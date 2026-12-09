package com.daver.scp.client.test;

import com.daver.scp.ScpMod;
import com.daver.scp.client.MissionClient;
import com.daver.scp.client.menu.SiteMenuScreen;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.GameMenuScreen;
import net.minecraft.client.gui.screen.option.OptionsScreen;
import net.minecraft.client.gui.screen.option.VideoOptionsScreen;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.util.ScreenshotRecorder;
import org.lwjgl.glfw.GLFW;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;

/**
 * Developer test: a hands-off tour of the whole game, for reviewing how it looks. Starts only when "scp_full_test.txt" exists in
 * the game folder (its first line is the world to load; the file is deleted when the tour starts). It needs no keyboard or mouse:
 * the window is maximised, the menu demo plays, then the tour opens the screens a player would see (world list, settings, video
 * settings), loads the world, opens the pause menu, plays Mission 1 scene by scene (walking forward and holding the look-down key
 * where the scenes need it), and closes the game. Every frame of it is saved small for a video, and full-size stills are saved
 * every few seconds and at each moment worth judging, with the frame rate written to the log.
 */
public final class TestTour {
	private TestTour() {}

	public static boolean active = false;
	private static String worldName = "New World (3)";
	private static Path frames, stills;
	private static long start = -1, lastFrame = 0, lastPeriodic = 0;
	private static String pendingStill = null, label = "boot";
	private static int stillNo = 0;
	private static final ExecutorService WRITER = Executors.newFixedThreadPool(6, r -> { Thread t = new Thread(r, "scp-tour-writer"); t.setDaemon(true); return t; });
	private static final AtomicInteger pending = new AtomicInteger();

	private record Step(double delay, BooleanSupplier waitFor, double timeout, Runnable run) {}
	private static final List<Step> steps = new ArrayList<>();
	private static int stepIdx = -1;
	private static long stepStart = 0;
	private static boolean mapMode = false, stepMode = false, calmMode = false, cineMode = false, recording = false, walkMode = false, storyMode = false, heightMode = false;
	private static String walkScene = "s3", storyFrom = "s0", storyUntil = "s6";
	private static double storySecs = 1500;   // the longest a recording may run
	private static int steerTo = -1;
	/** The points the walking player steers along; null = PATH_GULLY (uphill). */
	private static double[][] steerPath = null;
	private static boolean escapeMode = false, modelsMode = false;   // index of the PATH_GULLY point the walking player steers towards (-1 = off)
	static boolean walking = false;
	private static boolean menuDone = false, looking = false, periodic = false, gunMode = false, sprinting = false;
	private static float turnPerTick = 0;

	public static void register() {
		MinecraftClient mc = MinecraftClient.getInstance();
		File flag = new File(mc.runDirectory, "scp_full_test.txt");
		if (!flag.exists()) return;
		try {
			String w = Files.readString(flag.toPath()).trim();
			if (w.startsWith("gun|")) { gunMode = true; w = w.substring(4); }   // short test of the first-person rifle only
			if (w.startsWith("map|")) { mapMode = true; w = w.substring(4); }   // Mission 1 v2 map and storm stills
			if (w.startsWith("step|")) { stepMode = true; w = w.substring(5); }   // walk up the gully without jumping
			if (w.startsWith("calm|")) { calmMode = true; w = w.substring(5); }   // the new calm half, S1 to S5
			if (w.startsWith("cine|")) { cineMode = true; w = w.substring(5); }   // record the cutscenes at 30 frames a second
			if (w.startsWith("walk|")) { walkMode = true; w = w.substring(5); }   // walk the whole gully, logging where the player gets stuck
			if (w.startsWith("walk5|")) { walkMode = true; walkScene = "s5"; w = w.substring(6); }   // the same from the camp climb
			if (w.startsWith("story|")) { storyMode = true; w = w.substring(6); }   // record the new mission in one take, flyover to ridge
			if (w.startsWith("story1|")) { storyMode = true; storyFrom = "s1"; storyUntil = "s2"; storySecs = 420; w = w.substring(7); }   // the whole cabin scene
			if (w.startsWith("story6|")) { storyMode = true; storyFrom = "s6"; storyUntil = "flow"; storySecs = 300; w = w.substring(7); }   // the climax: overwatch, the turn, the incident, the end
			if (w.startsWith("story2|")) { storyMode = true; storyFrom = "s2"; storyUntil = "s3"; w = w.substring(7); }   // re-take the storm drop only
			if (w.startsWith("height|")) { heightMode = true; w = w.substring(7); }
			if (w.startsWith("models|")) { modelsMode = true; w = w.substring(7); }   // the quality review: the main menu, then every model in daylight from each side
			if (w.startsWith("escape|")) { escapeMode = true; w = w.substring(7); }   // play the escape like a player: run, hide, eyes down, destroy the camera, S10   // the player beside the squad, in third person
			if (!w.isEmpty()) worldName = w;
		} catch (Exception ignored) {}
		flag.delete();
		active = true;
		Path root = mc.runDirectory.toPath().resolve("scp_tour");
		frames = root.resolve("frames"); stills = root.resolve("stills");
		try { Files.createDirectories(frames); Files.createDirectories(stills); } catch (Exception e) { ScpMod.LOGGER.error("tour dirs", e); }
		ClientLifecycleEvents.CLIENT_STARTED.register(c -> GLFW.glfwMaximizeWindow(c.getWindow().getHandle()));   // the size a player sees
		ClientTickEvents.END_CLIENT_TICK.register(TestTour::tick);
		if (gunMode) buildGunScript(); else if (mapMode) buildMapScript(); else if (stepMode) buildStepScript(); else if (calmMode) buildCalmScript(); else if (cineMode) buildCineScript(); else if (walkMode) buildWalkScript(); else if (storyMode) buildStoryScript(); else if (heightMode) buildHeightScript(); else if (escapeMode) buildEscapeScript(); else if (modelsMode) buildModelsScript(); else buildScript();
		log("tour armed, world = " + worldName);
	}

