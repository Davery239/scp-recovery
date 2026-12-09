package com.daver.scp.mission;

import com.daver.scp.entity.ModEntities;
import com.daver.scp.entity.Scp096Entity;
import com.daver.scp.entity.SoldierEntity;
import com.daver.scp.world.MountainHeight;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.decoration.DisplayEntity;
import net.minecraft.entity.decoration.InteractionEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.packet.s2c.play.StopSoundS2CPacket;
import net.minecraft.particle.DustParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import org.joml.Vector3f;
import java.util.ArrayList;
import java.util.List;

import static com.daver.scp.mission.MissionController.*;

/**
 * Mission 1, the escape (Phase 5): S9 you run down the gully while the squad dies on the radio, hide in the rocks while 096 runs past,
 * find Walker's photo and destroy the camera; S10 it comes back up, crying, and stops beside you, and your head starts to lift.
 * The look rule is SCP: Containment Breach's (Gaze): it has seen you only if it faces you, its head is on your screen and nothing is between.
 * Seen at the rocks: a few seconds of warning, then it charges, and the tape resumes from the last record (s9b). S10 decides the ending.
 */
public final class Escape {
	private Escape() {}

	private static Identifier id(String n) { return new Identifier("scp_recovery", n); }
	private static final Identifier RAGE_ID = id("rage_loop"), CRY_ID = id("cry_loop"), CHASE_ID = id("rage_chase"), DRUMS_ID = id("target_drums"), CHARGE_ID = id("charge_run");
	private static final SoundEvent RAGE = SoundEvent.of(RAGE_ID), CRY = SoundEvent.of(CRY_ID), CHARGE = SoundEvent.of(CHARGE_ID), DOCILE = SoundEvent.of(id("rage_to_docile"));
	private static final long RAGE_TICKS = 212, CRY_TICKS = 880;   // 10.6 s and 44 s loops
	/** A retry picks the tape up at Tommo's "I'm in the trees" (80 s into S9): the radio before it is never repeated. */
	private static final double RETRY_FROM = 80;
	/** Where 096 runs during the pass (local east, south): down the slot, round the bend past the rocks, and on down the valley. */
	private static final double[][] RUN = {{-83.6, -78}, {-82, -118}, {-75, -128}, {-27.05, -124.49}, {20.24, -115.81}, {50, -112}};
	/** The way down the mountain from the slot, for "further down" and "back up" (the same line as RUN). */
	private static final double[][] DOWN = RUN;
	private static final String NOTE = "SCP-096 FIELD INCIDENT|Sgt. Hale, Zulu 9-A, saw the face of|SCP-096 while hiding below the ridge.|No further contact.";

	/** "kept" (eyes down) or "looked" once S10 is over, "" before. Phase 6 picks the ending from this. */
	static String result = "";
	/** For the in-game test tour (same game, integrated server). */
	public static String result() { return result; }
	/** How many times the player has been seen at the rocks this run. */
	static int fails = 0;
	private static boolean covered = false;
	private static Vec3d checkpoint = null;
	private static int leg = 0;
	private static boolean raging = false, crying = false, passing = false, warned = false, charging = false, returning = false, arrived = false;
	private static long nextRage = 0, nextCry = 0, chargeEnd = 0;
	private static Gaze.Timer gaze = null;
	private static BlockPos flareAt = null; private static BlockState flareWas = null;
	private static DisplayEntity.ItemDisplayEntity camera = null;
	private static InteractionEntity cameraHit = null;
	private static boolean cameraLit = false, cracked = false;
	private static Runnable cameraDone = null;

	// ------------------------------------------------------------------ state

	/** Takes away everything the escape added (flare, camera) and forgets it: a new mission or a reset. */
	static void clear() {
		stopLoops();
		unflare();
		dropCamera();
		dropPhoto();
		passing = warned = charging = returning = arrived = covered = false; gaze = null;
	}

	/** Stops every escape sound at once (the rage and crying follow 096; the chase music and drums are the player's own). */
	static void stopLoops() {
		raging = crying = false;
		if (player == null || player.isRemoved()) return;
		for (Identifier i : new Identifier[] {RAGE_ID, CRY_ID, CHARGE_ID}) player.networkHandler.sendPacket(new StopSoundS2CPacket(i, SoundCategory.HOSTILE));
		for (Identifier i : new Identifier[] {CHASE_ID, DRUMS_ID}) player.networkHandler.sendPacket(new StopSoundS2CPacket(i, SoundCategory.MASTER));
	}

