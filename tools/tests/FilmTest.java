import com.daver.scp.acting.Direction;
import com.daver.scp.film.CabinLayout;
import com.daver.scp.film.ShotMath;
import com.daver.scp.film.ShotMath.Vec;

/** Every directed shot, checked without the game: camera inside the cabin, never in a head, the subject in frame and unobstructed. */
public class FilmTest {
	static int failed = 0, passed = 0;
	static void check(boolean ok, String what) { if (ok) passed++; else { failed++; System.out.println("FAIL: " + what); } }

	/** Degrees right/up of the middle of the picture. */
	static double[] angles(ShotMath.Cam c, Vec p) {
		Vec f = c.look().sub(c.pos()).norm(), r = new Vec(-f.z(), 0, f.x()).norm(), u = r.cross(f).norm(), d = p.sub(c.pos());
		double z = d.dot(f); if (z <= 0) return new double[] {180, 180};
		return new double[] {Math.toDegrees(Math.atan2(d.dot(r), z)), Math.toDegrees(Math.atan2(d.dot(u), z))};
	}
	static double toSegment(Vec p, Vec a, Vec b) {
		Vec ab = b.sub(a); double t = Math.max(0, Math.min(1, p.sub(a).dot(ab) / ab.dot(ab)));
		return p.sub(a.add(ab.scale(t))).len();
	}

	public static void main(String[] args) {
		int shots = 0;
		java.util.List<String[]> all = new java.util.ArrayList<>();
		for (String key : Direction.keys()) {
			all.add(new String[] {key, Direction.of(key).shot()});
			double last = 0;
			for (Direction.Cut c : Direction.of(key).cuts()) { check(c.at() - last >= 1.0, "cuts at least a second apart: " + key); last = c.at(); all.add(new String[] {key, c.shot()}); }
		}
		for (String[] one : all) {
			String key = one[0], spec = one[1];
			if (spec.equals("pov")) continue;
			shots++;
			String[] part = spec.split(":");
			for (int facing = -1; facing < 5; facing++) for (double t : new double[] {0, 2.5, 8}) {
				if (facing >= 0 && (!(part[0].equals("cu") || part[0].equals("mcu")) || Direction.number(part[1]) == facing)) continue;
				ShotMath.Cam c = facing < 0 ? ShotMath.shot(spec, t) : ShotMath.shot(spec, t, CabinLayout.head(facing));
				String at = spec + (facing < 0 ? "" : " facing " + facing) + " at " + t + " s (" + key.substring(0, Math.min(30, key.length())) + ")";
				check(c != null, "known shot " + at);
				if (c == null) continue;
				check(CabinLayout.inside(c.pos()), "camera inside the cabin: " + at + " " + c.pos());
				for (int who = 0; who < 5; who++) check(c.pos().sub(CabinLayout.head(who)).len() > 0.55, "camera not in a head (" + who + "): " + at);
				int[] subjects; int foreground = -1;
				if (part[0].equals("cu") || part[0].equals("mcu")) subjects = new int[] {Direction.number(part[1])};
				else if (part[0].equals("ots")) { foreground = Direction.number(part[1]); subjects = new int[] {Direction.number(part[2])}; }
				else if (part[0].equals("two")) subjects = new int[] {Direction.number(part[1]), Direction.number(part[2])};
				else subjects = new int[] {0, 1, 2, 3};
				double halfV = c.fov() / 2, halfH = Math.toDegrees(Math.atan(Math.tan(Math.toRadians(halfV)) * 16 / 9));
				for (int s : subjects) {
					double[] a = angles(c, CabinLayout.head(s));
					check(Math.abs(a[0]) < halfH * (part[0].startsWith("wide") ? 0.95 : 0.7), "subject " + s + " framed sideways (" + Math.round(a[0]) + " of " + Math.round(halfH) + "): " + at);
					check(Math.abs(a[1]) < halfV * 0.55, "subject " + s + " not cut by the black bars (" + Math.round(a[1]) + " of " + Math.round(halfV) + "): " + at);
					for (int other = 0; other < 5; other++) {
						if (other == s || (part[0].startsWith("wide")) || (part[0].equals("two") && (other == subjects[0] || other == subjects[1]))) continue;
						double clear = toSegment(CabinLayout.head(other), c.pos(), CabinLayout.head(s));
						check(clear > 0.42, "nobody's head in front of " + s + " (" + other + " is " + String.format("%.2f", clear) + "): " + at);
					}
				}
				if (!part[0].startsWith("wide")) for (int s : subjects) {   // the top of the helmet (0.46 above the face) stays under the black bar
					double[] top = angles(c, CabinLayout.head(s).add(0, 0.46, 0));
					check(Math.toRadians(top[1]) < Math.atan(Math.tan(Math.toRadians(halfV)) * 0.745), "helmet not cut off: " + at);
				}
				if (part[0].equals("cu")) {   // head and shoulders: the helmeted head (0.62 blocks) fills 35-70 percent of the picture height
					double d = c.pos().sub(CabinLayout.head(subjects[0])).len(), visible = 2 * d * Math.tan(Math.toRadians(halfV)) * 0.745;
					check(0.62 / visible > 0.35 && 0.62 / visible < 0.72, "close-up size " + String.format("%.2f", 0.62 / visible) + ": " + at);
				}
				if (foreground >= 0) {
					double[] a = angles(c, CabinLayout.head(foreground));
					check(Math.abs(a[0]) > halfH * 0.5 && Math.abs(a[0]) < halfH * 1.18 && c.pos().sub(CabinLayout.head(foreground)).len() > 1.15, "the listener sits at the edge of the over-shoulder shot (" + Math.round(a[0]) + " of " + Math.round(halfH) + "): " + at);
				}
			}
		}
		check(shots > 35, "most lines have their own camera: " + shots);
		System.out.println(passed + " passed, " + failed + " failed");
		System.exit(failed == 0 ? 0 : 1);
	}
}