	/** Called by the menu demo when it has finished clicking through the menu (it ends on the world list). */
	public static void menuDone() { menuDone = true; }

	public static void still(String name) { pendingStill = name; }

	private static void log(String s) { ScpMod.LOGGER.info("[tour] {}", s); }

	// ------------------------------------------------------------------ the script after the menu demo
	private static void buildScript() {
		MinecraftClient mc = MinecraftClient.getInstance();
		at(1.0, () -> { label = "world_list"; still("world_list"); });
		at(1.5, () -> { label = "settings"; mc.setScreen(new OptionsScreen(mc.currentScreen, mc.options)); });
		at(1.2, () -> still("settings"));
		at(1.0, () -> { label = "video_settings"; mc.setScreen(new VideoOptionsScreen(mc.currentScreen, mc.options)); });
		at(1.2, () -> still("video_settings"));
		at(1.0, () -> { label = "loading_world"; periodic = true; log("loading " + worldName); mc.createIntegratedServerLoader().start(new SiteMenuScreen(), worldName); });
		waitFor(() -> mc.world != null && mc.player != null && mc.currentScreen == null, 120, () -> { label = "in_world"; log("in world"); });
		at(4.0, () -> still("in_world_hud"));
		at(1.0, () -> { label = "pause_menu"; mc.setScreen(new GameMenuScreen(true)); });
		at(1.5, () -> still("pause_menu"));
		at(0.5, () -> mc.setScreen(null));
		scene(1.0, "s0", 82);   // the whole opening, so the helicopter flight can be reviewed
		scene(0, "s1", 24);
		scene(0, "s3", 6);
		at(0, () -> { walking = true; log("walking forward"); });
		at(34, () -> { walking = false; });
		scene(0, "s4", 30);
		scene(0, "s5", 8);
		at(0, () -> looking = true);
		at(6, () -> looking = false);
		at(12, () -> { });
		scene(0, "s6", 170);   // overwatch, the turn, the incident and the tape cutting out, all on their own
		at(0, () -> { label = "after_incident"; still("after_incident"); });
		at(3, () -> { periodic = false; log("tour finished"); WRITER.shutdown(); });
		at(4, () -> { try { WRITER.awaitTermination(60, TimeUnit.SECONDS); } catch (InterruptedException ignored) {} mc.scheduleStop(); });
	}

	/** The rifle test: Walker hands over the rifle in scene 4, then it is held still, turned, walked, sprinted, aimed, fired and reloaded. */
	private static void buildGunScript() {
		MinecraftClient mc = MinecraftClient.getInstance();
		net.minecraft.client.util.InputUtil.Key lmb = net.minecraft.client.util.InputUtil.Type.MOUSE.createFromCode(GLFW.GLFW_MOUSE_BUTTON_LEFT);
		Runnable shoot = () -> net.minecraft.client.option.KeyBinding.onKeyPressed(lmb);
		at(2.0, () -> { label = "loading_world"; log("loading " + worldName); mc.createIntegratedServerLoader().start(new SiteMenuScreen(), worldName); });
		waitFor(() -> mc.world != null && mc.player != null && mc.currentScreen == null, 120, () -> { label = "in_world"; });
		at(3.0, () -> { label = "s4"; mc.player.networkHandler.sendChatCommand("scp_mission scene s4"); log("scene s4"); });
		waitFor(() -> com.daver.scp.client.gun.GunClient.holding(), 60, () -> { label = "draw"; log("rifle in hand"); });
		at(0.15, () -> still("draw_mid"));
		at(1.2, () -> still("hip_idle"));
		at(1.0, () -> { turnPerTick = 7f; label = "turn_right"; });
		at(0.25, () -> still("turn_right_sway"));
		at(0.35, () -> turnPerTick = 0);
		at(0.3, () -> still("turn_settle"));
		at(1.0, () -> { walking = true; label = "walk"; });
		at(1.0, () -> still("walk_a"));
		at(0.3, () -> still("walk_b"));
		at(0.3, () -> still("walk_c"));
		at(0.5, () -> { sprinting = true; label = "sprint"; });
		at(1.2, () -> still("sprint"));
		at(0.5, () -> { sprinting = false; walking = false; });
		at(1.2, () -> { mc.options.useKey.setPressed(true); label = "aim"; });
		at(0.12, () -> still("aim_in"));
		at(0.6, () -> still("ads"));
		for (int i = 0; i < 3; i++) { at(0.5, shoot); at(0.02, () -> still("ads_fire")); at(0.12, () -> still("ads_after_fire")); }
		at(0.6, () -> { mc.options.useKey.setPressed(false); label = "hip_fire"; });
		at(0.8, shoot); at(0.02, () -> still("hip_fire"));
		at(0.4, shoot); at(0.06, () -> still("hip_fire_kick"));
		at(0.8, () -> { label = "reload"; com.daver.scp.client.gun.GunClient.requestReload(); log("reload"); });
		for (double s : new double[] {0.3, 0.3, 0.3, 0.3, 0.25, 0.25, 0.3, 0.35, 0.4}) at(s, () -> still("reload"));
		at(1.0, () -> still("after_reload"));
		at(1.0, () -> { periodic = false; log("gun test finished"); WRITER.shutdown(); });
		at(3, () -> { try { WRITER.awaitTermination(60, TimeUnit.SECONDS); } catch (InterruptedException ignored) {} mc.scheduleStop(); });
	}

