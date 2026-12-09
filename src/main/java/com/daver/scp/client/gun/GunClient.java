package com.daver.scp.client.gun;

import com.daver.scp.item.ModItems;
import com.daver.scp.item.RifleItem;
import com.daver.scp.mission.MissionNet;
import io.netty.buffer.Unpooled;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import org.lwjgl.glfw.GLFW;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoObjectRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

import java.util.Random;

/**
 * First-person rifle: controls (left click fires, right click aims down the red-dot sight, R reloads) and the drawing of the
 * gun and arms with all the movement that makes it feel held: it lags behind the mouse, bobs with your steps, breathes when
 * still, leans when you strafe, drops to a carry pose when sprinting, kicks when it fires and comes up when you first take it.
 * Aiming moves the gun so the red dot sits exactly on the centre of the screen, which is where shots go.
 */
public final class GunClient {
	private GunClient() {}

	// poses in 1/16 block, camera space (x right, y up, z towards you); the gun's origin is its bore line at the receiver
	private static final float SIGHT_Y = 3.4f;   // must match tools/make_viewmodel.py
	/** The rifle is drawn this much larger, scaled about the sight glass so the red dot and the aim line do not move. */
	private static final float GUN_SCALE = 1.25f;
	private static final float[] HIP = {4.3f, -3.1f, -13.0f}, ADS = {0f, -SIGHT_Y, -5.2f};
	private static final float RETICLE_Z = -1.92f, RETICLE_R = 0.20f / 1.25f;   // the red dot sits on the sight's glass
	private static final Identifier RETICLE = new Identifier("scp_recovery", "textures/item/reddot.png");
	private static final Identifier FLASH = new Identifier("scp_recovery", "textures/item/muzzle_flash.png");
	private static float flashRoll = 0;
	private static final Identifier CROSS_DOT = new Identifier("scp_recovery", "textures/gui/crosshair_dot.png");
	private static float spread = 0;
	private static float glintX = 0, glintY = 0;   // where the reflection sits on the sight's glass
	private static final long RELOAD_MS = 2500, FIRE_MS = 90;   // about 600 rounds a minute, full auto

	public static float aim = 0;                 // 0 = hip, 1 = looking down the sight (smoothed)
	private static boolean aimWanted = false, wasHolding = false;
	private static long reloadStart = -1, lastFire = 0, lastFrame = -1;
	private static int ammoBeforeReload = 0;
	private static float recoil = 0, recoilRoll = 0, drawT = 1, sprintT = 0, strafeT = 0, hugT = 0;
	private static float lagYaw, lagPitch; private static boolean lagInit = false;
	private static final Random rnd = new Random();
	private static KeyBinding reloadKey;
	private static boolean reloadKeyWasDown = false;
	private static ViewModelActor vm;
	private static GeoObjectRenderer<ViewModelActor> renderer;

	public static void register() {
		reloadKey = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.scp_recovery.reload", GLFW.GLFW_KEY_R, "key.categories.scp_recovery"));
		ClientTickEvents.END_CLIENT_TICK.register(GunClient::tick);
	}

	public static boolean holding() {
		MinecraftClient mc = MinecraftClient.getInstance();
		return mc.player != null && mc.player.getMainHandStack().isOf(ModItems.RIFLE);
	}

	public static boolean reloading() { return reloadStart >= 0 && System.currentTimeMillis() - reloadStart < RELOAD_MS; }

	private static int ammo(ItemStack s) { return s.hasNbt() && s.getNbt().contains("ammo") ? s.getNbt().getInt("ammo") : RifleItem.MAG; }

	/** Rounds to show on the HUD: during a reload the old count stays until the new magazine is in. */
	public static int displayAmmo(ItemStack s) { return reloading() ? ammoBeforeReload : ammo(s); }

	private static void tick(MinecraftClient mc) {
		boolean holding = holding();
		if (holding && !wasHolding) { drawT = 0; reloadStart = -1; actor().play("idle"); }
		if (!holding && wasHolding) { aim = 0; lensOff(mc); }
		wasHolding = holding;
		boolean free = holding && mc.currentScreen == null;
		aimWanted = free && mc.options.useKey.isPressed() && !reloading() && drawT > 0.8f;
		if (aimWanted && mc.player.isSprinting()) mc.player.setSprinting(false);
		// Read the physical key instead of relying on the key-binding press: Iris also binds R ("reload shaders") and Minecraft only
		// delivers a shared key to one of the two bindings, which used to swallow the rifle reload.
		boolean down = false;
		if (free) {
			net.minecraft.client.util.InputUtil.Key bound = KeyBindingHelper.getBoundKeyOf(reloadKey);
			if (bound.getCategory() == net.minecraft.client.util.InputUtil.Type.KEYSYM)
				down = net.minecraft.client.util.InputUtil.isKeyPressed(mc.getWindow().getHandle(), bound.getCode());
		}
		if (down && !reloadKeyWasDown) startReload(mc);
		reloadKeyWasDown = down;
		while (reloadKey.wasPressed()) if (free) startReload(mc);   // still honours a binding that does not clash
		if (reloadStart >= 0 && !reloading()) { reloadStart = -1; actor().play("idle"); }
		// full auto: hold the fire button and it keeps firing (a click still fires one round)
		if (free && mc.options.attackKey.isPressed() && !reloading()) tryFire();
	}

