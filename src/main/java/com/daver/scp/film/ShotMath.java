package com.daver.scp.film;

import com.daver.scp.acting.Direction;

import java.util.HashMap;
import java.util.Map;

/**
 * Turns a shot name from the direction file into a camera: "cu:NAME" close-up, "mcu:NAME" medium close-up, "ots:LISTENER:SPEAKER"
 * over the shoulder, "two:A:B", "wide" and "wide2" (from either end of the cabin). Each shot tries a few camera places and takes
 * the first that stays inside the cabin, keeps out of everyone's head and sees its subject clearly. Plain Java (tools/tests/FilmTest).
 */
public final class ShotMath {
	private ShotMath() {}

	public record Vec(double x, double y, double z) {
		public Vec add(Vec o) { return new Vec(x + o.x, y + o.y, z + o.z); }
		public Vec add(double a, double b, double c) { return new Vec(x + a, y + b, z + c); }
		public Vec sub(Vec o) { return new Vec(x - o.x, y - o.y, z - o.z); }
		public Vec scale(double f) { return new Vec(x * f, y * f, z * f); }
		public double dot(Vec o) { return x * o.x + y * o.y + z * o.z; }
		public Vec cross(Vec o) { return new Vec(y * o.z - z * o.y, z * o.x - x * o.z, x * o.y - y * o.x); }
		public double len() { return Math.sqrt(dot(this)); }
		public Vec norm() { double l = len(); return l < 1e-9 ? new Vec(0, 0, 1) : scale(1 / l); }
	}

	/** Camera position, the point it looks at and the vertical field of view in degrees. */
	public record Cam(Vec pos, Vec look, double fov) {}

	private static final Map<String, Cam> picked = new HashMap<>();

	public static Cam shot(String spec, double t) { return shot(spec, t, null); }

	/** The camera t seconds into a shot. lookAt: what the subject of a close-up is looking at (the camera favours that side), or null. */
	public static synchronized Cam shot(String spec, double t, Vec lookAt) {
		String key = spec + (lookAt == null ? "" : "@" + Math.round(lookAt.x * 2) + "," + Math.round(lookAt.z * 2));
		Cam c = picked.get(key);
		if (c == null) { c = choose(spec.split(":"), lookAt); if (c == null) return null; picked.put(key, c); }
		// the operator creeps in while the line plays
		double f = Math.min(1, Math.max(0, t / 7.0)); f = f * f * (3 - 2 * f);
		double creep = spec.startsWith("wide") ? 0.08 : spec.startsWith("ots") ? 0.025 : 0.06;
		Vec to = c.look.sub(c.pos);
		return new Cam(c.pos.add(to.scale(creep * f * (spec.startsWith("ots") ? 0.5 : 1))), c.look, c.fov);
	}

	private static Cam choose(String[] p, Vec lookAt) {
		switch (p[0]) {
			case "cu", "mcu" -> {
				int s = Direction.number(p[1]); if (s < 0) return null;
				boolean close = p[0].equals("cu");
				Vec head = CabinLayout.head(s), face = new Vec(0, 0, CabinLayout.seatZ(s) < 3.5 ? 1 : -1);
				double want = 28;
				if (lookAt != null) { double a = turn(face, lookAt.sub(head)); want = Math.max(-46, Math.min(46, a * 0.55 + (a >= 0 ? 16 : -16))); }
				double[] angles = {want, want * 0.65, Math.copySign(45, want), -want, 20, -20, 35, -35, 50, -50, 8, -8, 60, -60};
				for (double dist : close ? new double[] {2.2, 2.35, 2.05} : new double[] {2.75, 2.55, 2.95})
					for (double a : angles) {
						Cam c = new Cam(head.add(turned(face, a).scale(dist)).add(0, -0.08, 0), head.add(0, close ? 0.0 : -0.14, 0), close ? 38 : 40);
						if (good(c, new int[] {s}, -1)) return c;
					}
			}
			case "ots" -> {
				int l = Direction.number(p[1]), s = Direction.number(p[2]); if (l < 0 || s < 0) return null;
				Vec near = CabinLayout.head(l), far = CabinLayout.head(s);
				Vec back = new Vec(near.x - far.x, 0, near.z - far.z).norm(), side = new Vec(back.z, 0, -back.x);
				for (double fov : new double[] {40, 46, 52})
					for (double up : new double[] {0.12, 0.26, 0.42})
						for (double b : new double[] {1.1, 1.3, 0.9, 1.5, 0.75, 0.55, 0.4, 1.3, 0.2, 0.0, -0.2, -0.4, -0.7, -1.0})
							for (double w : new double[] {0.5, -0.5, 0.65, -0.65, 0.8, -0.8, 1.0, -1.0, 1.3, -1.3, 1.6, -1.6}) {
								Cam c = new Cam(near.add(back.scale(b)).add(side.scale(w)).add(0, up, 0), far.add(0, -0.03, 0), fov);
								if (good(c, new int[] {s}, l)) return c;
							}
			}
			case "two" -> {
				int a = Direction.number(p[1]), b = Direction.number(p[2]); if (a < 0 || b < 0) return null;
				Vec ha = CabinLayout.head(a), hb = CabinLayout.head(b), mid = ha.add(hb).scale(0.5);
				Vec across = new Vec(-(hb.z - ha.z), 0, hb.x - ha.x).norm();
				for (double fov : new double[] {44, 50, 56})
					for (double dist : new double[] {2.0, 2.4, 2.8, 3.2, 3.6, 4.0})
						for (double ang : new double[] {0, 20, -20, 35, -35, 50, -50})
							for (int sgn : new int[] {1, -1}) {
								Cam c = new Cam(mid.add(turned(across.scale(sgn), ang).scale(dist)).add(0, 0.1, 0), mid.add(0, -0.12, 0), fov);
								if (good(c, new int[] {a, b}, -1)) return c;
							}
			}
			case "wide" -> { return new Cam(new Vec(9.55, 2.8, 3.5), new Vec(4.8, 1.85, 3.5), 60); }
			case "wide2" -> { return new Cam(new Vec(1.75, 2.9, 3.35), new Vec(6.4, 1.8, 3.55), 66); }
			default -> { }
		}
		return null;
	}