	private static void stop(Identifier i, SoundCategory c) { if (player != null) player.networkHandler.sendPacket(new StopSoundS2CPacket(i, c)); }

	private static void no096() {
		for (Entity e : allEntities()) if (e instanceof Scp096Entity) e.discard();
		scp = null; scpGoal = null;
	}

	// ------------------------------------------------------------------ S9 the escape

	static void s9() {
		newScene("s9");
		Climax.clear();
		stopLoops();
		result = ""; fails = 0; covered = false; checkpoint = null; passing = returning = false;
		ui("calm", "", 0, 0);   // the wind comes back
		fade(100, 0); at(0.4, () -> fade(0, 0.8));   // the tape jumps: 096 has gone after Tommo
		ui("freeze", "", 0, 0); ui("nv", "", 0, 0); ui("hide", "", 0, 0); ui("lift", "", 0, 0);
		ui("obj", "Get down the gully. Find cover.", 0, 0);
		no096();
		if (tommo != null) { tommo.discard(); tommo = null; }
		if (dana != null) { dana.discard(); dana = null; }
		if (captain != null && !captain.isRemoved()) { captain.getNavigation().stop(); captain.setPose2(2); }
		if (walker != null && !walker.isRemoved()) { walker.getNavigation().stop(); walker.setPose2(1); flare(); }
		at(0.5, () -> snd("rage_chase", 0.32f, 1f));
		at(55.3, () -> { if (!covered) snd("rage_chase", 0.32f, 1f); });
		at(2.2, () -> hint("HOLD CTRL TO SPRINT", 6));
		converse("s9", false, 2.5, Escape::s10);
	}

	/** The retry (and /scp_mission scene s9b): the player back where they were at "I'm in the trees", one 096, nobody else. */
	static void s9b() {
		newScene("s9b");
		stopLoops();
		for (Entity e : allEntities()) if (e instanceof Scp096Entity || e instanceof SoldierEntity) e.discard();
		scp = null; scpGoal = null; captain = walker = tommo = dana = null;
		unflare();
		passing = warned = charging = returning = covered = false; gaze = null;
		forceChunks(true);
		Vec3d to = checkpoint != null ? checkpoint : loc(-81.5, -112);
		player.teleport(world, to.x, to.y, to.z, 0f, 12f);
		fade(0, 1.0);
		ui("freeze", "", 0, 0); ui("hide", "", 0, 0); ui("lift", "", 0, 0); hint("", 0);
		List<SceneScript.Line> rest = new ArrayList<>();
		for (SceneScript.Line l : SceneScript.lines("s9"))
			if (l.at() > RETRY_FROM + 0.1) rest.add(new SceneScript.Line(l.at() - RETRY_FROM, l.type(), l.when(), l.data()));
		converse(rest, false, 2.5, Escape::s10);
	}

	/** {gate rocks}: waits until the player is in the hiding rocks, then 096 comes crashing down the gully. */
	static void rocksGate(Runnable done) {
		ui("obj", "Find cover in the rocks.", 0, 0);
		// near enough counts (7 blocks): stopping a few steps short must not leave the player waiting with nothing happening
		waitFor(() -> rockNear(7) != null, 45, () -> {
			if (rockNear(7) == null) {   // never got there: the tape skips ahead to the nearest rock
				Vec3d v = coverBeside(nearestRock());
				player.teleport(world, v.x, v.y, v.z, player.getYaw(), 40f);
			}
			takeCover(done);
		});
	}

	private static void takeCover(Runnable done) {
		covered = true;
		ui("freeze", "", 3, 0);   // down in the rocks, crouched; the mouse stays free
		ui("hide", "", 1, 0);
		ui("obj", "", 0, 0);
		stop(CHASE_ID, SoundCategory.MASTER);
		snd("boom", 0.8f, 0.6f); ui("kick", "", 15, 0);
		gaze = new Gaze.Timer(60);   // three seconds of warning
		at(5.0, Escape::startPass);
		done.run();
	}

