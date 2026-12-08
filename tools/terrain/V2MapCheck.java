import com.daver.scp.world.MountainHeight;
import java.util.ArrayList;
import java.util.List;

/**
 * Checks the Mission 1 v2 map (drop zone, gully, hikers' camp, hiding rocks) against the rules in the plan
 * (docs/superpowers/plans/2026-11-27-mission-1-v2.md, Task 2.1). Exits 0 when every check passes.
 * Run: java -cp "build/classes/java/main;tools/terrain/out/cls" V2MapCheck
 */
public class V2MapCheck {
	static final List<String> fails = new ArrayList<>();
	static double h(double x, double z) { return MountainHeight.height(x, z); }
	static void fail(String s) { fails.add(s); }

	/** Max minus min height within radius r of (x, z), sampled every block. */
	static double range(double x, double z, double r) {
		double lo = 1e9, hi = -1e9;
		for (double dx = -r; dx <= r; dx++) for (double dz = -r; dz <= r; dz++) {
			if (dx * dx + dz * dz > r * r) continue;
			double v = h(x + dx, z + dz); lo = Math.min(lo, v); hi = Math.max(hi, v);
		}
		return hi - lo;
	}

	static final java.util.HashMap<Long, Integer> TOPS = new java.util.HashMap<>();
	/** The y a player stands at in the column (x, z). */
	static int top(double x, double z) {
		long k = ((long) Math.floor(x) << 32) ^ ((long) Math.floor(z) & 0xffffffffL);
		return TOPS.computeIfAbsent(k, n -> (int) Math.floor(h(Math.floor(x), Math.floor(z))) + 1);
	}

	/** Whether the straight line from the eye to the point stays above the ground. */
	static boolean sees(double ex, double ey, double ez, double tx, double ty, double tz) {
		double d = Math.hypot(tx - ex, tz - ez);
		for (double s = 0.3; s < d - 0.5; s += 0.1) { double f = s / d; if (ey + (ty - ey) * f < top(ex + (tx - ex) * f, ez + (tz - ez) * f) + 0.15) return false; }
		return true;
	}

	/** Points along the gully every `step` blocks: {x, z, pathY, distance, dirX, dirZ}. */
	static List<double[]> samples(double step) {
		double[][] p = MountainHeight.PATH_GULLY; double[] y = MountainHeight.PATH_GULLY_Y;
		List<double[]> out = new ArrayList<>(); double dist = 0;
		for (int i = 0; i + 1 < p.length; i++) {
			double dx = p[i + 1][0] - p[i][0], dz = p[i + 1][1] - p[i][1], len = Math.hypot(dx, dz);
			for (double s = 0; s < len; s += step) {
				double f = s / len;
				out.add(new double[] {p[i][0] + dx * f, p[i][1] + dz * f, y[i] + (y[i + 1] - y[i]) * f, dist + s, dx / len, dz / len});
			}
			dist += len;
		}
		double[] last = p[p.length - 1];
		out.add(new double[] {last[0], last[1], y[y.length - 1], dist, 0, 0});
		return out;
	}

	/** The point `d` blocks from v towards w (clamped to w). */
	static double[] toward(double[] v, double[] w, double d) {
		double l = Math.hypot(w[0] - v[0], w[1] - v[1]), f = Math.min(1, d / l);
		return new double[] {v[0] + (w[0] - v[0]) * f, v[1] + (w[1] - v[1]) * f};
	}

