package com.daver.scp.client.cinematic;

/** Cinematic pieces of Mission 1 that run inside the game: the incident (S8), the tape cutting out, the title, and the dying view (kept for Phase 6). Camera is relative to the player (right, up, forward). */
public final class MissionScenes {
	private MissionScenes() {}

	/**
	 * S8, the dying view: lying in the snow, the camera looks up at SCP-096 standing over the bodies. It stops, sits back down and cries
	 * again (the server sits it down), the radio calls for a squad that will not answer, and the tape runs out.
	 */
	public static Script dying() {
		Script s = new Script();
		s.duration = 26;
		s.scope = true;
		s.brighten = true;
		s.grain.key(0, 0.1);
		s.grade.key(0, 0.45);
		s.softVignette.key(0, 0.6);
		s.vignette.key(0, 0.0).key(3, 0.2).key(22, 0.45);
		s.dazed.key(0, 0.2).key(4, 0.3).key(22, 0.5);
		s.fade.key(0, 0.9).key(1.2, 0.9).key(2.5, 0.0).key(22, 0).key(25.5, 1);
		// low, from the snow beside the body, looking up at it
		s.over(0, 26, "player", "scp", 0.0, 0.25, 0.35, 1.1);
		s.cam(0, 0, 0.35, 0, 0, 0).cam(26, 0, 0.35, 0, 0, 0);
		s.fov.key(0, -4).key(26, -12);
		s.shake.key(0, 0.03).key(20, 0.08).key(25, 0.2);
		for (double t : new double[] {2.5, 4.0, 5.6, 7.3, 9.1, 11.0, 13.0, 15.2, 17.6, 20.3}) s.heartbeats.add(t);
		s.sub(4.5, 10.0, "", "[it is crying again]");
		s.sub(14.5, 19.0, "OFFICER", "Zulu Nine Alpha. Zulu Nine Alpha, respond.");
		s.loop("wind_loop", 0, 26, new Track().key(0, 0).key(4, 0.2).key(22, 0.2).key(26, 0));
		s.cue(3.0, "sob_low", 0.9f, 1.0f);
		s.cue(14.2, "radio_static", 0.6f, 1.0f);
		s.tape = true; s.tapeStop = 23.5;   // the recording ends: static, then STOP
		s.cue(23.5, "radio_static", 0.7f, 0.6f);
		return s;
	}