	private static void startPass() {
		no096();
		Vec3d s = loc(RUN[0][0], RUN[0][1]);
		scp = ModEntities.SCP_096.create(world);
		scp.refreshPositionAndAngles(s.x, s.y, s.z, 0, 0);
		scp.setScpState(2);
		world.spawnEntity(scp);
		leg = 1; scpSpeed = 0.4; scpGoal = loc(RUN[1][0], RUN[1][1]);
		passing = true; warned = charging = false; raging = true; nextRage = now;
		com.daver.scp.ScpMod.LOGGER.info("[mission] escape: 096 runs down the gully");
	}

	/** Every tick of the pass: it runs its route; seen, it stops and turns to you; seen too long, it charges. */
	private static void pass() {
		if (scp == null || scp.isRemoved()) { passing = false; return; }
		if (charging) {
			if (scp.squaredDistanceTo(player) < 2.4 * 2.4 || now >= chargeEnd) caught();
			else scpGoal = player.getPos();
			return;
		}
		int g = gaze.tick(seen());
		if (g == Gaze.Timer.CAUGHT) { charge(); return; }
		if (g == Gaze.Timer.WARNING && !warned) {
			warned = true; scpGoal = null; scp.setScpState(4);
			snd("target_drums", 0.85f, 1f);
			com.daver.scp.ScpMod.LOGGER.info("[mission] escape: 096 noticed the player");
		} else if (g == Gaze.Timer.SAFE && warned) {
			warned = false; scp.setScpState(2);
			stop(DRUMS_ID, SoundCategory.MASTER);
			scpGoal = loc(RUN[leg][0], RUN[leg][1]);
			com.daver.scp.ScpMod.LOGGER.info("[mission] escape: 096 lost interest");
		}
		if (warned) { turnTo(scp, player.getPos()); return; }
		Vec3d goal = loc(RUN[leg][0], RUN[leg][1]);
		if (Math.hypot(scp.getX() - goal.x, scp.getZ() - goal.z) < 1.2) {
			if (++leg >= RUN.length) { endPass(); return; }
			goal = loc(RUN[leg][0], RUN[leg][1]);
		}
		scpGoal = goal;
		if (leg >= 3 && scp.getX() > player.getX() + 30) endPass();   // well past the player and on down the valley
	}

	private static void endPass() {
		passing = false; raging = false; gaze = null;
		stop(RAGE_ID, SoundCategory.HOSTILE);
		if (scp != null) scp.discard();
		scp = null; scpGoal = null;
		com.daver.scp.ScpMod.LOGGER.info("[mission] escape: 096 passed the rocks");
	}

	private static void charge() {
		charging = true; warned = false; chargeEnd = now + 60;
		raging = false; stop(RAGE_ID, SoundCategory.HOSTILE);
		scp.setScpState(2); scpSpeed = 0.62; scpGoal = player.getPos();
		world.playSoundFromEntity(null, scp, CHARGE, SoundCategory.HOSTILE, 3f, 1f);
		com.daver.scp.ScpMod.LOGGER.info("[mission] escape: seen, 096 charges");
	}

	/** It reached you. Black on the scream, nothing shown; the incident note; the tape resumes from the last record. */
	private static void caught() {
		fails++;
		com.daver.scp.ScpMod.LOGGER.info("[mission] escape: caught at the rocks ({} so far)", fails);
		newScene("s9fail");   // stops the radio and every step of the scene
		passing = charging = warned = false; gaze = null;
		snd("scream", 1.4f, 1.0f); ui("kick", "", 30, 0); fade(100, 0);
		stopLoops();
		no096();
		ui("hide", "", 0, 0); hint("", 0);
		at(1.2, () -> ui("note", NOTE, 130, 0));
		at(8.2, Escape::s9b);
	}

	// ------------------------------------------------------------------ S10 the return

	static void s10() {
		newScene("s10");
		passing = false; arrived = false; returning = false;
		ui("freeze", "", 3, 0); ui("hide", "", 1, 0); ui("obj", "", 0, 0); hint("", 0);
		converse("s10", false, 4.0, Escape::kept);
	}

