package com.daver.scp.mission;

/**
 * The look rule of the escape, taken from SCP: Containment Breach (NPCs.bb): you have seen 096's face only when
 * it faces you, its head is inside your view, and nothing stands in between. Plain Java (no Minecraft classes) so it can be tested alone.
 * Angles are Minecraft's: yaw 0 = south (+z), 90 = west; pitch positive = looking down.
 */
public final class Gaze {
	private Gaze() {}

	/** Half the default view: 70 degrees tall; at 16:9 that is about 100 degrees wide. */
	public static final double HALF_TALL = 35, HALF_WIDE = 50;

	/**
	 * @param ex,ey,ez the player's eyes
	 * @param yaw,pitch where the player looks
	 * @param hx,hy,hz 096's head
	 * @param scpYaw the way 096's body faces
	 * @param clear true when no block stands between the eyes and the head (the caller's ray test)
	 */
	public static boolean seen(double ex, double ey, double ez, double yaw, double pitch,
	                           double hx, double hy, double hz, double scpYaw, boolean clear) {
		if (!clear) return false;
		return faces(ex, ez, hx, hz, scpYaw) && inView(ex, ey, ez, yaw, pitch, hx, hy, hz);
	}

	/** 096 turned towards the player: less than 90 degrees between where it faces and where the player is. */
	public static boolean faces(double ex, double ez, double hx, double hz, double scpYaw) {
		double r = Math.toRadians(scpYaw);
		double fx = -Math.sin(r), fz = Math.cos(r);
		double tx = ex - hx, tz = ez - hz, d = Math.hypot(tx, tz);
		if (d < 1e-6) return true;
		return (fx * tx + fz * tz) / d > 0;   // cos < 90 degrees
	}

	/** The head is on the player's screen (projected into the view, inside the default field of view). */
	public static boolean inView(double ex, double ey, double ez, double yaw, double pitch, double hx, double hy, double hz) {
		double y = Math.toRadians(yaw), p = Math.toRadians(pitch);
		// forward, right and up of the view
		double fx = -Math.sin(y) * Math.cos(p), fy = -Math.sin(p), fz = Math.cos(y) * Math.cos(p);
		double rx = -Math.cos(y), ry = 0, rz = -Math.sin(y);
		double ux = ry * fz - rz * fy, uy = rz * fx - rx * fz, uz = rx * fy - ry * fx;
		double dx = hx - ex, dy = hy - ey, dz = hz - ez;
		double z = dx * fx + dy * fy + dz * fz;
		if (z <= 0.05) return false;   // behind the camera
		double x = dx * rx + dy * ry + dz * rz, up = dx * ux + dy * uy + dz * uz;
		return Math.abs(Math.toDegrees(Math.atan2(x, z))) < HALF_WIDE && Math.abs(Math.toDegrees(Math.atan2(up, z))) < HALF_TALL;
	}

	/**
	 * The warning window. Seen without a break for grace ticks means caught; looking away for a whole second starts the count again.
	 * While seen but not yet caught it is "warning": 096 has noticed and the player still has time.
	 */
	public static final class Timer {
		public static final int SAFE = 0, WARNING = 1, CAUGHT = 2;
		private final int grace;
		private int seenTicks = 0, awayTicks = 0;
		public Timer(int graceTicks) { this.grace = graceTicks; }
		public int tick(boolean seen) {
			if (seen) { seenTicks++; awayTicks = 0; }
			else if (seenTicks > 0 && ++awayTicks >= 20) { seenTicks = 0; awayTicks = 0; }
			if (seenTicks >= grace) return CAUGHT;
			return seenTicks > 0 ? WARNING : SAFE;
		}
		public void reset() { seenTicks = 0; awayTicks = 0; }
		public int seenTicks() { return seenTicks; }
	}
}
