package com.daver.scp.stage;

import com.daver.scp.ScpMod;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.LeavesBlock;
import net.minecraft.block.SnowBlock;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

/**
 * Builds the Mission 1 snowy valley around the player's position. Local coordinates (x east, z south):
 * landing clearing A at (0,0), winding path to the overlook B at (95,-15), then down to the hollow
 * with the ruined hut at (90,55). Everything is generated from fixed noise, so it is repeatable.
 * Meant for a Superflat world; overwrites about 260 x 220 blocks.
 */
public final class StageBuilder {
	public static final int X0 = -50, X1 = 210, Z0 = -85, Z1 = 135;
	public static final int PLATEAU = 12;
	public static final double[][] PATH_A_B = {{0, 0}, {22, -6}, {45, -2}, {68, -20}, {95, -15}};
	public static final double[][] PATH_B_HOLLOW = {{95, -15}, {104, 8}, {94, 30}, {90, 49}};
	public static final double HX = 90, HZ = 55;

	private static final List<Job> JOBS = new ArrayList<>();

	private StageBuilder() {}

	// ---- noise ----
	private static double hash(int x, int z, int seed) {
		long h = x * 374761393L + z * 668265263L + seed * 1442695040888963407L;
		h = (h ^ (h >>> 13)) * 1274126177L; h ^= (h >>> 16);
		return ((h & 0xFFFFFF) / (double) 0x1000000);
	}
	private static double smooth(double t) { return t * t * (3 - 2 * t); }
	private static double vnoise(double x, double z, int seed) {
		int xi = (int) Math.floor(x), zi = (int) Math.floor(z); double fx = smooth(x - xi), fz = smooth(z - zi);
		double a = hash(xi, zi, seed), b = hash(xi + 1, zi, seed), c = hash(xi, zi + 1, seed), d = hash(xi + 1, zi + 1, seed);
		return (a + (b - a) * fx) + ((c + (d - c) * fx) - (a + (b - a) * fx)) * fz;
	}
	private static double fbm(double x, double z, double scale, int seed) {
		return vnoise(x / scale, z / scale, seed) * 0.6 + vnoise(x / (scale / 2), z / (scale / 2), seed + 7) * 0.28 + vnoise(x / (scale / 4), z / (scale / 4), seed + 13) * 0.12;
	}
	private static double step(double t) { t = Math.max(0, Math.min(1, t)); return smooth(t); }

	static double distToPath(double x, double z, double[][] path) {
		double best = 1e9;
		for (int i = 0; i + 1 < path.length; i++) {
			double ax = path[i][0], az = path[i][1], bx = path[i + 1][0], bz = path[i + 1][1];
			double dx = bx - ax, dz = bz - az, t = ((x - ax) * dx + (z - az) * dz) / (dx * dx + dz * dz);
			t = Math.max(0, Math.min(1, t));
			best = Math.min(best, Math.hypot(x - (ax + t * dx), z - (az + t * dz)));
		}
		return best;
	}
	/** Path distance with a gentle wobble so it does not look ruler-straight. */
	static double pathDist(double x, double z) {
		double wob = (vnoise(x / 9.0, z / 9.0, 31) - 0.5) * 2.2;
		return Math.min(distToPath(x, z, PATH_A_B), distToPath(x, z, PATH_B_HOLLOW)) + wob;
	}

	/** Ground height above the stage floor for a local column. */
	static int heightAt(int x, int z) {
		double h = PLATEAU + (fbm(x, z, 30, 1) - 0.5) * 7;
		double dh = Math.hypot(x - HX, z - HZ);
		h -= 12 * step(1 - dh / 42);
		double db = Math.hypot(x - 95, z - (-15));
		h += 7 * step(1 - db / 16);
		double ex = Math.abs(x - 80) / 135.0, ez = Math.abs(z - 25) / 115.0, d = Math.max(ex, ez);
		double m = Math.max(0, Math.min(1, (d - 0.5) / 0.5));
		h += 58 * Math.pow(m, 1.6) * (0.5 + 1.0 * fbm(x, z, 22, 5));
		double da = Math.hypot(x, z);
		double w = step(1 - (da - 9) / 10);
		h = h + (PLATEAU - h) * w;
		return Math.max(2, (int) Math.round(h));
	}

	// ---- build ----
	public static void start(ServerCommandSource src, BlockPos origin, int refY) {
		ServerWorld world = src.getWorld();
		MinecraftServer server = src.getServer();
		ArrayDeque<int[]> cols = new ArrayDeque<>();
		for (int x = X0; x <= X1; x++) for (int z = Z0; z <= Z1; z++) cols.add(new int[]{x, z});
		ArrayDeque<int[]> trees = new ArrayDeque<>(cols);
		src.sendFeedback(() -> Text.literal("Building the stage (about 260 x 220 blocks). Stay near the middle and wait for 'Stage ready'."), false);
		JOBS.add(new Job(server, world, origin, refY, cols, trees, src));
	}

