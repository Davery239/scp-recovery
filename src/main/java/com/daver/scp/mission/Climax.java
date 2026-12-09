package com.daver.scp.mission;

import com.daver.scp.entity.ModEntities;
import com.daver.scp.entity.SoldierEntity;
import com.daver.scp.item.ModItems;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.decoration.DisplayEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtFloat;
import net.minecraft.nbt.NbtList;
import net.minecraft.particle.DustParticleEffect;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import org.joml.Vector3f;

import static com.daver.scp.mission.MissionController.*;

/**
 * Mission 1, the climax (Phase 4): S6 overwatch, S7 the turn, S8 the incident, which runs straight on into the escape (Escape.s9).
 * S6 and S7 run on the talk clock (the overwatch has an answer to wait for); S8 runs on a fixed clock, because the filmed shots
 * (client/cinematic/MissionScenes.incident) are timed to it. Positions are local (east, south) from the stage origin, like MissionController.
 */
final class Climax {
	private Climax() {}

	// Team B's marks on the way down to the hut, the hikers' camera in the snow, where 096 sits, and where Tommo runs to (below the player)
	static final double[] CAPTAIN_MARK = {HUT_X - 5, HUT_Z - 11}, TOMMO_MARK = {HUT_X + 3, HUT_Z - 12}, DANA_MARK = {HUT_X + 2, HUT_Z - 8};
	static final double[] CAMERA_SPOT = {HUT_X + 4.5, HUT_Z - 6};
	static final double[] SCP_SPOT = {HUT_X, HUT_Z + 3};
	static final double[] OVERWATCH = {95, -15};
	/** The incident's length: the filmed shots and the lines are both timed to this clock. */
	static final double INCIDENT = 40.3;

	/** 096 crying ("Man Crying and Whimmering" by qubodup, Freesound, CC BY 4.0, which SCP: Containment Breach also used): a 44 s loop, restarted as it ends and stopped at once when the crying stops. */
	private static final Identifier CRY_ID = new Identifier("scp_recovery", "cry_loop");
	private static final SoundEvent CRY = SoundEvent.of(CRY_ID);
	private static final long CRY_TICKS = 880;   // 44 s
	private static final SoundEvent THUD = SoundEvent.of(new Identifier("scp_recovery", "boom"));

	private static DisplayEntity.ItemDisplayEntity camera = null;
	private static boolean held = false, lit = false, sobbing = false, chasing = false, tommoRuns = false;
	private static long nextSob = 0, runEnd = 0;
	private static Vec3d runFrom = null;
	private static BlockPos glowAt = null; private static BlockState glowWas = null;
	/** The wind has died (from S7 on): no drifting snow. */
	static boolean calm = false;

	/** Puts everything the climax added back (camera prop, the light at Tommo's face) and forgets its state. */
	static void clear() {
		if (sobbing) stopCrying();
		if (camera != null && !camera.isRemoved()) camera.discard();
		camera = null; held = lit = sobbing = chasing = tommoRuns = false; calm = false; runFrom = null;
		unglow();
	}

	// ------------------------------------------------------------------ S6 overwatch

	static void s6() {
		newScene("s6");
		clear();
		ui("tape", "ff", 1600, 1000);   // seventeen minutes of waiting, skipped
		card("18:16:00", "LAST LIGHT. TEAM B MOVES ON THE HUT", "REED, WHITLOCK AND THE CAPTAIN. HOOD IN HAND.", 5);
		forceChunks(true);
		ui("freeze", "", 2, 0);   // eyes free, no walking off the rock
		hint("", 0);
		ui("obj", "Overwatch. Stay quiet.", 0, 0);
		ui("nv", "", 1, 0);
		storm(player, 0, 0);
		world.setTimeOfDay(12600);   // last light: the sun just down, still enough light to see the hollow
		if (player.hasVehicle()) player.stopRiding();
		teleportLocal(player, OVERWATCH[0], OVERWATCH[1]);   // during the fast-forward: on the rock, facing the hollow
		sittingScp();
		kneelBeside();
		placeCamera();
		goTo(captain, CAPTAIN_MARK[0], CAPTAIN_MARK[1], 1.0); goTo(tommo, TOMMO_MARK[0], TOMMO_MARK[1], 1.0); goTo(dana, DANA_MARK[0], DANA_MARK[1], 1.0);
		for (int i = 1; i <= 15; i++) at(i * 2, () -> {   // keep them walking (a path can be dropped on the slope)
			goTo(captain, CAPTAIN_MARK[0], CAPTAIN_MARK[1], 1.0); if (!held) goTo(tommo, TOMMO_MARK[0], TOMMO_MARK[1], 1.0); goTo(dana, DANA_MARK[0], DANA_MARK[1], 1.0);
		});
		converse("s6", false, 1.5, Climax::s7);
	}

