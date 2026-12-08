package com.daver.scp.client.menu;

import com.daver.scp.ScpMod;
import com.daver.scp.client.Ui;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.systems.VertexSorter;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.screen.option.OptionsScreen;
import net.minecraft.client.gui.screen.world.SelectWorldScreen;
import net.minecraft.client.render.DiffuseLighting;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.opengl.GL11;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoObjectRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * The main menu: a live 3D Foundation break room (Site-19). Scientists drink coffee, talk and walk between the blast door and the
 * terminal, SCP-999 wanders the floor. The menu options are objects in the room (blast door = deploy, terminal = settings,
 * memorial board = credits, SCP-999 can be petted); quit and the Minecraft menu sit in a corner row. Hover anything and it
 * lights up; every exit fades through black.
 *
 * Hover detection uses a steady camera (it follows the mouse but ignores the hover zoom), so zooming in on an object can never
 * move the object out from under the mouse and make the zoom flicker.
 */
public class SiteMenuScreen extends Screen {
	/** Set when the player asks for the normal Minecraft title screen, so the replacement lets it through once. */
	public static boolean allowVanilla = false;
	/** How many times the hovered item has changed (the self-running demo uses it to prove the hover does not flicker). */
	public static int hoverChanges = 0;

	private static final float U = 1f / 16f;   // model units to blocks
	// GeckoLib bakes Bedrock models with x mirrored, so the room appears with model x flipped: world x = -model x.
	// Everything here (actor paths, hotspot boxes) is written in model coordinates and flipped only when drawn or projected.
	private static final float CAM_Z = 1.9f / U;   // camera position along z, in room units
	private static final float ZB = -144;          // back wall

	private static GeoObjectRenderer<MenuActor> roomRenderer, actorRenderer;
	private final MenuActor room = new MenuActor("site_room", "site_room", "site_room", "idle");
	private final MenuActor sciA = new MenuActor("scientist", "scientist_a", "scientist", "drink").at(-88, 0, -116, 90);
	private final MenuActor sciB = new MenuActor("scientist", "scientist_b", "scientist", "talk").at(-72, 0, -104, 120);
	private final MenuActor sciC = new MenuActor("scientist", "scientist_c", "scientist", "walk").at(-10, 0, -122, 0);
	private final MenuActor scp999 = new MenuActor("scp999", "scp999", "scp999", "idle").at(10, 0, -70, 180);
	private final List<MenuActor> actors = List.of(sciA, sciB, sciC, scp999);

	/** A menu item. Room items have a hit box and a label anchor in room units; corner items have neither. */
	private record Item(String label, String sub, boolean inRoom, float x0, float y0, float z0, float x1, float y1, float z1,
	                    float ax, float ay, float az, boolean fade, Runnable action) {}
	private final List<Item> items = new ArrayList<>();
	private float[][] hitRects = new float[0][];    // where the mouse hits (steady camera)
	private float[][] drawRects = new float[0][];   // where things are drawn (with the hover lean)
	private float[] glow = new float[0];
	private int hovered = -1, idx999 = -1;
	private long opened = -1, last = -1, shown = -1;
	private float camYaw = 0, camPitch = 5, leanYaw = 0, leanPitch = 0, camFov = 62;
	private long happyUntil = 0;
	private int kbIndex = -1; private int lastMx = -1, lastMy = -1;   // keyboard focus (Tab / arrows), cleared when the mouse moves
	private Runnable pending = null; private long fadeStart = 0;       // the action waiting for the fade to black

	// Furniture footprints (x0, z0, x1, z1 in room units) the scientist and SCP-999 must keep clear of.
	private static final float[][] OBSTACLES = {
		{-112, -139, -94, -89},   // coffee counter
		{-112, -84, -102, -74},   // water cooler
		{-110, -70, -102, -62},   // bin
		{-76, -78, -44, -54},     // table
		{-88, -75, -77, -65},     // chair
		{-43, -71, -31, -61},     // chair
		{46, -144, 78, -124},     // terminal desk
		{98, -68, 112, -55}, {98, -54, 112, -41},   // filing cabinets
		{-93, -97, -83, -91},     // wet floor sign
		{-96, -124, -80, -108}, {-80, -112, -64, -96}   // the two scientists standing by the coffee machine
	};
	// walker route (room units): x, z, pause seconds, facing while paused (0 = looking at the back wall). Checked against OBSTACLES with 8 units of margin.
	private static final float[][] PATH = {{-10, -122, 3, 0}, {30, -100, 0, 0}, {63, -112, 5, 0}, {66, -60, 0, 0}, {20, -34, 0, 0}, {-10, -46, 0, 0}, {-12, -98, 0, 0}};
	private int pathIdx = 1; private double pauseLeft = 0, blockedFor = 0;
	private double wanderX = -10, wanderZ = -90, wanderPause = 2;
	private final Random rnd = new Random();