	/** Left click with the rifle (called instead of the normal attack). */
	public static void tryFire() {
		MinecraftClient mc = MinecraftClient.getInstance();
		long now = System.currentTimeMillis();
		if (!holding() || reloading() || drawT < 0.8f || now - lastFire < FIRE_MS) return;
		if (ammo(mc.player.getMainHandStack()) <= 0) {
			mc.getSoundManager().play(PositionedSoundInstance.master(SoundEvents.BLOCK_LEVER_CLICK, 1.8f, 0.5f));   // dry click
			lastFire = now; startReload(mc);
			return;
		}
		lastFire = now;
		actor().play("fire");
		recoil = 1f; recoilRoll = rnd.nextFloat() * 2 - 1; flashRoll = rnd.nextFloat() * 90f;
		send("rifle_fire", aim > 0.6f ? 1 : 0);
	}

	/** Starts a reload as if the reload key had been pressed (used by the self-test, which cannot press real keys). */
	public static void requestReload() {
		MinecraftClient mc = MinecraftClient.getInstance();
		if (holding() && mc.currentScreen == null) startReload(mc);
	}

	private static void startReload(MinecraftClient mc) {
		if (reloading() || ammo(mc.player.getMainHandStack()) >= RifleItem.MAG) return;
		ammoBeforeReload = ammo(mc.player.getMainHandStack());
		reloadStart = System.currentTimeMillis();
		actor().play("reload");
		send("rifle_reload", 0);
	}

	private static void send(String kind, int v) {
		PacketByteBuf buf = new PacketByteBuf(Unpooled.buffer());
		buf.writeString(kind); buf.writeInt(v);
		ClientPlayNetworking.send(MissionNet.IN, buf);
	}

	private static ViewModelActor actor() {
		if (vm == null) vm = new ViewModelActor();
		return vm;
	}

	private static GeoObjectRenderer<ViewModelActor> renderer() {
		if (renderer == null) {
			renderer = new GeoObjectRenderer<>(new GeoModel<>() {
				@Override public Identifier getModelResource(ViewModelActor a) { return ViewModelActor.MODEL; }
				@Override public Identifier getTextureResource(ViewModelActor a) { return ViewModelActor.TEXTURE; }
				@Override public Identifier getAnimationResource(ViewModelActor a) { return ViewModelActor.ANIMS; }
				// see-through glass on the sight needs blending
				@Override public net.minecraft.client.render.RenderLayer getRenderType(ViewModelActor a, Identifier texture) {
					return net.minecraft.client.render.RenderLayer.getEntityTranslucent(texture);
				}
				// the reflection on the glass slides as the gun moves, which is what makes it read as glass
				@Override public void setCustomAnimations(ViewModelActor a, long id, software.bernie.geckolib.core.animation.AnimationState<ViewModelActor> state) {
					var glint = getAnimationProcessor().getBone("glint");
					if (glint != null) { glint.setPosX(-glintX); glint.setPosY(glintY); }
					// the modelled glass is only for looking at the sight from outside; while aiming the lens shader takes over
					float vis = 1 - MathHelper.clamp((aim - 0.3f) / 0.4f, 0, 1);
					for (String name : new String[] {"lens", "glint"}) {
						var b = getAnimationProcessor().getBone(name);
						if (b != null) { b.setScaleX(vis); b.setScaleY(vis); b.setScaleZ(vis); }
					}
				}
			});
			renderer.addRenderLayer(new AutoGlowingGeoLayer<>(renderer));
		}
		return renderer;
	}

	private static float ease(float x) { x = MathHelper.clamp(x, 0, 1); return x * x * (3 - 2 * x); }

