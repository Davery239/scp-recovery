package com.daver.scp.mission;

import com.daver.scp.ScpMod;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;

/** Developer check: with -Dscp.selftest, a fake player runs through the mission scenes on a server with no screen. */
public final class SelfTest {
	private static long tick = 0;
	private static net.minecraft.server.network.ServerPlayerEntity fake;
	private SelfTest() {}

	private static double walked = 0;
	private static long sceneStart = 0;
	private static String lastScene = "";
	private static boolean rangeChecked = false;

	/** Walks the whole mission from the flyover to the flowchart: the fake player follows the gully, and strays once mid-hike. */
	private static void installFull() {
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			tick++;
			try {
				if (tick == 100) { fake = FakePlayer.get(server.getOverworld()); MissionController.start(fake, "s0"); }
				if (fake == null) return;
				String s = MissionController.scene();
				if (!s.equals(lastScene)) { ScpMod.LOGGER.info("[selftest] scene {} at {} s", s, tick / 20); lastScene = s; sceneStart = tick; }
				double t = (tick - sceneStart) / 20.0;
				double[][] g = com.daver.scp.world.MountainHeight.PATH_GULLY;
				double len = 0; for (int i = 0; i + 1 < g.length; i++) len += Math.hypot(g[i + 1][0] - g[i][0], g[i + 1][1] - g[i][1]);
				double campAt = 0, best = 1e9, acc = 0;
				double[] camp = com.daver.scp.world.MountainHeight.CAMP;
				for (int i = 0; i + 1 < g.length; i++) {
					double l = Math.hypot(g[i + 1][0] - g[i][0], g[i + 1][1] - g[i][1]);
					for (double u = 0; u <= l; u += 1) { double x = g[i][0] + (g[i + 1][0] - g[i][0]) * u / l, z = g[i][1] + (g[i + 1][1] - g[i][1]) * u / l, d = Math.hypot(x - camp[0], z - camp[1]); if (d < best) { best = d; campAt = acc + u; } }
					acc += l;
				}
				boolean s3 = s.equals("s3"), s5 = s.equals("s5");
				if (s3 || s5) {
					if (tick == sceneStart) walked = s3 ? 0 : campAt;
					walked = Math.min(walked + 2.6 / 20, s3 ? campAt : len);
					double rem = walked; int i = 0;
					while (i + 2 < g.length && rem > Math.hypot(g[i + 1][0] - g[i][0], g[i + 1][1] - g[i][1])) { rem -= Math.hypot(g[i + 1][0] - g[i][0], g[i + 1][1] - g[i][1]); i++; }
					double l = Math.hypot(g[i + 1][0] - g[i][0], g[i + 1][1] - g[i][1]), f = Math.min(1, rem / l);
					double x = g[i][0] + (g[i + 1][0] - g[i][0]) * f, z = g[i][1] + (g[i + 1][1] - g[i][1]) * f;
					double y = com.daver.scp.world.MountainHeight.height(x, z) + 1;
					boolean stray = s3 && t > 35 && t < 65;   // 30 s away from the squad
					fake.refreshPositionAndAngles(x, stray ? y + 40 : y, z, 0, 0);
				}
				if (s5 && !rangeChecked) {
					var stands = server.getOverworld().getEntitiesByClass(net.minecraft.entity.decoration.ArmorStandEntity.class, fake.getBoundingBox().expand(64), e -> e.getCommandTags().contains("scp_target"));
					if (!stands.isEmpty()) {
						rangeChecked = true;
						var eye = new net.minecraft.util.math.Vec3d(fake.getX(), fake.getY() + 1.62, fake.getZ());
						for (var st : stands) {
							boolean clear = true;
							for (double up : new double[] {1.75, 1.1}) clear &= server.getOverworld().raycast(new net.minecraft.world.RaycastContext(eye, st.getPos().add(0, up, 0),
									net.minecraft.world.RaycastContext.ShapeType.COLLIDER, net.minecraft.world.RaycastContext.FluidHandling.NONE, fake)).getType() == net.minecraft.util.hit.HitResult.Type.MISS;
							ScpMod.LOGGER.info("[selftest] target at ({}, {}, {}) from ({}, {}, {}): {}", (int) Math.floor(st.getX()), (int) st.getY(), (int) Math.floor(st.getZ()),
									(int) Math.floor(fake.getX()), (int) fake.getY(), (int) Math.floor(fake.getZ()), clear ? "visible" : "BLOCKED");
						}
					}
				}
				if (s.equals("flow") && t > 2) { ScpMod.LOGGER.info("[selftest] finished the whole mission"); server.stop(false); }
				if (tick > 20 * 60 * 25) { ScpMod.LOGGER.error("[selftest] FAILED: stuck in scene {}", s); server.stop(false); }
			} catch (Throwable e) { ScpMod.LOGGER.error("[selftest] FAILED", e); server.stop(false); }
		});
	}

	/** The player runs past the hikers' camp while the hike talk is still going, then walks back: the camp scene must still start. */
	private static void installAhead() {
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			tick++;
			try {
				if (tick == 100) { fake = FakePlayer.get(server.getOverworld()); MissionController.start(fake, "s3"); }
				if (fake == null || tick < 101) return;
				if (MissionController.scene().equals("s4")) { ScpMod.LOGGER.info("[selftest] camp scene started at {} s", tick / 20); server.stop(false); return; }
				double[][] g = com.daver.scp.world.MountainHeight.PATH_GULLY;
				double[] camp = com.daver.scp.world.MountainHeight.CAMP;
				double campAt = 0, best = 1e9, acc = 0;
				for (int i = 0; i + 1 < g.length; i++) {
					double l = Math.hypot(g[i + 1][0] - g[i][0], g[i + 1][1] - g[i][1]);
					for (double u = 0; u <= l; u += 1) { double x = g[i][0] + (g[i + 1][0] - g[i][0]) * u / l, z = g[i][1] + (g[i + 1][1] - g[i][1]) * u / l, d = Math.hypot(x - camp[0], z - camp[1]); if (d < best) { best = d; campAt = acc + u; } }
					acc += l;
				}
				double t = tick / 20.0;
				// run to 40 blocks past the camp at 5 blocks a second, wait there, then stop 18 blocks past the camp after 200 s
				walked = t < 200 ? Math.min(t * 5, campAt + 40) : campAt + 18;   // comes back only partway: 18 blocks past the camp
				double rem = walked; int i = 0;
				while (i + 2 < g.length && rem > Math.hypot(g[i + 1][0] - g[i][0], g[i + 1][1] - g[i][1])) { rem -= Math.hypot(g[i + 1][0] - g[i][0], g[i + 1][1] - g[i][1]); i++; }
				double l = Math.hypot(g[i + 1][0] - g[i][0], g[i + 1][1] - g[i][1]), f = Math.min(1, rem / l);
				double x = g[i][0] + (g[i + 1][0] - g[i][0]) * f, z = g[i][1] + (g[i + 1][1] - g[i][1]) * f;
				fake.refreshPositionAndAngles(x, com.daver.scp.world.MountainHeight.height(x, z) + 1, z, 0, 0);
				if (t > 420) { ScpMod.LOGGER.error("[selftest] FAILED: camp scene never started (scene {})", MissionController.scene()); server.stop(false); }
			} catch (Throwable e) { ScpMod.LOGGER.error("[selftest] FAILED", e); server.stop(false); }
		});
	}

	/** Terrain-only check: the new map is recognised, also when a tree grows on the drop zone column (a spruce can grow there). */
	private static void installTerrain() {
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			tick++;
			try {
				if (tick != 100) return;
				var w = server.getOverworld();
				ScpMod.LOGGER.info("[selftest] terrain {}", MissionController.terrainMatches(w) ? "ok" : "OLD");
				int x = (int) Math.floor(com.daver.scp.world.MountainHeight.DROP_ZONE[0]), z = (int) Math.floor(com.daver.scp.world.MountainHeight.DROP_ZONE[1]);
				w.getChunk(x >> 4, z >> 4);
				int top = w.getTopY(net.minecraft.world.Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, x, z);
				for (int i = 0; i < 8; i++) w.setBlockState(new net.minecraft.util.math.BlockPos(x, top + i, z), net.minecraft.block.Blocks.SPRUCE_LOG.getDefaultState());
				ScpMod.LOGGER.info("[selftest] terrain with a tree on the drop zone {}", MissionController.terrainMatches(w) ? "ok" : "OLD");
				for (int i = 0; i < 8; i++) w.setBlockState(new net.minecraft.util.math.BlockPos(x, top + i, z), net.minecraft.block.Blocks.AIR.getDefaultState());
				server.stop(false);
			} catch (Throwable t) { ScpMod.LOGGER.error("[selftest] FAILED", t); }
		});
	}

	public static void install() {
		if ("terrain".equals(System.getProperty("scp.selftest"))) { installTerrain(); return; }
		if ("full".equals(System.getProperty("scp.selftest"))) { installFull(); return; }
		if ("ahead".equals(System.getProperty("scp.selftest"))) { installAhead(); return; }
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			tick++;
			try {
				if (tick == 200) {
					fake = FakePlayer.get(server.getOverworld()); ScpMod.LOGGER.info("[selftest] fake player ready");
					ScpMod.LOGGER.info("[selftest] terrain {}", MissionController.terrainMatches(server.getOverworld()) ? "ok" : "OLD");
				}
				if (fake == null) return;
				String[] names = {"s1", "s3", "s4", "s5", "s6", "s7", "s8", "title"};
				long[] at = {300, 1500, 2100, 2700, 3300, 3900, 4300, 7800};   // s8 at 4300 runs on into end and flow by about 5800
				for (int i = 0; i < names.length; i++) if (tick == at[i]) {
					ScpMod.LOGGER.info("[selftest] scene {}", names[i]);
					MissionController.start(fake, names[i]);
				}
				if (tick == 9600) ScpMod.LOGGER.info("[selftest] finished without crashing");
				if (tick == 9700) { ScpMod.LOGGER.info("[selftest] stopping the server"); server.stop(false); }
			} catch (Throwable t) { ScpMod.LOGGER.error("[selftest] FAILED", t); }
		});
	}
}