	/** Moves the player on the integrated server (no command permission needed), standing on the ground 2 blocks up. */
	private static void place(double x, double z, float yaw, float pitch) {
		MinecraftClient mc = MinecraftClient.getInstance();
		var server = mc.getServer();
		if (server == null || mc.player == null) return;
		java.util.UUID id = mc.player.getUuid();
		double y = com.daver.scp.world.MountainHeight.height(x, z) + 2;
		server.execute(() -> { var sp = server.getPlayerManager().getPlayer(id); if (sp != null) { sp.changeGameMode(net.minecraft.world.GameMode.SPECTATOR); sp.teleport(sp.getServerWorld(), x, y, z, yaw, pitch); } });
	}

	/** Mission 1 v2 map check in the real game: the drop zone clear and in a storm, the camp, the ledge, the hiding rocks, the view down from the ridge. */
	private static void buildMapScript() {
		MinecraftClient mc = MinecraftClient.getInstance();
		double[] dz = com.daver.scp.world.MountainHeight.DROP_ZONE, camp = com.daver.scp.world.MountainHeight.CAMP;
		double[] rock = com.daver.scp.world.MountainHeight.HIDE_ROCKS[0];
		at(2.0, () -> { label = "loading_world"; log("loading " + worldName); mc.createIntegratedServerLoader().start(new SiteMenuScreen(), worldName); });
		waitFor(() -> mc.world != null && mc.player != null && mc.currentScreen == null, 120, () -> { label = "in_world"; log("in world"); });
		at(3.0, () -> { mc.options.hudHidden = true; var sv = mc.getServer(); if (sv != null) sv.execute(() -> { sv.getOverworld().setTimeOfDay(11900); sv.getGameRules().get(net.minecraft.world.GameRules.DO_DAYLIGHT_CYCLE).set(false, sv); }); place(dz[0] + 6, dz[1] + 4, 100f, -8f); label = "drop_zone"; });
		at(8.0, () -> still("drop_zone_clear"));
		at(0.5, () -> { com.daver.scp.client.Atmosphere.setStorm(1f, 40); log("storm 100"); });
		at(6.0, () -> still("drop_zone_storm"));
		at(0.5, () -> { com.daver.scp.client.Atmosphere.setStorm(0f, 0); place(camp[0] - 14, camp[1] - 3, -80f, 0f); label = "camp"; });
		at(7.0, () -> still("camp"));
		at(0.5, () -> { place(105, -45.5, 90f, 6f); label = "ledge"; });
		at(7.0, () -> still("ledge_west"));
		at(0.5, () -> { place(rock[0] + 7, rock[1] + 3, 120f, 8f); label = "hide_rocks"; });
		at(7.0, () -> still("hide_rocks"));
		at(0.5, () -> { place(93, -14, 180f, 38f); label = "overwatch_down"; });
		at(7.0, () -> still("overwatch_down"));
		at(1.0, () -> { periodic = false; log("map tour finished"); WRITER.shutdown(); });
		at(3, () -> { try { WRITER.awaitTermination(60, TimeUnit.SECONDS); } catch (InterruptedException ignored) {} mc.scheduleStop(); });
	}

