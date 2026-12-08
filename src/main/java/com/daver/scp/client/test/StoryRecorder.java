package com.daver.scp.client.test;

import com.daver.scp.ScpMod;
import com.daver.scp.client.MissionClient;
import com.daver.scp.client.cinematic.CinematicScreen;
import com.daver.scp.client.gun.GunClient;
import com.daver.scp.entity.HelicopterEntity;
import com.daver.scp.entity.SoldierEntity;
import com.daver.scp.mission.MissionController;
import com.daver.scp.world.MountainHeight;
import com.google.gson.Gson;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.sound.SoundInstance;
import net.minecraft.client.sound.SoundInstanceListener;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.item.Items;
import net.minecraft.sound.SoundCategory;
import net.minecraft.util.Hand;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Developer recording of the new mission in one take, flyover to ridge, for review. The mission runs by itself; this only does
 * what a player would do (walk with the squad, answer the choices, take the errands, shoot the targets). It saves JPEG frames
 * named by their time, and a log of the mod's own sounds so tools/encode_story.py can put the sound back on the video.
 */
final class StoryRecorder {
	private StoryRecorder() {}

	static long start = -1;
	private static final List<Map<String, Object>> sounds = new ArrayList<>();
	private static final List<Object[]> playing = new ArrayList<>();   // {SoundInstance, entry map, long lastSeen}
	private static final List<Object[]> scenes = new ArrayList<>();    // {millis, scene name}
	private static String lastScene = "";
	private static int sceneTicks = 0, answered = 0, shotTicks = 0, errandTicks = 0, stuckTicks = 0;
	private static Vec3d lastSpot = Vec3d.ZERO;
	private static long ticks = 0;
	private static double musicBefore = -1;
	private static final SoundInstanceListener LISTENER = (sound, set) -> {
		if (start < 0 || !sound.getId().getNamespace().equals(ScpMod.MOD_ID)) return;
		Map<String, Object> m = new LinkedHashMap<>();
		long t = System.currentTimeMillis() - start;
		m.put("id", sound.getId().getPath()); m.put("start", t); m.put("end", -1L);
		m.put("pitch", sound.getPitch()); m.put("loop", sound.isRepeatable());
		m.put("env", new ArrayList<>(List.of(new double[] {t, Math.min(1f, sound.getVolume())})));
		sounds.add(m);
		playing.add(new Object[] {sound, m, System.currentTimeMillis()});
	};

	static void begin() {
		MinecraftClient mc = MinecraftClient.getInstance();
		start = System.currentTimeMillis();
		musicBefore = mc.options.getSoundVolumeOption(SoundCategory.MUSIC).getValue();
		mc.options.getSoundVolumeOption(SoundCategory.MUSIC).setValue(1.0);   // the opening score is on the music slider
		mc.getSoundManager().registerListener(LISTENER);
	}

	@SuppressWarnings("unchecked")
	static void end(Path root) {
		MinecraftClient mc = MinecraftClient.getInstance();
		long t = System.currentTimeMillis() - start;
		mc.getSoundManager().unregisterListener(LISTENER);
		for (Object[] p : playing) ((Map<String, Object>) p[1]).put("end", t);
		playing.clear();
		if (musicBefore >= 0) mc.options.getSoundVolumeOption(SoundCategory.MUSIC).setValue(musicBefore);
		try {
			Files.writeString(root.resolve("story.json"), new Gson().toJson(Map.of("length", t, "scenes", scenes, "sounds", sounds)));
		} catch (Exception e) { ScpMod.LOGGER.error("[tour] story.json", e); }
		start = -1;
	}