	private record Heart(float x, float y, float vx, long born) {}
	private final List<Heart> hearts = new ArrayList<>();

	public SiteMenuScreen() { super(Text.literal("SCP: Recovery")); }

	@Override
	protected void init() {
		if (roomRenderer == null) {
			roomRenderer = new GeoObjectRenderer<>(model());
			roomRenderer.addRenderLayer(new AutoGlowingGeoLayer<>(roomRenderer));
			actorRenderer = new GeoObjectRenderer<>(model());
		}
		items.clear();
		// label anchors: DEPLOY sits on the door leaves, the terminal's label on its desk drawers (so the screen stays clear), CREDITS under the board
		items.add(new Item("DEPLOY", "MISSION 1  /  RECOVERY", true, -32, 0, -152, 32, 58, -143, 0, 40, -146, true, () -> client.setScreen(new SelectWorldScreen(this))));
		items.add(new Item("SETTINGS", "TERMINAL", true, 46, 22, -146, 78, 48, -124, 62, 13, -124, true, () -> client.setScreen(new OptionsScreen(this, client.options))));
		items.add(new Item("CREDITS", "MEMORIAL BOARD", true, -103, 20, -146, -55, 58, -141, -79, 17, -143, true, () -> client.setScreen(new MenuCreditsScreen(this))));
		items.add(new Item("SCP-999", "OBJECT CLASS: SAFE", true, 0, 0, 0, 0, 0, 0, 0, 0, 0, false, this::pet999));
		idx999 = 3;
		items.add(new Item("MINECRAFT MENU", "", false, 0, 0, 0, 0, 0, 0, 0, 0, 0, true, () -> { allowVanilla = true; client.setScreen(new TitleScreen(false)); }));
		items.add(new Item("QUIT", "", false, 0, 0, 0, 0, 0, 0, 0, 0, 0, true, () -> client.scheduleStop()));
		hitRects = new float[items.size()][];
		drawRects = new float[items.size()][];
		if (glow.length != items.size()) glow = new float[items.size()];
		if (opened < 0) { opened = System.currentTimeMillis(); shown = -1; }
		else shown = System.currentTimeMillis();   // fade back in when returning from another screen
		pending = null;
	}

	private static GeoModel<MenuActor> model() {
		return new GeoModel<>() {
			@Override public Identifier getModelResource(MenuActor a) { return a.model; }
			@Override public Identifier getTextureResource(MenuActor a) { return a.texture; }
			@Override public Identifier getAnimationResource(MenuActor a) { return a.animations; }
			// the default fills in world values (time of day etc.), but the title screen has no world; our animations do not use them
			@Override public void applyMolangQueries(MenuActor a, double animTime) { }
		};
	}

	@Override public boolean shouldCloseOnEsc() { return false; }

	private void click(float pitch) {
		client.getSoundManager().play(PositionedSoundInstance.master(SoundEvent.of(new Identifier(ScpMod.MOD_ID, "radio_click")), pitch, 0.5f));
	}

	private void pet999() {
		happyUntil = System.currentTimeMillis() + 3000; wanderPause = 3.0;
		client.getSoundManager().play(PositionedSoundInstance.master(SoundEvents.ENTITY_SLIME_SQUISH_SMALL, 1.5f, 0.9f));
		float[] r = drawRects[idx999];
		// hearts pop out sideways from the blob and rise either side of its label, never through the text
		if (r != null) for (int i = 0; i < 8; i++) {
			float side = i % 2 == 0 ? -1 : 1;
			hearts.add(new Heart((r[0] + r[2]) / 2 + side * (8 + rnd.nextFloat() * 6), (r[1] + r[3]) / 2, side * (34 + rnd.nextFloat() * 26), System.currentTimeMillis() + i * 120L));
		}
	}