	// ------------------------------------------------------------------ S7 the turn

	static void s7() {
		newScene("s7");
		ui("freeze", "", 2, 0);
		ui("obj", "", 0, 0);
		converse("s7", false, 2.2, Climax::s8);
	}

	/** Things that happen on a line of S6 and S7 (called by MissionController.runLine for every line shown). */
	static void onLine(SceneScript.Line l) {
		if (!l.data().has("text")) return;
		String t = l.data().get("text").getAsString();
		if (t.startsWith("[it is crying")) { sobbing = true; nextSob = now; }
		else if (t.startsWith("Captain. Something in the snow")) goTo(tommo, CAMERA_SPOT[0] - 0.9, CAMERA_SPOT[1] - 0.9, 0.7);
		else if (t.startsWith("It's a camera")) held = true;
		else if (t.startsWith("[a tiny blue glow")) switchOn();
		else if (t.startsWith("[the crying stops")) stopCrying();
		else if (t.startsWith("[the wind stops")) { calm = true; ui("calm", "", 1, 0); }
	}

	// ------------------------------------------------------------------ S8 the incident

	static void s8() {
		newScene("s8");
		script("s8");   // fixed clock: the shots are timed to the lines
		ui("cine", "incident", 0, 0);
		ui("freeze", "", 2, 0);
		ui("nv", "", 0, 0);
		ui("obj", "", 0, 0);
		unglow();   // Tommo will run: the screen still glows in his hand, but the light stays behind
		stopCrying();
		if (scp == null) sittingScp();
		at(0.2, () -> scp.setScpState(3));                                       // it rises
		at(1.0, () -> { snd("scream", 1.4f, 1.0f); scp.setScpState(4); ui("kick", "", 20, 0); });
		at(3.8, () -> { openFire(captain, 0.3, 0.3); openFire(dana, 0.2, 0.32); openFire(walker, 0.9, 0.5); });
		at(8.0, () -> { scp.setScpState(1); scpSpeed = 0.11; scpGoal = dana.getPos(); });   // it comes for Tommo; Dana is in the way
		at(12.8, () -> grabKill(dana, () -> { scpGoal = null; scp.setScpState(4); }));
		at(17.6, () -> { scp.setScpState(2); scpSpeed = 0.3; if (captain != null) scpGoal = captain.getPos(); });
		at(20.6, () -> startRun());                                              // "Reed, run!"
		at(21.8, () -> throwBack(captain));                                      // thrown into the rocks, alive
		at(23.2, () -> { chasing = true; scp.setScpState(2); });
		at(30.5, () -> { stopped.add(walker); if (walker != null) walker.setPose2(0); });   // Walker stops shooting: it is coming this way
		at(INCIDENT, () -> { firing = false; Escape.s9(); });
	}

	/** Tommo scrambles uphill towards the player and reaches the slope just below the rock at about 34 s, with it a few strides behind. */
	private static void startRun() {
		if (tommo == null) return;
		tommoRuns = true; runEnd = now + Math.round((34 - 20.6) * 20);
		runFrom = tommo.getPos();
		tommo.getNavigation().stop(); tommo.setPose2(0);
	}

	/** 096 swats the Captain aside: he flies into the rocks and lies still (he survives, as in canon). */
	private static void throwBack(SoldierEntity v) {
		if (v == null || v.isRemoved() || scp == null) return;
		stopped.add(v);
		if (scp.squaredDistanceTo(v) > 3.0 * 3.0) {   // never reached him: appear beside him
			Vec3d d = v.getPos().subtract(scp.getPos()).normalize().multiply(1.8), p = v.getPos().subtract(d);
			scp.refreshPositionAndAngles(p.x, p.y, p.z, scp.getYaw(), 0);
		}
		scpGoal = null; scp.setScpState(5);
		Vec3d away = v.getPos().subtract(scp.getPos()); away = new Vec3d(away.x, 0, away.z).normalize();
		v.getNavigation().stop();
		v.setVelocity(away.x * 1.05, 0.62, away.z * 1.05); v.velocityModified = true;
		world.playSound(null, v.getX(), v.getY(), v.getZ(), THUD, SoundCategory.HOSTILE, 1.4f, 1.4f);
		at(0.9, () -> { if (!v.isRemoved()) { v.setPose2(2); v.getNavigation().stop(); } });
		at(1.2, () -> { if (scp != null && scp.getScpState() == 5) scp.setScpState(2); });
	}

