import com.daver.scp.world.MountainHeight;

/** Checks the incident's character shots against the real mountain: camera height above ground, raise needed for a clear view, distance. */
public class IncidentCheck {
	static double top(double x, double z) { return Math.floor(MountainHeight.height(x, z)) + 1; }   // feet height on the surface block
	static boolean clear(double ax, double ay, double az, double bx, double by, double bz) {
		int n = 200;
		for (int i = 1; i < n; i++) {
			double f = i / (double) n, x = ax + (bx - ax) * f, y = ay + (by - ay) * f, z = az + (bz - az) * f;
			if (y < top(x, z) - 0.05) return false;
		}
		return true;
	}
	/** Where everyone stands in the Phase 4 incident (local x, z; see Climax): Team B at their marks by the hut, 096 sitting by the wall. */
	static double[] pos(String n) {
		double x, z;
		switch (n) {
			case "tommo" -> { x = 99.6; z = 9.1; } case "captain" -> { x = 91; z = 5; } case "dana" -> { x = 98; z = 8; }
			case "scp" -> { x = 96; z = 19; } case "player" -> { x = 95; z = -15; } case "walker" -> { x = 93.3; z = -14.1; }
			case "tommo_mid" -> { x = 97.5; z = -2; } case "tommo_late" -> { x = 95.8; z = -9; }
			case "scp_dana" -> { x = 98; z = 10; } case "scp_captain" -> { x = 92.5; z = 6.5; } case "scp_chase" -> { x = 98.5; z = 4; }
			default -> throw new RuntimeException(n);
		}
		return new double[] {x, top(x, z), z};
	}
	static void shot(String label, String subj, String target, double yaw, double dist, double up, double side, double lookUp, double[] subjOverride) {
		double[] s = subjOverride != null ? subjOverride : pos(subj);
		double[] tg = target == null ? null : pos(target);
		double heading = tg != null ? Math.toDegrees(Math.atan2(-(tg[0] - s[0]), tg[2] - s[2])) : yaw;
		double hr = Math.toRadians(heading), fx = -Math.sin(hr), fz = Math.cos(hr), rx = -Math.cos(hr), rz = -Math.sin(hr);
		double cx = s[0] - fx * dist + rx * side, cz = s[2] - fz * dist + rz * side, cy = s[1] + up;
		double[] look = tg != null ? tg : s;
		double lx = look[0], ly = look[1] + lookUp, lz = look[2];
		double raise = 0;
		for (int i = 0; i < 6 && !clear(cx, cy + raise, cz, lx, ly, lz); i++) raise += 1.5;
		boolean ok = clear(cx, cy + raise, cz, lx, ly, lz);
		double g = top(cx, cz);
		System.out.printf(java.util.Locale.ROOT, "%-34s cam (%5.1f,%5.1f,%5.1f)  %4.1f above ground  raised %3.1f  view %s  %4.1f blocks to what it films%n",
			label, cx, cy + raise, cz, cy + raise - g, raise, ok ? "clear  " : "BLOCKED", Math.sqrt((lx - cx) * (lx - cx) + (ly - cy - raise) * (ly - cy - raise) + (lz - cz) * (lz - cz)));
	}
	public static void main(String[] a) {
		double base = MountainHeight.ST + 2;
		for (String n : new String[] {"player", "tommo", "captain", "dana", "scp"}) { double[] p = pos(n); System.out.printf(java.util.Locale.ROOT, "%-8s stands at (%3.0f, %5.1f, %3.0f)%n", n, p[0], p[1], p[2]); }
		System.out.println();
		shot(" 1  0-4   over Tommo to 096", "tommo", "scp", 0, 2.4, 1.75, 0.7, 1.0, null);
		shot(" 2  4-8   over Captain to 096", "captain", "scp", 0, 2.2, 1.8, -0.8, 1.4, null);
		shot(" 3  8-11  low on 096 (running)", "scp", null, 150, 7, 0.7, 0, 1.3, pos("scp_dana"));
		shot(" 4 11-14  over Dana to 096", "dana", "scp_dana", 0, 2.2, 1.7, 0.6, 1.3, null);
		shot(" 5 14-17  096 at Dana", "scp", null, 150, 7, 1.7, 0, 1.2, pos("scp_dana"));
		shot(" 6 17-20  wide flank on 096", "scp", null, -90, 13, 1.6, 0, 1.3, pos("scp_captain"));
		shot(" 7 20-23  side on the Captain", "captain", null, 90, 6, 1.5, 0, 1.0, null);
		shot(" 8 23-28  ahead of Tommo, uphill", "tommo", null, 0, 6, 1.8, 0, 1.2, pos("tommo_mid"));
		shot(" 9 28-31  096 chasing", "scp", null, -120, 6.5, 1.5, 0, 1.2, pos("scp_chase"));
		shot("10 31-35  over Walker to Tommo", "walker", "tommo_late", 0, 1.4, 1.65, 0.6, 1.2, null);
		shot("11 35-40  player's eye to 096", "player", "scp_chase", 0, 0, 1.62, 0, 1.0, null);
		System.out.println(); System.out.println("angle scan (yaw = direction the camera looks)");
		String[][] subs = {{"scp at Dana", "scp_dana", "7", "1.7"}, {"scp chasing", "scp_chase", "6.5", "1.5"}, {"captain", "captain", "6", "1.5"}, {"scp at Captain wide", "scp_captain", "12", "1.6"}, {"tommo running", "tommo_mid", "6", "1.8"}};
		for (String[] q : subs) for (int yaw = -180; yaw < 180; yaw += 30)
			shot(q[0] + " yaw " + yaw, q[1], null, yaw, Double.parseDouble(q[2]), Double.parseDouble(q[3]), 0, 1.2, null);
	}
}