	// ------------------------------------------------------------------ people and SCP-999 moving around
	private void simulate(double dt) {
		// walker: follow the loop of waypoints, pausing at the door and the terminal; stop and look if SCP-999 is in the way
		float[] wp = PATH[pathIdx];
		if (pauseLeft > 0) {
			pauseLeft -= dt; sciC.anim = "idle"; sciC.yaw = approachAngle(sciC.yaw, wp[3], (float) (dt * 240));
			if (pauseLeft <= 0) pathIdx = (pathIdx + 1) % PATH.length;
		} else {
			double dx = wp[0] - sciC.x, dz = wp[1] - sciC.z, d = Math.hypot(dx, dz), step = 21 * dt;
			double ox = scp999.x - sciC.x, oz = scp999.z - sciC.z, od = Math.hypot(ox, oz);
			boolean blocked = od < 26 && d > 1e-3 && (ox * dx + oz * dz) / (od * d) > 0.2;   // SCP-999 close and ahead
			if (blocked) {
				sciC.anim = "idle"; blockedFor += dt;
				sciC.yaw = approachAngle(sciC.yaw, (float) Math.toDegrees(Math.atan2(-ox, -oz)), (float) (dt * 240));   // look down at it
				if (blockedFor > 1.6 && wanderPause > 0) { wanderPause = 0; pickWander(); }   // it notices and moves along
			} else if (d <= step) {
				blockedFor = 0; sciC.x = wp[0]; sciC.z = wp[1]; if (wp[2] > 0) pauseLeft = wp[2]; else pathIdx = (pathIdx + 1) % PATH.length;
			} else {
				blockedFor = 0; sciC.x += dx / d * step; sciC.z += dz / d * step; sciC.anim = "walk";
				sciC.yaw = approachAngle(sciC.yaw, (float) Math.toDegrees(Math.atan2(-dx, -dz)), (float) (dt * 300));
			}
		}
		// SCP-999: always keeps its face towards you (leaning a little into the way it moves), wanders off the walking route
		float face = (float) Math.toDegrees(Math.atan2(scp999.x, -(CAM_Z - scp999.z)));
		if (System.currentTimeMillis() < happyUntil) {
			scp999.anim = "happy"; scp999.yaw = approachAngle(scp999.yaw, face, (float) (dt * 360));
			return;
		}
		if (wanderPause > 0) { wanderPause -= dt; scp999.anim = "idle"; scp999.yaw = approachAngle(scp999.yaw, face, (float) (dt * 150)); return; }
		double dx = wanderX - scp999.x, dz = wanderZ - scp999.z, d = Math.hypot(dx, dz), step = 11 * dt;
		if (d <= step) { wanderPause = 1.5 + rnd.nextDouble() * 3.5; pickWander(); }
		else {
			scp999.x += dx / d * step; scp999.z += dz / d * step; scp999.anim = "crawl";
			float move = (float) Math.toDegrees(Math.atan2(-dx, -dz));
			scp999.yaw = approachAngle(scp999.yaw, face + MathHelper.clamp(MathHelper.wrapDegrees(move - face), -40, 40), (float) (dt * 160));
		}
	}

	private void pickWander() {
		for (int tries = 0; tries < 40; tries++) {
			double x = -18 + rnd.nextDouble() * 36, z = -112 + rnd.nextDouble() * 50;   // its whole body stays inside the yellow floor square
			if (nearObstacle(x, z, 14) || distToPath(x, z) < 8) continue;
			wanderX = x; wanderZ = z; return;
		}
		wanderX = -10; wanderZ = -90;
	}

	private static boolean nearObstacle(double x, double z, double pad) {
		for (float[] o : OBSTACLES) if (x > o[0] - pad && x < o[2] + pad && z > o[1] - pad && z < o[3] + pad) return true;
		return false;
	}

	private static double distToPath(double x, double z) {
		double best = 1e9;
		for (int i = 0; i < PATH.length; i++) {
			float[] a = PATH[i], b = PATH[(i + 1) % PATH.length];
			double vx = b[0] - a[0], vz = b[1] - a[1], t = MathHelper.clamp(((x - a[0]) * vx + (z - a[1]) * vz) / (vx * vx + vz * vz), 0, 1);
			best = Math.min(best, Math.hypot(x - (a[0] + vx * t), z - (a[1] + vz * t)));
		}
		return best;
	}

	private static float approachAngle(float cur, float target, float maxStep) {
		float d = MathHelper.wrapDegrees(target - cur);
		return cur + MathHelper.clamp(d, -maxStep, maxStep);
	}

	// ------------------------------------------------------------------ camera
	private Matrix4f view(float yaw, float pitch) {
		return new Matrix4f().rotateX((float) Math.toRadians(pitch)).rotateY((float) Math.toRadians(yaw)).translate(0, -1.72f, -1.9f);
	}