	public static void tick(MinecraftServer server) {
		JOBS.removeIf(j -> j.step());
	}

	private static final class Job {
		final MinecraftServer server; final ServerWorld world; final BlockPos origin; final int refY;
		final ArrayDeque<int[]> cols, trees; final ServerCommandSource src;
		final ArrayDeque<String> biomeCmds = new ArrayDeque<>(); int phase = 0; int total, doneCount; boolean ringDone = false;

		Job(MinecraftServer s, ServerWorld w, BlockPos o, int y, ArrayDeque<int[]> c, ArrayDeque<int[]> t, ServerCommandSource src) {
			server = s; world = w; origin = o; refY = y; cols = c; trees = t; this.src = src; total = c.size();
		}

		boolean step() {
			try {
				if (phase == 0) { for (int i = 0; i < 350 && !cols.isEmpty(); i++) column(cols.poll()); if (cols.isEmpty()) { ring(); phase = 1; } }
				else if (phase == 1) { for (int i = 0; i < 700 && !trees.isEmpty(); i++) tree(trees.poll()); if (trees.isEmpty()) { queueBiomes(); phase = 2; } }
				else if (phase == 2) {
					for (int i = 0; i < 4 && !biomeCmds.isEmpty(); i++)
						server.getCommandManager().executeWithPrefix(server.getCommandSource().withLevel(4).withSilent().withWorld(world), biomeCmds.poll());
					if (biomeCmds.isEmpty()) { finish(); return true; }
				}
			} catch (Exception e) {
				ScpMod.LOGGER.error("Stage build failed", e);
				src.sendFeedback(() -> Text.literal("Stage build failed: " + e), false);
				return true;
			}
			return false;
		}

		BlockPos at(int lx, int ly, int lz) { return new BlockPos(origin.getX() + lx, refY + ly, origin.getZ() + lz); }
		void set(BlockPos p, BlockState s) { world.setBlockState(p, s, Block.NOTIFY_LISTENERS | Block.FORCE_STATE); }

		void column(int[] c) {
			int x = c[0], z = c[1], h = heightAt(x, z);
			double pd = pathDist(x, z);
			boolean path = pd < 1.9 && h < 36;
			int slope = Math.max(Math.abs(heightAt(x + 1, z) - h), Math.abs(heightAt(x, z + 1) - h));
			double rock = fbm(x, z, 14, 9), ice = fbm(x, z, 10, 17);
			BlockState top;
			if (path) top = hash(x, z, 3) < 0.55 ? Blocks.COARSE_DIRT.getDefaultState() : Blocks.GRAVEL.getDefaultState();
			else if (slope >= 3 || rock > 0.72) top = hash(x, z, 4) < 0.5 ? Blocks.STONE.getDefaultState() : Blocks.ANDESITE.getDefaultState();
			else if (ice > 0.78) top = Blocks.PACKED_ICE.getDefaultState();
			else top = Blocks.SNOW_BLOCK.getDefaultState();
			for (int y = 0; y <= h; y++) {
				BlockState s;
				if (y == h) s = top;
				else if (y >= h - 3) s = (top.isOf(Blocks.STONE) || top.isOf(Blocks.ANDESITE)) ? Blocks.STONE.getDefaultState() : Blocks.DIRT.getDefaultState();
				else s = Blocks.STONE.getDefaultState();
				set(at(x, y, z), s);
			}
			// clear anything above (old terrain, trees) up to the top of the tallest mountain
			int clearTo = Math.min(h + 14, 110);
			for (int y = h + 1; y <= clearTo; y++) { BlockPos p = at(x, y, z); if (!world.getBlockState(p).isAir()) set(p, Blocks.AIR.getDefaultState()); }
			// soft snow layer on plain snow
			if (top.isOf(Blocks.SNOW_BLOCK) && !path && hash(x, z, 6) < 0.35)
				set(at(x, h + 1, z), Blocks.SNOW.getDefaultState().with(SnowBlock.LAYERS, 1 + (int) (hash(x, z, 8) * 2)));
		}