	/**
	 * Walk test: stand on the climbing part of the gully after the camp, in mission mode, walk along the path for 8 seconds without
	 * jumping, then log how far it got and how high it climbed. With the normal 0.6-block step every whole-block rise stops you.
	 */
	private static void buildStepScript() {
		MinecraftClient mc = MinecraftClient.getInstance();
		double[][] g = com.daver.scp.world.MountainHeight.PATH_GULLY;
		double[] gy = com.daver.scp.world.MountainHeight.PATH_GULLY_Y;
		int start = 0;
		for (int i = 0; i + 1 < g.length; i++) if (gy[i] > 70 && gy[i + 1] > gy[i] + 2) { start = i; break; }
		final int s0 = start;
		final double[] from = new double[3];
		at(2.0, () -> { label = "loading_world"; log("loading " + worldName); mc.createIntegratedServerLoader().start(new SiteMenuScreen(), worldName); });
		waitFor(() -> mc.world != null && mc.player != null && mc.currentScreen == null, 120, () -> { label = "in_world"; log("in world"); });
		at(3.0, () -> {
			MissionClient.skinOverride = true;   // mission mode, as during the hike
			var server = mc.getServer(); java.util.UUID id = mc.player.getUuid();
			double x = g[s0][0], z = g[s0][1], y = com.daver.scp.world.MountainHeight.height(x, z) + 1.5;
			server.execute(() -> { var sp = server.getPlayerManager().getPlayer(id); if (sp != null) { sp.changeGameMode(net.minecraft.world.GameMode.ADVENTURE); sp.teleport(sp.getServerWorld(), x, y, z, 0f, 10f); } });
			log("step test from gully point " + s0);
		});
		at(4.0, () -> { from[0] = mc.player.getX(); from[1] = mc.player.getY(); from[2] = mc.player.getZ(); steerTo = s0 + 1; walking = true; label = "step_walk"; });
		at(8.0, () -> {
			walking = false; steerTo = -1;
			double moved = Math.hypot(mc.player.getX() - from[0], mc.player.getZ() - from[2]), climbed = mc.player.getY() - from[1];
			log(String.format("step test: moved %.1f blocks along the path, climbed %.1f blocks, step height %.1f", moved, climbed, mc.player.getStepHeight()));
			still("step_end");
		});
		at(2.0, () -> { periodic = false; log("step test finished"); WRITER.shutdown(); });
		at(3, () -> { try { WRITER.awaitTermination(60, TimeUnit.SECONDS); } catch (InterruptedException ignored) {} mc.scheduleStop(); });
	}

	/** Starts a mission scene on the integrated server (needs no command permission). */
	private static void mission(String name) {
		MinecraftClient mc = MinecraftClient.getInstance();
		var server = mc.getServer(); java.util.UUID id = mc.player.getUuid();
		server.execute(() -> { var sp = server.getPlayerManager().getPlayer(id); if (sp != null) com.daver.scp.mission.MissionController.start(sp, name); });
		label = name; log("scene " + name);
	}

	/** Walk the gully from the point nearest the player. */
	private static void followGully() {
		MinecraftClient mc = MinecraftClient.getInstance();
		double[][] g = com.daver.scp.world.MountainHeight.PATH_GULLY;
		int best = 0; double bd = 1e9;
		for (int i = 0; i < g.length; i++) { double d = Math.hypot(g[i][0] - mc.player.getX(), g[i][1] - mc.player.getZ()); if (d < bd) { bd = d; best = i; } }
		if (best + 1 < g.length && Math.hypot(g[best + 1][0] - mc.player.getX(), g[best + 1][1] - mc.player.getZ()) < Math.hypot(g[best + 1][0] - g[best][0], g[best + 1][1] - g[best][1]) + 1) best++;
		steerTo = best; walking = true;
	}

	/** The new calm half: cabin, storm drop, hike, camp, climb and rifle, with stills along the way. */
	private static void buildCalmScript() {
		MinecraftClient mc = MinecraftClient.getInstance();
		at(2.0, () -> { label = "loading_world"; log("loading " + worldName); mc.createIntegratedServerLoader().start(new SiteMenuScreen(), worldName); });
		waitFor(() -> mc.world != null && mc.player != null && mc.currentScreen == null, 120, () -> { label = "in_world"; });
		at(3.0, () -> mission("s1"));
		at(9.0, () -> still("cabin"));
		at(42.0, () -> still("cabin_choice"));
		at(5.0, () -> still("cabin_answer"));
		at(1.0, () -> mission("s2"));
		at(5.0, () -> still("drop"));
		at(10.0, () -> still("drop_count"));
		at(1.0, () -> mission("s3"));
		at(5.0, () -> { followGully(); });
		at(14.0, () -> still("hike_a"));
		at(26.0, () -> still("hike_errand"));
		at(25.0, () -> still("hike_b"));
		at(1.0, () -> { walking = false; steerTo = -1; mission("s4"); });
		at(8.0, () -> still("camp_a"));
		at(14.0, () -> still("camp_b"));
		at(1.0, () -> mission("s5"));
		at(4.0, () -> followGully());
		at(16.0, () -> still("climb"));
		at(60.0, () -> still("ridge_arrive"));
		at(18.0, () -> still("rifle"));
		at(20.0, () -> still("targets"));
		at(1.0, () -> { walking = false; periodic = false; log("calm tour finished"); WRITER.shutdown(); });
		at(3, () -> { try { WRITER.awaitTermination(60, TimeUnit.SECONDS); } catch (InterruptedException ignored) {} mc.scheduleStop(); });
	}

