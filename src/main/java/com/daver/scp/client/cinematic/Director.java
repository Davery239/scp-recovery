package com.daver.scp.client.cinematic;

import com.daver.scp.acting.Direction;
import com.daver.scp.client.MissionClient;
import com.daver.scp.client.Stage;
import com.daver.scp.entity.ModEntities;
import com.daver.scp.entity.SoldierEntity;
import com.daver.scp.film.CabinLayout;
import com.daver.scp.film.ShotMath;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.option.Perspective;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.MarkerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

/**
 * Films the cabin scene while it is played: each directed line cuts to its shot (close-up, over the shoulder, two-shot, wide)
 * with black bars, and the picture goes back to the player's own eyes to look around and to decide. Unlike CinematicScreen it
 * takes no screen, so choices and subtitles carry on as usual.
 */
public final class Director {
	private Director() {}

	private static final int CAMERA_ID = 0x5CB00003, DOUBLE_ID = 0x5CB00004;
	/** A shot stays at least this long before the next cut; the scene opens in your own eyes for this long, to look around. */
	private static final double MIN_HOLD = 1.0, OPENING = 6.0;   // short enough to cut to someone who interrupts

	/** Camera space: x right, y up, z towards the camera. */
	private static final org.joml.Vector3f keyLight = new org.joml.Vector3f(-0.45f, 0.5f, 0.74f), topLight = new org.joml.Vector3f(0.35f, 0.85f, 0.4f);
	/** The lens while the player decides: close enough to read the face of whoever is asking. */
	private static final double ASK_FOV = 52;

	private static BlockPos origin = null;
	private static MarkerEntity cam = null;
	private static SoldierEntity stand = null;
	private static String shot = "pov";
	private static ShotMath.Vec lookAt = null;
	private static long shotSince = 0, started = 0;
	private static Direction.Line pending = null, line = null;
	private static int nextCut = 0;
	private static int seen = 0;
	private static float bars = 0, ask = 0, flood = 0;
	private static boolean ramp = false;
	private static long lastFrame = 0;
	private static Perspective before = null;

	public static void register() { WorldRenderEvents.END.register(context -> { Stage.runClock(); frame(); });
		// The game lights people from two fixed directions in the world, so anyone facing east or west is half dark. In a film shot
		// the lights follow the camera instead, as on a set: a key light on the side the face is turned to and a softer one from above.
		// (Given in camera space, like the game's own; the game puts its lights back before every frame and for the interface.)
		WorldRenderEvents.BEFORE_ENTITIES.register(context -> {
			if (filming()) com.mojang.blaze3d.systems.RenderSystem.setShaderLights(keyLight, topLight);
		}); }

	public static boolean active() { return origin != null; }
	/** The picture is on the film camera (not the player's eyes). */
	public static boolean filming() { return origin != null && !shot.equals("pov"); }
	/** The rear ramp is opening: daylight pours into the cabin. */
	public static void openRamp() { ramp = true; }
	/** How far the daylight has come in, 0..1 (the cabin and everyone in it are lit by it). */
	public static float flood() { return flood; }
	/** Black bar amount 0..1, for laying out the subtitles. */
	public static float bars() { return bars; }

	/** corner: the cabin's corner block (CabinLayout's numbers count from there). */
	public static void start(BlockPos corner) {
		stop();
		MinecraftClient mc = MinecraftClient.getInstance();
		origin = corner; shot = "pov"; seen = Stage.serial(); pending = line = null; started = shotSince = Stage.now();
		before = mc.options.getPerspective();
		Stage.clearMasks();
	}

	public static void stop() {
		MinecraftClient mc = MinecraftClient.getInstance();
		if (origin == null) return;
		origin = null; shot = "pov"; bars = ask = flood = 0; ramp = false;
		if (!(mc.currentScreen instanceof CinematicScreen)) CinematicState.fovDelta = 0;
		if (mc.player != null && mc.getCameraEntity() == cam && cam != null) toPlayer(mc);
		if (mc.world != null) {
			if (cam != null) mc.world.removeEntity(CAMERA_ID, Entity.RemovalReason.DISCARDED);
			if (stand != null) mc.world.removeEntity(DOUBLE_ID, Entity.RemovalReason.DISCARDED);
		}
		cam = null; stand = null;
		if (before != null) mc.options.setPerspective(before);
	}