	private Matrix4f projection(float fov) {
		return new Matrix4f().perspective((float) Math.toRadians(fov), (float) client.getWindow().getFramebufferWidth() / Math.max(1, client.getWindow().getFramebufferHeight()), 0.05f, 100f);
	}

	/** Screen rectangle (gui pixels) covering a box given in room units, or null when behind the camera. */
	private float[] project(Matrix4f pv, float x0, float y0, float z0, float x1, float y1, float z1) {
		float minX = 1e9f, minY = 1e9f, maxX = -1e9f, maxY = -1e9f;
		for (int i = 0; i < 8; i++) {
			Vector4f v = pv.transform(new Vector4f(-((i & 1) == 0 ? x0 : x1) * U, ((i & 2) == 0 ? y0 : y1) * U, ((i & 4) == 0 ? z0 : z1) * U, 1f));
			if (v.w <= 0.01f) return null;
			float sx = (v.x / v.w + 1f) / 2f * width, sy = (1f - v.y / v.w) / 2f * height;
			minX = Math.min(minX, sx); maxX = Math.max(maxX, sx); minY = Math.min(minY, sy); maxY = Math.max(maxY, sy);
		}
		return new float[] {minX, minY, maxX, maxY};
	}

	private float[] point(Matrix4f pv, float x, float y, float z) {
		Vector4f v = pv.transform(new Vector4f(-x * U, y * U, z * U, 1f));
		if (v.w <= 0.01f) return null;
		return new float[] {(v.x / v.w + 1f) / 2f * width, (1f - v.y / v.w) / 2f * height};
	}

	private float[] boxOf(Item s, Matrix4f pv) {
		return s.label().equals("SCP-999") ? project(pv, (float) scp999.x - 12, 0, (float) scp999.z - 12, (float) scp999.x + 12, 16, (float) scp999.z + 12)
			: project(pv, s.x0(), s.y0(), s.z0(), s.x1(), s.y1(), s.z1());
	}

	// corner menu, bottom right: MINECRAFT MENU  QUIT
	private static final float CORNER_TRACK = 2f;
	private void layoutCorner() {
		float x = width - 24, y = height - 26;
		for (int i = items.size() - 1; i >= 0; i--) {
			Item it = items.get(i);
			if (it.inRoom()) continue;
			float w = Ui.width(it.label(), Ui.LABEL, CORNER_TRACK);
			float[] r = {x - w - 4, y - 6, x + 4, y + 12};
			hitRects[i] = r; drawRects[i] = r;
			x -= w + 22;
		}
	}

	@Override
	public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
		if (MenuDemo.active && MenuDemo.mx >= 0) { mouseX = Math.round(MenuDemo.mx); mouseY = Math.round(MenuDemo.my); }
		long now = System.nanoTime();
		double dt = last < 0 ? 0 : Math.min(0.1, (now - last) / 1e9); last = now;
		simulate(dt);
		Item hov = hovered >= 0 ? items.get(hovered) : null;

		// steady camera: follows the mouse a little. Hover detection uses only this one.
		float tYaw = (mouseX / (float) width - 0.5f) * 9f, tPitch = 5f + (mouseY / (float) height - 0.5f) * 4f;
		float k = (float) (1 - Math.exp(-dt * 3.0));
		camYaw += (tYaw - camYaw) * k; camPitch += (tPitch - camPitch) * k;
		// the lean towards a hovered object (and the zoom) are added on top for drawing only
		float wantLeanYaw = 0, wantLeanPitch = 0, wantFov = 62f;
		if (hov != null && hov.inRoom() && hovered != idx999) {   // no camera lean towards SCP-999, it is tiny and wanders
			float[] c = centre(hov);
			wantLeanYaw = -0.5f * tYaw + (float) Math.toDegrees(Math.atan2(c[0] * U, -(c[2] * U - 1.9f))) * 0.3f;
			wantLeanPitch = -0.4f * tPitch + (float) Math.toDegrees(Math.atan2(1.72f - c[1] * U, -(c[2] * U - 1.9f))) * 0.3f;
			wantFov = 56f;
		}
		leanYaw += (wantLeanYaw - leanYaw) * k; leanPitch += (wantLeanPitch - leanPitch) * k; camFov += (wantFov - camFov) * k;
		double t = (System.currentTimeMillis() % 100000) / 1000.0;
		float breathe = (float) (Math.sin(t * 0.5) * 0.25), sway = (float) (Math.sin(t * 0.31) * 0.35);