	/** It comes back up the gully from below, crying, and stops beside the player. */
	private static void startReturn() {
		no096();
		double[] me = local(player.getPos());
		double[] from = along(me, 22);
		Vec3d s = loc(from[0], from[1]);
		scp = ModEntities.SCP_096.create(world);
		scp.refreshPositionAndAngles(s.x, s.y, s.z, 0, 0);
		scp.setScpState(1);
		world.spawnEntity(scp);
		Vec3d p = player.getPos(), d = new Vec3d(s.x - p.x, 0, s.z - p.z).normalize(), side = new Vec3d(-d.z, 0, d.x);
		scpGoal = p.add(d.multiply(1.0)).add(side.multiply(1.2));   // about 1.5 blocks from you, on its way past
		scpSpeed = 0.085;
		crying = true; nextCry = now; returning = true;
		gaze = new Gaze.Timer(60);   // three seconds while it is still coming; one second once it stands beside you
		hint("EYES DOWN", 5);
	}

	private static void returnTick() {
		if (scp == null || scp.isRemoved()) return;
		if (!arrived && scpGoal != null && Math.hypot(scp.getX() - scpGoal.x, scp.getZ() - scpGoal.z) < 0.9) {
			arrived = true; scpGoal = null;
			turnTo(scp, player.getPos());
			gaze = new Gaze.Timer(20);
		}
		if (gaze != null && gaze.tick(seen()) == Gaze.Timer.CAUGHT) looked();
	}

	/** The head came up, or the player looked: the scream, then the tape cuts. */
	private static void looked() {
		result = "looked";
		com.daver.scp.ScpMod.LOGGER.info("[mission] escape: S10 result looked");
		newScene("s10end");
		returning = false; gaze = null;
		stopLoops();
		ui("lift", "", 0, 0);
		if (scp != null) scp.setScpState(4);
		snd("scream", 1.5f, 1.0f); ui("kick", "", 30, 0);
		at(0.6, () -> { fade(100, 0); no096(); });
		at(2.0, MissionController::ending);
	}

	/** S10 is over and the player kept their eyes down: it calms, and walks on up the mountain, crying. */
	private static void kept() {
		if (!result.isEmpty()) return;
		result = "kept";
		com.daver.scp.ScpMod.LOGGER.info("[mission] escape: S10 result kept");
		newScene("s10end");
		returning = false; gaze = null;
		ui("lift", "", 0, 0);
		if (scp != null) {
			world.playSoundFromEntity(null, scp, DOCILE, SoundCategory.HOSTILE, 2.5f, 1f);
			at(6.5, () -> {
				if (scp == null) return;
				double[] up = along(local(player.getPos()), -40);
				scp.setScpState(1); scpSpeed = 0.085; scpGoal = loc(up[0], up[1]);
			});
		}
		at(12, () -> fade(100, 2.0));
		at(14.5, MissionController::ending);
	}

	// ------------------------------------------------------------------ lines of S9 and S10

	static void onLine(SceneScript.Line l) {
		if (!l.data().has("text")) return;
		String t = l.data().get("text").getAsString();
		if (t.startsWith("[gunfire above you")) {
			for (int i = 0; i < 14; i++) at(i * 0.38 + world.random.nextDouble() * 0.15, () -> snd("rifle_shot", 0.26f, 0.85f + world.random.nextFloat() * 0.2f));
		} else if (t.startsWith("[a scream above you")) {
			snd("scream", 0.5f, 0.95f);
			unflare();
			if (walker != null) { walker.discard(); walker = null; }
		} else if (t.startsWith("I'm in the trees") && scene().equals("s9")) {
			checkpoint = player.getPos();
		} else if (t.startsWith("[get down")) {
			hint("LOOK DOWN. DON'T LOOK AT IT.", 10);
		} else if (t.startsWith("[you dive between")) {
			snd("thermos_clank", 0.9f, 1f);
		} else if (t.startsWith("[a scream, far down")) {
			snd("scream", 0.22f, 0.85f);
		} else if (t.startsWith("[silence. only snow")) {
			ui("freeze", "", 0, 0); ui("hide", "", 0, 0); hint("", 0); covered = false;
		} else if (t.startsWith("[the photo has fallen")) {
			photo();
		} else if (t.startsWith("[further down, a small blue light")) {
			placeCamera();
			ui("obj", "Destroy the camera.", 0, 0);
		} else if (t.startsWith("[crying again")) {
			startReturn();
		} else if (t.startsWith("[your head starts to lift")) {
			ui("lift", "", 1, 0);
		}
	}

