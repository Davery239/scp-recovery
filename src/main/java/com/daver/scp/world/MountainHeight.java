package com.daver.scp.world;

/**
 * The shape of the Mission 1 mountain. Pure maths (no Minecraft classes) so it can be previewed offline.
 *
 * World x = east, z = south. The landing clearing A is at (0,0); the walk goes to the overwatch rock B (95,-15) along a
 * ridge with a sheer drop on its north side; the hollow with the hut is south of B. Everything around rises into peaks.
 * Fixed seeds: the mountain is identical in every world.
 */
public final class MountainHeight {
	private MountainHeight() {}

	// ---- landmarks (also used by the mission) ----
	public static final double[][] PATH_A_B = {{-30, 6}, {0, 0}, {22, -6}, {45, -2}, {68, -20}, {95, -15}};
	/** The stage stands high on the mountain: everything is lifted by this many blocks so there is a long drop below it. */
	public static final double ST = 150;
	public static final double[] PATH_A_B_Y = {ST + 124 - 124, ST + 2, ST + 3, ST + 5, ST + 8, ST + 10};
	public static final double[][] PATH_B_HOLLOW = {{95, -15}, {104, 8}, {94, 30}, {90, 49}};
	public static final double[] PATH_B_HOLLOW_Y = {ST + 10, ST + 4, ST - 4, ST - 11};
	public static final double HOLLOW_X = 96, HOLLOW_Z = 30, HOLLOW_R = 40;

	// ---- Mission 1 v2: the valley drop zone, the gully up to the ridge, the hikers' camp, hiding rocks ----
	/** Where the helicopter drops the squad in the forest valley below the cliff (the storm stops it reaching the ridge). */
	public static final double[] DROP_ZONE = {50, -112};
	public static final double DROP_ZONE_Y = ST - 130;
	/** The walking route from the drop zone up to the overwatch rock: long legs along a spur and across the cliff face. */
	public static final double[][] PATH_GULLY = {{50, -112}, {20.24, -115.81}, {-27.05, -124.49}, {-75, -128}, {-82, -118}, {-84, -60}, {-74, -50}, {-23.92, -51.15}, {26, -47}, {50, -46.5}, {98.97, -43.95}, {148, -45}, {160, -36}, {156, -28}, {112, -27}, {93, -13}};
	/** Path height at each point of PATH_GULLY: an even climb from the drop zone to the overwatch rock. */
	/** Indexes of the two PATH_GULLY points that bracket the level stretch beside the camp. */
	private static final int CAMP_FROM = 8, CAMP_TO = 9;
	public static final double[] PATH_GULLY_Y = gullyHeights();
	/** The hikers' abandoned camp: a shelf beside the gully about halfway up. */
	public static final double[] CAMP = {38, -40};
	/** Rocks to hide behind in the forest near the bottom of the gully (the escape). */
	public static final double[][] HIDE_ROCKS = {{-8.3, -126.7}, {-41.3, -119.9}, {-66.5, -133.0}};

	private static double[] gullyHeights() {
		double[][] p = PATH_GULLY;
		double[] cum = new double[p.length];
		for (int i = 1; i < p.length; i++) cum[i] = cum[i - 1] + Math.hypot(p[i][0] - p[i - 1][0], p[i][1] - p[i - 1][1]);
		double[] y = new double[p.length];
		// level for the first 30 blocks (out of the drop zone) and for 24 blocks beside the hikers' camp (points CAMP_FROM and
		// CAMP_TO), an even climb everywhere else
		// (the last leg runs level onto the overwatch rock's platform)
		double total = cum[p.length - 2], flat0 = 30, c0 = cum[CAMP_FROM], c1 = cum[CAMP_TO];
		double climbLen = total - flat0 - (c1 - c0);
		for (int i = 0; i < p.length; i++) {
			double c = Math.min(cum[i], total);
			double climbed = Math.max(0, Math.min(c, c0) - flat0) + Math.max(0, c - c1);
			y[i] = DROP_ZONE_Y + (ST + 10 - DROP_ZONE_Y) * climbed / climbLen;
		}
		return y;
	}

	/** The world is 1024 blocks tall (our own dimension type), so peaks are not squashed under the vanilla 320 limit. */
	public static final int MIN_Y = -64, MAX_Y = 959;