		float vYaw = camYaw + leanYaw + sway, vPitch = camPitch + leanPitch + breathe;
		Matrix4f proj = projection(camFov);
		Matrix4f pv = new Matrix4f(proj).mul(view(vYaw, vPitch));
		Matrix4f pvHit = new Matrix4f(projection(62f)).mul(view(camYaw, camPitch));
		draw3d(proj, vYaw, vPitch);

		// ---- hit areas (steady camera) and draw areas (with lean)
		for (int i = 0; i < items.size(); i++) {
			Item s = items.get(i);
			if (!s.inRoom()) continue;
			hitRects[i] = boxOf(s, pvHit); drawRects[i] = boxOf(s, pv);
		}
		layoutCorner();
		int over = -1; float overArea = 1e9f;
		for (int i = 0; i < items.size(); i++) {
			float[] r = hitRects[i];
			if (r == null) continue;
			float m = i == hovered ? 8 : 0;   // once hovered, the mouse has to leave by a margin before it lets go
			if (mouseX >= r[0] - m && mouseX <= r[2] + m && mouseY >= r[1] - m && mouseY <= r[3] + m) {
				float area = items.get(i).inRoom() ? (r[2] - r[0]) * (r[3] - r[1]) : 0;   // corner items win over the room behind them
				if (area < overArea) { overArea = area; over = i; }
			}
		}
		if (mouseX != lastMx || mouseY != lastMy) { if (lastMx >= 0) kbIndex = -1; lastMx = mouseX; lastMy = mouseY; }
		if (over < 0 && kbIndex >= 0) over = kbIndex;
		if (pending != null) over = hovered;   // freeze while fading out
		if (over != hovered) hoverChanges++;
		if (over != hovered && over >= 0 && over != idx999) click(1.3f);
		hovered = over;

		float intro = MathHelper.clamp((System.currentTimeMillis() - opened) / 1400f, 0f, 1f);
		drawHearts(ctx);   // under the labels
		List<float[]> plates = new ArrayList<>();
		for (int i = 0; i < items.size(); i++) {
			Item s = items.get(i);
			glow[i] += ((i == hovered ? 1f : 0f) - glow[i]) * Math.min(1f, (float) dt * 9f);
			if (!s.inRoom()) continue;
			float[] r = drawRects[i];
			if (r == null) continue;
			if (i == idx999) continue;   // SCP-999 is just a toy: no label, no backing plate, no brackets
			float[] anchor = point(pv, s.ax(), s.ay(), s.az());
			if (anchor == null) continue;
			String sub = s.sub();
			float half = Math.max(Ui.width(s.label(), Ui.HEAD, 2f), Ui.width(sub, Ui.LABEL, 1.5f)) / 2 + 8;
			float cx = MathHelper.clamp(anchor[0], half + 4, width - half - 4);
			float top = anchor[1] - 6;
			for (int pass = 0; pass < 3; pass++) for (float[] p : plates)   // step clear of labels already placed
				if (cx - half < p[2] + 6 && cx + half > p[0] - 6 && top - 6 < p[3] && top + 25 > p[1]) top = p[3] + 10;
			top = MathHelper.clamp(top, 30, height - 96);
			plates.add(new float[] {cx - half, top - 6, cx + half, top + 25});
			drawLabel(ctx, r, cx, top, half, s.label(), sub, glow[i], intro);
		}

		// ---- title block, small print, film look
		RenderSystem.enableBlend();
		ctx.setShaderColor(1f, 1f, 1f, 0.55f);
		ctx.drawTexture(new Identifier(ScpMod.MOD_ID, "textures/gui/cine/vignette.png"), 0, 0, width, height, 0, 0, 256, 256, 256, 256);
		int q = (int) ((System.currentTimeMillis() / 80) % 4);
		ctx.setShaderColor(1f, 1f, 1f, 0.04f);
		ctx.drawTexture(new Identifier(ScpMod.MOD_ID, "textures/gui/cine/grain.png"), 0, 0, width, height, (q % 2) * 128, (q / 2) * 128, 128, 128, 256, 256);
		ctx.setShaderColor(1f, 1f, 1f, 1f);
		Ui.scrimLeft(ctx, 0, height - 70, height, 260, 0.45f * intro);
		Ui.text(ctx, "SCP: RECOVERY", Ui.TITLE, 20, height - 58, Ui.WHITE, intro, Ui.LEFT, 2f);
		Ui.text(ctx, "A DAVER PRODUCTION", Ui.LABEL, 22, height - 26, Ui.DIM, intro, Ui.LEFT, 2f);
		long secs = (System.currentTimeMillis() / 1000) % 86400;
		Ui.text(ctx, String.format("SITE-19  /  STAFF AREA C  /  CAM 02     %02d:%02d:%02d", (secs / 3600 + 1) % 24, (secs / 60) % 60, secs % 60), Ui.LABEL, width - 18, 14, Ui.DIM, intro * 0.9f, Ui.RIGHT, 1.5f);
		drawCorner(ctx, intro);