	/** Walks the whole gully from the drop zone to the ridge (mission mode, hiking speed) and logs every spot where progress stops. */
	private static void buildWalkScript() {
		MinecraftClient mc = MinecraftClient.getInstance();
		at(2.0, () -> { label = "loading_world"; log("loading " + worldName); mc.createIntegratedServerLoader().start(new SiteMenuScreen(), worldName); });
		waitFor(() -> mc.world != null && mc.player != null && mc.currentScreen == null, 120, () -> { label = "in_world"; });
		at(3.0, () -> mission(walkScene));
		at(4.0, () -> { followGully(); log(String.format("walk start pos(%.1f, %.1f, %.1f) next point %d", mc.player.getX(), mc.player.getY(), mc.player.getZ(), steerTo)); });
		double[] last = new double[2];
		for (int i = 0; i < (walkScene.equals("s5") ? 40 : 100); i++) {
			final int k = i;
			at(3.0, () -> {
				if (mc.player == null) return;
				double x = mc.player.getX(), y = mc.player.getY(), z = mc.player.getZ();
				double moved = Math.hypot(x - last[0], z - last[1]);
				boolean stuck = walking && moved < 0.6 && k > 0;
				log(String.format("walk %3d s  pos(%.0f, %.1f, %.0f)  moved %.1f  next point %d%s", k * 3, x, y, z, moved, steerTo, stuck ? "  STUCK" : ""));
				if (stuck) still("stuck");
				if (k % 8 == 0) still("walk");
				last[0] = x; last[1] = z;
			});
		}
		at(1.0, () -> { walking = false; periodic = false; log("walk tour finished"); WRITER.shutdown(); });
		at(3, () -> { try { WRITER.awaitTermination(60, TimeUnit.SECONDS); } catch (InterruptedException ignored) {} mc.scheduleStop(); });
	}

	/** Records the cutscenes only: the opening, then the incident, the tape cutting out and the title. */
	private static void buildCineScript() {
		MinecraftClient mc = MinecraftClient.getInstance();
		at(2.0, () -> { label = "loading_world"; log("loading " + worldName); mc.createIntegratedServerLoader().start(new SiteMenuScreen(), worldName); });
		waitFor(() -> mc.world != null && mc.player != null && mc.currentScreen == null, 120, () -> { label = "in_world"; });
		at(3.0, () -> mission("s0"));
		waitFor(() -> mc.currentScreen instanceof com.daver.scp.client.cinematic.CinematicScreen, 20, () -> { recording = true; log("recording the opening"); });
		waitFor(() -> !(mc.currentScreen instanceof com.daver.scp.client.cinematic.CinematicScreen), 110, () -> { recording = false; log("opening recorded"); });
		at(2.0, () -> mission("s8"));
		waitFor(() -> mc.currentScreen instanceof com.daver.scp.client.cinematic.CinematicScreen, 20, () -> { recording = true; log("recording the incident to the title"); });
		waitFor(() -> "flow".equals(com.daver.scp.mission.MissionController.scene()), 150, () -> { });
		at(3.0, () -> { recording = false; log("cutscene recording finished"); WRITER.shutdown(); });
		at(3, () -> { try { WRITER.awaitTermination(120, TimeUnit.SECONDS); } catch (InterruptedException ignored) {} mc.scheduleStop(); });
	}

	/** The new mission from the flyover to the ridge in one take, recorded with its sound log (see StoryRecorder). */
	private static void buildStoryScript() {
		MinecraftClient mc = MinecraftClient.getInstance();
		at(2.0, () -> { label = "loading_world"; log("loading " + worldName); mc.createIntegratedServerLoader().start(new SiteMenuScreen(), worldName); });
		waitFor(() -> mc.world != null && mc.player != null && mc.currentScreen == null, 120, () -> { label = "in_world"; });
		at(3.0, () -> { StoryRecorder.begin(); mission(storyFrom); });
		waitFor(() -> !storyFrom.equals("s0") || mc.currentScreen instanceof com.daver.scp.client.cinematic.CinematicScreen, 20, () -> { recording = true; log("recording"); });
		waitFor(() -> storyUntil.equals(com.daver.scp.mission.MissionController.scene()), storySecs, () -> log("stopping: " + com.daver.scp.mission.MissionController.scene()));
		at(storyUntil.equals("s6") ? 8.0 : storyUntil.equals("flow") ? 4.0 : 1.5, () -> { recording = false; StoryRecorder.end(frames.getParent()); walking = false; log("story recording finished"); WRITER.shutdown(); });
		at(3, () -> { try { WRITER.awaitTermination(180, TimeUnit.SECONDS); } catch (InterruptedException ignored) {} mc.scheduleStop(); });
	}