	/**
	 * The incident (S8, Phase 4) as helmet-cam footage over the live world, 40.3 s. The server choreography (mission/Climax.s8) runs underneath
	 * on the same clock and sends the lines live, so the voices and captions come from the mission, not from this script:
	 * 0 it rises and screams, 3.8 the squad opens fire, 8 it runs, 12.8 it takes Dana, 20.6 "Reed, run!", 21.8 the Captain is thrown,
	 * 23 Tommo runs uphill with it behind him, 31 Walker on the ridge, 38 "Run."
	 * Every shot films the real characters (Script.follow / over); angles checked against the terrain with tools/terrain/IncidentCheck.java.
	 */
	public static Script incident() {
		Script s = new Script();
		s.duration = 40.3;
		s.worldFrame = true;
		s.scope = true;
		s.tape = true;
		s.brighten = true;
		s.liveCaptions = true;
		s.grain.key(0, 0.08);
		s.grade.key(0, 0.35);
		s.softVignette.key(0, 0.45);
		s.vignette.key(0, 0.0).key(12, 0.1).key(24, 0.25).key(40.3, 0.4);
		s.header(0, 40.3, "HELMET CAM 04   ZULU 9-A");
		s.shake.key(0, 0.02).key(0.9, 0.03).key(1.1, 0.4).key(3.6, 0.15).key(4.0, 0.3).key(8, 0.3).key(8.1, 0.45).key(11, 0.45).key(11.1, 0.25)
			.key(14, 0.3).key(14.1, 0.45).key(20, 0.4).key(21.8, 0.6).key(23.5, 0.45).key(31, 0.45).key(31.1, 0.15).key(38, 0.2).key(40.3, 0.35);
		// long lens on the far shots so it is big in frame; normal lens for the close, hand-held ones
		s.fov.key(0, -14).key(3.99, -14).key(4, -12).key(7.99, -12).key(8, -4).key(10.99, -4).key(11, -8).key(13.99, -8).key(14, -4).key(16.99, -4)
			.key(17, -10).key(19.99, -10).key(20, -4).key(23.49, -4).key(23.5, -2).key(27.99, -2).key(28, -4).key(30.99, -4).key(31, -8).key(34.99, -8)
			.key(35, -18).key(40.3, -24);
		// 1. over Tommo's shoulder, the blue screen in his hand: beyond him it rises
		s.over(0, 4, "tommo", "scp", 2.4, 0.7, 1.75, 1.0);
		// 2. over the Captain's shoulder: "Contact! Weapons free!", the squad opens fire
		s.over(4, 8, "captain", "scp", 2.2, -0.8, 1.8, 1.4);
		// 3. low and close on it as it breaks into a run
		s.follow(8, 11, "scp", 150, 7, 0.7, -1.0, 1.3);
		// 4. over Dana's shoulder: it is coming at her
		s.over(11, 14, "dana", "scp", 2.2, 0.6, 1.7, 1.3);
		// 5. hand-held on it as it takes her
		s.follow(14, 17, "scp", 150, 7, 1.7, -1.0, 1.2);
		// 6. wide, from the far side of the hollow: it turns on the Captain
		s.follow(17, 20, "scp", -150, 12, 1.6, 0, 1.3);
		// 7. side on the Captain: "Reed, run!", and he is thrown
		s.follow(20, 23.5, "captain", 150, 6, 1.5, 0, 1.0);
		// 8. ahead of Tommo, uphill: he runs at the camera with it behind him
		s.follow(23.5, 28, "tommo", 30, 6, 1.8, 0, 1.2);
		// 9. on it, chasing
		s.follow(28, 31, "scp", 120, 6.5, 1.5, -1.0, 1.2);
		// 10. on the ridge, over Walker's shoulder: Tommo coming up the slope towards us
		s.over(31, 35, "walker", "tommo", 1.4, 0.6, 1.65, 1.2);
		// 11. the player's own eye, long lens: it is coming. "Run."
		s.over(35, 40.3, "player", "scp", 0.0, 0.0, 1.62, 1.0);
		// fallback if a character cannot be found: the player's view from the ridge
		s.cam(0, 0, 1.62, 0, 0, 3).cam(40.3, 0, 1.62, 0, 0, 3);
		s.fade.key(0, 0).key(39.9, 0).key(40.3, 1);
		return s;
	}

	/** The tape cuts out after "Run.": static on black, RECORDING INTERRUPTED (until the escape, Phase 5, takes over from here). */
	public static Script interrupted() {
		Script s = new Script();
		s.duration = 6;
		s.scope = false;
		s.fade.key(0, 1);
		s.cam(0, 0, 0, 0, 0, 0).cam(6, 0, 0, 0, 0, 0);
		s.title(1.0, 5.2, "RECORDING INTERRUPTED", 1.6f, 0xD8D8D8);
		s.cue(0.0, "radio_static", 0.8f, 0.6f);
		return s;
	}

	public static Script title() {
		Script s = new Script();
		s.duration = 26;
		s.scope = false;
		s.fade.key(0, 1);
		s.cam(0, 0, 0, 0, 0, 0).cam(26, 0, 0, 0, 0, 0);
		s.title(1.5, 6.0, "DaVeR presents", 1.4f, 0xE8E8E8);
		s.title(9.0, 24.0, "SCP: RECOVERY", 3.0f, 0xE8E8E8);
		s.cue(9.0, "boom", 1.0f, 0.7f);
		s.cue(9.1, "riser", 0.6f, 0.8f);
		return s;
	}
}