	/** One client tick of the playthrough. Sets TestTour's walking flag and the view; everything else is the mission itself. */
	@SuppressWarnings("unchecked")
	static void tick(MinecraftClient mc) {
		if (start < 0 || mc.player == null || mc.world == null) return;
		ticks++;
		long now = System.currentTimeMillis();
		for (int i = playing.size() - 1; i >= 0; i--) {
			Object[] p = playing.get(i); SoundInstance s = (SoundInstance) p[0]; Map<String, Object> m = (Map<String, Object>) p[1];
			if (mc.getSoundManager().isPlaying(s)) {
				p[2] = now;
				if (ticks % 5 == 0) ((List<double[]>) m.get("env")).add(new double[] {now - start, Math.max(0, Math.min(1f, s.getVolume()))});
			} else if (now - (long) p[2] > 600) { m.put("end", (long) p[2] - start); playing.remove(i); }
		}
		String scene = MissionController.scene();
		if (!scene.equals(lastScene)) { scenes.add(new Object[] {now - start, scene}); lastScene = scene; sceneTicks = 0; ScpMod.LOGGER.info("[tour] recording scene {} at {} s", scene, (now - start) / 1000); }
		sceneTicks++;
		TestTour.walking = false;
		// snagged on a corner while walking: hop, as a player would (and say so in the log)
		if (ticks % 60 == 0) {
			if (stuckTicks >= 50 && mc.player.getPos().distanceTo(lastSpot) < 0.6) { mc.player.jump(); ScpMod.LOGGER.info("[tour] snag at {}", mc.player.getBlockPos().toShortString()); }
			lastSpot = mc.player.getPos(); stuckTicks = 0;
		}
		if (mc.options.forwardKey.isPressed()) stuckTicks++;   // set from the previous tick
		boolean cinema = mc.currentScreen instanceof CinematicScreen;
		// answer the choices after reading them for a moment, alternating so different answers are heard
		if (MissionClient.choosing()) { if (++answered == 70) MissionClient.autoAnswer(scene.equals("s1") && sceneTicks > 1500 ? 2 : 1); }
		else answered = 0;
		mc.options.useKey.setPressed(false);
		mc.options.attackKey.setPressed(false);
		if (cinema || mc.currentScreen != null) return;
		SoldierEntity errand = errandSoldier(mc);
		if (errand != null) { errandStep(mc, errand); return; }
		double[] camp = MountainHeight.CAMP;
		switch (scene) {
			case "s1" -> {
				if (com.daver.scp.client.MissionClient.choosing()) break;   // the game itself turns the view to whoever is asking
				// seated: look round at whoever is speaking, as someone listening would
				SoldierEntity talker = com.daver.scp.client.Stage.live(1.2) ? com.daver.scp.client.Stage.soldier(mc, com.daver.scp.client.Stage.speaker()) : null;
				if (talker != null) turn(mc, 180f + net.minecraft.util.math.MathHelper.wrapDegrees(yawTo(mc, talker.getPos()) - 180f) * 0.7f, 3f, 0.07f);
				else turn(mc, 180f, 3f, 0.04f);
			}
			case "s2" -> {
				// off the ramp: a look up at the helicopter leaving, then back to the squad, as a player would
				Entity heli = null; Vec3d squad = Vec3d.ZERO; int n = 0;
				for (Entity e : mc.world.getEntities()) {
					if (e instanceof HelicopterEntity) heli = e;
					if (e instanceof SoldierEntity && e.distanceTo(mc.player) < 24) { squad = squad.add(e.getPos()); n++; }
				}
				if (heli != null && sceneTicks > 60 && sceneTicks < 170) face(mc, heli.getPos().add(0, 1, 0), 0.06f);
				else if (n > 0 && sceneTicks >= 170) face(mc, squad.multiply(1.0 / n).add(0, 1.2, 0), 0.05f);
			}
			case "s3" -> {
				double here = progress(mc.player.getX(), mc.player.getZ()), goal = progress(camp[0], camp[1]) - 5;
				if (here < goal) walkGully(mc);
				else face(mc, ground(camp[0], camp[1], 0.8), 0.05f);
			}
			case "s4" -> {
				double d = Math.hypot(camp[0] - mc.player.getX(), camp[1] - mc.player.getZ());
				if (d > 6 && sceneTicks < 200) { face(mc, ground(camp[0], camp[1], 1.0), 0.15f); TestTour.walking = true; }
				else {   // look slowly from one side of the camp to the other
					double sweep = Math.sin(sceneTicks * 0.012) * 5;
					face(mc, ground(camp[0] + sweep, camp[1] - sweep * 0.5, 0.6), 0.05f);
				}
			}
			case "s5" -> {
				List<ArmorStandEntity> targets = targets(mc);
				if (!targets.isEmpty() && GunClient.holding()) shoot(mc, targets);
				else if (!GunClient.holding() && Math.hypot(mc.player.getX() - 93, mc.player.getZ() + 13) > 6.5) walkGully(mc);
			}
			default -> { }
		}
	}

	private static SoldierEntity errandSoldier(MinecraftClient mc) {
		int v = MissionController.errandVariant();
		if (v < 0) { errandTicks = 0; return null; }
		for (Entity e : mc.world.getEntities()) if (e instanceof SoldierEntity s && s.getVariant() == v) return s;
		return null;
	}

	/** Waits a moment (so the hint can be read), walks up to the soldier and right-clicks them. */
	private static void errandStep(MinecraftClient mc, SoldierEntity s) {
		face(mc, s.getPos().add(0, 1.3, 0), 0.15f);
		if (++errandTicks < 60) return;
		if (mc.player.distanceTo(s) > 3.2) TestTour.walking = true;
		else if (errandTicks % 20 == 0) mc.interactionManager.interactEntity(mc.player, s, Hand.MAIN_HAND);
	}