	/** Third person on flat ground: the player in mission gear with a soldier either side, then the seated squad in the cabin. */
	private static void buildHeightScript() {
		MinecraftClient mc = MinecraftClient.getInstance();
		at(2.0, () -> { label = "loading_world"; log("loading " + worldName); mc.createIntegratedServerLoader().start(new SiteMenuScreen(), worldName); });
		waitFor(() -> mc.world != null && mc.player != null && mc.currentScreen == null, 120, () -> { label = "in_world"; });
		at(2.0, () -> mission("s2"));   // the flat drop zone, mission gear on
		at(3.0, () -> {
			var server = mc.getServer(); java.util.UUID id = mc.player.getUuid();
			server.execute(() -> {
				var sp = server.getPlayerManager().getPlayer(id);
				com.daver.scp.mission.MissionController.reset(sp);
				sp.changeGameMode(net.minecraft.world.GameMode.ADVENTURE);
				sp.teleport(sp.getServerWorld(), sp.getX(), sp.getY(), sp.getZ(), 0f, 0f);
				com.daver.scp.mission.MissionNet.ui(sp, "skin", "", 1, 0);
				for (int side = -1; side <= 1; side += 2) {
					var s = com.daver.scp.entity.ModEntities.SOLDIER.create(sp.getServerWorld());
					s.refreshPositionAndAngles(sp.getX() + side * 1.3, sp.getY(), sp.getZ(), 0f, 0f);
					s.setVariant(side < 0 ? 1 : 2); s.setHeadYaw(0f); s.setBodyYaw(0f);   // gravity settles them as it does the player
					s.addCommandTag("scp_prop");
					sp.getServerWorld().spawnEntity(s);
				}
			});
		});
		at(3.0, () -> { mc.options.setPerspective(net.minecraft.client.option.Perspective.THIRD_PERSON_FRONT); mc.player.setPitch(0f); mc.player.setYaw(0f); });
		var parts = java.util.EnumSet.noneOf(net.minecraft.client.render.entity.PlayerModelPart.class);
		at(2.0, () -> {   // square-on and bare skin: no outer layer, body facing the same way as the squad
			for (var part : net.minecraft.client.render.entity.PlayerModelPart.values()) if (mc.options.isPlayerModelPartEnabled(part)) { parts.add(part); mc.options.togglePlayerModelPart(part, false); }
			mc.player.setYaw(0f); mc.player.setPitch(0f); mc.player.headYaw = mc.player.prevHeadYaw = 0f; mc.player.bodyYaw = mc.player.prevBodyYaw = 0f;
		});
		at(1.0, () -> {
			still("height_front");
			for (var e : mc.world.getEntities()) if (e == mc.player || e instanceof com.daver.scp.entity.SoldierEntity) log(String.format("height: %s stands at y %.3f", e == mc.player ? "player" : "soldier", e.getY()));
		});
		at(1.0, () -> { for (var part : parts) mc.options.togglePlayerModelPart(part, true); mc.options.setPerspective(net.minecraft.client.option.Perspective.FIRST_PERSON); mission("s1"); });
		at(12.0, () -> still("height_cabin"));
		at(1.0, () -> { log("height tour finished"); WRITER.shutdown(); });
		at(3, () -> { try { WRITER.awaitTermination(60, TimeUnit.SECONDS); } catch (InterruptedException ignored) {} mc.scheduleStop(); });
	}

	/** The escape (S9, S10) played like a player would: sprint down the gully, hide at the first rocks with eyes down while it passes,
	 *  walk to the camera and right-click it, then keep eyes down through the return. Stills every 3 s, and at the moments that matter. */
	private static void buildEscapeScript() {
		MinecraftClient mc = MinecraftClient.getInstance();
		double[][] g = com.daver.scp.world.MountainHeight.PATH_GULLY;
		double[][] down = new double[g.length - 2][];
		for (int i = 0; i < g.length - 3; i++) down[i] = g[g.length - 2 - i];   // from below the ridge down to the bend at the bottom (-75, -128)
		double[] rock = com.daver.scp.world.MountainHeight.HIDE_ROCKS[2];
		down[g.length - 3] = new double[] {rock[0], rock[1] + 3.3};   // the path side of the first hiding rock
		at(1.0, () -> { label = "loading_world"; log("loading " + worldName); mc.createIntegratedServerLoader().start(new SiteMenuScreen(), worldName); });
		waitFor(() -> mc.world != null && mc.player != null && mc.currentScreen == null, 120, () -> { label = "in_world"; log("in world"); });
		at(3.0, () -> { periodic = true; label = "s9"; mission("s9"); });
		at(2.5, () -> still("s9_start"));
		at(1.0, () -> { steerPath = down; steerTo = 0; walking = true; sprinting = true; label = "s9_run"; log("running down the gully"); });
		waitFor(() -> !walking, 240, () -> { sprinting = false; label = "s9_rocks"; log("at the rocks: " + com.daver.scp.mission.MissionController.scene()); });
		waitFor(() -> com.daver.scp.client.MissionClient.freeze == 3, 60, () -> { looking = true; label = "s9_hiding"; still("s9_hiding"); log("hiding, eyes down"); });
		waitFor(() -> mc.world != null && camera(mc) != null, 200, () -> { looking = false; label = "s9_camera"; still("s9_camera_seen"); });
		at(0.5, () -> { var c = camera(mc); if (c != null) { steerPath = new double[][] {{c.getX(), c.getZ()}}; steerTo = 0; walking = true; } log("walking to the camera"); });
		waitFor(() -> !walking, 30, () -> {
			var c = camera(mc);
			if (c != null && mc.interactionManager != null) {
				mc.player.setPitch(60f);
				mc.interactionManager.interactEntity(mc.player, c, net.minecraft.util.Hand.MAIN_HAND);
				log("right-clicked the camera at " + String.format("%.1f", mc.player.distanceTo(c)) + " blocks");
			}
		});
		at(1.5, () -> still("s9_camera_cracked"));
		waitFor(() -> com.daver.scp.mission.MissionController.scene().equals("s10"), 60, () -> { looking = true; label = "s10"; log("S10, eyes down"); });
		at(20, () -> still("s10_beside"));
		at(6, () -> still("s10_lift"));
		waitFor(() -> com.daver.scp.mission.MissionController.scene().equals("end"), 90, () -> { label = "end"; log("S10 result: " + com.daver.scp.mission.Escape.result()); still("end"); });
		at(8, () -> { periodic = false; log("escape tour finished"); WRITER.shutdown(); });
		at(4, () -> { try { WRITER.awaitTermination(60, TimeUnit.SECONDS); } catch (InterruptedException ignored) {} mc.scheduleStop(); });
	}