	/** Inside the cabin, out of every head, the subjects well framed with nobody's head in the way; the listener (if any) at the edge. */
	private static boolean good(Cam c, int[] subjects, int listener) {
		Cam end = new Cam(c.pos.add(c.look.sub(c.pos).scale(0.06)), c.look, c.fov);
		for (Cam k : new Cam[] {c, end}) {
			if (!CabinLayout.inside(k.pos)) return false;
			for (int who = 0; who < 5; who++) if (k.pos.sub(CabinLayout.head(who)).len() <= 0.6) return false;
			double halfV = k.fov / 2, halfH = Math.toDegrees(Math.atan(Math.tan(Math.toRadians(halfV)) * 16 / 9));
			Vec f = k.look.sub(k.pos).norm(), r = new Vec(-f.z, 0, f.x).norm(), u = r.cross(f).norm();
			for (int s : subjects) {
				Vec d = CabinLayout.head(s).sub(k.pos); double z = d.dot(f); if (z <= 0) return false;
				if (Math.abs(Math.toDegrees(Math.atan2(d.dot(r), z))) >= halfH * 0.66) return false;
				if (Math.abs(Math.toDegrees(Math.atan2(d.dot(u), z))) >= halfV * 0.5) return false;
				Vec top = d.add(0, 0.46, 0);   // the top of the helmet stays under the black bar
				if (top.dot(u) / Math.max(1e-6, top.dot(f)) >= Math.tan(Math.toRadians(halfV)) * 0.73) return false;
				for (int other = 0; other < 5; other++) {
					boolean partOf = false; for (int x : subjects) partOf |= x == other;
					if (!partOf && segment(CabinLayout.head(other), k.pos, CabinLayout.head(s)) <= 0.45) return false;
				}
			}
			if (listener >= 0) {
				Vec d = CabinLayout.head(listener).sub(k.pos); double z = d.dot(f); if (z <= 0) return false;
				double a = Math.abs(Math.toDegrees(Math.atan2(d.dot(r), z)));
				if (a <= halfH * 0.64 || a >= halfH * 1.15 || d.len() < 1.2) return false;   // a shoulder at the edge, not a wall of head
			}
		}
		return true;
	}

	private static double segment(Vec p, Vec a, Vec b) {
		Vec ab = b.sub(a); double t = Math.max(0, Math.min(1, p.sub(a).dot(ab) / ab.dot(ab)));
		return p.sub(a.add(ab.scale(t))).len();
	}

	/** Degrees from one flat direction to another. */
	private static double turn(Vec from, Vec to) {
		double a = Math.toDegrees(Math.atan2(to.x, to.z) - Math.atan2(from.x, from.z));
		return ((a + 540) % 360) - 180;
	}

	private static Vec turned(Vec v, double degrees) {
		double a = Math.toRadians(degrees), c = Math.cos(a), s = Math.sin(a);
		return new Vec(v.x * c + v.z * s, v.y, -v.x * s + v.z * c);
	}
}