	// ---- noise ----
	private static double hash(int x, int z, int seed) {
		long h = x * 374761393L + z * 668265263L + seed * 1442695040888963407L;
		h = (h ^ (h >>> 13)) * 1274126177L; h ^= (h >>> 16);
		return (h & 0xFFFFFF) / (double) 0x1000000;
	}
	private static double fade(double t) { return t * t * t * (t * (t * 6 - 15) + 10); }
	private static double grad(int xi, int zi, double dx, double dz, int seed) {
		double a = hash(xi, zi, seed) * Math.PI * 2;
		return Math.cos(a) * dx + Math.sin(a) * dz;
	}
	/** Smooth gradient noise, about -0.7..0.7. */
	public static double perlin(double x, double z, int seed) {
		int xi = (int) Math.floor(x), zi = (int) Math.floor(z);
		double fx = x - xi, fz = z - zi, u = fade(fx), v = fade(fz);
		double a = grad(xi, zi, fx, fz, seed), b = grad(xi + 1, zi, fx - 1, fz, seed);
		double c = grad(xi, zi + 1, fx, fz - 1, seed), d = grad(xi + 1, zi + 1, fx - 1, fz - 1, seed);
		return (a + (b - a) * u) + ((c + (d - c) * u) - (a + (b - a) * u)) * v;
	}
	public static double fbm(double x, double z, int octaves, int seed) {
		double sum = 0, amp = 1, norm = 0, f = 1;
		for (int i = 0; i < octaves; i++) { sum += amp * perlin(x * f, z * f, seed + i * 17); norm += amp; amp *= 0.5; f *= 2; }
		return sum / norm * 1.4;
	}
	/** Sharp crests: 0 in the valleys, up to about 1 on the ridge lines. */
	public static double ridged(double x, double z, int octaves, int seed) {
		double sum = 0, amp = 1, norm = 0, f = 1, weight = 1;
		for (int i = 0; i < octaves; i++) {
			double n = 1 - Math.abs(perlin(x * f, z * f, seed + i * 31) * 1.6);
			n = Math.max(0, n); n *= n;
			n *= weight; weight = Math.min(1, n * 1.6);
			sum += n * amp; norm += amp; amp *= 0.5; f *= 2.05;
		}
		return sum / norm;
	}
	public static double smooth(double t) { t = Math.max(0, Math.min(1, t)); return t * t * (3 - 2 * t); }
	public static double step(double a, double b, double x) { return smooth((x - a) / (b - a)); }

	// ---- paths ----
	/** Distance to a polyline, and the interpolated path height at the nearest point. out[0]=distance, out[1]=height. */
	private static void nearest(double x, double z, double[][] path, double[] ys, double[] out) {
		double best = 1e9, by = 0;
		for (int i = 0; i + 1 < path.length; i++) {
			double ax = path[i][0], az = path[i][1], bx = path[i + 1][0], bz = path[i + 1][1];
			double dx = bx - ax, dz = bz - az, t = ((x - ax) * dx + (z - az) * dz) / (dx * dx + dz * dz);
			t = Math.max(0, Math.min(1, t));
			double d = Math.hypot(x - (ax + t * dx), z - (az + t * dz));
			if (d < best) { best = d; by = ys[i] + (ys[i + 1] - ys[i]) * t; }
		}
		out[0] = best; out[1] = by;
	}
	/**
	 * Like nearest, but the height blends between segments that are almost equally close. At a hairpin the nearest-segment choice
	 * would flip between two legs at different heights and leave a wall a few blocks tall just inside the bend.
	 */
	private static void nearestBlended(double x, double z, double[][] path, double[] ys, double[] out) {
		int n = path.length - 1;
		double[] d = new double[n], y = new double[n];
		double best = 1e9;
		for (int i = 0; i < n; i++) {
			double ax = path[i][0], az = path[i][1], dx = path[i + 1][0] - ax, dz = path[i + 1][1] - az;
			double t = Math.max(0, Math.min(1, ((x - ax) * dx + (z - az) * dz) / (dx * dx + dz * dz)));
			d[i] = Math.hypot(x - (ax + t * dx), z - (az + t * dz));
			y[i] = ys[i] + (ys[i + 1] - ys[i]) * t;
			best = Math.min(best, d[i]);
		}
		double sum = 0, total = 0;
		for (int i = 0; i < n; i++) {
			double w = Math.exp(-(d[i] - best) * 0.9);
			if (w < 1e-4) continue;
			sum += w * y[i]; total += w;
		}
		out[0] = best; out[1] = sum / total;
	}