	// ------------------------------------------------------------------ incident choreography: the squad fires, 096 runs down a victim and lifts them

	private static final SoundEvent SHOT = SoundEvent.of(new Identifier("scp_recovery", "rifle_shot"));
	private static final SoundEvent KILL = SoundEvent.of(new Identifier("scp_recovery", "kill_short"));

	/** Starts a soldier shooting at 096: aim, muzzle flash, tracer line, sparks on the target, gunshot from the soldier's own position. */
	static void openFire(SoldierEntity s, double firstDelay, double interval) {
		if (s == null) return;
		firing = true;
		at(firstDelay, () -> fireLoop(s, interval));
	}

	private static void fireLoop(SoldierEntity s, double interval) {
		if (!firing || s == null || s.isRemoved() || !s.isAlive() || stopped.contains(s) || scp == null) return;
		s.getNavigation().stop();
		s.setPose2(1);
		Vec3d to = scp.getPos().add(0, 1.2, 0), from = s.getPos().add(0, 1.45, 0), dir = to.subtract(from).normalize();
		float yaw = (float) Math.toDegrees(Math.atan2(-dir.x, dir.z));
		s.setYaw(yaw); s.setHeadYaw(yaw); s.setBodyYaw(yaw);
		Vec3d m = from.add(dir.multiply(0.9));
		world.spawnParticles(net.minecraft.particle.ParticleTypes.FLAME, m.x, m.y, m.z, 3, 0.03, 0.03, 0.03, 0.02);
		world.spawnParticles(net.minecraft.particle.ParticleTypes.SMOKE, m.x, m.y, m.z, 2, 0.05, 0.05, 0.05, 0.01);
		double len = Math.min(to.distanceTo(m), 40);
		for (double d = 1.5; d < len; d += Math.max(1.5, len / 10)) {
			Vec3d t = m.add(dir.multiply(d));
			world.spawnParticles(net.minecraft.particle.ParticleTypes.END_ROD, t.x, t.y, t.z, 1, 0, 0, 0, 0);
		}
		world.spawnParticles(net.minecraft.particle.ParticleTypes.ELECTRIC_SPARK, to.x, to.y, to.z, 4, 0.25, 0.3, 0.25, 0.2);
		world.playSound(null, s.getX(), s.getY() + 1.4, s.getZ(), SHOT, SoundCategory.HOSTILE, 1.5f, 0.9f + world.random.nextFloat() * 0.3f);
		at(interval * (0.7 + world.random.nextDouble() * 0.6), () -> fireLoop(s, interval));
	}

	/** 096 runs to the victim, grabs and lifts them off the snow, shakes them, then tears them apart. next runs when the body drops. */
	static void grabKill(SoldierEntity v, Runnable next) {
		if (v == null || v.isRemoved() || scp == null) { next.run(); return; }
		stopped.add(v);
		scpGoal = v.getPos(); scpSpeed = 0.62; scp.setScpState(2);
		waitFor(() -> scp.squaredDistanceTo(v) < 2.6 * 2.6, 4, () -> {
			if (scp.squaredDistanceTo(v) > 3.2 * 3.2) {   // never reached it: appear beside it
				Vec3d d = v.getPos().subtract(scp.getPos()).normalize().multiply(1.8);
				Vec3d p = v.getPos().subtract(d);
				scp.refreshPositionAndAngles(p.x, p.y, p.z, scp.getYaw(), 0);
			}
			scpGoal = null;
			scp.setScpState(5);
			v.setPose2(0); v.getNavigation().stop(); v.setNoGravity(true);
			world.playSound(null, v.getX(), v.getY(), v.getZ(), KILL, SoundCategory.HOSTILE, 1.2f, 0.8f);
			for (int i = 1; i <= 26; i++) {
				final int k = i;
				atTick(i, () -> {
					if (v.isRemoved() || scp == null) return;
					double yaw = Math.toRadians(scp.getYaw());
					Vec3d f = new Vec3d(-Math.sin(yaw), 0, Math.cos(yaw));
					double lift = Math.min(1.0, k / 8.0) * 1.3;
					Vec3d pos = scp.getPos().add(f.multiply(1.0)).add(0, lift + Math.sin(k * 1.7) * 0.07, 0);
					v.refreshPositionAndAngles(pos.x, pos.y, pos.z, scp.getYaw() + 180f + (float) Math.sin(k * 2.3) * 14f, 0);
					if (k % 6 == 0) world.spawnParticles(new net.minecraft.particle.BlockStateParticleEffect(net.minecraft.particle.ParticleTypes.BLOCK, Blocks.REDSTONE_BLOCK.getDefaultState()), pos.x, pos.y + 0.8, pos.z, 6, 0.2, 0.3, 0.2, 0.05);
				});
			}
			at(26 / 20.0 + 0.05, () -> {
				double yaw = Math.toRadians(scp.getYaw());
				Vec3d f = new Vec3d(-Math.sin(yaw), 0, Math.cos(yaw));
				world.spawnParticles(new net.minecraft.particle.BlockStateParticleEffect(net.minecraft.particle.ParticleTypes.BLOCK, Blocks.REDSTONE_BLOCK.getDefaultState()), v.getX(), v.getY() + 1.0, v.getZ(), 40, 0.35, 0.5, 0.35, 0.25);
				v.setNoGravity(false);
				v.setVelocity(f.x * 0.5, 0.35, f.z * 0.5); v.velocityModified = true;
				v.kill();
				world.playSound(null, v.getX(), v.getY(), v.getZ(), KILL, SoundCategory.HOSTILE, 1.5f, 1.0f);
				ui("kick", "", 25, 0);
				scp.setScpState(2);
				next.run();
			});
		});
	}

