package com.daver.scp.film;

/**
 * Where everyone sits in the helicopter cabin, in blocks from the cabin's corner block. The server seats them here and the film
 * camera frames them here. Numbers 0..3 are the squad, 4 the player. The benches run east to west, north and south of the aisle.
 */
public final class CabinLayout {
	private CabinLayout() {}

	/**
	 * x and z of each seat; the north bench (low z) faces south, the south bench faces north. The three who talk to the new man sit
	 * across the aisle from him, so he sees every face and conversations can be filmed from one side and then the other. The Captain
	 * sits on the new man's side, at the cockpit end (low x).
	 */
	private static final double[][] SEATS = {{4.1, 5.25}, {4.1, 1.75}, {5.6, 1.75}, {7.1, 1.75}, {5.8, 5.25}};
	/** Height of the invisible armour stand each soldier rides; the player's sits lower so their eyes are level with the others'. */
	public static final double SEAT_Y = 1.15, PLAYER_SEAT_Y = 0.9;
	/** Where a seated soldier's feet position ends up, and how high above it the face is drawn. */
	public static final double SOLDIER_Y = SEAT_Y - 0.35, HEAD_ABOVE = 1.30;

	public static double seatX(int who) { return SEATS[who][0]; }
	public static double seatZ(int who) { return SEATS[who][1]; }
	public static float seatYaw(int who) { return SEATS[who][1] < 3.5 ? 0f : 180f; }

	/** The middle of someone's face. */
	public static ShotMath.Vec head(int who) {
		return new ShotMath.Vec(SEATS[who][0], SOLDIER_Y + HEAD_ABOVE, SEATS[who][1] + (SEATS[who][1] < 3.5 ? 0.1 : -0.1));
	}

	/** Whether a camera may stand there. */
	public static boolean inside(ShotMath.Vec p) {
		return p.x() >= 1.3 && p.x() <= 9.8 && p.y() >= 1.5 && p.y() <= 4.3 && p.z() >= 1.4 && p.z() <= 5.6;
	}
}
