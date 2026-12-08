import com.daver.scp.world.MountainHeight;

/** Compares the old (noise) and new (true-height ramp) snow-layer rules on the slope below the ridge: how bumpy the walked surface is. */
public class SnowCheck {
	static int mode = 0;   // 0 old, 1 ramp on rounded ground, 2 ground rounded down + ramp up to 7
	static int base(int x, int z) { double hd = MountainHeight.height(x, z); return mode == 2 && !rockAt(x, z) ? (int) Math.floor(hd) : (int) Math.round(hd); }
	static boolean rockAt(int x, int z) { return false; }
	static int layers(int x, int z, boolean ramp) {
		double hd = MountainHeight.height(x, z);
		int h = base(x, z);
		double slope = MountainHeight.slope(x, z);
		double curv = hd - 0.25 * (MountainHeight.height(x + 6, z) + MountainHeight.height(x - 6, z) + MountainHeight.height(x, z + 6) + MountainHeight.height(x, z - 6));
		double pathD = MountainHeight.pathDistance(x, z);
		boolean walkway = pathD < 6.5 || Math.hypot(x, z) < 22 || Math.hypot(x - 93, z + 12) < 14 || Math.hypot(x - 96, z - 18) < 13;
		boolean path = pathD < 1.9 && slope < 0.8 && h > 120 && h < 190;
		double rockPatch = MountainHeight.fbm(x / 15.0, z / 15.0, 2, 9);
		boolean rockTop = !walkway && (slope >= 1.55 || (curv > 1.8 && slope > 0.7) || (rockPatch > 0.42 && slope > 0.9));
		double stripe = Math.sin((x * 0.8 + z * 0.35) / 5.5 + MountainHeight.perlin(x / 28.0, z / 28.0, 5) * 4);
		boolean ice = !walkway && !rockTop && h < 560 && slope < 1.1 && (stripe > 0.86 || MountainHeight.fbm(x / 11.0, z / 11.0, 2, 17) > 0.5);
		if (rockTop || ice || path || h <= 100 || slope >= 1.3) return 0;
		double n = MountainHeight.fbm(x / 9.0, z / 9.0, 2, 41) + MountainHeight.fbm(x / 31.0, z / 31.0, 2, 43) * 0.8;
		int l;
		if (!ramp) l = (int) Math.round(Math.max(0, n * 3.2 + (curv < -0.8 ? 2.0 : 0) + (walkway ? -1.2 : 0.4)));
		else {
			int r = (int) Math.round(Math.max(0, hd - h) * 8);
			l = mode == 2 || mode == 3 ? r : r + (curv < -0.8 ? 1 : 0) + (n > 0.45 ? 1 : 0);
			if (mode == 2) return Math.min(l, 7);
		}
		return Math.min(l, walkway ? 2 : 4);
	}
	static double surf(int x, int z, boolean ramp) { int l = layers(x, z, ramp); return base(x, z) + 1 + (l > 0 ? (l - 1) / 8.0 : 0) + (l > 0 ? 1 / 8.0 : 0); }
	public static void main(String[] a) {
		for (int m = 0; m <= 3; m++) { mode = m; boolean ramp = m > 0;
			double err = 0, jag = 0; int n = 0, teeth = 0, steps = 0;
			for (int x = 84; x <= 110; x++) for (int z = -10; z <= 22; z++) {
				double s = surf(x, z, ramp), truth = MountainHeight.height(x, z) + 1;
				err += Math.abs(s - truth);
				double sx = surf(x + 1, z, ramp), sz = surf(x, z + 1, ramp), sx0 = surf(x - 1, z, ramp);
				jag += Math.abs(sx - 2 * s + sx0);
				if ((sx - s) * (s - sx0) < 0 && Math.abs(sx - s) > 0.1 && Math.abs(s - sx0) > 0.1) teeth++;
				if (Math.abs(sx - s) > 0.6) steps++;
				n++;
			}
			System.out.printf(java.util.Locale.ROOT, "%-28s off true slope %.2f, jaggedness %.2f, saw-teeth %d, steps too tall to walk %d (of %d)%n",
				m == 0 ? "OLD noise layers" : m == 1 ? "ramp on rounded ground" : m == 2 ? "ground down + ramp to 7/8" : "ramp, no drift", err / n, jag / n, teeth, steps, n);
		}
	}
}