		// ---- fades: in on open / return, out before leaving
		float back = MathHelper.clamp((System.currentTimeMillis() - shown) / 350f, 0f, 1f);
		float black = Math.max(1f - intro, shown < 0 ? 0f : 1f - back);
		if (pending != null) {
			float f = MathHelper.clamp((System.currentTimeMillis() - fadeStart) / 380f, 0f, 1f);
			black = Math.max(black, f);
			if (f >= 1f) { Runnable a = pending; pending = null; client.execute(a); }
		}
		if (black > 0.004f) ctx.fill(0, 0, width, height, Ui.argb(black, 0x000000));
	}

	private void drawCorner(DrawContext ctx, float intro) {
		float[] first = null, lastR = null;
		for (int i = 0; i < items.size(); i++) if (!items.get(i).inRoom() && hitRects[i] != null) { if (first == null) first = hitRects[i]; lastR = hitRects[i]; }
		if (first != null) Ui.scrim(ctx, Math.round((first[0] + lastR[2]) / 2), Math.round(first[1] - 2), Math.round(first[3] + 2), Math.round((lastR[2] - first[0]) / 2 + 18), 0.55f * intro);
		for (int i = 0; i < items.size(); i++) {
			Item it = items.get(i); float[] r = hitRects[i];
			if (it.inRoom() || r == null) continue;
			float g = glow[i], cx = r[2] - 4, w = Ui.width(it.label(), Ui.LABEL, CORNER_TRACK);
			int col = g > 0.5f ? 0xFFF4DE : 0xDAD6CC;
			if (g > 0.02f) for (int a = 0; a < 8; a++) {
				double ang = a * Math.PI / 4;
				Ui.text(ctx, it.label(), Ui.LABEL, cx + (float) Math.cos(ang), r[1] + 6 + (float) Math.sin(ang), 0xFFD9A0, g * 0.18f * intro, Ui.RIGHT, CORNER_TRACK);
			}
			Ui.text(ctx, it.label(), Ui.LABEL, cx, r[1] + 6, col, intro, Ui.RIGHT, CORNER_TRACK);
			ctx.fill(Math.round(cx - w * g), Math.round(r[1] + 13), Math.round(cx), Math.round(r[1] + 14), Ui.argb(g * intro, Ui.RED));
			if (g > 0.02f) {   // brackets either side of the hovered item, same language as the room labels
				int c = Ui.argb(g * 0.8f * intro, Ui.WHITE), x0 = Math.round(cx - w - 7), x1 = Math.round(cx + 6), y0 = Math.round(r[1] + 3);
				ctx.fill(x0, y0, x0 + 3, y0 + 1, c); ctx.fill(x0, y0, x0 + 1, y0 + 12, c); ctx.fill(x0, y0 + 11, x0 + 3, y0 + 12, c);
				ctx.fill(x1 - 3, y0, x1, y0 + 1, c); ctx.fill(x1 - 1, y0, x1, y0 + 12, c); ctx.fill(x1 - 3, y0 + 11, x1, y0 + 12, c);
			}
		}
	}

	private void drawHearts(DrawContext ctx) {
		long now = System.currentTimeMillis();
		hearts.removeIf(h -> now - h.born() > 1400);
		for (Heart h : hearts) {
			float age = (now - h.born()) / 1000f;
			if (age < 0) continue;
			float a = MathHelper.clamp(1.2f - age / 1.2f, 0f, 1f);
			float out = 1 - (float) Math.exp(-age * 3);   // fly out sideways quickly, then drift up
			int x = Math.round(h.x() + h.vx() * out + (float) Math.sin(age * 6 + h.vx()) * 2), y = Math.round(h.y() - age * 30);
			int c = Ui.argb(a, 0xFF8FB0), o = Ui.argb(a * 0.6f, 0x3A0A14);
			// 5x4 pixel heart, doubled
			int[][] px = {{1, 0}, {3, 0}, {0, 1}, {1, 1}, {2, 1}, {3, 1}, {4, 1}, {1, 2}, {2, 2}, {3, 2}, {2, 3}};
			for (int[] p : px) ctx.fill(x + p[0] * 2 - 4, y + p[1] * 2 + 1, x + p[0] * 2 - 2, y + p[1] * 2 + 3, o);
			for (int[] p : px) ctx.fill(x + p[0] * 2 - 5, y + p[1] * 2, x + p[0] * 2 - 3, y + p[1] * 2 + 2, c);
		}
	}

	/** Last hit rectangle of a menu item (used by the self-running demo). */
	public float[] spotRect(String label) {
		for (int i = 0; i < items.size() && i < hitRects.length; i++) if (items.get(i).label().equals(label)) return hitRects[i];
		return null;
	}

	private float[] centre(Item s) {
		if (s.label().equals("SCP-999")) return new float[] {-(float) scp999.x, 8, (float) scp999.z};
		return new float[] {-(s.x0() + s.x1()) / 2, (s.y0() + s.y1()) / 2, (s.z0() + s.z1()) / 2};
	}

	private void drawLabel(DrawContext ctx, float[] r, float cx, float top, float half, String label, String sub, float g, float intro) {
		float a = intro * (0.9f + 0.1f * g);
		// dark backing plate so the label reads against any wall, sign or lab coat behind it
		Ui.scrim(ctx, Math.round(cx), Math.round(top - 6), Math.round(top + 25), Math.round(half + 10), (0.72f + 0.16f * g) * intro);
		if (g > 0.02f) {
			for (int i = 0; i < 8; i++) {
				double ang = i * Math.PI / 4;
				Ui.text(ctx, label, Ui.HEAD, cx + (float) Math.cos(ang) * 1.2f, top + (float) Math.sin(ang) * 1.2f, 0xFFD9A0, g * 0.16f * intro, Ui.CENTER, 2f);
			}
			// corner brackets around the label
			int c = Ui.argb(g * 0.8f * intro, Ui.WHITE), L = 6;
			int x0 = Math.round(cx - half + 2), y0 = Math.round(top - 5), x1 = Math.round(cx + half - 2), y1 = Math.round(top + 24);   // brackets frame the label block, the same for every item
			ctx.fill(x0, y0, x0 + L, y0 + 1, c); ctx.fill(x0, y0, x0 + 1, y0 + L, c);
			ctx.fill(x1 - L, y0, x1, y0 + 1, c); ctx.fill(x1 - 1, y0, x1, y0 + L, c);
			ctx.fill(x0, y1 - 1, x0 + L, y1, c); ctx.fill(x0, y1 - L, x0 + 1, y1, c);
			ctx.fill(x1 - L, y1 - 1, x1, y1, c); ctx.fill(x1 - 1, y1 - L, x1, y1, c);
		}
		float w = Ui.width(label, Ui.HEAD, 2f);
		Ui.text(ctx, label, Ui.HEAD, cx, top, g > 0.5f ? 0xFFF4DE : Ui.WHITE, a, Ui.CENTER, 2f);
		ctx.fill(Math.round(cx - w / 2 * g), Math.round(top + 10), Math.round(cx + w / 2 * g), Math.round(top + 11), Ui.argb(g * intro, Ui.RED));
		Ui.text(ctx, sub, Ui.LABEL, cx, top + 15, 0xE2DED4, a, Ui.CENTER, 1.5f);
	}

	private void draw3d(Matrix4f proj, float yaw, float pitch) {
		RenderSystem.backupProjectionMatrix();
		RenderSystem.setProjectionMatrix(proj, VertexSorter.BY_DISTANCE);
		MatrixStack mv = RenderSystem.getModelViewStack();
		mv.push(); mv.loadIdentity(); RenderSystem.applyModelViewMatrix();
		RenderSystem.clear(GL11.GL_DEPTH_BUFFER_BIT, MinecraftClient.IS_SYSTEM_MAC);
		RenderSystem.enableDepthTest();
		RenderSystem.setShaderFogStart(9f); RenderSystem.setShaderFogEnd(26f); RenderSystem.setShaderFogColor(0.05f, 0.06f, 0.08f, 0.6f);

		MatrixStack ms = new MatrixStack();
		ms.multiply(RotationAxis.POSITIVE_X.rotationDegrees(pitch));
		ms.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(yaw));
		DiffuseLighting.enableForLevel(new Matrix4f(ms.peek().getPositionMatrix()));
		ms.translate(0, -1.72f, -1.9f);
		client.gameRenderer.getLightmapTextureManager().enable();
		client.gameRenderer.getOverlayTexture().setupOverlayColor();
		VertexConsumerProvider.Immediate buf = client.getBufferBuilders().getEntityVertexConsumers();
		int light = 0xF000F0;
		renderActor(roomRenderer, ms, room, buf, light, 0, 1, 1);
		for (MenuActor a : actors) {
			if (a == scp999 && System.currentTimeMillis() < happyUntil) {
				// big happy hops: up, stretch in the air, squash on landing
				double p = ((happyUntil - System.currentTimeMillis()) % 520) / 520.0, s = Math.sin(Math.PI * p);
				float hop = (float) (s * 11), sy = (float) (1 + 0.22 * s - 0.3 * Math.pow(1 - s, 6)), sx = (float) (1 / Math.sqrt(sy));
				renderActor(actorRenderer, ms, a, buf, light, hop, sx, sy);
			} else renderActor(actorRenderer, ms, a, buf, light, 0, 1, 1);
		}
		drawTerminalScreen(ms, buf, light);
		buf.draw();
		client.gameRenderer.getLightmapTextureManager().disable();
		client.gameRenderer.getOverlayTexture().teardownOverlayColor();

		RenderSystem.setShaderFogColor(0f, 0f, 0f, 0f);
		mv.pop(); RenderSystem.applyModelViewMatrix();
		RenderSystem.restoreProjectionMatrix();
		RenderSystem.clear(GL11.GL_DEPTH_BUFFER_BIT, MinecraftClient.IS_SYSTEM_MAC);
		DiffuseLighting.enableGuiDepthLighting();
	}

	/** The terminal's screen: a flat quad just in front of the monitor, showing the code-drawn running text. */
	private static void drawTerminalScreen(MatrixStack ms, VertexConsumerProvider buf, int light) {
		TerminalFx.update();
		float x0 = 50, x1 = 74, y0 = 29.5f, y1 = 43f, z = ZB + 13.1f;   // monitor face spans x 47.5..76.5, y 28..46 at z = ZB + 13
		VertexConsumer vc = buf.getBuffer(RenderLayer.getEntityCutoutNoCull(TerminalFx.ID));
		Matrix4f m = ms.peek().getPositionMatrix(); Matrix3f n = ms.peek().getNormalMatrix();
		// model x is mirrored on screen, so the larger-x edge is the left edge of the picture
		float[][] v = {{x1, y1, 0, 0}, {x0, y1, 1, 0}, {x0, y0, 1, 1}, {x1, y0, 0, 1}};
		for (float[] p : v) vc.vertex(m, -p[0] * U, p[1] * U, z * U).color(255, 255, 255, 255).texture(p[2], p[3]).overlay(OverlayTexture.DEFAULT_UV).light(light).normal(n, 0, 0, 1).next();
	}

	private static void renderActor(GeoObjectRenderer<MenuActor> r, MatrixStack ms, MenuActor a, VertexConsumerProvider buf, int light, float hop, float sx, float sy) {
		ms.push();
		ms.translate(-a.x * U, (a.y + hop) * U, a.z * U);   // mirror the position to match the mirrored room
		ms.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-a.yaw));
		if (sx != 1 || sy != 1) ms.scale(sx, sy, sx);
		ms.translate(-0.5f, -0.51f, -0.5f);   // GeoObjectRenderer centres objects on a block; undo that
		r.render(ms, a, buf, null, null, light);
		ms.pop();
	}

	private void activate(int i) {
		if (i < 0 || pending != null) return;
		Item it = items.get(i);
		click(0.8f);
		if (it.fade()) { pending = it.action(); fadeStart = System.currentTimeMillis(); }
		else it.action().run();
	}

	@Override
	public boolean mouseClicked(double mx, double my, int button) {
		if (button != 0) return false;
		if (hovered >= 0) { activate(hovered); return true; }
		return false;
	}

	@Override
	public boolean keyPressed(int key, int scan, int mods) {
		// keyboard: Tab / arrow keys move between all menu items, Enter or Space opens
		int n = items.size();
		if (key == GLFW.GLFW_KEY_TAB || key == GLFW.GLFW_KEY_RIGHT || key == GLFW.GLFW_KEY_DOWN) { kbIndex = (kbIndex + 1) % n; return true; }
		if (key == GLFW.GLFW_KEY_LEFT || key == GLFW.GLFW_KEY_UP) { kbIndex = (kbIndex + n - 1) % n; return true; }
		if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_SPACE) { activate(hovered >= 0 ? hovered : 0); return true; }
		return super.keyPressed(key, scan, mods);
	}
}