		void ring() {
			int cx = (int) HX, cz = (int) HZ, base = heightAt(cx, cz);
			for (int dx = -9; dx <= 9; dx++) for (int dz = -9; dz <= 9; dz++) {
				double r = Math.hypot(dx, dz); int x = cx + dx, z = cz + dz, h = heightAt(x, z);
				if (r < 5.4) { // floor inside the ruin
					set(at(x, h, z), hash(x, z, 21) < 0.5 ? Blocks.COBBLESTONE.getDefaultState() : Blocks.GRAVEL.getDefaultState());
					set(at(x, h + 1, z), Blocks.AIR.getDefaultState());
				} else if (r >= 5.4 && r <= 6.6 && hash(x, z, 22) > 0.22) { // broken wall
					int wallH = 1 + (int) (hash(x, z, 23) * 3);
					for (int y = 1; y <= wallH; y++) set(at(x, h + y, z), hash(x, z + y, 24) < 0.4 ? Blocks.MOSSY_COBBLESTONE.getDefaultState() : Blocks.COBBLESTONE.getDefaultState());
				}
			}
			// a few fallen blocks and the corner pillar
			for (int i = 0; i < 9; i++) {
				int x = cx + (int) (hash(i, 1, 40) * 18 - 9), z = cz + (int) (hash(i, 2, 40) * 18 - 9);
				set(at(x, heightAt(x, z) + 1, z), Blocks.COBBLESTONE.getDefaultState());
			}
			// overlook rock at B
			int bx = 95, bz = -15, bh = heightAt(bx, bz);
			for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) {
				int hh = bh + 1 + (Math.abs(dx) + Math.abs(dz) <= 2 ? 1 : 0);
				for (int y = bh; y <= hh; y++) set(at(bx + dx, y, bz + dz), Blocks.STONE.getDefaultState());
			}
			ScpMod.LOGGER.info("[stage] hut centre local ({},{}) ground y={}", cx, cz, refY + base);
		}

		void tree(int[] c) {
			int x = c[0], z = c[1];
			if (x < X0 + 4 || x > X1 - 4 || z < Z0 + 4 || z > Z1 - 4) return;
			int h = heightAt(x, z);
			if (h > 40 || Math.hypot(x, z) < 15 || Math.hypot(x - HX, z - HZ) < 13 || Math.hypot(x - 95, z + 15) < 8 || pathDist(x, z) < 3.8) return;
			double forest = fbm(x, z, 40, 11);
			double dens = forest > 0.5 ? 0.035 : 0.003;
			if (hash(x, z, 50) > dens) return;
			BlockPos base = at(x, h, z);
			BlockState below = world.getBlockState(base);
			if (below.isOf(Blocks.STONE) || below.isOf(Blocks.ANDESITE) || below.isOf(Blocks.PACKED_ICE)) return;
			int th = 5 + (int) (hash(x, z, 51) * 5);
			for (int y = 1; y <= th; y++) set(base.up(y), Blocks.SPRUCE_LOG.getDefaultState());
			BlockState leaf = Blocks.SPRUCE_LEAVES.getDefaultState().with(LeavesBlock.PERSISTENT, true);
			for (int layer = 0; layer < th - 1; layer++) {
				int y = th + 1 - layer; int rad = layer == 0 ? 0 : 1 + (layer / 2) % 3; if (layer > th - 3) rad = 0;
				rad = Math.min(2, rad);
				for (int dx = -rad; dx <= rad; dx++) for (int dz = -rad; dz <= rad; dz++) {
					if (Math.abs(dx) + Math.abs(dz) > rad + (rad == 2 ? 0 : 1)) continue;
					BlockPos p = base.add(dx, y - 1, dz);
					if (world.getBlockState(p).isAir()) set(p, leaf);
				}
			}
			set(base.up(th + 1), leaf);
			set(base.up(th + 2), Blocks.SNOW.getDefaultState());
		}

		void queueBiomes() {
			int y0 = refY - 4;
			for (int x = origin.getX() + X0; x <= origin.getX() + X1; x += 32)
				for (int z = origin.getZ() + Z0; z <= origin.getZ() + Z1; z += 32)
					for (int y = y0; y < y0 + 96; y += 32)
						biomeCmds.add("fillbiome " + x + " " + y + " " + z + " " + (x + 31) + " " + (y + 31) + " " + (z + 31) + " minecraft:snowy_taiga");
		}

		void finish() {
			world.setTimeOfDay(11800);   // evening: low sun, long shadows; the mission runs from sunset into last light
			server.getGameRules().get(net.minecraft.world.GameRules.DO_DAYLIGHT_CYCLE).set(false, server);
			server.getGameRules().get(net.minecraft.world.GameRules.DO_WEATHER_CYCLE).set(false, server);
			world.setWeather(0, 1_000_000, true, false);   // snowfall (the biome is snowy), no thunder
			var p = src.getPlayer();
			if (p != null) { int h = heightAt(0, 0); p.teleport(world, origin.getX() + 0.5, refY + h + 1, origin.getZ() + 0.5, p.getYaw(), 0); }
			src.sendFeedback(() -> Text.literal("Stage ready. Landing clearing A is here. Overlook B is 95 east, 15 north. The ruined hut is 90 east, 55 south."), false);
		}
	}
}
