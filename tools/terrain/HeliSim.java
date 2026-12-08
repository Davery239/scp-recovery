import com.daver.scp.world.MountainHeight;

/**
 * Offline flight simulation of the opening helicopter. A point-mass helicopter is steered towards a moving target on a planned route:
 * thrust is a lagged acceleration (the rotor takes time to tilt and spool), limited by what a helicopter can do, with drag, and a
 * look-ahead that lifts it over rising ground. The result is printed as keyframes (t, east, up from the clearing, south) for Opening.java.
 * Coordinates match the cinematic: east/south from the start point, up measured from the landing clearing.
 */
public class HeliSim {
	static final double MARGIN = 16;
	static final double BASE = MountainHeight.ST + 2;
	static double ground(double x, double z) { return MountainHeight.height(x, z) - BASE; }

	// planned route (t, east, up, south): the intent, not the final motion
	static final double[][] ROUTE = {{0, 70, 95, -260}, {12, 58, 84, -190}, {20, 50, 70, -138}, {24, 48, 58, -100}, {28, 56, 38, -30}, {31, 68, 32, 8},
		{37, 92, 28, 44}, {44, 62, 25, 52}, {50, 32, 22, 46}, {57, 16, 19, 36}, {65, 14, 16, 22}, {73, 9, 14, 12}, {80, 4, 12, 6}, {86, 2, 11, 3}};

	static double[] route(double t) {
		int n = ROUTE.length;
		if (t <= ROUTE[0][0]) return new double[] {ROUTE[0][1], ROUTE[0][2], ROUTE[0][3]};
		if (t >= ROUTE[n - 1][0]) return new double[] {ROUTE[n - 1][1], ROUTE[n - 1][2], ROUTE[n - 1][3]};
		int i = 0; while (i < n - 2 && t > ROUTE[i + 1][0]) i++;
		double[] p0 = ROUTE[Math.max(i - 1, 0)], p1 = ROUTE[i], p2 = ROUTE[i + 1], p3 = ROUTE[Math.min(i + 2, n - 1)];
		double f = (t - p1[0]) / (p2[0] - p1[0]);
		double[] r = new double[3];
		for (int k = 0; k < 3; k++) {
			double a = p0[k + 1], b = p1[k + 1], c = p2[k + 1], d = p3[k + 1];
			r[k] = 0.5 * ((2 * b) + (-a + c) * f + (2 * a - 5 * b + 4 * c - d) * f * f + (-a + 3 * b - 3 * c + d) * f * f * f);
		}
		return r;
	}

	public static void main(String[] args) {
		double dt = 0.02;
		double[] p = route(0);               // east, up, south
		double[] v = {(route(1)[0] - p[0]), (route(1)[1] - p[1]), (route(1)[2] - p[2])};
		double[] a = {0, 0, 0};
		double minClear = 1e9, minWall = 1e9, maxSp = 0, maxBank = 0, maxPitch = 0, maxClimb = 0, maxDescent = 0;
		StringBuilder out = new StringBuilder();
		StringBuilder trace = new StringBuilder();
		int step = 0;
		for (double t = 0; t <= 86.0001; t += dt, step++) {
			// look-ahead: highest ground in front (5 s along the velocity plus a margin to the sides)
			double floor = -1e9;
			for (double la = 0; la <= 6; la += 0.5) for (double side = -14; side <= 14; side += 7) {
				double sp = Math.hypot(v[0], v[2]) + 1e-6;
				double fx = v[0] / sp, fz = v[2] / sp;
				double gx = p[0] + fx * sp * la - fz * side, gz = p[2] + fz * sp * la + fx * side;
				floor = Math.max(floor, ground(gx, gz) + MARGIN);
			}
			double[] g = route(t + 1.3), g0 = route(t + 1.31);
			double tx = g[0], ty = Math.max(g[1], floor), tz = g[2];
			double[] gv = {(g0[0] - g[0]) / 0.01, 0, (g0[2] - g[2]) / 0.01};
			gv[1] = (g0[1] - g[1]) / 0.01;
			double[] cmd = {0.8 * (tx - p[0]) + 1.7 * (gv[0] - v[0]), 0.8 * (ty - p[1]) + 1.7 * (gv[1] - v[1]), 0.8 * (tz - p[2]) + 1.7 * (gv[2] - v[2])};
			// what the machine can do
			double h = Math.hypot(cmd[0], cmd[2]); if (h > 4.5) { cmd[0] *= 4.5 / h; cmd[2] *= 4.5 / h; }
			cmd[1] = Math.max(-1.8, Math.min(2.5, cmd[1]));
			for (int k = 0; k < 3; k++) a[k] += (cmd[k] - a[k]) * Math.min(1, dt / 0.55);   // the rotor takes time to tilt and spool
			for (int k = 0; k < 3; k++) v[k] += (a[k] - 0.04 * v[k]) * dt;
			v[1] = Math.max(-4.5, Math.min(3.5, v[1]));
			double hs = Math.hypot(v[0], v[2]); if (hs > 38) { v[0] *= 38 / hs; v[2] *= 38 / hs; }
			for (int k = 0; k < 3; k++) p[k] += v[k] * dt;
			// stats
			double clear = p[1] - ground(p[0], p[2]);
			minClear = Math.min(minClear, clear);
			for (double ang = 0; ang < 360; ang += 20) for (double r = 8; r <= 40; r += 8) {
				double gx = p[0] + r * Math.cos(Math.toRadians(ang)), gz = p[2] + r * Math.sin(Math.toRadians(ang));
				double dy = p[1] - ground(gx, gz);
				minWall = Math.min(minWall, Math.hypot(r, Math.max(0, dy)) * (dy < 0 ? 0.0 : 1.0) + (dy < 0 ? 0 : 0));
			}
			double speed = Math.hypot(v[0], v[2]);
			maxSp = Math.max(maxSp, speed); maxClimb = Math.max(maxClimb, v[1]); maxDescent = Math.min(maxDescent, v[1]);
			double fwdAcc = hs > 0.5 ? (a[0] * v[0] + a[2] * v[2]) / hs : 0, latAcc = hs > 0.5 ? (a[0] * -v[2] + a[2] * v[0]) / hs : 0;
			maxPitch = Math.max(maxPitch, Math.toDegrees(Math.atan(Math.abs(fwdAcc) / 9.8)));
			maxBank = Math.max(maxBank, Math.toDegrees(Math.atan(Math.abs(latAcc) / 9.8)));
			if (step % 50 == 0) {   // every 1 s
				out.append(String.format(java.util.Locale.ROOT, "{%.0f, %.1f, %.1f, %.1f},%s", t, p[0], p[1], p[2], ((int) t % 4 == 3) ? "\n" : " "));
				trace.append(String.format(java.util.Locale.ROOT, "t=%4.0f pos(%6.1f,%6.1f,%6.1f) speed %4.1f vy %5.1f clearance %5.1f%n", t, p[0], p[1], p[2], speed, v[1], clear));
			}
		}
		System.out.println(trace);
		System.out.printf(java.util.Locale.ROOT, "min height above ground under it: %.1f%nmax speed %.1f blocks/s, max climb %.1f, max descent %.1f%nmax bank %.1f deg, max pitch %.1f deg%n", minClear, maxSp, maxClimb, maxDescent, maxBank, maxPitch);
		System.out.println("KEYS");
		System.out.println(out);
	}
}
