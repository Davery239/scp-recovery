package com.daver.scp.client.cinematic;

import com.daver.scp.client.Ui;

import com.daver.scp.entity.HelicopterEntity;
import com.daver.scp.entity.ModEntities;
import com.daver.scp.entity.Scp096Entity;
import com.daver.scp.entity.SoldierEntity;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.MessageScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.option.Perspective;
import net.minecraft.client.sound.MovingSoundInstance;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.client.sound.SoundInstance;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.MarkerEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.Util;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.Heightmap;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/**
 * Plays a Script full screen. It swallows all input and cannot be closed with Escape, so the
 * cinematic cannot be skipped. The world keeps running underneath.
 */
public class CinematicScreen extends Screen {
	private static final int CAMERA_ENTITY_ID = 0x5CB00001;
	private static final int HELI_ENTITY_ID = 0x5CB00002;
	private static final String NS = "scp_recovery";

	/** A looping sound whose volume the cutscene sets every frame. */
	private static final class LoopSound extends MovingSoundInstance {
		boolean stop = false;
		LoopSound(String name) {
			super(SoundEvent.of(new Identifier(NS, name)), SoundCategory.MASTER, Random.create());
			this.repeat = true;
			this.repeatDelay = 0;
			this.relative = true;
			this.attenuationType = SoundInstance.AttenuationType.NONE;
			this.volume = 0.0001f;
		}
		void setVol(float v) { this.volume = Math.max(0.0001f, v); }
		@Override public void tick() { if (stop) this.setDone(); }
	}

	private record Sample(double t, Vec3d pos, float yaw) {}

	private final Script script;
	private final boolean returnToTitle;
	private final double startOffset;
	private final boolean blurEnabled;

	private boolean started = false;
	private boolean finished = false;
	private long startNano;
	private Entity cam;
	private HelicopterEntity heli;
	private Double oldGamma = null;   // the player's brightness setting, put back when a brightened scene ends
	private Vec3d origin;
	private double baseYaw;
	private boolean oldHudHidden;
	private Perspective oldPerspective;
	private int nextBeat = 0;
	private int nextCue = 0;
	private double groundSmooth = Double.NaN;
	private double heliGroundSmooth = Double.NaN;
	private double liftSmooth = 0;
	private final List<Sample> history = new ArrayList<>();
	private final List<LoopSound> loopSounds = new ArrayList<>();
	private PositionedSoundInstance scoreSound = null;
	private boolean scoreStarted = false;

	public CinematicScreen(Script script, boolean returnToTitle) {
		this(script, returnToTitle, 0, true);
	}

	/** startOffset: begin this many seconds into the script (debugging). blurEnabled: switch the blur effect off for testing. */
	public CinematicScreen(Script script, boolean returnToTitle, double startOffset, boolean blurEnabled) {
		super(Text.empty());
		this.script = script;
		this.returnToTitle = returnToTitle;
		this.startOffset = startOffset;
		this.blurEnabled = blurEnabled;
	}

	@Override public boolean shouldPause() { return false; }
	@Override public boolean shouldCloseOnEsc() { return false; }

	@Override
	protected void init() {
		if (started) return;
		started = true;
		MinecraftClient mc = MinecraftClient.getInstance();
		startNano = Util.getMeasuringTimeNano() - (long) (startOffset * 1.0e9);
		while (nextBeat < script.heartbeats.size() && script.heartbeats.get(nextBeat) < startOffset) nextBeat++;
		while (nextCue < script.cues.size() && script.cues.get(nextCue).t() < startOffset) nextCue++;
		origin = mc.player.getPos();
		baseYaw = mc.player.getYaw();
		oldHudHidden = mc.options.hudHidden;
		oldPerspective = mc.options.getPerspective();
		mc.options.hudHidden = true;
		mc.options.setPerspective(Perspective.FIRST_PERSON);

		cam = new MarkerEntity(EntityType.MARKER, mc.world);
		cam.setId(CAMERA_ENTITY_ID);
		cam.refreshPositionAndAngles(origin.x, origin.y, origin.z, (float) baseYaw, 0f);
		mc.world.addEntity(CAMERA_ENTITY_ID, cam);
		mc.setCameraEntity(cam);

		if (!script.heli.isEmpty()) {
			heli = new HelicopterEntity(ModEntities.HELICOPTER, mc.world);
			heli.setId(HELI_ENTITY_ID);
			Vec3d p = heliTarget(startOffset);
			heli.refreshPositionAndAngles(p.x, p.y, p.z, 0f, 0f);
			mc.world.addEntity(HELI_ENTITY_ID, heli);
		}
		if (script.brighten) { oldGamma = mc.options.getGamma().getValue(); mc.options.getGamma().setValue(1.0); }
		mc.getMusicTracker().stop();
		GLFW.glfwSetInputMode(mc.getWindow().getHandle(), GLFW.GLFW_CURSOR, GLFW.GLFW_CURSOR_HIDDEN);
	}