	public static void main(String[] a) {
		double ST = MountainHeight.ST;
		double[] dz = MountainHeight.DROP_ZONE, camp = MountainHeight.CAMP;
		double[][] gully = MountainHeight.PATH_GULLY;

		// drop zone
		if (range(dz[0], dz[1], 18) > 2) fail(String.format("drop_zone_flat: range %.1f > 2", range(dz[0], dz[1], 18)));
		if (ST - h(dz[0], dz[1]) < 100) fail(String.format("drop_zone_in_valley: only %.0f below ST", ST - h(dz[0], dz[1])));

		// gully ends
		if (Math.hypot(gully[0][0] - dz[0], gully[0][1] - dz[1]) > 25) fail("gully_connects: start is more than 25 blocks from the drop zone");
		double[] end = gully[gully.length - 1];
		if (Math.hypot(end[0] - 93, end[1] + 12) > 20) fail("gully_connects: end is more than 20 blocks from the overwatch rock (93,-12)");

		List<double[]> s = samples(0.5);
		double length = s.get(s.size() - 1)[3];
		if (length < 500 || length > 700) fail(String.format("gully_length: %.0f not in 500..700", length));

		// walkable: 1-block steps and 10-block grade, sides level
		int badStep = 0, badGrade = 0, badSide = 0; String firstStep = null, firstGrade = null, firstSide = null;
		for (int i = 0; i + 2 < s.size(); i++) {
			double[] p = s.get(i), q = s.get(i + 2);   // 1 block apart
			double d = Math.abs(h(q[0], q[1]) - h(p[0], p[1]));
			if (d > 1.0) { badStep++; if (firstStep == null) firstStep = String.format("at %.0f blocks (%.0f,%.0f): %.2f", p[3], p[0], p[1], d); }
			if (i + 20 < s.size()) {
				double[] r = s.get(i + 20);
				double g = Math.abs(h(r[0], r[1]) - h(p[0], p[1])) / 10.0;
				if (g > 0.35) { badGrade++; if (firstGrade == null) firstGrade = String.format("at %.0f blocks (%.0f,%.0f): %.2f", p[3], p[0], p[1], g); }
			}
			double here = h(p[0], p[1]);
			double nx = -p[5], nz = p[4];   // sideways
			for (int side = -1; side <= 1; side += 2) {
				double v = h(p[0] + nx * 2.5 * side, p[1] + nz * 2.5 * side);
				if (Math.abs(v - here) > 1.5) { badSide++; if (System.getenv("V2DEBUG") != null) System.out.printf("side at %.0f (%.0f,%.0f) %.2f%n", p[3], p[0], p[1], Math.abs(v - here)); if (firstSide == null) firstSide = String.format("at %.0f blocks (%.0f,%.0f): %.2f", p[3], p[0], p[1], Math.abs(v - here)); break; }
			}
		}
		if (badStep > 0) fail("gully_walkable (1-block steps > 1.0): " + badStep + " samples, first " + firstStep);
		if (badGrade > 0) fail("gully_walkable (10-block grade > 0.35): " + badGrade + " samples, first " + firstGrade);
		if (badSide > 0) fail("gully_wide (side 2.5 blocks off by > 1.5): " + badSide + " samples, first " + firstSide);

		// real blocks along the centre line, and cutting each corner (from 8 blocks before a bend to 8 blocks after, as a player
		// walking naturally does): neighbouring half-block samples differ by at most one block
		double[][] gp = MountainHeight.PATH_GULLY;
		int bad2 = 0; String firstBad = null;
		for (int i = 1; i + 1 < gp.length; i++) {
			double[] v = gp[i];
			for (double cut : new double[] {4, 8}) {
				double[] a0 = toward(v, gp[i - 1], cut), b0 = toward(v, gp[i + 1], cut);
				double len = Math.hypot(b0[0] - a0[0], b0[1] - a0[1]);
				int prev = Integer.MIN_VALUE;
				for (double t = 0; t <= len; t += 0.5) {
					double x = a0[0] + (b0[0] - a0[0]) * t / len, z = a0[1] + (b0[1] - a0[1]) * t / len;
					int top = (int) Math.round(h(Math.floor(x), Math.floor(z)));
					if (prev != Integer.MIN_VALUE && Math.abs(top - prev) > 1) { if (System.getenv("V2DEBUG") != null) System.out.printf("  corner %d cut %.0f (%.0f,%.0f) %d to %d%n", i, cut, x, z, prev, top); bad2++; if (firstBad == null) firstBad = String.format("bend %d at (%.0f,%.0f): %d blocks", i, x, z, top - prev); }
					prev = top;
				}
			}
		}
		if (bad2 > 0) fail("gully_corners (2+ block step cutting a bend): " + bad2 + " places, first " + firstBad);

		// camp
		if (range(camp[0], camp[1], 10) > 2) fail(String.format("camp_flat: range %.1f > 2", range(camp[0], camp[1], 10)));
		double nearest = 1e9; for (double[] p : s) nearest = Math.min(nearest, Math.hypot(p[0] - camp[0], p[1] - camp[1]));
		if (nearest > 8) fail(String.format("camp_flat: %.1f blocks from the gully (> 8)", nearest));
		double y0 = MountainHeight.PATH_GULLY_Y[0], y1 = MountainHeight.PATH_GULLY_Y[MountainHeight.PATH_GULLY_Y.length - 1];
		double frac = (h(camp[0], camp[1]) - y0) / (y1 - y0);
		if (frac < 0.35 || frac > 0.65) fail(String.format("camp_flat: at %.0f%% of the climb (needs 35..65%%)", frac * 100));

		// hiding rocks
		double[][] rocks = MountainHeight.HIDE_ROCKS;
		if (rocks.length < 3) fail("hide_rocks: only " + rocks.length);
		for (double[] r : rocks) {
			double best = 1e9; double[] at = null;
			for (double[] p : s) if (p[3] <= length / 3) { double d = Math.hypot(p[0] - r[0], p[1] - r[1]); if (d < best) { best = d; at = p; } }
			if (best > 6) fail(String.format("hide_rocks: rock at (%.0f,%.0f) is %.1f blocks from the lower third of the gully", r[0], r[1], best));
			else if (h(r[0], r[1]) - h(at[0], at[1]) < 2) fail(String.format("hide_rocks: rock at (%.0f,%.0f) only %.1f above the gully", r[0], r[1], h(r[0], r[1]) - h(at[0], at[1])));
		}

		// the practice targets: from nearly every spot the player can stand on when handed the rifle, head and body are in plain view
		List<double[]> eyes = new ArrayList<>();
		for (double x = 88; x <= 101; x++) for (double z = -19; z <= -10; z++) if (Math.hypot(x + 0.5 - 93, z + 0.5 + 13) <= 9) eyes.add(new double[] {x + 0.5, z + 0.5});
		for (double[] tg : MountainHeight.RANGE_TARGETS) {
			double tx = tg[0] + 0.5, tz = tg[1] + 0.5, base = top(tx, tz) + tg[2]; int seen = 0;
			for (double[] e : eyes) { double ey = top(e[0], e[1]) + 1.62; if (sees(e[0], ey, e[1], tx, base + 1.75, tz) && sees(e[0], ey, e[1], tx, base + 1.1, tz)) seen++; }
			if (seen < eyes.size() * 0.95) fail(String.format("targets_visible: target (%.0f,%.0f) seen from only %d of %d spots", tg[0], tg[1], seen, eyes.size()));
			double d = Math.hypot(tx - 93, tz + 13), bearing = Math.toDegrees(Math.atan2(-(tx - 93), tz + 13));
			if (d < 12 || d > 30 || Math.abs(bearing) > 40) fail(String.format("targets_in_one_view: target (%.0f,%.0f) at %.0f blocks, %.0f degrees", tg[0], tg[1], d, bearing));
		}

		// the old stage must not change
		if (range(0, 0, 9) > 2 || Math.abs(h(0, 0) - (ST + 2)) > 1) fail("old_stage_unchanged: landing clearing");
		if (Math.abs(h(93, -12) - (ST + 10)) > 1) fail(String.format("old_stage_unchanged: overwatch rock at %.1f, not ST+10", h(93, -12)));
		// the hut clearing measured 149.8 before the v2 map work (the hollow path flattens it above ST-2), so that is the baseline
		if (Math.abs(h(96, 18) - 149.8) > 0.5) fail(String.format("old_stage_unchanged: hut clearing at %.1f, baseline 149.8", h(96, 18)));

		// the squad's and 096's standing spots in the hollow, as measured before the v2 map work (top block + 1)
		int[][] spots = {{99, 3, 156}, {91, 4, 150}, {95, 6, 149}, {96, 19, 150}, {95, -15, 161}};
		for (int[] sp : spots) {
			int top = (int) Math.floor(h(sp[0], sp[1])) + 1;
			if (top != sp[2]) fail(String.format("stage_spots_unchanged: (%d,%d) stands at %d, was %d", sp[0], sp[1], top, sp[2]));
		}

		System.out.printf("gully %.0f blocks, climb %.0f (from y %.0f to %.0f), camp at %.0f%% of the climb%n", length, y1 - y0, y0, y1, frac * 100);
		if (fails.isEmpty()) { System.out.println("all map checks passed"); System.exit(0); }
		System.out.println(fails.size() + " failures:");
		for (String f : fails) System.out.println("  FAIL " + f);
		System.exit(1);
	}
}