	// ------------------------------------------------------------------ every tick

	static void tick() {
		String sc = scene();
		if (!sc.startsWith("s9") && !sc.startsWith("s10")) return;
		if (now % 40 == 0) { player.getHungerManager().setFoodLevel(20); player.getHungerManager().setSaturationLevel(5f); }   // sprinting never stops
		if (flareAt != null && now % 2 == 0) {
			world.spawnParticles(new DustParticleEffect(new Vector3f(1f, 0.25f, 0.1f), 0.8f), flareAt.getX() + 0.5, flareAt.getY() + 0.25, flareAt.getZ() + 0.5, 2, 0.05, 0.08, 0.05, 0);
			if (now % 4 == 0) world.spawnParticles(ParticleTypes.FLAME, flareAt.getX() + 0.5, flareAt.getY() + 0.2, flareAt.getZ() + 0.5, 1, 0.02, 0.02, 0.02, 0.005);
			if (now % 6 == 0) world.spawnParticles(ParticleTypes.SMOKE, flareAt.getX() + 0.5, flareAt.getY() + 0.8, flareAt.getZ() + 0.5, 1, 0.05, 0.1, 0.05, 0.01);
		}
		if (cameraLit && camera != null && !camera.isRemoved() && now % 3 == 0) {
			Vec3d c = camera.getPos();
			world.spawnParticles(new DustParticleEffect(new Vector3f(0.45f, 0.75f, 1f), 0.7f), c.x, c.y + 0.15, c.z, 1, 0.08, 0.06, 0.08, 0);
		}
		if (raging && scp != null && !scp.isRemoved() && now >= nextRage) { world.playSoundFromEntity(null, scp, RAGE, SoundCategory.HOSTILE, 3f, 1f); nextRage = now + RAGE_TICKS; }
		if (crying && scp != null && !scp.isRemoved() && now >= nextCry) { world.playSoundFromEntity(null, scp, CRY, SoundCategory.HOSTILE, 2.6f, 1f); nextCry = now + CRY_TICKS; }
		if (passing && gaze != null) pass();
		if (returning) returnTick();
	}

	private static void thought(String text, double secs) { if (!text.isEmpty()) ui("thought", text, (int) Math.round(secs * 20), 0); }

	// ------------------------------------------------------------------ the look rule

	/** Whether 096 has seen the player's face this tick (and the player its face): CB's rule, see Gaze. */
	static boolean seen() {
		if (scp == null || scp.isRemoved()) return false;
		Vec3d eye = player.getEyePos(), head = scp.getPos().add(0, 2.15, 0);
		return Gaze.seen(eye.x, eye.y, eye.z, player.getYaw(), player.getPitch(), head.x, head.y, head.z, scp.getYaw(), clear(eye, head));
	}

	private static boolean clear(Vec3d from, Vec3d to) {
		return world.raycast(new RaycastContext(from, to, RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, player)).getType() == HitResult.Type.MISS;
	}

	private static void turnTo(Entity e, Vec3d p) {
		float yaw = (float) Math.toDegrees(Math.atan2(-(p.x - e.getX()), p.z - e.getZ()));
		e.setYaw(yaw); e.setHeadYaw(yaw); e.setBodyYaw(yaw);
	}

	// ------------------------------------------------------------------ places and props

	/** Local (east, south) position of a world point. */
	private static double[] local(Vec3d p) { Vec3d o = loc(0, 0); return new double[] {p.x - o.x, p.z - o.z}; }