	/** The quality review: stills of the main menu and its credits, then every model set out in daylight (ModelShow), then the rifle in hand. */
	private static void buildModelsScript() {
		MinecraftClient mc = MinecraftClient.getInstance();
		at(4.0, () -> still("menu_a"));
		at(5.0, () -> still("menu_b"));
		at(5.0, () -> still("menu_c"));
		at(0.5, () -> mc.setScreen(new com.daver.scp.client.menu.MenuCreditsScreen(mc.currentScreen)));
		at(2.5, () -> still("menu_credits"));
		at(0.5, () -> mc.setScreen(new SiteMenuScreen()));
		at(1.0, () -> { label = "loading_world"; log("loading " + worldName); mc.createIntegratedServerLoader().start(new SiteMenuScreen(), worldName); });
		waitFor(() -> mc.world != null && mc.player != null && mc.currentScreen == null, 120, () -> { label = "in_world"; log("in world"); });
		at(3.0, () -> { mc.options.hudHidden = true; var sp = mc.getServer().getPlayerManager().getPlayer(mc.player.getUuid()); mc.getServer().execute(() -> com.daver.scp.mission.ModelShow.begin(sp)); });
		at(4.0, () -> log("views: " + com.daver.scp.mission.ModelShow.views().size()));
		for (int i = 0; i < 24; i++) {
			final int k = i;
			at(0.2, () -> { if (k < com.daver.scp.mission.ModelShow.views().size()) mc.getServer().execute(() -> com.daver.scp.mission.ModelShow.view(k)); });
			at(k == 0 ? 6.0 : 2.2, () -> { if (k < com.daver.scp.mission.ModelShow.views().size()) still("model_" + com.daver.scp.mission.ModelShow.views().get(k).name()); });
		}
		at(0.5, () -> { mc.getServer().execute(com.daver.scp.mission.ModelShow::end); mc.options.hudHidden = false; });
		at(1.0, () -> { periodic = false; log("models tour finished"); WRITER.shutdown(); });
		at(4, () -> { try { WRITER.awaitTermination(60, TimeUnit.SECONDS); } catch (InterruptedException ignored) {} mc.scheduleStop(); });
	}

	private static net.minecraft.entity.decoration.InteractionEntity camera(MinecraftClient mc) {
		if (mc.world == null || mc.player == null) return null;
		for (var e : mc.world.getEntities()) if (e instanceof net.minecraft.entity.decoration.InteractionEntity ie && ie.squaredDistanceTo(mc.player) < 40 * 40) return ie;
		return null;
	}

	private static void at(double delay, Runnable r) { steps.add(new Step(delay, null, 0, r)); }
	private static void waitFor(BooleanSupplier c, double timeout, Runnable r) { steps.add(new Step(0, c, timeout, r)); }
	private static void scene(double delay, String name, double hold) {
		MinecraftClient mc = MinecraftClient.getInstance();
		at(delay, () -> {
			label = "scene_" + name;
			if (mc.currentScreen != null) mc.setScreen(null);
			if (mc.player != null) mc.player.networkHandler.sendChatCommand(name.equals("s0") ? "scp_mission start" : "scp_mission scene " + name);
			log("scene " + name);
		});
		at(hold, () -> { });
	}