	/** Aims down the sights at one target after another and fires single shots. */
	private static void shoot(MinecraftClient mc, List<ArmorStandEntity> targets) {
		shotTicks++;
		if (shotTicks < 70) return;   // the view turns to the range first
		ArmorStandEntity t = targets.get(0);
		for (ArmorStandEntity o : targets) if (o.getX() < t.getX()) t = o;
		face(mc, t.getPos().add(0, 1.4, 0), 0.22f);
		mc.options.useKey.setPressed(true);
		if (shotTicks % 40 == 0) { mc.options.attackKey.setPressed(true); ScpMod.LOGGER.info("[tour] shot, {} targets standing", targets.size()); }
	}

	private static List<ArmorStandEntity> targets(MinecraftClient mc) {
		List<ArmorStandEntity> out = new ArrayList<>();
		for (Entity e : mc.world.getEntities()) if (e instanceof ArmorStandEntity a && a.getEquippedStack(EquipmentSlot.HEAD).isOf(Items.TARGET)) out.add(a);
		return out;
	}

	/** Walks towards the next point of the gully, turning smoothly. */
	private static void walkGully(MinecraftClient mc) {
		double[][] g = MountainHeight.PATH_GULLY;
		double here = progress(mc.player.getX(), mc.player.getZ()) + 3.5, acc = 0;
		for (int i = 0; i + 1 < g.length; i++) {
			double l = Math.hypot(g[i + 1][0] - g[i][0], g[i + 1][1] - g[i][1]);
			if (acc + l >= here || i + 2 == g.length) {
				double f = MathHelper.clamp((here - acc) / l, 0, 1);
				double x = g[i][0] + (g[i + 1][0] - g[i][0]) * f, z = g[i][1] + (g[i + 1][1] - g[i][1]) * f;
				turn(mc, (float) Math.toDegrees(Math.atan2(-(x - mc.player.getX()), z - mc.player.getZ())), 4f, 0.25f);
				TestTour.walking = true;
				return;
			}
			acc += l;
		}
	}

	/** Distance along the gully of the point of it nearest to (x, z). */
	private static double progress(double x, double z) {
		double[][] g = MountainHeight.PATH_GULLY;
		double best = 1e18, at = 0, acc = 0;
		for (int i = 0; i + 1 < g.length; i++) {
			double dx = g[i + 1][0] - g[i][0], dz = g[i + 1][1] - g[i][1], l = Math.hypot(dx, dz);
			double f = MathHelper.clamp(((x - g[i][0]) * dx + (z - g[i][1]) * dz) / (l * l), 0, 1);
			double d = Math.hypot(x - g[i][0] - dx * f, z - g[i][1] - dz * f);
			if (d < best) { best = d; at = acc + l * f; }
			acc += l;
		}
		return at;
	}

	private static float yawTo(MinecraftClient mc, Vec3d at) {
		float to = (float) Math.toDegrees(Math.atan2(-(at.x - mc.player.getX()), at.z - mc.player.getZ()));
		return -90f + MathHelper.wrapDegrees(to + 90f);   // kept on the same side of the circle as east, the way the seat faces
	}

	private static Vec3d ground(double x, double z, double up) { return new Vec3d(x, MountainHeight.height(x, z) + 1 + up, z); }

	private static void face(MinecraftClient mc, Vec3d at, float ease) {
		Vec3d eye = mc.player.getEyePos();
		double dx = at.x - eye.x, dz = at.z - eye.z;
		turn(mc, (float) Math.toDegrees(Math.atan2(-dx, dz)), (float) -Math.toDegrees(Math.atan2(at.y - eye.y, Math.hypot(dx, dz))), ease);
	}

	private static void turn(MinecraftClient mc, float yaw, float pitch, float ease) {
		mc.player.setYaw(mc.player.getYaw() + MathHelper.wrapDegrees(yaw - mc.player.getYaw()) * ease);
		mc.player.setPitch(mc.player.getPitch() + (pitch - mc.player.getPitch()) * ease);
	}

	/** Writes a frame as a JPEG (far smaller and quicker than PNG for a long recording). */
	static void writeJpeg(NativeImage img, Path to) throws java.io.IOException {
		int w = img.getWidth(), h = img.getHeight();
		BufferedImage b = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
		b.setRGB(0, 0, w, h, img.makePixelArray(), 0, w);
		ImageIO.write(b, "jpg", to.toFile());
	}
}