	/** The point a distance further down the mountain (negative: back up) from the nearest point of the way down. */
	static double[] along(double[] at, double dist) {
		int bi = 0; double bu = 0, best = 1e18;
		for (int i = 0; i + 1 < DOWN.length; i++) {
			double ax = DOWN[i][0], az = DOWN[i][1], bx = DOWN[i + 1][0], bz = DOWN[i + 1][1], l2 = (bx - ax) * (bx - ax) + (bz - az) * (bz - az);
			double u = Math.max(0, Math.min(1, ((at[0] - ax) * (bx - ax) + (at[1] - az) * (bz - az)) / l2));
			double x = ax + (bx - ax) * u, z = az + (bz - az) * u, d = (x - at[0]) * (x - at[0]) + (z - at[1]) * (z - at[1]);
			if (d < best) { best = d; bi = i; bu = u; }
		}
		double s = bu * Math.hypot(DOWN[bi + 1][0] - DOWN[bi][0], DOWN[bi + 1][1] - DOWN[bi][1]) + dist;
		int i = bi;
		while (s < 0 && i > 0) { i--; s += Math.hypot(DOWN[i + 1][0] - DOWN[i][0], DOWN[i + 1][1] - DOWN[i][1]); }
		while (i + 1 < DOWN.length) {
			double l = Math.hypot(DOWN[i + 1][0] - DOWN[i][0], DOWN[i + 1][1] - DOWN[i][1]);
			if (s <= l || i + 2 >= DOWN.length) { double f = Math.max(0, Math.min(1, s / l)); return new double[] {DOWN[i][0] + (DOWN[i + 1][0] - DOWN[i][0]) * f, DOWN[i][1] + (DOWN[i + 1][1] - DOWN[i][1]) * f}; }
			s -= l; i++;
		}
		return DOWN[DOWN.length - 1].clone();
	}

	private static double[] rockNear(double r) {
		for (double[] k : MountainHeight.HIDE_ROCKS) { Vec3d v = loc(k[0], k[1]); if (Math.hypot(player.getX() - v.x, player.getZ() - v.z) < r) return k; }
		return null;
	}

	private static double[] nearestRock() {
		double[] best = MountainHeight.HIDE_ROCKS[0]; double bd = 1e18;
		for (double[] k : MountainHeight.HIDE_ROCKS) { Vec3d v = loc(k[0], k[1]); double d = player.squaredDistanceTo(v.x, player.getY(), v.z); if (d < bd) { bd = d; best = k; } }
		return best;
	}

	/** A spot beside a rock on the side of the path, where you crouch to hide. */
	static Vec3d coverBeside(double[] rock) {
		double[] p = along(rock, 0);
		double dx = p[0] - rock[0], dz = p[1] - rock[1], d = Math.max(0.01, Math.hypot(dx, dz));
		return loc(rock[0] + dx / d * 3.3, rock[1] + dz / d * 3.3);
	}

	/** Walker on the ridge, a red flare burning beside him while he draws it away. */
	private static void flare() {
		if (walker == null) return;
		Vec3d f = Vec3d.fromPolar(0, walker.getYaw()).multiply(1.3);
		BlockPos at = BlockPos.ofFloored(walker.getX() + f.x, walker.getY(), walker.getZ() + f.z);
		if (!world.getBlockState(at).isAir()) return;
		flareAt = at; flareWas = world.getBlockState(at);
		world.setBlockState(at, Blocks.LIGHT.getDefaultState().with(net.minecraft.block.LightBlock.LEVEL_15, 12), 3);
	}

	private static void unflare() {
		if (flareAt != null && world != null && world.getBlockState(flareAt).isOf(Blocks.LIGHT)) world.setBlockState(flareAt, flareWas, 3);
		flareAt = null; flareWas = null;
	}

	/** Walker's photo of his daughter, fallen open beside the player: its back shows, with her name. */
	private static ItemEntity photo = null;

	private static void photo() {
		Vec3d p = player.getPos(), f = Vec3d.fromPolar(0, player.getYaw()).multiply(1.2);
		Vec3d at = loc(local(p.add(f))[0], local(p.add(f))[1]);
		if (photo != null && !photo.isRemoved()) photo.discard();
		ItemEntity e = photo = new ItemEntity(world, at.x, at.y + 0.05, at.z, new ItemStack(Items.PAPER));
		e.setNoGravity(true); e.setPickupDelay(32767); e.setVelocity(Vec3d.ZERO); e.setCovetedItem();
		e.setCustomName(Text.literal("\"Emily\""));
		e.setCustomNameVisible(true);
		e.addCommandTag("scp_prop");
		world.spawnEntity(e);
	}