	// ------------------------------------------------------------------ every tick

	static void tick() {
		if (camera != null && !camera.isRemoved() && held && tommo != null && !tommo.isRemoved()) {
			// in Tommo's hands, at chest height in front of him, screen towards his face
			double yaw = Math.toRadians(tommo.getBodyYaw());
			Vec3d f = new Vec3d(-Math.sin(yaw), 0, Math.cos(yaw));
			Vec3d p = tommo.getPos().add(f.multiply(0.42)).add(0, 1.08, 0);
			camera.refreshPositionAndAngles(p.x, p.y, p.z, tommo.getBodyYaw(), 25f);
		}
		if (lit && camera != null && !camera.isRemoved() && now % 3 == 0) {
			Vec3d c = camera.getPos();
			world.spawnParticles(new DustParticleEffect(new Vector3f(0.45f, 0.75f, 1f), 0.7f), c.x, c.y + 0.15, c.z, 1, 0.08, 0.06, 0.08, 0);
		}
		if (sobbing && scp != null && now >= nextSob) {
			world.playSound(null, scp.getX(), scp.getY() + 1.2, scp.getZ(), CRY, SoundCategory.HOSTILE, 3.2f, 1.0f);
			nextSob = now + CRY_TICKS;
		}
		if (tommoRuns && tommo != null && !tommo.isRemoved() && runFrom != null) runTommo();
		if (chasing && scp != null && tommo != null && !tommo.isRemoved()) {
			// it follows him, a few strides behind, so it is coming towards the ridge
			double d = scp.getPos().distanceTo(tommo.getPos());
			scpGoal = tommo.getPos();
			scpSpeed = Math.max(0.05, Math.min(0.45, 0.12 + (d - 6) * 0.06));
		}
	}

	/** Moves Tommo along the slope from where he stood to just below the overwatch rock, paced to arrive as the cutscene ends. */
	private static void runTommo() {
		Vec3d target = loc(OVERWATCH[0] + 0.5, OVERWATCH[1] + 4.0);
		double left = Math.max(1, runEnd - now);
		Vec3d p = tommo.getPos(), d = new Vec3d(target.x - p.x, 0, target.z - p.z);
		double dist = d.length();
		if (dist < 0.6) return;
		double step = Math.min(dist, Math.max(0.09, Math.min(0.2, dist / left)));   // a scramble in deep snow, never a walk
		double nx = p.x + d.x / dist * step, nz = p.z + d.z / dist * step;
		int ty = world.getTopY(net.minecraft.world.Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, (int) Math.floor(nx), (int) Math.floor(nz));
		double ny = p.y + Math.max(-0.6, Math.min(0.6, ty - p.y));
		float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
		tommo.setPosition(nx, ny, nz);   // not refreshPositionAndAngles: that resets the last position, so his legs would not move
		tommo.setYaw(yaw); tommo.setHeadYaw(yaw); tommo.setBodyYaw(yaw);
	}

	// ------------------------------------------------------------------ props and staging

	/** 096 sitting by the hut wall with its back to the ridge, crying. */
	private static void sittingScp() {
		if (scp != null && !scp.isRemoved()) { scp.setScpState(0); return; }
		Vec3d h = loc(SCP_SPOT[0], SCP_SPOT[1]);
		scp = ModEntities.SCP_096.create(world);
		scp.refreshPositionAndAngles(h.x, h.y, h.z, 0, 0);
		scp.setScpState(0);
		world.spawnEntity(scp);
	}