	private static void frame() {
		MinecraftClient mc = MinecraftClient.getInstance();
		if (origin == null) return;
		if (mc.world == null || mc.player == null) { origin = null; cam = null; stand = null; return; }
		long now = Stage.now();
		float dt = lastFrame == 0 ? 0.016f : Math.min(0.1f, (now - lastFrame) / 1000f);
		lastFrame = now;
		if (now - started < 4000) mc.inGameHud.setOverlayMessage(Text.empty(), false);   // no "press shift to get up"
		stand(mc);
		flood += ((ramp ? 1f : 0f) - flood) * (1 - (float) Math.exp(-dt * 1.6));

		if (Stage.serial() != seen) { seen = Stage.serial(); pending = Stage.directed(); }
		if (MissionClient.choosing()) { if (!shot.equals("pov")) cut("pov", null); }
		else if (pending != null && (now - started) / 1000.0 >= OPENING && (shot.equals("pov") || (now - shotSince) / 1000.0 >= MIN_HOLD)) {
			line = pending; nextCut = 0; pending = null;
			cutIfDifferent(line.shot(), subjectLook(line.shot(), line));
		} else if (pending == null && line != null && line == Stage.directed() && !shot.equals("pov") && nextCut < line.cuts().size()
				&& Stage.directedTime() >= line.cuts().get(nextCut).at() && (now - shotSince) / 1000.0 >= 1.0) {
			String next = line.cuts().get(nextCut++).shot();
			cutIfDifferent(next, subjectLook(next, line));
		}
		bars += ((shot.equals("pov") ? 0f : 1f) - bars) * (1 - (float) Math.exp(-dt * 9));

		ShotMath.Cam c = shot.equals("pov") ? null : ShotMath.shot(shot, (now - shotSince) / 1000.0, lookAt);
		if (c == null) {
			if (mc.getCameraEntity() == cam && cam != null) { toPlayer(mc); ask = MissionClient.choosing() ? 1 : 0; }   // cut straight to the lens for the decision
			ask += ((MissionClient.choosing() ? 1f : 0f) - ask) * (1 - (float) Math.exp(-dt * 5));
			CinematicState.fovDelta = ask * (ASK_FOV - mc.options.getFov().getValue());
			return;
		}
		if (cam == null || cam.isRemoved()) {
			cam = new MarkerEntity(EntityType.MARKER, mc.world);
			cam.setId(CAMERA_ID);
			mc.world.addEntity(CAMERA_ID, cam);
		}
		Vec3d at = world(c.pos()), to = world(c.look()), d = to.subtract(at);
		double t = now / 1000.0, rough = 0.35 + 1.6 * MissionClient.turb();
		// a hand-held camera in a shaking helicopter
		double yaw = Math.toDegrees(Math.atan2(-d.x, d.z)) + (Math.sin(t * 1.7) * 0.22 + Math.sin(t * 11.3) * 0.09) * rough;
		double pitch = -Math.toDegrees(Math.atan2(d.y, Math.hypot(d.x, d.z))) + (Math.sin(t * 2.3 + 1) * 0.18 + Math.sin(t * 14.9) * 0.08) * rough;
		double jolt = Math.pow(Math.max(0, Math.sin(t * 1.9)), 8) * MissionClient.turb() * 0.05;
		cam.refreshPositionAndAngles(at.x, at.y + jolt, at.z, (float) yaw, (float) MathHelper.clamp(pitch, -89, 89));
		mc.options.setPerspective(Perspective.FIRST_PERSON);
		if (mc.getCameraEntity() != cam) mc.setCameraEntity(cam);
		CinematicState.fovDelta = c.fov() - mc.options.getFov().getValue();
	}