	/** The hikers' camera, face up in the snow about 15 blocks further down, its screen still lit. */
	private static void placeCamera() {
		dropCamera();
		double[] at = along(local(player.getPos()), 15);
		Vec3d p = loc(at[0], at[1]);
		camera = Climax.cameraEntity(true);
		camera.refreshPositionAndAngles(p.x, p.y + 0.08, p.z, 30f, -80f);
		world.spawnEntity(camera);
		cameraLit = true;
		cameraHit = EntityType.INTERACTION.create(world);
		NbtCompound n = new NbtCompound();
		n.putFloat("width", 0.9f); n.putFloat("height", 0.6f); n.putBoolean("response", true);
		cameraHit.readNbt(n);
		cameraHit.refreshPositionAndAngles(p.x, p.y, p.z, 0, 0);
		cameraHit.addCommandTag("scp_prop");
		world.spawnEntity(cameraHit);
	}

	/** The photo never despawns on its own (it must stay while you look at it), so it is taken away when the escape ends. */
	private static void dropPhoto() {
		if (photo != null && !photo.isRemoved()) photo.discard();
		photo = null;
	}

	private static void dropCamera() {
		if (camera != null && !camera.isRemoved()) camera.discard();
		if (cameraHit != null && !cameraHit.isRemoved()) cameraHit.discard();
		camera = null; cameraHit = null; cameraLit = false; cameraDone = null; cracked = false;
	}

	/** {use camera}: right-click it to crack the screen (after 25 s it is done for you, so no one is ever stuck). */
	static void useCamera(Runnable done) {
		if (cracked) { at(0.3, done); return; }   // already done before it was asked for
		if (camera == null || camera.isRemoved()) placeCamera();
		cameraDone = done;
		hint("RIGHT-CLICK THE CAMERA TO DESTROY IT", 25);
		Runnable mine = done;
		at(25, () -> { if (cameraDone == mine) crackCamera(); });
	}

	/** Right-click on an entity during the mission: true when it was the camera. */
	static boolean onUse(Entity e) {
		if (e == null || e != cameraHit || cracked) return false;
		crackCamera();   // also before the hint: a player who goes straight to it is not ignored
		return true;
	}

	/** For the self-test: the player destroys the camera. */
	static void testUseCamera() { if (cameraDone != null) crackCamera(); }

	private static void crackCamera() {
		cracked = true;
		Runnable d = cameraDone;
		cameraDone = null;
		hint("", 0); ui("obj", "", 0, 0);
		if (camera != null && !camera.isRemoved()) {
			Vec3d p = camera.getPos(); float yaw = camera.getYaw(), pitch = camera.getPitch();
			camera.discard();
			camera = Climax.cameraEntity(false);
			camera.refreshPositionAndAngles(p.x, p.y, p.z, yaw, pitch);
			world.spawnEntity(camera);
			world.playSound(null, p.x, p.y, p.z, SoundEvents.BLOCK_GLASS_BREAK, SoundCategory.MASTER, 1f, 0.8f);
			world.spawnParticles(new net.minecraft.particle.BlockStateParticleEffect(ParticleTypes.BLOCK, Blocks.GLASS.getDefaultState()), p.x, p.y + 0.15, p.z, 12, 0.15, 0.05, 0.15, 0.05);
		}
		cameraLit = false;
		com.daver.scp.ScpMod.LOGGER.info("[mission] escape: camera destroyed");
		if (d != null) d.run();
	}

	/** Puts the player at the first rocks for a scene entered directly (/scp_mission scene s10). */
	static void atRocks() {
		Vec3d v = coverBeside(MountainHeight.HIDE_ROCKS[2]);
		player.teleport(world, v.x, v.y, v.z, 0f, 45f);
	}

	/** For the ending bridge: nothing of the escape may keep playing under the cutscenes. */
	static void endScene() {
		stopLoops();
		returning = passing = false; gaze = null;
		dropPhoto(); dropCamera();   // nothing of the escape is left lying in the world after the tape ends
		ui("lift", "", 0, 0); ui("hide", "", 0, 0);
	}
}