	/** Walker kneels at the player's left on the rock, rifle up, looking down into the hollow. */
	private static void kneelBeside() {
		if (walker == null) return;
		walker.getNavigation().stop();
		walker.refreshPositionAndAngles(player.getX() - 1.7, player.getY(), player.getZ() + 0.9, 0, 0);
		walker.setYaw(0); walker.setHeadYaw(0); walker.setBodyYaw(0);
		walker.setPose2(1);
	}

	/** For a scene entered directly (/scp_mission scene s7 or s8): Team B already at the hut, Tommo holding the camera. */
	static void atHut(boolean screenOn) {
		clear();
		forceChunks(true);
		world.setTimeOfDay(12600);
		storm(player, 0, 0);
		sittingScp();
		Vec3d c = loc(CAPTAIN_MARK[0], CAPTAIN_MARK[1]), t = loc(CAMERA_SPOT[0] - 0.9, CAMERA_SPOT[1] - 0.9), d = loc(DANA_MARK[0], DANA_MARK[1]);
		captain.refreshPositionAndAngles(c.x, c.y, c.z, 0, 0);
		tommo.refreshPositionAndAngles(t.x, t.y, t.z, 0, 0);
		dana.refreshPositionAndAngles(d.x, d.y, d.z, 0, 0);
		kneelBeside();
		placeCamera();
		held = true;
		sobbing = true; nextSob = now;
		ui("nv", "", 1, 0);
		if (screenOn) { switchOn(); stopCrying(); calm = true; ui("calm", "", 1, 0); }
	}

	/** The hikers' camera, face down in the snow near the hut. */
	private static void placeCamera() {
		if (camera != null && !camera.isRemoved()) camera.discard();
		Vec3d p = loc(CAMERA_SPOT[0], CAMERA_SPOT[1]);
		camera = cameraEntity(false);
		camera.refreshPositionAndAngles(p.x, p.y + 0.08, p.z, 30f, 80f);
		world.spawnEntity(camera);
	}

	/** Tommo turns it on: the screen lights (a lit model, drawn at full brightness), a soft light on his face, a faint blue haze. */
	private static void switchOn() {
		if (camera == null || camera.isRemoved()) return;
		Vec3d p = camera.getPos(); float yaw = camera.getYaw(), pitch = camera.getPitch();
		camera.discard();
		camera = cameraEntity(true);
		camera.refreshPositionAndAngles(p.x, p.y, p.z, yaw, pitch);
		world.spawnEntity(camera);
		lit = true;
		if (tommo != null) {
			BlockPos at = BlockPos.ofFloored(tommo.getX(), tommo.getY() + 1.4, tommo.getZ());
			if (world.getBlockState(at).isAir()) {
				glowAt = at; glowWas = world.getBlockState(at);
				world.setBlockState(at, Blocks.LIGHT.getDefaultState().with(net.minecraft.block.LightBlock.LEVEL_15, 9), 3);
			}
		}
	}

	/** The crying stops mid-sob, not at the end of the loop: the player is told to stop that sound. */
	private static void stopCrying() {
		sobbing = false;
		if (player != null && !player.isRemoved()) player.networkHandler.sendPacket(new net.minecraft.network.packet.s2c.play.StopSoundS2CPacket(CRY_ID, SoundCategory.HOSTILE));
	}

	private static void unglow() {
		if (glowAt != null && world != null && world.getBlockState(glowAt).isOf(Blocks.LIGHT)) world.setBlockState(glowAt, glowWas, 3);
		glowAt = null; glowWas = null;
	}

	static DisplayEntity.ItemDisplayEntity cameraEntity(boolean on) {
		DisplayEntity.ItemDisplayEntity e = EntityType.ITEM_DISPLAY.create(world);
		NbtCompound n = new NbtCompound();
		n.put("item", new ItemStack(on ? ModItems.HIKERS_CAMERA_ON : ModItems.HIKERS_CAMERA).writeNbt(new NbtCompound()));
		n.putString("item_display", "fixed");
		NbtCompound tr = new NbtCompound();
		tr.put("left_rotation", floats(0, 0, 0, 1)); tr.put("right_rotation", floats(0, 0, 0, 1));
		tr.put("translation", floats(0, 0, 0)); tr.put("scale", floats(0.42f, 0.42f, 0.42f));
		n.put("transformation", tr);
		if (on) { NbtCompound b = new NbtCompound(); b.putInt("sky", 15); b.putInt("block", 15); n.put("brightness", b); }
		e.readNbt(n);
		e.addCommandTag("scp_prop");
		return e;
	}

	private static NbtList floats(float... v) { NbtList l = new NbtList(); for (float f : v) l.add(NbtFloat.of(f)); return l; }
}