	@Override
	public void removed() {
		MinecraftClient mc = MinecraftClient.getInstance();
		PostFx.off(mc);
		CinematicState.fovDelta = 0.0;
		if (oldGamma != null) { mc.options.getGamma().setValue(oldGamma); oldGamma = null; }
		for (LoopSound l : loopSounds) { if (l == null) continue; l.stop = true; mc.getSoundManager().stop(l); }
		if (scoreSound != null) mc.getSoundManager().stop(scoreSound);
		if (mc.world != null) {
			if (cam != null) {
				mc.setCameraEntity(mc.player);
				mc.world.removeEntity(CAMERA_ENTITY_ID, Entity.RemovalReason.DISCARDED);
			}
			if (heli != null) mc.world.removeEntity(HELI_ENTITY_ID, Entity.RemovalReason.DISCARDED);
		}
		mc.options.hudHidden = oldHudHidden;
		if (oldPerspective != null) mc.options.setPerspective(oldPerspective);
	}

	@Override
	public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
		MinecraftClient mc = MinecraftClient.getInstance();
		double t = (Util.getMeasuringTimeNano() - startNano) / 1.0e9;
		if (t >= script.duration) {
			finish(mc);
			return;
		}
		if (mc.player == null || mc.world == null) return;

		updateHeli(t);
		updateCamera(t);
		CinematicState.fovDelta = script.fov.at(t);
		PostFx.setDazed(mc, blurEnabled ? (float) script.dazed.at(t) : 0f);
		playHeartbeats(mc, t);
		updateAudio(mc, t);
		drawOverlays(ctx, t);
	}

	private void finish(MinecraftClient mc) {
		if (finished) return;
		finished = true;
		if (returnToTitle) {
			boolean single = mc.isInSingleplayer();
			mc.world.disconnect();
			if (single) mc.disconnect(new MessageScreen(Text.translatable("menu.savingLevel")));
			else mc.disconnect();
			mc.setScreen(new TitleScreen());
		} else {
			mc.setScreen(null);
		}
	}

	// ---------------------------------------------------------------- positions

	private static CamKey4 keyAt(List<Script.CamKey> keys, double t) {
		int i = 0;
		while (i < keys.size() - 2 && t > keys.get(i + 1).t()) i++;
		Script.CamKey p0 = keys.get(Math.max(i - 1, 0));
		Script.CamKey p1 = keys.get(i);
		Script.CamKey p2 = keys.get(Math.min(i + 1, keys.size() - 1));
		Script.CamKey p3 = keys.get(Math.min(i + 2, keys.size() - 1));
		double span = p2.t() - p1.t();
		double f = span <= 0 ? 1 : MathHelper.clamp((t - p1.t()) / span, 0, 1);
		return new CamKey4(
			spline(p0.right(), p1.right(), p2.right(), p3.right(), f),
			spline(p0.up(), p1.up(), p2.up(), p3.up(), f),
			spline(p0.forward(), p1.forward(), p2.forward(), p3.forward(), f),
			spline(p0.yaw(), p1.yaw(), p2.yaw(), p3.yaw(), f),
			spline(p0.pitch(), p1.pitch(), p2.pitch(), p3.pitch(), f));
	}

	private record CamKey4(double right, double up, double fwd, double yaw, double pitch) {}

	private double groundTop(double x, double z) {
		MinecraftClient mc = MinecraftClient.getInstance();
		int bx = MathHelper.floor(x), bz = MathHelper.floor(z);
		if (!mc.world.getChunkManager().isChunkLoaded(bx >> 4, bz >> 4)) return Double.NaN;
		return mc.world.getTopY(Heightmap.Type.MOTION_BLOCKING, bx, bz);
	}

	/** Highest ground in a small area around the point, so the helicopter clears slopes and trees. */
	private double groundAround(double x, double z, double radius) {
		double best = Double.NaN;
		double[][] o = {{0, 0}, {radius, 0}, {-radius, 0}, {0, radius}, {0, -radius}};
		for (double[] d : o) {
			double g = groundTop(x + d[0], z + d[1]);
			if (!Double.isNaN(g) && (Double.isNaN(best) || g > best)) best = g;
		}
		return best;
	}

	private double[] worldXZ(double right, double fwd) {
		if (script.worldFrame) return new double[] {origin.x + right, origin.z + fwd};
		double yr = Math.toRadians(baseYaw);
		double fx = -Math.sin(yr), fz = Math.cos(yr), rx = -Math.cos(yr), rz = -Math.sin(yr);
		return new double[] {origin.x + rx * right + fx * fwd, origin.z + rz * right + fz * fwd};
	}

	/** The helicopter's position at time t, with height only roughly right (used before the first frame). */
	private Vec3d heliTarget(double t) {
		CamKey4 k = keyAt(script.heli, t);
		double[] xz = worldXZ(k.right(), k.fwd());
		return new Vec3d(xz[0], origin.y + k.up(), xz[1]);
	}

	private double[] heliXZ(double t) {
		CamKey4 k = keyAt(script.heli, Math.max(0, t));
		return worldXZ(k.right(), k.fwd());
	}

	/** Ground velocity (blocks per second) of the helicopter around time t. */
	private double[] heliVel(double t) {
		double[] a = heliXZ(t - 0.3), b = heliXZ(t + 0.3);
		return new double[] {(b[0] - a[0]) / 0.6, (b[1] - a[1]) / 0.6};
	}

	private double heliYaw = Double.NaN, heliRoll = 0, heliPitch = 0, heliLastT = Double.NaN;

	private void updateHeli(double t) {
		if (heli == null) return;
		CamKey4 k = keyAt(script.heli, t);
		double[] xz = worldXZ(k.right(), k.fwd());
		double y = origin.y + k.up();   // fixed heights from the clearing: the flight path is planned against the mountain, it must not ride up the walls

		double dt = Double.isNaN(heliLastT) ? 0.0 : MathHelper.clamp(t - heliLastT, 0, 0.1);
		heliLastT = t;
		double[] v = heliVel(t);
		double speed = Math.hypot(v[0], v[1]);

		// Heading: the nose points where it is going, but it turns at a limited rate, like a real helicopter, and holds its heading when nearly still.
		double[] far = heliVel(t + 0.8), near = heliVel(t - 0.8);
		double hx = (v[0] + far[0]) * 0.5, hz = (v[1] + far[1]) * 0.5;
		double targetYaw = Math.hypot(hx, hz) > 1.5 ? Math.toDegrees(Math.atan2(-hx, hz)) : (Double.isNaN(heliYaw) ? Math.toDegrees(Math.atan2(-v[0], v[1])) : heliYaw);
		if (Double.isNaN(heliYaw)) heliYaw = targetYaw;
		double turn = MathHelper.wrapDegrees(targetYaw - heliYaw);
		double maxTurn = 50 * dt;                                            // degrees per second at most
		heliYaw += MathHelper.clamp(turn * Math.min(1, dt * 2.2), -maxTurn, maxTurn);
		float yaw = (float) MathHelper.wrapDegrees(heliYaw);

		// Tilt from acceleration: lean into turns (bank), nose down when speeding up, nose up when slowing down.
		double[] fa = heliVel(t + 1.2), na = heliVel(t - 1.2);
		double ax = (fa[0] - na[0]) / 2.4, az = (fa[1] - na[1]) / 2.4;   // blocks per second squared, over a wide window so the path's key points do not twitch it
		double yr = Math.toRadians(yaw);
		double fx = -Math.sin(yr), fz = Math.cos(yr), rx = -Math.cos(yr), rz = -Math.sin(yr);
		double aRight = ax * rx + az * rz, aFwd = ax * fx + az * fz;
		double turnRate = MathHelper.wrapDegrees(targetYaw - heliYaw);                            // also bank a little while still catching up on heading
		double rollTarget = MathHelper.clamp(Math.toDegrees(Math.atan(aRight / 10.0)) * 1.5 + Math.min(1, speed / 6) * MathHelper.clamp(turnRate * 0.25, -8, 8), -26, 26);
		double pitchTarget = MathHelper.clamp(-Math.toDegrees(Math.atan(aFwd / 10.0)) * 1.2 - Math.min(speed, 24) * 0.3, -16, 10);
		double ease = Math.min(1, dt * 2.5);
		heliRoll += (rollTarget - heliRoll) * ease;
		heliPitch += (pitchTarget - heliPitch) * ease;
		heli.visualRoll = (float) heliRoll;
		heli.visualPitch = (float) heliPitch;

		heli.refreshPositionAndAngles(xz[0], y, xz[1], yaw, 0f);
		heli.setBodyYaw(yaw);
		history.add(new Sample(t, new Vec3d(xz[0], y, xz[1]), yaw));
		if (history.size() > 600) history.remove(0);
	}

	private Sample heliAt(double t) {
		if (history.isEmpty()) return null;
		Sample best = history.get(0);
		for (Sample s : history) { if (Math.abs(s.t() - t) < Math.abs(best.t() - t)) best = s; }
		return best;
	}

	// ---------------------------------------------------------------- camera

	private void updateCamera(double t) {
		if (cam == null) return;
		List<Script.CamKey> keys = script.camera;
		for (Script.Shot s : script.shots) if (t >= s.start() && t < s.end()) { keys = s.keys(); break; }
		if (keys.isEmpty()) {
			if (script.shots.isEmpty()) return;
			keys = script.shots.get(script.shots.size() - 1).keys();
			if (keys.isEmpty()) return;
		}
		CamKey4 k = keyAt(keys, t);
		double right = k.right(), up = k.up(), fwd = k.fwd(), yaw = k.yaw(), pitch = k.pitch();

		// Footstep bob, only while walking.
		double w = script.walk.at(t);
		up += Math.sin(t * Math.PI * 3.6) * 0.035 * w;
		right += Math.sin(t * Math.PI * 1.8) * 0.03 * w;
		pitch += Math.sin(t * Math.PI * 3.6 + 1.0) * 0.5 * w;

		double[] xz;
		if (script.worldFrame) { xz = worldXZ(right, fwd); yaw += 0; }
		else { xz = worldXZ(right, fwd); yaw += baseYaw; }
		double x = xz[0], z = xz[1];

		MinecraftClient mc = MinecraftClient.getInstance();
		// heights are fixed relative to where the scene started (script.dy shifts it for scenes played on lower ground), never to the
		// block under the camera, so the picture does not step up and down as the camera passes over terrain
		double y = origin.y + script.dy + up;

		// Placement relative to the helicopter (chase and orbit shots)
		double relW = script.rel.at(t);
		if (relW > 0.001 && heli != null) {
			Sample s = heliAt(t - script.relLag.at(t));
			if (s != null) {
				double hy = Math.toRadians(s.yaw());
				double fx = -Math.sin(hy), fz = Math.cos(hy), rx = -Math.cos(hy), rz = -Math.sin(hy);
				double ox = rx * script.relRight.at(t) + fx * script.relFwd.at(t);
				double oz = rz * script.relRight.at(t) + fz * script.relFwd.at(t);
				double px = s.pos().x + ox, py = s.pos().y + script.relUp.at(t), pz = s.pos().z + oz;
				x = x + (px - x) * relW; y = y + (py - y) * relW; z = z + (pz - z) * relW;
			}
		}

		// Look at the helicopter
		double aimW = script.aim.at(t);
		if (aimW > 0.001 && heli != null) {
			Sample cur = history.isEmpty() ? null : history.get(history.size() - 1);
			if (cur != null) {
				double dx = cur.pos().x - x, dy = cur.pos().y + 1.6 - y, dz = cur.pos().z - z;
				double ay = Math.toDegrees(Math.atan2(-dx, dz)), ap = -Math.toDegrees(Math.atan2(dy, Math.hypot(dx, dz)));
				double dyaw = MathHelper.wrapDegrees(ay - yaw);
				yaw = yaw + dyaw * aimW; pitch = pitch + (ap - pitch) * aimW;
			}
		}

		// Shots that film a character wherever it really is (the incident and the dying view)
		boolean followed = false;
		Script.Follow fo = null; int foIdx = -1;
		for (int i = 0; i < script.follows.size(); i++) { Script.Follow f = script.follows.get(i); if (t >= f.start() && t < f.end()) { fo = f; foIdx = i; break; } }
		if (fo != null) {
			double[] r = followCam(fo, foIdx, t);
			if (r != null) { x = r[0]; y = r[1]; z = r[2]; yaw = r[3]; pitch = r[4]; followed = true; }
		}

		// Camera shake (rotor vibration, turbulence)
		double sh = script.shake.at(t);
		if (sh > 0.001) {
			yaw += (Math.sin(t * 17.3) + 0.6 * Math.sin(t * 29.1 + 1.0)) * 0.35 * sh;
			pitch += (Math.sin(t * 21.7 + 2.0) + 0.6 * Math.sin(t * 33.7)) * 0.3 * sh;
			x += Math.sin(t * 13.1) * 0.03 * sh; y += Math.sin(t * 19.3 + 0.5) * 0.03 * sh;
		}

		// never inside terrain (character shots keep their own, lower, ground limit)
		double gHere = groundAround(x, z, 1.5);
		double want = followed || Double.isNaN(gHere) ? 0 : Math.max(0, gHere + 1.0 - y);
		liftSmooth += (want - liftSmooth) * (want > liftSmooth ? 0.5 : 0.06);   // eased, so the lift never snaps from block to block
		y += liftSmooth;
		cam.refreshPositionAndAngles(x, y, z, (float) yaw, (float) MathHelper.clamp(pitch, -89, 89));
	}

	// ---------------------------------------------------------------- character shots

	private final java.util.Map<String, Vec3d> lastSeen = new java.util.HashMap<>();
	private int followShot = -1;
	private double followRaise = 0, followLastT = Double.NaN;
	private Vec3d followSmooth = null;

	/** Where a named character is right now (feet), or where it was last seen if it is gone (a body that has been removed). */
	private Vec3d subjectPos(String name) {
		MinecraftClient mc = MinecraftClient.getInstance();
		Vec3d found = null;
		float pt = mc.getTickDelta();
		if (name.equals("player")) found = mc.player.getLerpedPos(pt);
		else {
			int variant = switch (name) { case "captain" -> SoldierEntity.CAPTAIN; case "walker" -> SoldierEntity.WALKER; case "tommo" -> SoldierEntity.TOMMO; case "dana" -> SoldierEntity.DANA; default -> -1; };
			double best = Double.MAX_VALUE;
			for (Entity e : mc.world.getEntities()) {
				boolean match = name.equals("scp") ? e instanceof Scp096Entity : (e instanceof SoldierEntity s && s.getVariant() == variant);
				if (!match) continue;
				double d = e.squaredDistanceTo(origin);
				if (d < best) { best = d; found = e.getLerpedPos(pt); }
			}
		}
		if (found != null) lastSeen.put(name, found); else found = lastSeen.get(name);
		return found;
	}

	private boolean clearView(Vec3d from, Vec3d to) {
		MinecraftClient mc = MinecraftClient.getInstance();
		var hit = mc.world.raycast(new net.minecraft.world.RaycastContext(from, to, net.minecraft.world.RaycastContext.ShapeType.VISUAL,
			net.minecraft.world.RaycastContext.FluidHandling.NONE, cam));
		return hit.getType() == net.minecraft.util.hit.HitResult.Type.MISS;
	}

	/** Camera position and angles for a character shot: {x, y, z, yaw, pitch}, or null if the character cannot be found. */
	private double[] followCam(Script.Follow f, int index, double t) {
		Vec3d s = subjectPos(f.subject());
		if (s == null) return null;
		Vec3d tg = f.target() == null ? null : subjectPos(f.target());
		double frac = MathHelper.clamp((t - f.start()) / Math.max(0.01, f.end() - f.start()), 0, 1);
		double dist = f.dist() + f.dolly() * frac;
		double heading = tg != null && tg.squaredDistanceTo(s) > 0.01 ? Math.toDegrees(Math.atan2(-(tg.x - s.x), tg.z - s.z)) : f.yaw();
		double hr = Math.toRadians(heading);
		double fx = -Math.sin(hr), fz = Math.cos(hr), rx = -Math.cos(hr), rz = -Math.sin(hr);
		double cx = s.x - fx * dist + rx * f.side(), cz = s.z - fz * dist + rz * f.side();
		double cy = s.y + f.up();
		Vec3d look = (tg != null ? tg : s).add(0, f.lookUp(), 0);
		double dt = Double.isNaN(followLastT) ? 0 : MathHelper.clamp(t - followLastT, 0, 0.1);
		followLastT = t;
		if (followShot != index) {
			// a new shot: if a slope or rock is in the way, raise the camera until the character is in clear view
			followShot = index; followRaise = 0; followSmooth = null;
			for (int i = 0; i < 6 && !clearView(new Vec3d(cx, cy + followRaise, cz), look); i++) followRaise += 1.5;
		}
		cy += followRaise;
		double g = groundAround(cx, cz, 0.6);
		if (!Double.isNaN(g)) cy = Math.max(cy, g + 0.35);
		Vec3d want = new Vec3d(cx, cy, cz);
		// a hand-held operator: keeps up with the subject but never snaps
		followSmooth = followSmooth == null ? want : followSmooth.lerp(want, Math.min(1, dt * 5));
		double dx = look.x - followSmooth.x, dy = look.y - followSmooth.y, dz = look.z - followSmooth.z;
		double yaw = Math.toDegrees(Math.atan2(-dx, dz)), pitch = -Math.toDegrees(Math.atan2(dy, Math.hypot(dx, dz)));
		return new double[] {followSmooth.x, followSmooth.y, followSmooth.z, yaw, pitch};
	}

	private static double spline(double a, double b, double c, double d, double f) {
		double f2 = f * f, f3 = f2 * f;
		return 0.5 * ((2 * b) + (-a + c) * f + (2 * a - 5 * b + 4 * c - d) * f2 + (-a + 3 * b - 3 * c + d) * f3);
	}

	// ---------------------------------------------------------------- sound

	private void playHeartbeats(MinecraftClient mc, double t) {
		while (nextBeat < script.heartbeats.size() && t >= script.heartbeats.get(nextBeat)) {
			float vol = (float) MathHelper.clamp(0.6 + nextBeat * 0.025, 0.6, 1.2);
			mc.getSoundManager().play(PositionedSoundInstance.master(SoundEvents.ENTITY_WARDEN_HEARTBEAT, 0.9f, vol));
			nextBeat++;
		}
	}

	private void updateAudio(MinecraftClient mc, double t) {
		if (!scoreStarted && script.score != null && startOffset <= 0.01) {
			scoreStarted = true;
			scoreSound = PositionedSoundInstance.master(SoundEvent.of(new Identifier(NS, script.score)), 1.0f, 0.9f);
			mc.getSoundManager().play(scoreSound);
		}
		while (nextCue < script.cues.size() && t >= script.cues.get(nextCue).t()) {
			Script.Cue c = script.cues.get(nextCue++);
			mc.getSoundManager().play(PositionedSoundInstance.master(SoundEvent.of(new Identifier(NS, c.sound())), c.pitch(), c.volume()));
		}
		for (int i = 0; i < script.loops.size(); i++) {
			Script.Loop l = script.loops.get(i);
			while (loopSounds.size() <= i) loopSounds.add(null);
			LoopSound s = loopSounds.get(i);
			boolean on = t >= l.start() && t < l.end();
			if (on && s == null) { s = new LoopSound(l.sound()); loopSounds.set(i, s); mc.getSoundManager().play(s); }
			if (s != null) {
				if (!on) { s.stop = true; mc.getSoundManager().stop(s); loopSounds.set(i, null); }
				else s.setVol((float) l.volume().at(t));
			}
		}
	}

	// ---------------------------------------------------------------- drawing

	private void drawOverlays(DrawContext ctx, double t) {
		int w = ctx.getScaledWindowWidth();
		int h = ctx.getScaledWindowHeight();

		// Letterbox height in pixels
		int bar = (int) (h * script.bars.at(t));
		if (script.scope) bar = Math.max(bar, (int) ((h - w / 2.39) / 2));

		// Cold colour grade (a faint blue-teal wash over the picture)
		double grade = script.grade.at(t);
		if (grade > 0.01) {
			ctx.fill(0, 0, w, h, ((int) (grade * 38) << 24) | 0x2A4A70);
			ctx.fillGradient(0, 0, w, h / 3, ((int) (grade * 30) << 24) | 0x10284A, 0x00000000);
		}

		// Soft round vignette
		double sv = script.softVignette.at(t);
		if (sv > 0.01) {
			RenderSystem.enableBlend();
			ctx.setShaderColor(1f, 1f, 1f, (float) sv);
			ctx.drawTexture(new Identifier(NS, "textures/gui/cine/vignette.png"), 0, 0, w, h, 0, 0, 256, 256, 256, 256);
			ctx.setShaderColor(1f, 1f, 1f, 1f);
		}

		// Red edges (dying vision)
		double v = script.vignette.at(t);
		if (v > 0.01) {
			int edge = (int) (v * 190) << 24 | 0x5A0000;
			int clear = 0x005A0000;
			int sx = (int) (w * 0.28), sy = (int) (h * 0.30);
			ctx.fillGradient(0, 0, w, sy, edge, clear);
			ctx.fillGradient(0, h - sy, w, h, clear, edge);
			int steps = 14;
			for (int i = 0; i < steps; i++) {
				int a = (int) (v * 170 * (1.0 - i / (double) steps));
				int col = a << 24 | 0x5A0000;
				int x0 = (int) (sx * i / (double) steps), x1 = (int) (sx * (i + 1) / (double) steps);
				ctx.fill(x0, 0, x1, h, col);
				ctx.fill(w - x1, 0, w - x0, h, col);
			}
		}

		// Archive stills, shown inside the letterbox with a flicker
		for (Script.Still st : script.stills) {
			if (t >= st.start() && t <= st.end()) {
				double a = alphaFor(t, st.start(), st.end(), 0.18);
				a *= 0.9 + 0.1 * Math.sin(t * 61.0);
				int areaH = h - 2 * bar;
				float regionH = Math.min(540f, 960f * areaH / w);
				float vOff = (540f - regionH) / 2f;
				RenderSystem.enableBlend();
				ctx.setShaderColor(1f, 1f, 1f, (float) a);
				ctx.drawTexture(new Identifier(NS, "textures/gui/cine/" + st.texture() + ".png"), 0, bar, w, areaH, 0, vOff, 960, (int) regionH, 960, 540);
				ctx.setShaderColor(1f, 1f, 1f, 1f);
			}
		}

		// Film grain: four quadrants of one noise texture, swapped about 18 times a second
		double gr = script.grain.at(t);
		if (gr > 0.01) {
			// tiled at 2 screen pixels per grain dot (it used to be one small square stretched over the screen, which read as coarse blocks)
			int frame = (int) (t * 18);
			double sf = MinecraftClient.getInstance().getWindow().getScaleFactor();
			float k = (float) (2.0 / sf);
			int tw = (int) Math.ceil(w / k) + 1, th = (int) Math.ceil(h / k) + 1;
			int gu = (frame * 97) & 255, gv = (frame * 61) & 255;
			RenderSystem.enableBlend();
			ctx.setShaderColor(1f, 1f, 1f, (float) gr);
			ctx.getMatrices().push();
			ctx.getMatrices().scale(k, k, 1f);
			ctx.drawTexture(new Identifier(NS, "textures/gui/cine/grain.png"), 0, 0, gu, gv, tw, th, 256, 256);
			ctx.getMatrices().pop();
			ctx.setShaderColor(1f, 1f, 1f, 1f);
		}

		// White flash (lens flare / camera flash)
		double fl = script.flash.at(t);
		if (fl > 0.01) ctx.fill(0, 0, w, h, alpha(fl) << 24 | 0xFFFFFF);

		// Cinema bars
		if (bar > 0) {
			ctx.fill(0, 0, w, bar, 0xFF000000);
			ctx.fill(0, h - bar, w, h, 0xFF000000);
		}

		// Document header (top-left, inside the picture) with a blinking REC dot
		for (Script.Header hd : script.headers) {
			if (t >= hd.start() && t <= hd.end()) {
				double a = alphaFor(t, hd.start(), hd.end(), 0.5);
				int y = bar + 12;
				if (((int) (t * 1.6)) % 2 == 0) ctx.fill(16, y, 20, y + 5, Ui.argb((float) a, Ui.RED));
				Ui.text(ctx, hd.text(), Ui.LABEL, 27, y, 0xB8B4A8, (float) a, Ui.LEFT, 1.5f);
			}
		}

		// Credits (lower-left, typed out, with a thin rule above)
		for (Script.Credit cr : script.credits) {
			if (t >= cr.start() && t <= cr.end()) {
				double a = alphaFor(t, cr.start(), cr.end(), 0.7);
				int shown = (int) MathHelper.clamp((t - cr.start()) * 28, 0, cr.text().length());
				String txt = cr.text().substring(0, shown);
				int y = h - bar - 26;
				ctx.fill(18, y - 7, 18 + (int) (Math.min(1, (t - cr.start()) / 0.8) * 120), y - 6, Ui.argb((float) a, Ui.DIM));
				Ui.text(ctx, txt, Ui.LABEL, 18, y, Ui.WHITE, (float) a, Ui.LEFT, 1.5f);
			}
		}

		// Subtitles use the same caption panel as the game, above the bottom bar
		for (Script.Sub s : script.subs) {
			if (t >= s.start() && t <= s.end()) {
				double a = alphaFor(t, s.start(), s.end(), 0.25);
				String who = s.speaker();
				boolean radio = who.equals("OFFICER") || who.equals("RADIO") || s.text().startsWith("[static]");
				Ui.caption(ctx, w, h, h - bar - 18, who, s.text(), radio, (float) a, Float.NaN);
			}
		}

		if (script.liveCaptions) com.daver.scp.client.MissionClient.drawLiveCaptions(ctx, w, h, bar);

		// Fade to / from black
		double fade = script.fade.at(t);
		if (fade > 0.002) ctx.fill(0, 0, w, h, alpha(fade) << 24);

		// Titles, drawn above the fade so they show on black.
		for (Script.Title ti : script.titles) {
			if (t >= ti.start() && t <= ti.end()) {
				double a = alphaFor(t, ti.start(), ti.end(), 0.9);
				// big titles use the large font, scaled down (never up) so they stay sharp
				float px = 7f * ti.scale();                       // wanted cap height, matching the old pixel-font size
				Ui.Font f = px <= Ui.HEAD.capHeight() * 1.1f ? Ui.HEAD : Ui.TITLE;
				float k = px / f.capHeight();
				ctx.getMatrices().push();
				ctx.getMatrices().translate(w / 2f, h / 2f - 10 * ti.scale(), 0);
				ctx.getMatrices().scale(k, k, 1f);
				Ui.text(ctx, ti.text(), f, 0, 0, ti.rgb(), (float) a, Ui.CENTER, 2f);
				ctx.getMatrices().pop();
			}
		}

		// Rubber stamps
		for (Script.Stamp sp : script.stamps) {
			if (t >= sp.start() && t <= sp.end()) {
				double a = alphaFor(t, sp.start(), sp.end(), 0.12);
				int tw = Math.round(Ui.width(sp.text(), Ui.HEAD, 1f));
				ctx.getMatrices().push();
				ctx.getMatrices().translate(w / 2f, h / 2f + 26, 0);
				ctx.getMatrices().multiply(RotationAxis.POSITIVE_Z.rotationDegrees(-4f));
				ctx.getMatrices().scale(2f, 2f, 1f);
				int col = alpha(a) << 24 | sp.rgb();
				ctx.fill(-tw / 2 - 5, -5, tw / 2 + 5, -4, col);
				ctx.fill(-tw / 2 - 5, 13, tw / 2 + 5, 14, col);
				ctx.fill(-tw / 2 - 5, -5, -tw / 2 - 4, 14, col);
				ctx.fill(tw / 2 + 4, -5, tw / 2 + 5, 14, col);
				Ui.text(ctx, sp.text(), Ui.HEAD, 0, 0.5f, sp.rgb(), (float) a, Ui.CENTER, 1f);
				ctx.getMatrices().pop();
			}
		}
		if (script.tape) Ui.tapeHook(ctx, w, h, t, script.tapeStop);
	}

	private static double alphaFor(double t, double start, double end, double fadeTime) {
		double in = MathHelper.clamp((t - start) / fadeTime, 0, 1);
		double out = MathHelper.clamp((end - t) / fadeTime, 0, 1);
		return Math.min(in, out);
	}

	/** Text with alpha below about 4 is drawn fully opaque by the game, so keep a floor of 8. */
	private static int alpha(double a) {
		return MathHelper.clamp((int) Math.round(a * 255), a <= 0.004 ? 0 : 8, 255);
	}
}