	/** Distance from (x,z) to the walking path (with a small wobble), used for the path surface. */
	public static double pathDistance(double x, double z) {
		double[] o1 = new double[2], o2 = new double[2];
		nearest(x, z, PATH_A_B, PATH_A_B_Y, o1);
		nearest(x, z, PATH_B_HOLLOW, PATH_B_HOLLOW_Y, o2);
		double[] o3 = new double[2];
		nearest(x, z, PATH_GULLY, PATH_GULLY_Y, o3);
		return Math.min(Math.min(o1[0], o2[0]), o3[0]) + perlin(x / 7.0, z / 7.0, 41) * 1.6;
	}
	private static double pathZ(double x) {
		double best = 1e9, bz = 0;
		for (int i = 0; i + 1 < PATH_A_B.length; i++) {
			double ax = PATH_A_B[i][0], bx = PATH_A_B[i + 1][0];
			if (x >= ax && x <= bx) { double t = (x - ax) / (bx - ax); return PATH_A_B[i][1] + (PATH_A_B[i + 1][1] - PATH_A_B[i][1]) * t; }
		}
		return x < PATH_A_B[0][0] ? PATH_A_B[0][1] : PATH_A_B[PATH_A_B.length - 1][1];
	}

	/** The three practice targets below the overwatch rock: block x, block z, wooden post height.
	 * Chosen so each is in plain view from where the player is handed the rifle (V2MapCheck targets_visible). */
	public static final double[][] RANGE_TARGETS = {{84, -2, 1}, {93, 0, 3}, {99, 1, 1}};