	/** A shot called for by the mission itself, outside the talk (the ramp opening). */
	public static void call(String next) { if (origin != null) { pending = line = null; cut(next, null); } }

	/** Cuts unless the picture would be the same: the same shot again counts as new only if its subject has turned to the other side. */
	private static void cutIfDifferent(String next, ShotMath.Vec look) {
		if (next.equals(shot)) {
			ShotMath.Cam was = ShotMath.shot(shot, 0, lookAt), now = ShotMath.shot(next, 0, look);
			if (was == null || now == null || look == null || was.pos().sub(now.pos()).len() < 1.2) return;
		}
		cut(next, look);
	}

	private static void cut(String next, ShotMath.Vec look) {
		shot = next; lookAt = look; shotSince = Stage.now();
		boolean right = false;
		ShotMath.Cam c = look == null || next.equals("pov") ? null : ShotMath.shot(next, 0, look);
		if (c != null) {
			ShotMath.Vec f = c.look().sub(c.pos()).norm();
			right = look.sub(c.look()).dot(new ShotMath.Vec(-f.z(), 0, f.x())) > 0;   // they look towards the right of the picture
		}
		keyLight.set(right ? 0.45f : -0.45f, 0.5f, 0.74f);
		topLight.set(right ? -0.35f : 0.35f, 0.85f, 0.4f);
	}

	private static void toPlayer(MinecraftClient mc) { mc.setCameraEntity(mc.player); }

	/** In a close-up: what its subject is looking at (as directed, else whom they speak to, else the speaker), so we see their face. */
	private static ShotMath.Vec subjectLook(String spec, Direction.Line line) {
		String[] p = spec.split(":");
		if (!p[0].equals("cu") && !p[0].equals("mcu")) return null;
		String told = line.look().get(p[1]);
		if ("COCKPIT".equals(told)) return new ShotMath.Vec(-0.5, 2.2, 3.5);
		int subject = Direction.number(p[1]);
		int who = told != null ? Direction.number(told) : subject == Stage.speaker() ? Stage.addressee() : Stage.speaker();
		return who >= 0 && who <= 4 && who != subject ? CabinLayout.head(who) : null;
	}

	/** The player's own soldier, sitting in the player's seat for the camera to film. */
	private static void stand(MinecraftClient mc) {
		if (stand != null && !stand.isRemoved()) {
			float yaw = CabinLayout.seatYaw(Stage.PLAYER);
			stand.setBodyYaw(yaw); stand.setHeadYaw(yaw);
			return;
		}
		stand = new SoldierEntity(ModEntities.SOLDIER, mc.world);
		stand.setId(DOUBLE_ID);
		stand.setVariant(Stage.PLAYER);
		stand.clientSeated = true;
		stand.setNoGravity(true);
		Vec3d at = world(new ShotMath.Vec(CabinLayout.seatX(Stage.PLAYER), CabinLayout.SOLDIER_Y, CabinLayout.seatZ(Stage.PLAYER)));
		float yaw = CabinLayout.seatYaw(Stage.PLAYER);
		stand.refreshPositionAndAngles(at.x, at.y, at.z, yaw, 0);
		stand.setBodyYaw(yaw); stand.setHeadYaw(yaw);
		mc.world.addEntity(DOUBLE_ID, stand);
	}

	private static Vec3d world(ShotMath.Vec v) { return new Vec3d(origin.getX() + v.x(), origin.getY() + v.y(), origin.getZ() + v.z()); }

	/** How tall each black bar is right now. */
	public static float barHeight(int w, int h) { return origin == null ? 0 : Math.max(0, (h - w / 2.39f) / 2f) * bars; }

	/** The cinema bars (2.39:1), drawn under the subtitles. */
	public static void drawBars(DrawContext ctx) {
		if (origin == null || bars < 0.01f) return;
		int w = ctx.getScaledWindowWidth(), h = ctx.getScaledWindowHeight();
		int bar = Math.round(barHeight(w, h));
		ctx.fill(0, 0, w, bar, 0xFF000000);
		ctx.fill(0, h - bar, w, h, 0xFF000000);
	}
}
