package com.daver.scp.mission;

import com.daver.scp.entity.ModEntities;
import com.daver.scp.entity.Scp096Entity;
import com.daver.scp.entity.SoldierEntity;
import com.daver.scp.film.CabinLayout;
import com.daver.scp.item.ModItems;
import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;
import net.minecraft.world.Heightmap;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;

/**
 * Runs Mission 1 on the server: scenes S0 to S5 here, the climax S6 to S8 in Climax, the escape S9 and S10 in Escape, then the ending (end, title, flow).
 * Every scene sets up its world and schedules timed steps; changing scene cancels the old scene's steps.
 * Positions are "local" (east, south) from the stage origin, which is the landing clearing.
 */
public final class MissionController {
	static ServerPlayerEntity player;
	static ServerWorld world;
	static boolean active = false;
	static long now = 0;
	private static int gen = 0;
	private static String scene = "";
	private static int ox = 0, oz = 0;

	private record Task(long at, int gen, Runnable run) {}
	private record Wait(BooleanSupplier cond, long deadline, int gen, Runnable run) {}
	private static final List<Task> tasks = new ArrayList<>();
	private static final List<Wait> waits = new ArrayList<>();

	// choices
	static int bet = 2;
	private static int pendingChoice = 0; // 0 none
	private static int choiceDefault = 2, chosen = -1;
	private static java.util.function.IntConsumer choiceDone = null;
	private static long choiceEnd = 0;

	// actors
	static SoldierEntity captain, walker, tommo, dana;
	static Scp096Entity scp;
	/** The squad is shooting at 096; members in stopped have stopped (dead, thrown, or told to hold fire). */
	static boolean firing = false;
	static final java.util.Set<SoldierEntity> stopped = new java.util.HashSet<>();
	private static final List<ArmorStandEntity> seats = new ArrayList<>();
	private static ArmorStandEntity playerSeat = null;
	private static int targetsHit = 0;
	private static BlockPos cabin = null;

	// Mission 1 v2: the conversation clock, answers, errands, camp props
	private static Talk talk = null;
	private static final java.util.Map<String, Integer> choices = new java.util.HashMap<>();
	private static SoldierEntity useTarget = null;
	private static Runnable useDone = null;
	private static final List<Object[]> props = new ArrayList<>();   // {BlockPos, BlockState before} for the hikers' camp
	private static final List<Object[]> rangePosts = new ArrayList<>();   // the same, for the practice-target posts
	private static final java.util.UUID SNOW_SLOW = java.util.UUID.fromString("5c0a1f10-3b6e-4a55-9a2e-1f0d7c9a1b21");

	// 096 driver
	static Vec3d scpGoal = null;
	static double scpSpeed = 0.55;
	// squad follow
	private static boolean squadFollow = false;
	private static final double[] OFFS = {7, 3, -3, 1.5}; // captain, walker, tommo, dana: blocks ahead of the player along the gully
	private static final double[] SIDES = {0.9, -0.9, 0.9, -1.1};

	// where the incident happens: open snow about 30 blocks south of the overwatch rock, in plain view
	static final double HUT_X = 96, HUT_Z = 16;

	private MissionController() {}

	// ------------------------------------------------------------------ public entry points

