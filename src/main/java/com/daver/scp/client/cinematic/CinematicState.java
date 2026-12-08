package com.daver.scp.client.cinematic;

/** Values the cutscene writes every frame for other parts of the game to read. */
public final class CinematicState {
	/** Degrees added to the field of view (negative zooms in). */
	public static volatile double fovDelta = 0.0;
	private CinematicState() {}
}