	// ---- the mountain ----
	/** Ground height (top solid block y) for a column. */
	public static double height(double x, double z) {
		// warp the coordinates so ridges meander
		double wx = x + 70 * perlin(x / 210.0, z / 210.0, 1);
		double wz = z + 70 * perlin(x / 210.0 + 9, z / 210.0 + 9, 2);

		// stage region: an oval saddle that is gentle inside and climbs into peaks outside it
		double north = step(-10, -70, z);   // the valley to the north is wide: its far wall is a long way off
		double ex = (x - 55) / 100.0, ez = (z - 14) / (78.0 + 80.0 * north);
		double d = Math.sqrt(ex * ex + ez * ez);
		double rise = step(0.8, 2.6, d);
		double crest = ridged(wx / 300.0, wz / 300.0, 6, 5);                 // sharp ridge lines
		double mass = 0.5 + 0.5 * fbm(wx / 520.0, wz / 520.0, 3, 11);         // which areas are the big peaks
		double ribs = ridged(wx / 75.0, wz / 75.0, 4, 23);                    // buttresses and gullies running down the slopes
		double peaks = rise * (60 + 380 * crest * (0.55 + 0.7 * mass) + 55 * ribs);
		// rolling drifts and ribs on the shelf itself, so even the 'flat' part is a slope you climb
		double base = ST + fbm(x / 46.0, z / 46.0, 4, 3) * 13 + (ridged(x / 85.0, z / 85.0, 3, 19) - 0.3) * 20;

		double h = base + peaks;

		// the hollow with the hut: a shallow bowl
		double dh = Math.hypot(x - HOLLOW_X, z - HOLLOW_Z);
		h -= 12 * step(HOLLOW_R, 6, dh) * (1 - rise);
		// the overwatch rock: a knuckle of stone standing above the ridge
		// (kept level: the squad and the player stand here side by side, so no knuckle or steps)
		double db = Math.hypot(x - 93, z + 12);
		h = h + (ST + 10 - h) * (1 - step(11, 20, db));

		// the sheer drop on the north side of the ridge walk
		double xmask = step(-110, -10, x + perlin(z / 60.0, 0.5, 33) * 25) * (1 - step(100, 200, x + perlin(z / 60.0, 7.5, 34) * 25));
		double edge = pathZ(x) - 14 + perlin(x / 45.0, 3.3, 22) * 9;
		double cliff = (135 + 30 * perlin(x / 80.0, 1.7, 23)) * step(0, 22, edge - z + perlin(x / 23.0, z / 23.0, 21) * 8) * xmask;
		h -= cliff;
		// ledges on the cliff face so it reads as rock strata and not a smooth wall
		if (cliff > 4) h += 3.2 * Math.sin(h * 0.5 + perlin(x / 11.0, z / 11.0, 8) * 3) * Math.min(1, cliff / 60.0) * (1 - step(135, 175, cliff));

		// the hut clearing in the hollow: level ground for 096 and the team
		double dk = Math.hypot(x - 96, z - 18);
		h = h + (ST - 2 - h) * (1 - step(11, 24, dk));

		// walkable corridors along the two paths
		double[] o1 = new double[2], o2 = new double[2];
		nearest(x, z, PATH_A_B, PATH_A_B_Y, o1);
		nearest(x, z, PATH_B_HOLLOW, PATH_B_HOLLOW_Y, o2);
		double[] o = o1[0] <= o2[0] ? o1 : o2;
		double w = 1 - step(2.2, 9, o[0]);
		h = h + (o[1] - h) * w;

		// Mission 1 v2 gully: where the ground is above the path it is cut as a narrow ledge; where it is below, it is filled as a
		// broad spur, so the route reads as a ledge across the cliff and a ridge running down into the valley
		double[] og = new double[2];
		nearestBlended(x, z, PATH_GULLY, PATH_GULLY_Y, og);
		if (og[0] < 40) {
			// (the broad fill only below the shelf: up on the stage it would raise the hollow where the squad stands)
			// at the bends the ledge is wider, so cutting a corner never runs into a wall of rock
			double bend = 0;
			for (int i = 1; i + 1 < PATH_GULLY.length; i++) bend = Math.max(bend, 1 - step(7, 13, Math.hypot(x - PATH_GULLY[i][0], z - PATH_GULLY[i][1])));
			double flat = 2.6 + 2.8 * bend;
			double wg = h > og[1] || og[1] > ST - 6 ? 1 - step(flat, flat + 4.4, og[0]) : 1 - step(flat, 30, og[0]);
			wg *= step(6, 14, Math.hypot(x - 93, z + 12));   // fades out onto the overwatch rock's own level platform
			h = h + (og[1] - h) * wg;
		}
		// the drop zone and the hikers' camp: level ground
		double dd = Math.hypot(x - DROP_ZONE[0], z - DROP_ZONE[1]);
		h = h + (DROP_ZONE_Y - h) * (1 - step(19, 30, dd));
		double dc = Math.hypot(x - CAMP[0], z - CAMP[1]);
		if (dc < 30) {
			double[] oc = new double[2];
			nearest(CAMP[0], CAMP[1], PATH_GULLY, PATH_GULLY_Y, oc);
			h = h + (oc[1] - h) * (1 - step(11, 18, dc));
		}
		// hiding rocks: knobs of stone beside the lower gully
		for (double[] r : HIDE_ROCKS) {
			double dr = Math.hypot(x - r[0], z - r[1]);
			if (dr < 3) h += 3.5 * (1 - step(1.0, 2.8, dr));
		}

		// landing clearing: flat so the helicopter can land
		double da = Math.hypot(x, z);
		double wa = 1 - step(9, 20, da);
		h = h + (ST + 2 - h) * wa;

		// soft ceiling so the peaks never hit the top of the world
		if (h > 700) h = 700 + (h - 700) * 0.35;
		return Math.max(MIN_Y + 8, Math.min(MAX_Y - 4, h));
	}

	public static int heightInt(int x, int z) { return (int) Math.round(height(x, z)); }

	/** Steepness: blocks of height change per block, taken over 2 blocks. */
	public static double slope(double x, double z) {
		double gx = (height(x + 1, z) - height(x - 1, z)) / 2, gz = (height(x, z + 1) - height(x, z - 1)) / 2;
		return Math.hypot(gx, gz);
	}
}