	// ------------------------------------------------------------------ running it
	private static void tick(MinecraftClient mc) {
		if (!active) return;
		if (start < 0) start = System.currentTimeMillis();
		if (storyMode) StoryRecorder.tick(mc);
		// inputs the scenes need, set directly on the game's key bindings (nothing is sent to the operating system)
		mc.options.forwardKey.setPressed(walking);
		if (walking && mc.player != null && steerTo >= 0) {   // follow the gully point by point
			double[][] g = steerPath != null ? steerPath : com.daver.scp.world.MountainHeight.PATH_GULLY;
			if (steerTo < g.length && Math.hypot(g[steerTo][0] - mc.player.getX(), g[steerTo][1] - mc.player.getZ()) < 3) steerTo++;
			if (steerTo >= g.length) walking = false;
			if (steerTo < g.length) mc.player.setYaw((float) Math.toDegrees(Math.atan2(-(g[steerTo][0] - mc.player.getX()), g[steerTo][1] - mc.player.getZ())));
		} else if (walking && mc.player != null && !storyMode) mc.player.setYaw(-90f);   // the path to the ridge runs east
		if (looking && mc.player != null) mc.player.setPitch(net.minecraft.util.math.MathHelper.lerp(0.25f, mc.player.getPitch(), 78f));   // eyes on your boots, with the mouse
		mc.options.sprintKey.setPressed(sprinting);
		if (turnPerTick != 0 && mc.player != null) mc.player.setYaw(mc.player.getYaw() + turnPerTick);
		if (!menuDone && !com.daver.scp.client.menu.MenuDemo.active && mc.currentScreen instanceof SiteMenuScreen) menuDone = true;   // no menu demo armed
		// The mountain is a custom world type, so loading it shows Minecraft's "experimental settings" warning; answer it like a player would.
		if (mc.currentScreen != null && "loading_world".equals(label)) {
			for (var el : mc.currentScreen.children()) {
				if (el instanceof net.minecraft.client.gui.widget.ButtonWidget b && b.getMessage().getString().toLowerCase().contains("know what")) {
					log("accepting the experimental-settings warning");
					b.onPress();
					break;
				}
			}
		}
		if (!menuDone) return;
		if (stepIdx < 0) { stepIdx = 0; stepStart = System.currentTimeMillis(); }
		while (stepIdx < steps.size()) {
			Step s = steps.get(stepIdx);
			double t = (System.currentTimeMillis() - stepStart) / 1000.0;
			if (s.waitFor() != null) {
				if (!s.waitFor().getAsBoolean() && t < s.timeout()) return;
				if (t >= s.timeout()) log("wait timed out at step " + stepIdx);
			} else if (t < s.delay()) return;
			try { s.run().run(); } catch (Throwable e) { ScpMod.LOGGER.error("[tour] step " + stepIdx + " failed", e); }
			stepIdx++; stepStart = System.currentTimeMillis();
		}
	}

	/** Called at the very end of every rendered frame (everything is drawn, nothing shown yet). */
	public static void onFrame() {
		if (!active || WRITER.isShutdown()) return;
		MinecraftClient mc = MinecraftClient.getInstance();
		long now = System.currentTimeMillis();
		if (start < 0) start = now;
		boolean wantStill = pendingStill != null || (periodic && now - lastPeriodic >= 3000);
		boolean wantFrame = now - lastFrame >= (gunMode ? 50 : cineMode || storyMode ? 33 : 100) && pending.get() < (cineMode || storyMode ? 240 : 60) && (!(cineMode || storyMode) || recording);
		if (!wantStill && !wantFrame) return;
		NativeImage full = ScreenshotRecorder.takeScreenshot(mc.getFramebuffer());
		if (wantStill) {
			String name = pendingStill != null ? pendingStill : label;
			pendingStill = null; lastPeriodic = now;
			String file = String.format("%03d_%s_t%03d.png", stillNo++, name, (now - start) / 1000);
			log(String.format("still %s  fps=%d  size=%dx%d  screen=%s", file, mc.getCurrentFps(), full.getWidth(), full.getHeight(),
				mc.currentScreen == null ? "none" : mc.currentScreen.getClass().getSimpleName()));
			NativeImage copy = new NativeImage(full.getWidth(), full.getHeight(), false);
			copy.copyFrom(full);
			write(copy, stills.resolve(file));
		}
		if (wantFrame) {
			lastFrame = now;
			int w = storyMode ? 1280 : 960, h = Math.max(2, Math.round(w * (float) full.getHeight() / full.getWidth()) / 2 * 2);
			NativeImage small = new NativeImage(w, h, false);
			full.resizeSubRectTo(0, 0, full.getWidth(), full.getHeight(), small);
			if (storyMode) writeJpeg(small, frames.resolve(String.format("f_%08d.jpg", now - StoryRecorder.start)));
			else write(small, frames.resolve(String.format("f_%08d.png", now - start)));
		}
		full.close();
	}

	private static void writeJpeg(NativeImage img, Path to) {
		pending.incrementAndGet();
		WRITER.submit(() -> { try { StoryRecorder.writeJpeg(img, to); } catch (Exception e) { ScpMod.LOGGER.error("tour write", e); } finally { img.close(); pending.decrementAndGet(); } });
	}

	private static void write(NativeImage img, Path to) {
		pending.incrementAndGet();
		WRITER.submit(() -> { try { img.writeTo(to); } catch (Exception e) { ScpMod.LOGGER.error("tour write", e); } finally { img.close(); pending.decrementAndGet(); } });
	}
}