	/**
	 * True when this world's ground matches the Mission 1 v2 map (checked at the valley drop zone and halfway up the gully).
	 * Worlds made before the new map have no gully, so the mission refuses to start there.
	 */
	public static boolean terrainMatches(net.minecraft.server.world.ServerWorld w) {
		// Probed on the ledge part of the gully (path above y 100), where no trees grow: a spruce on a probed column in the forest
		// valley would read 5 to 10 blocks too high and turn away a good world. Five spots, at least four must match.
		double[][] g = com.daver.scp.world.MountainHeight.PATH_GULLY;
		double[] gy = com.daver.scp.world.MountainHeight.PATH_GULLY_Y;
		java.util.List<double[]> ledge = new java.util.ArrayList<>();
		for (int i = 0; i < g.length; i++) if (gy[i] > 100 && gy[i] < com.daver.scp.world.MountainHeight.ST - 5) ledge.add(g[i]);
		int probes = 0, matches = 0;
		for (int k = 0; k < 5 && !ledge.isEmpty(); k++) {
			double[] q = ledge.get(k * (ledge.size() - 1) / 4);
			int x = (int) Math.floor(q[0]), z = (int) Math.floor(q[1]);
			w.getChunk(x >> 4, z >> 4);   // generate it if needed
			int top = w.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, x, z) - 1;
			probes++;
			if (Math.abs(top - com.daver.scp.world.MountainHeight.height(x, z)) <= 3) matches++;
		}
		return probes >= 5 && matches >= 4;
	}

	public static void start(ServerPlayerEntity p, String sceneName) {
		if (!terrainMatches(p.getServerWorld())) {
			p.sendMessage(net.minecraft.text.Text.literal("This world was made before the new map. Create a new SCP Mountains world to play Mission 1.").formatted(net.minecraft.util.Formatting.RED), false);
			com.daver.scp.ScpMod.LOGGER.info("[mission] refused: this world's terrain is from before the v2 map");
			return;
		}
		world = p.getServerWorld();   // set first, so the cleanup looks at the world you are in now
		cleanup();
		player = p;
		active = true;
		now = 0;
		bet = 2; choices.clear();
		ox = StageInfo.ox; oz = StageInfo.oz;
		p.getInventory().clear();
		p.changeGameMode(GameMode.ADVENTURE);
		world.getGameRules().get(net.minecraft.world.GameRules.DO_DAYLIGHT_CYCLE).set(false, world.getServer());
		world.getGameRules().get(net.minecraft.world.GameRules.DO_WEATHER_CYCLE).set(false, world.getServer());
		world.getGameRules().get(net.minecraft.world.GameRules.DO_MOB_SPAWNING).set(false, world.getServer());
		world.setWeather(24000, 0, false, false);
		world.setTimeOfDay(23400);
		p.setInvulnerable(true);
		MissionNet.ui(p, "skin", "", 1, 0);
		if (!sceneName.equals("s0")) MissionNet.ui(p, "tape", "start", 0, 0);   // jumping into a later scene still plays as footage
		MissionNet.ui(p, "hud", "", sceneName.equals("s0") || sceneName.matches("s[1-4]") ? 0 : 1, 0);
		switch (sceneName) {
			case "s2" -> s2();
			case "s3" -> { arrive(com.daver.scp.world.MountainHeight.DROP_ZONE[0], com.daver.scp.world.MountainHeight.DROP_ZONE[1]); s3(); }
			case "s4" -> { double[] c = com.daver.scp.world.MountainHeight.CAMP; arrive(c[0] - 8, c[1]); s4(); }
			case "s5" -> { double[] c = com.daver.scp.world.MountainHeight.CAMP; arrive(c[0] + 6, c[1]); s5(); }
			case "s6" -> { world.setTimeOfDay(11900); teleportLocal(p, Climax.OVERWATCH[0], Climax.OVERWATCH[1]); spawnSquad(91, -13); giveRifle(); Climax.s6(); }
			case "s7" -> { teleportLocal(p, Climax.OVERWATCH[0], Climax.OVERWATCH[1]); spawnSquad(91, -13); giveRifle(); Climax.atHut(false); Climax.s7(); }
			case "s8" -> { teleportLocal(p, Climax.OVERWATCH[0], Climax.OVERWATCH[1]); spawnSquad(91, -13); giveRifle(); Climax.atHut(true); Climax.s8(); }
			case "s9" -> { world.setTimeOfDay(12600); teleportLocal(p, Climax.OVERWATCH[0], Climax.OVERWATCH[1]); forceChunks(true); spawnSquad(91, -13); giveRifle(); Escape.s9(); }
			case "s9b" -> { world.setTimeOfDay(12600); giveRifle(); Escape.s9b(); }
			case "s10" -> { world.setTimeOfDay(12600); forceChunks(true); giveRifle(); Escape.atRocks(); Escape.result = ""; Escape.s10(); }
			case "end" -> ending();
			case "title" -> titleScene();
			case "flow" -> flowScene();
			case "s1" -> s1();
			default -> s0();
		}
	}

	public static void reset(ServerPlayerEntity p) {
		cleanup();
		active = false;
		if (p != null) {
			p.changeGameMode(GameMode.CREATIVE);
			p.setInvulnerable(false);
			MissionNet.ui(p, "reset", "", 0, 0);
		}
	}

	public static void onInput(ServerPlayerEntity p, String kind, int v) {
		if (!active) return;
		switch (kind) {
			case "choice" -> { if (pendingChoice != 0) chosen = v; }
			case "cine_done" -> cineDone = true;
			default -> { }
		}
	}

	public static void rifleEvent(ServerPlayerEntity p, String what) {
		if (what.equals("reload")) return;   // the reload is shown by the first-person animation
		if (!active) return;
		if (what.equals("hit")) {
			targetsHit++;
			if (scene.equals("s5")) ui("obj", "Shoot the targets. " + Math.min(3, targetsHit) + " / 3", 0, 0);
		}
	}

	/** Right-clicking the soldier of an errand completes it (see the "use" action). */
	public static void onUse(net.minecraft.entity.player.PlayerEntity p, Entity e) {
		if (!active || p != player || e == null) return;
		if (e == useTarget) completeUse(); else Escape.onUse(e);
	}

	public static String scene() { return scene; }

	/** For the test recording: which soldier (SoldierEntity variant) is waiting to be right-clicked, or -1. */
	public static int errandVariant() { SoldierEntity t = useTarget; return t == null ? -1 : t.getVariant(); }

	private static void completeUse() {
		Runnable d = useDone;
		if (d == null) return;
		com.daver.scp.ScpMod.LOGGER.info("[mission] errand done");
		useDone = null; useTarget = null; hint("", 0);
		d.run();
	}

	public static void tick(MinecraftServer server) {
		if (!active) return;
		if (player == null || player.isRemoved()) { active = false; return; }
		now++;
		for (int i = 0; i < tasks.size(); i++) {
			Task t = tasks.get(i);
			if (t.gen != gen) { tasks.remove(i--); continue; }
			if (now >= t.at) { tasks.remove(i--); t.run.run(); }
		}
		for (int i = 0; i < waits.size(); i++) {
			Wait w = waits.get(i);
			if (w.gen != gen) { waits.remove(i--); continue; }
			if (w.cond.getAsBoolean() || now >= w.deadline) { waits.remove(i--); w.run.run(); }
		}
		if (scene.equals("s1") && playerSeat != null && !playerSeat.isRemoved() && !player.hasVehicle() && now % 10 == 0) player.startRiding(playerSeat, true);
		// choice timer
		if (pendingChoice != 0 && (chosen > 0 || now >= choiceEnd)) {
			int c = chosen > 0 ? chosen : choiceDefault;
			pendingChoice = 0; chosen = -1;
			MissionNet.ui(player, "choice", "", 0, 0);
			var cb = choiceDone; choiceDone = null;
			if (cb != null) cb.accept(c);
		}
		if (talk != null) talk.tick();
		if (useTarget != null && now % 10 == 0 && useTarget.squaredDistanceTo(player) > 6) goTo(useTarget, player.getX() - ox, player.getZ() - oz, 1.0);
		driveScp();
		followSquad();
		Climax.tick();
		Escape.tick();
		if (now % 4 == 0 && !scene.equals("s0") && !scene.equals("s1") && !Climax.calm) {
			// light snow drifting through the air around the player
			world.spawnParticles(net.minecraft.particle.ParticleTypes.SNOWFLAKE, player.getX(), player.getY() + 5, player.getZ(), 10, 12, 4, 12, 0.01);
		}
	}

	// ------------------------------------------------------------------ helpers

	static void at(double seconds, Runnable r) { tasks.add(new Task(now + Math.round(seconds * 20), gen, r)); }
	/** Runs r this many ticks from now (cancelled by a scene change like everything else). */
	static void atTick(long ticks, Runnable r) { tasks.add(new Task(now + ticks, gen, r)); }
	static void waitFor(BooleanSupplier c, double timeoutSeconds, Runnable r) { waits.add(new Wait(c, now + Math.round(timeoutSeconds * 20), gen, r)); }
	/** Plays the timed lines of a scene on the clock (used by the overwatch and incident; see SceneScript and missions/mission1.json). */
	static void script(String sceneId) {
		for (SceneScript.Line l : SceneScript.lines(sceneId)) {
			if (!l.when().isEmpty() && !whenHolds(l.when())) continue;
			at(l.at(), () -> runLine(l));
		}
	}

	/** Shows or plays one ordinary line. */
	private static void runLine(SceneScript.Line l) {
		var d = l.data();
		switch (l.type()) {
			// a spoken line leaves the screen just after its voice; the written time is only for lines nobody speaks
			case "sub" -> sub(d.get("who").getAsString(), d.get("text").getAsString(), speakSecs(l) > 0 ? speakSecs(l) + 0.3 : d.get("secs").getAsDouble());
			case "subR" -> subR(d.get("who").getAsString(), d.get("text").getAsString(), speakSecs(l) > 0 ? speakSecs(l) + 0.3 : d.get("secs").getAsDouble());
			case "snd" -> snd(d.get("name").getAsString(), d.get("vol").getAsFloat(), d.get("pitch").getAsFloat());
			case "card" -> card(d.get("time").getAsString(), d.get("l1").getAsString(), d.get("l2").getAsString(), d.get("secs").getAsDouble());
			case "hint" -> hint(d.get("text").getAsString(), d.get("secs").getAsDouble());
			case "fade" -> fade(d.get("percent").getAsInt(), d.get("secs").getAsDouble());
			case "rifle" -> giveRifle();
			default -> ui(d.get("k").getAsString(), d.get("text").getAsString(), d.get("a").getAsInt(), d.get("b").getAsInt());
		}
		if (scene.equals("s6") || scene.equals("s7")) Climax.onLine(l);
		else if (scene.startsWith("s9") || scene.startsWith("s10")) Escape.onLine(l);
	}

	/** The length of a line's voice, or 0 when nobody speaks it aloud. */
	private static double speakSecs(SceneScript.Line l) {
		if (!l.type().equals("sub") && !l.type().equals("subR")) return 0;
		var v = Voices.of(l.data().get("who").getAsString(), l.data().get("text").getAsString());
		return v == null ? 0 : v.secs();
	}

	/** A scene's conversation on the talk clock (it waits for the squad on walking scenes and for choices, errands and drills). */
	static void converse(String sceneId, boolean walking, double tail, Runnable after) { converse(SceneScript.lines(sceneId), walking, tail, after); }

	/** The same with a list of lines made here (the escape's retry plays only the part of S9 after the checkpoint). */
	static void converse(List<SceneScript.Line> lines, boolean walking, double tail, Runnable after) {
		talk = new Talk(lines, HOST, walking, tail, () -> { talk = null; after.run(); });
	}

	private static final Talk.Host HOST = new Talk.Host() {
		@Override public boolean squadNear() {
			for (SoldierEntity s : new SoldierEntity[] {captain, walker, tommo, dana})
				if (s != null && !s.isRemoved() && s.squaredDistanceTo(player) < 12 * 12) return true;
			return false;
		}
		@Override public boolean whenHolds(String c) { return MissionController.whenHolds(c); }
		@Override public void line(SceneScript.Line l) { runLine(l); }
		@Override public double speakSecs(SceneScript.Line l) { return MissionController.speakSecs(l); }
		@Override public void log(String m) { com.daver.scp.ScpMod.LOGGER.info("[mission] {}", m); }
		@Override public void block(SceneScript.Line l, Runnable done) {
			var d = l.data();
			switch (l.type()) {
				case "choice" -> {
					String id = d.get("id").getAsString();
					choice("", d.get("a").getAsString() + "|" + d.get("b").getAsString() + "|" + d.get("c").getAsString(), 3, 8, c -> {
						choices.put(id, c);
						if (id.equals("c1")) bet = c == 1 ? 1 : 2;
						com.daver.scp.ScpMod.LOGGER.info("[mission] choice {} -> {}", id, c);
						done.run();
					});
				}
				case "use" -> {
					String id = d.get("id").getAsString();
					if (id.equals("camera")) { Escape.useCamera(done); return; }
					useTarget = id.equals("strap") ? dana : tommo;
					useDone = done;
					hint(id.equals("strap") ? "RIGHT-CLICK DANA TO FREE THE STRAP" : "RIGHT-CLICK TOMMO TO TAKE THE THERMOS", 25);
					Runnable mine = done;
					at(25, () -> { if (useDone == mine) completeUse(); });   // never leave the player stuck
				}
				case "gate" -> {
					if (d.has("id") && d.get("id").getAsString().equals("rocks")) { Escape.rocksGate(done); return; }
					Vec3d ridge = loc(93, -13);
					ui("obj", "Reach the ridge.", 0, 0);
					waitFor(() -> player.squaredDistanceTo(ridge) < 8 * 8, 900, () -> { atRidge(); done.run(); });
				}
				case "targets" -> {
					targetsHit = 0;
					spawnTargets();
					faceRange();
					ui("obj", "Shoot the targets. 0 / 3", 0, 0);
					hint("SHOOT THE THREE TARGETS", 8);
					waitFor(() -> targetsHit >= 3, 60, () -> {
						for (Entity e : allEntities()) if (e.getCommandTags().contains("scp_target")) e.discard();
						restore(rangePosts);   // the posts must not stand in the overwatch view of the hut
						ui("obj", "Hold the ridge.", 0, 0);
						done.run();
					});
				}
				default -> done.run();
			}
		}
	};

	private static boolean whenHolds(String cond) {
		if (cond.equals("bet=1")) return bet == 1;
		if (cond.equals("bet!=1")) return bet != 1;
		int eq = cond.indexOf('=');
		if (cond.startsWith("c") && eq > 0) return choices.getOrDefault(cond.substring(0, eq), 3) == Integer.parseInt(cond.substring(eq + 1));
		return true;
	}

	static void newScene(String name) {
		com.daver.scp.ScpMod.LOGGER.info("[mission] scene {}", name); gen++; firing = false; stopped.clear(); scene = name; squadFollow = false; scpGoal = null;
		talk = null; useTarget = null; useDone = null; slow(false);
		if (pendingChoice != 0) { pendingChoice = 0; choiceDone = null; ui("choice", "", 0, 0); }
	}
	static void ui(String k, String t, int a, int b) { MissionNet.ui(player, k, t, a, b); }
	private static void sub(String who, String text, double secs) { ui("sub", who + "|" + text, (int) (secs * 20), 0); }
	private static void subR(String who, String text, double secs) { ui("sub", who + "|" + text, (int) (secs * 20), 1); }
	static void card(String time, String l1, String l2, double secs) { ui("card", time + "|" + l1 + "|" + l2, (int) (secs * 20), 0); }
	static void hint(String text, double secs) { ui("hint", text, (int) (secs * 20), 0); }
	static void snd(String name, float vol, float pitch) { ui("snd", name, Math.round(vol * 100), Math.round(pitch * 100)); }
	static void fade(int toPercent, double secs) { ui("fade", "", toPercent, (int) (secs * 20)); }
	static boolean cineDone = false;

	/** Mission 1 v2 storm: ease the client's storm to percent (0..100) over seconds. */
	public static void storm(ServerPlayerEntity p, int percent, double seconds) { MissionNet.ui(p, "storm", "", percent, (int) Math.round(seconds * 20)); }

	private static void choice(String prompt, String opts, int def, double secs, java.util.function.IntConsumer cb) {
		pendingChoice = 1; chosen = -1; choiceDefault = def; choiceDone = cb; choiceEnd = now + Math.round(secs * 20);
		ui("choice", prompt + "|" + opts, def, (int) (secs * 20));
	}

	/** Test only (ModelShow): the world, the player and the map offset, without starting a scene. */
	static void stageForTest(ServerPlayerEntity p) {
		world = p.getServerWorld(); player = p; ox = StageInfo.ox; oz = StageInfo.oz;
	}

	static Vec3d loc(double lx, double lz) {
		double x = ox + lx, z = oz + lz;
		int y = world.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, (int) Math.floor(x), (int) Math.floor(z));
		return new Vec3d(x, y, z);
	}

	static void teleportLocal(ServerPlayerEntity p, double lx, double lz) {
		Vec3d v = loc(lx, lz);
		p.teleport(world, v.x, v.y, v.z, 0f, 6f); // face south, towards the hollow
	}

	private static SoldierEntity soldier(int variant, double lx, double lz) {
		Vec3d v = loc(lx, lz);
		return soldierAt(variant, v.x, v.y, v.z);
	}

	private static SoldierEntity soldierAt(int variant, double x, double y, double z) {
		SoldierEntity s = ModEntities.SOLDIER.create(world);
		s.refreshPositionAndAngles(x, y, z, 0, 0);
		s.setVariant(variant);
		s.equipStack(EquipmentSlot.MAINHAND, new ItemStack(ModItems.RIFLE));
		s.equipStack(EquipmentSlot.HEAD, new ItemStack(Items.NETHERITE_HELMET));
		for (var pair : new Object[][] {{EquipmentSlot.CHEST, Items.LEATHER_CHESTPLATE}, {EquipmentSlot.LEGS, Items.LEATHER_LEGGINGS}, {EquipmentSlot.FEET, Items.LEATHER_BOOTS}}) {
			ItemStack st = new ItemStack((net.minecraft.item.Item) pair[1]);
			boolean white = pair[0] == EquipmentSlot.CHEST && (variant == SoldierEntity.CAPTAIN || variant == SoldierEntity.DANA);
			((net.minecraft.item.DyeableItem) st.getItem()).setColor(st, white ? 0xC4C8CC : 0x1E2022);   // white reflective vest, like the field teams
			s.equipStack((EquipmentSlot) pair[0], st);
		}
		s.setPose2(1);
		world.spawnEntity(s);
		return s;
	}

	private static void spawnSquad(double lx, double lz) {
		captain = soldier(SoldierEntity.CAPTAIN, lx - 1, lz);
		walker = soldier(SoldierEntity.WALKER, lx + 1, lz + 1);
		tommo = soldier(SoldierEntity.TOMMO, lx, lz + 2);
		dana = soldier(SoldierEntity.DANA, lx - 2, lz + 2);
	}

	static void forceChunks(boolean on) {
		try {
			for (int lx = -112; lx <= 200; lx += 16)
				for (int lz = -144; lz <= 144; lz += 16)
					world.setChunkForced((ox + lx) >> 4, (oz + lz) >> 4, on);
		} catch (Exception ignored) { }
	}

	static List<Entity> allEntities() {
		List<Entity> l = new ArrayList<>();
		for (Entity e : world.iterateEntities()) l.add(e);
		return l;
	}

	private static void cleanup() {
		if (world != null) {
			for (Entity e : allEntities()) {
				if (e instanceof SoldierEntity || e instanceof Scp096Entity || e instanceof com.daver.scp.entity.HelicopterEntity
					|| e.getCommandTags().contains("scp_prop") || e.getCommandTags().contains("scp_target")) e.discard();
			}
			forceChunks(false);
		}
		restore(rangePosts); restore(props);
		Climax.clear();
		Escape.clear();
		talk = null; useTarget = null; useDone = null;
		if (player != null) slow(false);
		if (player != null && player.hasVehicle()) player.stopRiding();
		playerSeat = null;
		seats.clear(); tasks.clear(); waits.clear();
		captain = walker = tommo = dana = null; scp = null;
		pendingChoice = 0; scpGoal = null; squadFollow = false; gen++;
	}

	/** An invisible seat. A rider is drawn facing the way the seat faces, so it is turned to the seat's yaw. */
	private static ArmorStandEntity chair(double x, double y, double z, float yaw) {
		NbtCompound tag = new NbtCompound();
		tag.putBoolean("Marker", true); tag.putBoolean("Invisible", true); tag.putBoolean("NoGravity", true);
		ArmorStandEntity st = new ArmorStandEntity(world, x, y, z);
		st.readCustomDataFromNbt(tag);
		st.refreshPositionAndAngles(x, y, z, yaw, 0);
		st.setBodyYaw(yaw); st.setHeadYaw(yaw);
		st.addCommandTag("scp_prop");
		world.spawnEntity(st);
		seats.add(st);
		return st;
	}

	private static void seat(SoldierEntity s, double x, double y, double z, float yaw) {
		ArmorStandEntity st = chair(x, y, z, yaw);
		s.refreshPositionAndAngles(x, y, z, yaw, 0);
		s.startRiding(st, true);
		s.setYaw(yaw); s.setBodyYaw(yaw); s.setHeadYaw(yaw);
	}

	// ------------------------------------------------------------------ 096 and squad drivers

	private static void driveScp() {
		if (scp == null || scpGoal == null) return;
		Vec3d p = scp.getPos();
		double dx = scpGoal.x - p.x, dz = scpGoal.z - p.z, d = Math.hypot(dx, dz);
		if (d < 0.8) return;
		double step = Math.min(scpSpeed, d);
		double nx = p.x + dx / d * step, nz = p.z + dz / d * step;
		int ty = world.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, (int) Math.floor(nx), (int) Math.floor(nz));
		double ny = p.y + Math.max(-0.6, Math.min(0.6, ty - p.y));
		scp.refreshPositionAndAngles(nx, ny, nz, (float) (Math.toDegrees(Math.atan2(-dx, dz))), 0);
		scp.setHeadYaw(scp.getYaw());
		scp.setBodyYaw(scp.getYaw());
	}

	private static double pathLen(double[][] path) {
		double s = 0; for (int i = 0; i + 1 < path.length; i++) s += Math.hypot(path[i + 1][0] - path[i][0], path[i + 1][1] - path[i][1]); return s;
	}

	/** Progress along the path (blocks from the start) of the point nearest to (lx, lz). */
	private static double progress(double lx, double lz) {
		double[][] path = com.daver.scp.world.MountainHeight.PATH_GULLY; double best = 1e9, bestS = 0, acc = 0;
		for (int i = 0; i + 1 < path.length; i++) {
			double ax = path[i][0], az = path[i][1], bx = path[i + 1][0], bz = path[i + 1][1];
			double dx = bx - ax, dz = bz - az, len = Math.hypot(dx, dz);
			double t = Math.max(0, Math.min(1, ((lx - ax) * dx + (lz - az) * dz) / (len * len)));
			double d = Math.hypot(lx - (ax + t * dx), lz - (az + t * dz));
			if (d < best) { best = d; bestS = acc + t * len; }
			acc += len;
		}
		return bestS;
	}

	private static double[] pointAt(double s) {
		double[][] path = com.daver.scp.world.MountainHeight.PATH_GULLY; double acc = 0;
		for (int i = 0; i + 1 < path.length; i++) {
			double len = Math.hypot(path[i + 1][0] - path[i][0], path[i + 1][1] - path[i][1]);
			if (s <= acc + len || i + 2 == path.length) {
				double t = Math.max(0, Math.min(1, (s - acc) / len));
				return new double[] {path[i][0] + t * (path[i + 1][0] - path[i][0]), path[i][1] + t * (path[i + 1][1] - path[i][1])};
			}
			acc += len;
		}
		return path[path.length - 1];
	}

	static void goTo(SoldierEntity s, double lx, double lz, double speed) {
		if (s == null || s.isRemoved() || !s.isAlive()) return;
		Vec3d v = loc(lx, lz);
		if (s.squaredDistanceTo(v) > 40 * 40) { s.refreshPositionAndAngles(v.x, v.y, v.z, s.getYaw(), 0); return; }
		s.getNavigation().startMovingTo(v.x, v.y, v.z, speed);
	}

	private static void followSquad() {
		if (!squadFollow || now % 10 != 0) return;
		double px = player.getX() - ox, pz = player.getZ() - oz;
		double s = progress(px, pz), len = pathLen(com.daver.scp.world.MountainHeight.PATH_GULLY);
		// on the way to the camp the squad stops there: run ahead and they wait (and so does the talk)
		if (scene.equals("s3")) s = Math.min(s, campProgress());
		SoldierEntity[] all = {captain, walker, tommo, dana};
		for (int i = 0; i < 4; i++) {
			if (all[i] == null || all[i] == useTarget) continue;
			double at = Math.max(0, Math.min(len, s + OFFS[i]));
			double[] pt = pointAt(at), ahead = pointAt(Math.min(len, at + 2)), behind = pointAt(Math.max(0, at - 2));
			double dx = ahead[0] - behind[0], dz = ahead[1] - behind[1], d = Math.max(1e-6, Math.hypot(dx, dz));
			double lag = all[i].squaredDistanceTo(player);
			double tx = pt[0] - dz / d * SIDES[i], tz = pt[1] + dx / d * SIDES[i];
			if (lag > 18 * 18) { Vec3d v = loc(tx, tz); all[i].refreshPositionAndAngles(v.x, v.y, v.z, all[i].getYaw(), 0); continue; }   // left far behind: catch up
			goTo(all[i], tx, tz, lag > 36 ? 1.7 : 1.3);
		}
	}

	/** Slower walking on the hike (deep snow, full kit), so the conversations fit the route. */
	private static void slow(boolean on) {
		if (player == null) return;
		var a = player.getAttributeInstance(net.minecraft.entity.attribute.EntityAttributes.GENERIC_MOVEMENT_SPEED);
		if (a == null) return;
		a.removeModifier(SNOW_SLOW);
		if (on) a.addTemporaryModifier(new net.minecraft.entity.attribute.EntityAttributeModifier(SNOW_SLOW, "scp snow", -0.35,
			net.minecraft.entity.attribute.EntityAttributeModifier.Operation.MULTIPLY_TOTAL));
	}

	/** Puts the player and the squad on the mountain for a scene entered directly with /scp_mission scene sN. */
	private static void arrive(double x, double z) {
		forceChunks(true);
		Vec3d v = loc(x, z);
		player.teleport(world, v.x, v.y, v.z, -90f, 8f);
		spawnSquad(x + 3, z);
		ui("freeze", "", 0, 0);
	}

	/** Trees can grow on the drop zone and over the lower gully; the mission clears a landing space and a walking lane. */
	private static void clearRoute() {
		double[] dz = com.daver.scp.world.MountainHeight.DROP_ZONE;
		double len = pathLen(com.daver.scp.world.MountainHeight.PATH_GULLY);
		List<double[]> spots = new ArrayList<>();
		for (double dx = -14; dx <= 14; dx += 2) for (double dd = -14; dd <= 14; dd += 2) if (dx * dx + dd * dd <= 14 * 14) spots.add(new double[] {dz[0] + dx, dz[1] + dd});
		for (double s = 0; s <= len; s += 1.5) {
			double[] p = pointAt(s);
			if (com.daver.scp.world.MountainHeight.height(p[0], p[1]) > com.daver.scp.world.MountainGenerator.VALLEY_TOP + 20) continue;
			for (int ax = -2; ax <= 2; ax++) for (int az = -2; az <= 2; az++) spots.add(new double[] {p[0] + ax, p[1] + az});
		}
		BlockPos.Mutable pos = new BlockPos.Mutable();
		for (double[] q : spots) {
			int x = (int) Math.floor(ox + q[0]), z = (int) Math.floor(oz + q[1]);
			int base = (int) Math.floor(com.daver.scp.world.MountainHeight.height(q[0], q[1])) + 1;
			for (int y = base; y < base + 14; y++) {
				var st = world.getBlockState(pos.set(x, y, z));
				if (st.isIn(net.minecraft.registry.tag.BlockTags.LOGS) || st.isIn(net.minecraft.registry.tag.BlockTags.LEAVES))
					world.setBlockState(pos, Blocks.AIR.getDefaultState(), 2);
			}
		}
	}

	/** The hikers' abandoned camp: a torn tent, two beds as sleeping bags, a snapped tripod, a cold fire, one boot. Removed again by cleanup. */
	private static void buildCamp() {
		double[] c = com.daver.scp.world.MountainHeight.CAMP;
		var wool = Blocks.ORANGE_WOOL.getDefaultState();
		camp(c, -2, 1, 0, wool); camp(c, -1, 1, 0, wool); camp(c, 0, 1, 0, wool); camp(c, -1, 1, 1, wool);   // the collapsed tent
		camp(c, 1, 1, 0, Blocks.ORANGE_CARPET.getDefaultState()); camp(c, -2, 2, 0, Blocks.ORANGE_CARPET.getDefaultState());
		for (Object[] bed : new Object[][] {{2, -1, Blocks.RED_BED}, {2, -3, Blocks.BLUE_BED}}) {
			var base = ((net.minecraft.block.Block) bed[2]).getDefaultState().with(net.minecraft.block.HorizontalFacingBlock.FACING, net.minecraft.util.math.Direction.EAST);
			camp(c, (int) bed[0], (int) bed[1], 0, base.with(net.minecraft.block.BedBlock.PART, net.minecraft.block.enums.BedPart.FOOT));
			camp(c, (int) bed[0] + 1, (int) bed[1], 0, base.with(net.minecraft.block.BedBlock.PART, net.minecraft.block.enums.BedPart.HEAD));
		}
		camp(c, -4, -2, 0, Blocks.OAK_FENCE.getDefaultState()); camp(c, -4, -2, 1, Blocks.OAK_FENCE.getDefaultState());   // the tripod's leg
		camp(c, -5, -2, 0, Blocks.END_ROD.getDefaultState().with(net.minecraft.block.RodBlock.FACING, net.minecraft.util.math.Direction.WEST));
		camp(c, 1, 3, 0, Blocks.CAMPFIRE.getDefaultState().with(net.minecraft.block.CampfireBlock.LIT, false));
		Vec3d boot = loc(c[0] + 4, c[1] + 1);
		dropProp(Items.LEATHER_BOOTS, boot.x, boot.y, boot.z);
	}

	/** Puts back the blocks a prop list replaced (newest first) and empties the list. */
	private static void restore(List<Object[]> list) {
		if (world != null) for (int i = list.size() - 1; i >= 0; i--) world.setBlockState((BlockPos) list.get(i)[0], (net.minecraft.block.BlockState) list.get(i)[1], net.minecraft.block.Block.NOTIFY_LISTENERS | net.minecraft.block.Block.FORCE_STATE);
		list.clear();
	}

	/** Places one camp block on the snow surface (replacing the loose snow there) and remembers what was there. */
	private static void camp(double[] c, int dx, int dz, int up, net.minecraft.block.BlockState state) {
		double x = c[0] + dx, z = c[1] + dz;
		BlockPos pos = new BlockPos((int) Math.floor(ox + x), (int) Math.round(com.daver.scp.world.MountainHeight.height(Math.floor(x), Math.floor(z))) + 1 + up, (int) Math.floor(oz + z));
		props.add(new Object[] {pos, world.getBlockState(pos)});
		world.setBlockState(pos, state, net.minecraft.block.Block.NOTIFY_LISTENERS | net.minecraft.block.Block.FORCE_STATE);
	}

	static void giveRifle() {
		var rifle = new ItemStack(ModItems.RIFLE);
		rifle.getOrCreateNbt().putInt("ammo", com.daver.scp.item.RifleItem.MAG);
		player.getInventory().setStack(0, rifle);
		player.getInventory().selectedSlot = 0;
		player.networkHandler.sendPacket(new net.minecraft.network.packet.s2c.play.UpdateSelectedSlotS2CPacket(0));
		if (walker != null) walker.setPose2(0);
		ui("hud", "", 1, 0);
	}

	/** Three practice targets on wooden posts below the ridge, with any tree between them and the player cut away. */
	private static void spawnTargets() {
		BlockPos.Mutable pos = new BlockPos.Mutable();
		for (int lx = 80; lx <= 104; lx++) for (int lz = -12; lz <= 4; lz++) {
			int x = (int) Math.floor(ox + lx), z = (int) Math.floor(oz + lz);
			int base = (int) Math.floor(com.daver.scp.world.MountainHeight.height(lx, lz));
			for (int y = base; y < base + 18; y++) {
				var st = world.getBlockState(pos.set(x, y, z));
				if (st.isIn(net.minecraft.registry.tag.BlockTags.LOGS) || st.isIn(net.minecraft.registry.tag.BlockTags.LEAVES))
					world.setBlockState(pos, Blocks.AIR.getDefaultState(), 2);
			}
		}
		for (double[] t : com.daver.scp.world.MountainHeight.RANGE_TARGETS) {
			Vec3d v = loc(t[0] + 0.5, t[1] + 0.5);
			// a post left standing by a mission that was quit mid-drill would otherwise grow taller each time
			while (world.getBlockState(pos.set((int) Math.floor(v.x), (int) v.y - 1, (int) Math.floor(v.z))).isOf(Blocks.SPRUCE_FENCE)) {
				world.setBlockState(pos, Blocks.AIR.getDefaultState(), 2);
				v = v.add(0, -1, 0);
			}
			int post = (int) t[2];
			for (int i = 0; i < post; i++) {
				BlockPos p = new BlockPos((int) Math.floor(v.x), (int) v.y + i, (int) Math.floor(v.z));
				rangePosts.add(new Object[] {p, world.getBlockState(p)});
				world.setBlockState(p, Blocks.SPRUCE_FENCE.getDefaultState(), net.minecraft.block.Block.NOTIFY_LISTENERS | net.minecraft.block.Block.FORCE_STATE);
			}
			ArmorStandEntity st = new ArmorStandEntity(world, v.x, v.y + post, v.z);
			NbtCompound tag = new NbtCompound(); tag.putBoolean("NoGravity", true);
			st.readCustomDataFromNbt(tag);
			st.setYaw(180);
			st.equipStack(EquipmentSlot.HEAD, new ItemStack(Items.TARGET));
			st.addCommandTag("scp_target");
			world.spawnEntity(st);
		}
	}

	/** Turns the player's view (eased on the client) towards the middle practice target. */
	private static void faceRange() {
		double[] t = com.daver.scp.world.MountainHeight.RANGE_TARGETS[1];
		Vec3d v = loc(t[0] + 0.5, t[1] + 0.5);   // the top of its post, which is already standing
		double dx = v.x - player.getX(), dz = v.z - player.getZ(), dy = v.y + 1.4 - player.getEyeY();
		double yaw = Math.toDegrees(Math.atan2(-dx, dz)), pitch = -Math.toDegrees(Math.atan2(dy, Math.hypot(dx, dz)));
		ui("face", "", (int) Math.round(yaw * 10), (int) Math.round(pitch * 10));
	}

	/** The squad takes its places along the ridge, off to the sides so the player's view of the range stays clear. */
	private static void atRidge() {
		squadFollow = false;
		slow(false);
		goTo(captain, 102, -11, 1.0); goTo(tommo, 102, -14, 1.0); goTo(dana, 85, -10, 1.0);
		goTo(walker, player.getX() - ox + 2.0, player.getZ() - oz - 0.4, 1.0);
		ui("obj", "Take your place on the ridge.", 0, 0);
	}

	// ------------------------------------------------------------------ S0 opening cinematic

	private static void s0() {
		newScene("s0");
		forceChunks(true);
		teleportLocal(player, 0, 0);
		player.setYaw(0);
		cineDone = false;
		storm(player, 0, 0);
		at(30, () -> storm(player, 30, 30));   // the weather closing in during the flight
		ui("cine", "opening", 0, 0);
		waitFor(() -> cineDone, 120, MissionController::s1);
	}

	// ------------------------------------------------------------------ S1 cabin

	private static com.daver.scp.entity.CabinEntity cabinEntity;

	/** The helicopter interior is a custom model (CabinEntity). The player stands on an invisible floor one block below the standing height. */
	private static void buildCabin() {
		Vec3d a = loc(-30, -60);
		Vec3d ground = loc(0, 0);   // the landing clearing, never touched by the cabin
		cabin = new BlockPos((int) a.x, (int) Math.min(ground.y + 70, 300), (int) a.z);
		int cx = cabin.getX(), cy = cabin.getY(), cz = cabin.getZ();
		for (int x = -2; x <= 12; x++) for (int y = 0; y <= 6; y++) for (int z = -1; z <= 8; z++)
			world.setBlockState(new BlockPos(cx + x, cy + y, cz + z), Blocks.AIR.getDefaultState());   // clear anything left by older builds
		for (int x = 1; x <= 10; x++) for (int z = 1; z <= 6; z++) world.setBlockState(new BlockPos(cx + x, cy, cz + z), Blocks.BARRIER.getDefaultState());
		// The cabin floats in the pre-dawn sky, so only the dim sky lit it and the interior played almost black. Invisible light blocks
		// along the roof give it the dim glow of cabin lights: readable, still dark and moody.
		// (the cabin model takes its lighting from the block at its floor, so the lights sit just above the floor, not up at the roof)
		for (int x = 2; x <= 10; x += 2)
			world.setBlockState(new BlockPos(cx + x, cy + 1, cz + 3), Blocks.LIGHT.getDefaultState().with(net.minecraft.block.LightBlock.LEVEL_15, 14));
		cabinEntity =com.daver.scp.entity.ModEntities.CABIN.create(world);
		cabinEntity.refreshPositionAndAngles(cx + 5.5, cy, cz + 3.5, 180f, 0f);   // facing north = model axes line up with the world axes
		cabinEntity.setYaw(180f); cabinEntity.setBodyYaw(180f); cabinEntity.setHeadYaw(180f);
		cabinEntity.addCommandTag("scp_prop");
		world.spawnEntity(cabinEntity);
	}

	private static void openDoor() {
		if (cabinEntity != null && !cabinEntity.isRemoved()) cabinEntity.setOpen(true);
	}

	private static void s1() {
		newScene("s1");
		buildCabin();
		int cx = cabin.getX(), cy = cabin.getY(), cz = cabin.getZ();
		captain = soldierAt(0, cx + 3.5, cy + 1, cz + 3);
		walker = soldierAt(1, cx + 3.5, cy + 1, cz + 3);
		tommo = soldierAt(2, cx + 5.5, cy + 1, cz + 3);
		dana = soldierAt(3, cx + 7.5, cy + 1, cz + 3);
		// two benches facing each other across the aisle (film/CabinLayout, shared with the film camera)
		SoldierEntity[] squad = {captain, walker, tommo, dana};
		for (int i = 0; i < 4; i++) seat(squad[i], cx + CabinLayout.seatX(i), cy + CabinLayout.SEAT_Y, cz + CabinLayout.seatZ(i), CabinLayout.seatYaw(i));
		// the player sits beside the Captain, looking across the aisle at the other three
		double px = cx + CabinLayout.seatX(4), pz = cz + CabinLayout.seatZ(4);
		player.teleport(world, px, cy + 1.0, pz, 180f, 3f);
		playerSeat = chair(px, cy + CabinLayout.PLAYER_SEAT_Y, pz, 180f);
		player.startRiding(playerSeat, true);
		ui("film", cx + "," + cy + "," + cz, 0, 0);
		ui("freeze", "", 1, 0);
		ui("indoors", "", 1, 0);   // no snow falls inside the cabin
		ui("hud", "", 0, 0);
		fade(0, 1.5);
		ui("obj", "", 0, 0);
		hint("LOOK AROUND", 6);
		ui("tape", "start", 0, 0);   // the mission is played back as recovered helmet-cam footage
		snd("rotor_loop", 0.35f, 1.0f);   // low enough to hear the squad over it
		storm(player, 30, 0);
		ui("turb", "", 10, 0);
		at(60, () -> { ui("turb", "", 40, 0); storm(player, 45, 20); });
		at(115, () -> { ui("turb", "", 90, 0); storm(player, 75, 12); snd("boom", 0.5f, 0.8f); });   // the pilot: forty knots
		converse("s1", false, 3, () -> {
			// the ramp drops, daylight floods in, and the picture burns out to the white of the storm outside
			openDoor(); ui("shot", "wide2", 0, 0); ui("ramp", "", 0, 0);
			snd("boom", 0.35f, 0.6f);
			at(1.8, () -> ui("white", "", 100, 34));
			at(3.6, MissionController::s2);
		});
	}

	// ------------------------------------------------------------------ S2 the drop into the storm

	private static void s2() {
		newScene("s2");
		world.setTimeOfDay(11500);
		ui("film", "", 0, 0);
		player.stopRiding();
		playerSeat = null;
		for (var st : seats) st.discard();
		seats.clear();
		for (SoldierEntity s : new SoldierEntity[] {captain, walker, tommo, dana}) if (s != null) s.discard();
		forceChunks(true);
		clearRoute();
		double[] d = com.daver.scp.world.MountainHeight.DROP_ZONE;
		double[] first = com.daver.scp.world.MountainHeight.PATH_GULLY[1];
		Vec3d a = loc(d[0], d[1]);
		float yaw = (float) Math.toDegrees(Math.atan2(-(first[0] - d[0]), first[1] - d[1]));
		player.teleport(world, a.x, a.y, a.z, yaw, 6f);
		player.setInvulnerable(true);
		spawnSquad(d[0] - 3, d[1]);
		for (SoldierEntity s : new SoldierEntity[] {captain, walker, tommo, dana}) { s.setYaw(yaw); s.setHeadYaw(yaw); s.setBodyYaw(yaw); }
		ui("freeze", "", 0, 0);
		ui("hud", "", 0, 0);
		ui("turb", "", 0, 0);
		ui("indoors", "", 0, 0);
		storm(player, 100, 0);
		slow(true);
		ui("white", "", 0, 70);   // out of the white and into the storm
		// the helicopter leaving the drop zone
		var heli = ModEntities.HELICOPTER.create(world);
		heli.refreshPositionAndAngles(a.x + 6, a.y + 3, a.z + 2, 90, 0);
		heli.addCommandTag("scp_prop");
		world.spawnEntity(heli);
		for (int i = 1; i <= 260; i++) {
			final int k = i;
			tasks.add(new Task(now + i, gen, () -> {
				if (heli.isRemoved()) return;
				double t = k / 20.0;
				heli.refreshPositionAndAngles(a.x + 6 + t * t * 0.6, a.y + 3 + t * t * 0.9, a.z + 2 - t * t * 0.3, (float) (90 - t * 2), 0f);
				if (k == 260) heli.discard();
			}));
		}
		snd("rotor_loop", 1.0f, 1.0f);
		fade(0, 2.0);
		ui("obj", "Reach the ridge before dark.", 0, 0);
		converse("s2", false, 2, MissionController::s3);
	}

	// ------------------------------------------------------------------ S3 the valley and the gully

	private static void s3() {
		newScene("s3");
		world.setTimeOfDay(11900);
		forceChunks(true);
		clearRoute();
		buildCamp();
		slow(true);
		squadFollow = true;
		ui("freeze", "", 0, 0);
		ui("hud", "", 0, 0);
		ui("obj", "Reach the ridge before dark.", 0, 0);
		card("17:52:20", "ZULU 9-A ON FOOT", "FOUR KILOMETRES UP THE GULLY.", 5);
		hint("STAY WITH THE SQUAD", 5);
		storm(player, 65, 15);
		at(45, () -> storm(player, 40, 20));
		at(90, () -> storm(player, 20, 20));
		// the camp scene starts once the hike talk is over and the player has reached (or passed) the camp
		converse("s3", true, 3, () -> waitFor(() -> playerProgress() >= campProgress() - 8, 900, MissionController::s4));
		waitFor(() -> playerProgress() > campProgress() + 16, 900, () -> hint("STAY WITH THE SQUAD", 6));
	}

	private static double playerProgress() { return progress(player.getX() - ox, player.getZ() - oz); }
	private static double campProgress() { double[] c = com.daver.scp.world.MountainHeight.CAMP; return progress(c[0], c[1]); }

	// ------------------------------------------------------------------ S4 the hikers' camp

	private static void s4() {
		newScene("s4");
		world.setTimeOfDay(11900);
		forceChunks(true);
		if (props.isEmpty()) buildCamp();
		slow(false);
		ui("freeze", "", 0, 0);
		ui("hud", "", 0, 0);
		ui("obj", "Search the camp.", 0, 0);
		card("17:56:40", "THE HIKERS' CAMP", "NOBODY HOME.", 5);
		storm(player, 10, 10);
		double[] c = com.daver.scp.world.MountainHeight.CAMP;
		goTo(captain, c[0] + 6, c[1] - 3, 1.0); goTo(walker, c[0] + 2, c[1] + 2, 1.0); goTo(tommo, c[0] - 3, c[1] + 3, 1.0); goTo(dana, c[0] - 2, c[1] - 3, 1.0);
		converse("s4", true, 2, MissionController::s5);
	}

	// ------------------------------------------------------------------ S5 the climb, the ridge, the rifle

	private static void s5() {
		newScene("s5");
		world.setTimeOfDay(12300);
		forceChunks(true);
		slow(true);
		squadFollow = true;
		ui("freeze", "", 0, 0);
		ui("hud", "", 0, 0);
		ui("obj", "Find the camera. Reach the ridge.", 0, 0);
		storm(player, 0, 40);
		converse("s5", true, 3, Climax::s6);
	}

	// ------------------------------------------------------------------ the climax (S6 overwatch, S7 the turn, S8 the incident) is in Climax

	static void dropProp(net.minecraft.item.Item item, double x, double y, double z) {
		var e = new net.minecraft.entity.ItemEntity(world, x, y + 0.05, z, new ItemStack(item));
		e.setNoGravity(true); e.setPickupDelay(32767); e.setVelocity(Vec3d.ZERO); e.setCovetedItem();
		e.addCommandTag("scp_prop");
		world.spawnEntity(e);
	}

	// ------------------------------------------------------------------ the end of the recording so far: interrupted, title, flowchart

	/** After the return (S10), until the endings exist (Phase 6): recording interrupted, the title, then the flowchart. */
	static void ending() {
		newScene("end");
		Climax.clear();
		Escape.endScene();
		fade(100, 0);
		ui("cine", "interrupted", 0, 0);
		ui("cine", "title", 0, 0);
		at(33, MissionController::flowScene);   // both cutscenes (6 s and 26 s); a player cannot skip them
	}

	private static void titleScene() {
		newScene("title");
		cineDone = false;
		ui("cine", "title", 0, 0);
		waitFor(() -> cineDone, 60, MissionController::flowScene);
	}

	private static void flowScene() {
		newScene("flow");
		Climax.clear();
		for (Entity e : allEntities()) if (e instanceof Scp096Entity || e instanceof SoldierEntity || e.getCommandTags().contains("scp_prop")) e.discard();
		fade(0, 0);
		ui("flow", "bet=" + (bet != 2 ? 1 : 0), 0, 0);
		active = false;
		forceChunks(false);
	}
}