	/** Draws the rifle and arms in first person. Returns false when the player is not holding the rifle. */
	public static boolean render(float tickDelta, MatrixStack ms, VertexConsumerProvider.Immediate buf, ClientPlayerEntity p, int light) {
		if (!p.getMainHandStack().isOf(ModItems.RIFLE)) { lagInit = false; return false; }
		long nowNs = System.nanoTime();
		float dt = lastFrame < 0 ? 0.016f : Math.min(0.1f, (nowNs - lastFrame) / 1e9f); lastFrame = nowNs;
		float kAim = 1 - (float) Math.exp(-dt * 13), kLag = 1 - (float) Math.exp(-dt * 10), kSlow = 1 - (float) Math.exp(-dt * 7);
		aim += ((aimWanted ? 1 : 0) - aim) * kAim;
		drawT = Math.min(1, drawT + dt / 0.6f);
		sprintT += ((p.isSprinting() && !aimWanted && !reloading() ? 1 : 0) - sprintT) * kSlow;
		recoil *= (float) Math.exp(-dt * 15);
		float e = ease(aim), steady = 1 - 0.85f * e;

		// look sway: the gun trails behind the camera when you turn, then settles
		float yaw = p.getYaw(tickDelta), pitch = p.getPitch(tickDelta);
		if (!lagInit) { lagYaw = yaw; lagPitch = pitch; lagInit = true; }
		lagYaw += MathHelper.wrapDegrees(yaw - lagYaw) * kLag; lagPitch += (pitch - lagPitch) * kLag;
		float swYaw = MathHelper.clamp(MathHelper.wrapDegrees(yaw - lagYaw), -14, 14), swPitch = MathHelper.clamp(pitch - lagPitch, -12, 12);
		glintX = MathHelper.clamp(-swYaw * 0.05f - 0.12f * aim, -0.3f, 0.3f);
		glintY = MathHelper.clamp(swPitch * 0.05f + 0.1f * aim, -0.3f, 0.3f);

		// walking: a figure-8 that follows the player's stride; breathing when still; lean into strafes
		float strideF = -(p.horizontalSpeed + (p.horizontalSpeed - p.prevHorizontalSpeed) * tickDelta);
		float stride = MathHelper.lerp(tickDelta, p.prevStrideDistance, p.strideDistance);
		float phase = strideF * (float) Math.PI;
		float bobX = MathHelper.sin(phase) * stride * 2.4f, bobY = -Math.abs(MathHelper.cos(phase) * stride) * 3.0f, bobRoll = MathHelper.sin(phase) * stride * 5f;
		float t = (System.currentTimeMillis() % 100000) / 1000f;
		float breatheY = MathHelper.sin(t * 1.6f) * 0.2f, breatheP = MathHelper.sin(t * 1.6f + 0.7f) * 0.45f;
		float side = p.input != null ? p.input.movementSideways : 0;
		strafeT += (side - strafeT) * kSlow;

		// pose: hip <-> sight, plus carry pose when sprinting, plus coming up when drawn
		float x = MathHelper.lerp(e, HIP[0], ADS[0]), y = MathHelper.lerp(e, HIP[1], ADS[1]), z = MathHelper.lerp(e, HIP[2], ADS[2]);
		float rx = MathHelper.lerp(e, 0.8f, 0f), ry = MathHelper.lerp(e, 2.2f, 0f), rz = 0;
		x += (-1.2f) * sprintT; y += (-1.6f) * sprintT; z += 1.2f * sprintT; rx += -18 * sprintT; ry += 34 * sprintT; rz += 12 * sprintT;
		// hiding: the rifle is pulled in against the chest and down out of the picture, so eyes down shows the snow
		hugT += ((com.daver.scp.client.MissionClient.hiding() ? 1 : 0) - hugT) * kSlow;
		if (hugT > 0.97f) return true;
		float hg = ease(hugT);
		x += -3f * hg; y += -15f * hg; z += 2f * hg; rx += -35 * hg; rz += 30 * hg;
		float d = 1 - ease(drawT);
		y += -11 * d; rx += -42 * d; rz += 18 * d;
		// movement and sway, much calmer while aiming
		x += (bobX - swYaw * 0.07f) * steady; y += (bobY + breatheY + swPitch * 0.06f) * steady;
		rx += (breatheP + swPitch * 0.32f) * steady; ry += swYaw * 0.32f * steady; rz += (bobRoll + strafeT * 4.5f) * steady;
		// recoil: back, muzzle up, a little roll
		z += recoil * (1.8f - 0.7f * e); rx += recoil * (5.5f - 3f * e); rz += recoil * recoilRoll * (2.4f - 1.6f * e);

		ms.push();
		ms.translate(x / 16f, y / 16f, z / 16f);
		ms.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(rz));
		ms.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(ry));
		ms.multiply(RotationAxis.POSITIVE_X.rotationDegrees(rx));
		ms.translate(0, SIGHT_Y / 16f, LENS_Z / 16f);
		ms.scale(GUN_SCALE, GUN_SCALE, GUN_SCALE);
		ms.translate(0, -SIGHT_Y / 16f, -LENS_Z / 16f);
		ms.push();
		ms.translate(-0.5f, -0.51f, -0.5f);   // GeoObjectRenderer centres objects on a block; undo that
		renderer().render(ms, actor(), buf, null, null, light);
		ms.pop();
		if (!reloading()) drawReticle(ms, buf);   // after the glass, so the glass does not cover it
		if (recoil > 0.45f && aim < 0.6f && !reloading()) drawFlash(ms, buf);
		placeLens(ms, e);
		ms.pop();
		buf.draw();
		return true;
	}

	// ------------------------------------------------------------------ lens shader (shaders/program/scp_sight.fsh)
	private static final float LENS_Z = -1.97f, LENS_R = 0.84f;   // the sight's front glass, in gun units (see make_viewmodel.py)
	private static net.minecraft.client.gl.PostEffectProcessor lensFx = null;

	/** Works out where the sight's glass is on screen this frame and hands it to the lens shader. */
	private static void placeLens(MatrixStack ms, float aimEased) {
		MinecraftClient mc = MinecraftClient.getInstance();
		float strength = MathHelper.clamp((aimEased - 0.55f) / 0.4f, 0, 1);
		if (strength <= 0 || reloading()) { lensOff(mc); return; }
		org.joml.Matrix4f pose = new org.joml.Matrix4f(ms.peek().getPositionMatrix());
		org.joml.Matrix4f proj = new org.joml.Matrix4f(com.mojang.blaze3d.systems.RenderSystem.getProjectionMatrix());
		org.joml.Vector4f c = proj.transform(pose.transform(new org.joml.Vector4f(0, SIGHT_Y / 16f, LENS_Z / 16f, 1)));
		org.joml.Vector4f r = proj.transform(pose.transform(new org.joml.Vector4f(LENS_R / 16f, SIGHT_Y / 16f, LENS_Z / 16f, 1)));
		if (c.w <= 0 || r.w <= 0) { lensOff(mc); return; }
		float aspect = (float) mc.getWindow().getFramebufferWidth() / Math.max(1, mc.getWindow().getFramebufferHeight());
		float cx = c.x / c.w * 0.5f + 0.5f, cy = c.y / c.w * 0.5f + 0.5f, rx = r.x / r.w * 0.5f + 0.5f, ry = r.y / r.w * 0.5f + 0.5f;
		float radius = (float) Math.hypot((rx - cx) * aspect, ry - cy);
		lensOn(mc, strength, cx, cy, radius);
	}

	private static void lensOn(MinecraftClient mc, float strength, float cx, float cy, float radius) {
		if (com.daver.scp.client.cinematic.PostFx.isActive()) return;   // the dying-vision effect has the screen
		var acc = (com.daver.scp.mixin.GameRendererAccessor) mc.gameRenderer;
		if (lensFx == null || acc.scp$getPostProcessor() != lensFx) {
			acc.scp$loadPostProcessor(new Identifier("scp_recovery", "shaders/post/sight.json"));
			lensFx = acc.scp$getPostProcessor();
		}
		if (lensFx == null) return;
		for (net.minecraft.client.gl.PostEffectPass pass : ((com.daver.scp.mixin.PostEffectProcessorAccessor) lensFx).scp$getPasses()) {
			var prog = pass.getProgram();
			var u = prog.getUniformByName("Center"); if (u != null) u.set(cx, cy);
			u = prog.getUniformByName("Radius"); if (u != null) u.set(radius);
			u = prog.getUniformByName("Strength"); if (u != null) u.set(strength);
			u = prog.getUniformByName("Glint"); if (u != null) u.set(glintX * 1.5f, glintY * 1.5f);
		}
	}

	private static void lensOff(MinecraftClient mc) {
		if (lensFx == null) return;
		var acc = (com.daver.scp.mixin.GameRendererAccessor) mc.gameRenderer;
		if (acc.scp$getPostProcessor() == lensFx) mc.gameRenderer.disablePostProcessor();   // only ever switch off our own effect
		lensFx = null;
	}

	/** The muzzle flash: one flat star that always faces the camera, at the end of the barrel, for the first few frames after a shot. */
	private static void drawFlash(MatrixStack ms, VertexConsumerProvider buf) {
		var vc = buf.getBuffer(net.minecraft.client.render.RenderLayer.getEyes(FLASH));
		org.joml.Matrix4f m = ms.peek().getPositionMatrix(); org.joml.Matrix3f n = ms.peek().getNormalMatrix();
		float s = (1.6f + 1.4f * recoil) / 16f, cx = 0f, cy = 0.3f / 16f, z = -23.0f / 16f;
		double a = Math.toRadians(flashRoll); float ca = (float) Math.cos(a), sa = (float) Math.sin(a);
		float[][] q = {{-1, -1, 0, 1}, {1, -1, 1, 1}, {1, 1, 1, 0}, {-1, 1, 0, 0}};
		for (int pass = 0; pass < 2; pass++)
			for (int i = 0; i < 4; i++) {
				float[] v = q[pass == 0 ? i : 3 - i];
				float vx = (v[0] * ca - v[1] * sa) * s, vy = (v[0] * sa + v[1] * ca) * s;
				vc.vertex(m, cx + vx, cy + vy, z).color(255, 255, 255, 255).texture(v[2], v[3])
					.overlay(net.minecraft.client.render.OverlayTexture.DEFAULT_UV).light(0xF000F0).normal(n, 0, 0, 1).next();
			}
	}

	/** The red dot: a smooth glowing disc (not pixel art) on the sight's glass, always full brightness. */
	private static void drawReticle(MatrixStack ms, VertexConsumerProvider buf) {
		var vc = buf.getBuffer(net.minecraft.client.render.RenderLayer.getEyes(RETICLE));
		org.joml.Matrix4f m = ms.peek().getPositionMatrix(); org.joml.Matrix3f n = ms.peek().getNormalMatrix();
		float r = RETICLE_R / 16f, cy = SIGHT_Y / 16f, z = RETICLE_Z / 16f;
		float[][] q = {{-r, -r, 0, 1}, {r, -r, 1, 1}, {r, r, 1, 0}, {-r, r, 0, 0}};
		for (int pass = 0; pass < 2; pass++)   // both windings, so it shows whichever way the quad faces
			for (int i = 0; i < 4; i++) {
				float[] v = q[pass == 0 ? i : 3 - i];
				vc.vertex(m, v[0], cy + v[1], z).color(255, 255, 255, 255).texture(v[2], v[3])
					.overlay(net.minecraft.client.render.OverlayTexture.DEFAULT_UV).light(0xF000F0).normal(n, 0, 0, 1).next();
			}
	}

	/**
	 * Hip-fire crosshair: four thin lines and a soft round dot, drawn at the screen's real pixel size so it stays fine
	 * (not chunky). The gap opens while you move and when the rifle kicks, and it fades away as you aim down the sight.
	 */
	public static void drawCrosshair(net.minecraft.client.gui.DrawContext ctx, int w, int h) {
		MinecraftClient mc = MinecraftClient.getInstance();
		float alpha = 1 - MathHelper.clamp(aim / 0.3f, 0, 1);
		if (alpha <= 0.01f) return;
		float speed = mc.player == null ? 0 : (float) mc.player.getVelocity().horizontalLength();
		spread += (MathHelper.clamp(speed * 45f, 0, 9) + recoil * 10 - spread) * 0.25f;
		float sf = (float) mc.getWindow().getScaleFactor();
		ctx.getMatrices().push();
		ctx.getMatrices().scale(1 / sf, 1 / sf, 1);
		int cx = Math.round(w * sf / 2f), cy = Math.round(h * sf / 2f), gap = Math.round(6 + spread), len = 8;
		int line = com.daver.scp.client.Ui.argb(0.9f * alpha, 0xFFFFFF), edge = com.daver.scp.client.Ui.argb(0.3f * alpha, 0x000000);
		int[][] bars = {{cx - gap - len, cy, len, 1}, {cx + gap + 1, cy, len, 1}, {cx, cy - gap - len, 1, len}, {cx, cy + gap + 1, 1, len}};
		for (int[] b : bars) ctx.fill(b[0] - 1, b[1] - 1, b[0] + b[2] + 1, b[1] + b[3] + 1, edge);
		for (int[] b : bars) ctx.fill(b[0], b[1], b[0] + b[2], b[1] + b[3], line);
		com.mojang.blaze3d.systems.RenderSystem.enableBlend();
		ctx.setShaderColor(1f, 1f, 1f, 0.95f * alpha);
		ctx.drawTexture(CROSS_DOT, cx - 3, cy - 3, 0, 0, 7, 7, 7, 7);
		ctx.setShaderColor(1f, 1f, 1f, 1f);
		ctx.getMatrices().pop();
	}
}
