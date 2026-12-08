import java.nio.file.*;
import java.util.*;
import java.util.regex.*;

/** Replays the cutscene's heading and tilt logic over the baked flight and reports how the helicopter would turn, bank and pitch. */
public class HeliLook {
	static double[][] K;   // t, east, up, south
	static double sp(double a, double b, double c, double d, double f) { return 0.5 * ((2 * b) + (-a + c) * f + (2 * a - 5 * b + 4 * c - d) * f * f + (-a + 3 * b - 3 * c + d) * f * f * f); }
	static double[] key(double t) {
		int n = K.length, i = 0;
		while (i < n - 2 && t > K[i + 1][0]) i++;
		double[] p0 = K[Math.max(i - 1, 0)], p1 = K[i], p2 = K[Math.min(i + 1, n - 1)], p3 = K[Math.min(i + 2, n - 1)];
		double span = p2[0] - p1[0], f = span <= 0 ? 1 : Math.max(0, Math.min(1, (t - p1[0]) / span));
		return new double[] {sp(p0[1], p1[1], p2[1], p3[1], f), sp(p0[2], p1[2], p2[2], p3[2], f), sp(p0[3], p1[3], p2[3], p3[3], f)};
	}
	static double[] xz(double t) { double[] k = key(Math.max(0, t)); return new double[] {k[0], k[2]}; }
	static double[] vel(double t) { double[] a = xz(t - 0.3), b = xz(t + 0.3); return new double[] {(b[0] - a[0]) / 0.6, (b[1] - a[1]) / 0.6}; }
	static double wrap(double d) { d %= 360; if (d >= 180) d -= 360; if (d < -180) d += 360; return d; }
	static double clamp(double v, double lo, double hi) { return Math.max(lo, Math.min(hi, v)); }

	public static void main(String[] a) throws Exception {
		List<double[]> ks = new ArrayList<>();
		Matcher m = Pattern.compile("\\{(\\d+), ([-\\d.]+), ([-\\d.]+), ([-\\d.]+)\\}").matcher(Files.readString(Path.of(a[0])).split("KEYS")[1]);
		while (m.find()) ks.add(new double[] {Double.parseDouble(m.group(1)), Double.parseDouble(m.group(2)), Double.parseDouble(m.group(3)), Double.parseDouble(m.group(4))});
		K = ks.toArray(new double[0][]);
		double yaw = Double.NaN, roll = 0, pitch = 0, last = Double.NaN, maxRoll = 0, minRoll = 0, maxPitch = -99, minPitch = 99, maxRate = 0, prevYaw = Double.NaN;
		double dtF = 1.0 / 60;
		for (double t = 0; t <= 80; t += dtF) {
			double dt = Double.isNaN(last) ? 0 : clamp(t - last, 0, 0.1); last = t;
			double[] v = vel(t); double speed = Math.hypot(v[0], v[1]);
			double[] far = vel(t + 0.8), near = vel(t - 0.8);
			double hx = (v[0] + far[0]) * 0.5, hz = (v[1] + far[1]) * 0.5;
			double target = Math.hypot(hx, hz) > 1.5 ? Math.toDegrees(Math.atan2(-hx, hz)) : (Double.isNaN(yaw) ? Math.toDegrees(Math.atan2(-v[0], v[1])) : yaw);
			if (Double.isNaN(yaw)) yaw = target;
			double turn = wrap(target - yaw), maxTurn = 50 * dt;
			yaw += clamp(turn * Math.min(1, dt * 2.2), -maxTurn, maxTurn);
			double[] fa = vel(t + 1.2), na = vel(t - 1.2); double ax = (fa[0] - na[0]) / 2.4, az = (fa[1] - na[1]) / 2.4, yr = Math.toRadians(yaw);
			double fx = -Math.sin(yr), fz = Math.cos(yr), rx = -Math.cos(yr), rz = -Math.sin(yr);
			double aR = ax * rx + az * rz, aF = ax * fx + az * fz, err = wrap(target - yaw);
			double rT = clamp(Math.toDegrees(Math.atan(aR / 10.0)) * 1.5 + Math.min(1, speed / 6) * clamp(err * 0.25, -8, 8), -26, 26);
			double pT = clamp(-Math.toDegrees(Math.atan(aF / 10.0)) * 1.2 - Math.min(speed, 24) * 0.3, -16, 10);
			double e = Math.min(1, dt * 2.5); roll += (rT - roll) * e; pitch += (pT - pitch) * e;
			if (!Double.isNaN(prevYaw) && dt > 0) maxRate = Math.max(maxRate, Math.abs(wrap(yaw - prevYaw)) / dt);
			prevYaw = yaw;
			maxRoll = Math.max(maxRoll, roll); minRoll = Math.min(minRoll, roll); maxPitch = Math.max(maxPitch, pitch); minPitch = Math.min(minPitch, pitch);
			if (Math.abs(t - Math.round(t / 4) * 4) < dtF / 2 && t > 0)
				System.out.printf(java.util.Locale.ROOT, "t=%4.0f  heading %6.1f  speed %5.1f  roll %6.1f  pitch %6.1f%n", t, wrap(yaw), speed, roll, pitch);
		}
		System.out.printf(java.util.Locale.ROOT, "roll range %.1f .. %.1f deg, pitch range %.1f .. %.1f deg, fastest turn %.1f deg/s%n", minRoll, maxRoll, minPitch, maxPitch, maxRate);
	}
}
