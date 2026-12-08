package com.daver.scp.client.cinematic;

/**
 * Mission 1 opening (S0): cold open on the mountains, a helicopter flies in, credits and an old planning recording,
 * a title card, and a push-in through the cabin window. Roughly 80 seconds, no player control.
 *
 * Coordinates are in the stage frame, measured from where the player stands when it starts (the landing clearing):
 * x = east, z = south, "up" = height above the ground below.
 */
public final class Opening {
	private Opening() {}

	/** Height of the mountain at (x, z) measured from the landing clearing, so shots and the helicopter can keep clear of the slopes. */
	private static double g(double x, double z) { return com.daver.scp.world.MountainHeight.height(x, z) - (com.daver.scp.world.MountainHeight.ST + 2); }


	public static Script build() {
		Script s = new Script();
		s.duration = 80;
		s.worldFrame = true;
		s.scope = true;
		s.score = "opening_score";

		// ---------------- the helicopter's flight
		// Baked from an offline flight simulation (tools/terrain/HeliSim.java): a helicopter with lagging rotor thrust, drag and limited climb and
		// descent, steered along a route and kept at least 16 blocks above the real mountain. It comes in over the valley, descends steadily,
		// crosses the cliff edge fast and low, then eases into a slow wide arc over the flat shelf, well away from the southern wall.
		// Keys are one per second: {time, east, height above the clearing, south}.
		double[][] flight = {
			{0, 70.0, 95.0, -259.9}, {1, 69.2, 94.3, -255.6}, {2, 68.0, 93.3, -248.6}, {3, 66.7, 92.2, -241.0},
			{4, 65.5, 91.2, -234.0}, {5, 64.3, 90.2, -227.1}, {6, 63.1, 89.2, -220.0}, {7, 61.9, 88.1, -212.9},
			{8, 60.7, 87.0, -206.0}, {9, 59.6, 85.9, -199.5}, {10, 58.6, 84.8, -193.5}, {11, 57.7, 83.7, -188.0},
			{12, 56.6, 82.3, -181.6}, {13, 55.3, 80.4, -173.8}, {14, 54.1, 78.5, -166.4}, {15, 53.0, 76.6, -159.9},
			{16, 52.1, 74.8, -153.8}, {17, 51.2, 72.9, -147.8}, {18, 50.4, 71.2, -141.9}, {19, 49.7, 69.5, -136.2},
			{20, 48.9, 67.1, -128.9}, {21, 47.8, 64.0, -119.3}, {22, 47.2, 60.9, -109.8}, {23, 47.5, 57.6, -99.2},
			{24, 48.5, 53.3, -85.4}, {25, 50.2, 48.8, -67.9}, {26, 52.7, 44.3, -46.9}, {27, 56.0, 39.8, -26.0},
			{28, 59.5, 35.4, -8.9}, {29, 63.3, 32.3, 3.3}, {30, 68.1, 31.2, 12.3}, {31, 73.2, 30.7, 19.5},
			{32, 78.1, 30.2, 24.5}, {33, 83.7, 29.6, 30.0}, {34, 89.2, 28.9, 36.3}, {35, 93.1, 28.4, 42.0},
			{36, 94.3, 27.8, 46.3}, {37, 92.3, 27.3, 48.8}, {38, 88.2, 26.9, 50.1}, {39, 83.0, 26.5, 51.1},
			{40, 77.2, 26.1, 51.8}, {41, 71.2, 25.7, 52.1}, {42, 65.4, 25.3, 52.2}, {43, 60.3, 24.9, 52.2},
			{44, 55.6, 24.4, 52.1}, {45, 50.3, 23.9, 51.5}, {46, 44.7, 23.4, 50.2}, {47, 39.4, 22.9, 48.7},
			{48, 34.6, 22.4, 47.1}, {49, 30.4, 21.9, 45.7}, {50, 27.2, 21.4, 44.4}, {51, 24.8, 21.0, 43.2},
			{52, 22.5, 20.6, 41.9}, {53, 20.2, 20.2, 40.5}, {54, 18.3, 19.7, 38.9}, {55, 16.7, 19.3, 37.3},
			{56, 15.3, 18.9, 35.6}, {57, 14.4, 18.5, 34.0}, {58, 14.0, 18.1, 32.3}, {59, 14.0, 17.7, 30.5},
			{60, 14.1, 17.3, 28.5}, {61, 14.2, 16.9, 26.6}, {62, 14.4, 16.7, 24.8}, {63, 14.3, 16.8, 23.1},
			{64, 14.1, 17.9, 21.5}, {65, 13.5, 19.6, 20.0}, {66, 12.9, 20.8, 18.7}, {67, 12.2, 21.3, 17.4},
			{68, 11.6, 21.4, 16.1}, {69, 10.9, 21.4, 14.9}, {70, 10.2, 21.4, 13.8}, {71, 9.5, 21.3, 12.7},
			{72, 8.8, 21.3, 11.7}, {73, 8.1, 21.2, 10.6}, {74, 7.3, 20.8, 9.6}, {75, 6.5, 19.6, 8.7},
			{76, 5.7, 18.2, 7.9}, {77, 5.0, 17.6, 7.1}, {78, 4.3, 17.5, 6.4}, {79, 3.8, 17.6, 5.8},
			{80, 3.3, 17.6, 5.1}, {81, 2.8, 17.6, 4.4}, {82, 2.5, 17.6, 3.9}, {83, 2.3, 17.6, 3.5},
			{84, 2.1, 17.5, 3.1}, {85, 1.9, 17.4, 2.8}, {86, 1.9, 17.4, 2.8}
		};
		for (double[] p : flight) s.heli(p[0], p[1], p[2], p[3]);

		// ---------------- camera shots (hard cuts)
		// Shot 1, 0:04 to 0:24: very wide, slow pan over the north-west ridge towards the valley
		s.beginShot(0, 24)
			.cam(0, 10, 30, -6, -168, -15)
			.cam(12, 12, 30, -6, -172, -10)
			.cam(24, 14, 30, -6, -178, -6);
		// Shot 2, 0:24 to 0:30.5: ground-level low angle, the helicopter roars overhead
		s.beginShot(24, 30.5)
			.cam(24, 58, g(58, -22) + 1.8, -22, 176, 12)
			.cam(30.5, 58, g(58, -22) + 1.8, -22, 176, 12);
		// Shot 3, 0:30.5 to 0:50: chase from behind and above (placement and aim are driven by the helicopter)
		s.beginShot(30.5, 50)
			.cam(30.5, 0, 6, 0, 0, 0).cam(50, 0, 6, 0, 0, 0);
		// Shot 4, 0:50 to 1:05: orbit round the right side to the front
		s.beginShot(50, 65)
			.cam(50, 0, 6, 0, 0, 0).cam(65, 0, 6, 0, 0, 0);
		// Shot 5, 1:05 to 1:14.4: push in on the cabin window
		s.beginShot(65, 80)
			.cam(65, 0, 6, 0, 0, 0).cam(80, 0, 6, 0, 0, 0);

		// aim / rel tracks (hard cuts are made with very short transitions)
		s.aim.key(0, 0).key(23.9, 0).key(24.0, 1).key(80, 1);
		s.rel.key(0, 0).key(30.4, 0).key(30.5, 1).key(80, 1);
		s.relLag.key(0, 0).key(30.5, 1.3).key(49.8, 1.3).key(50.0, 0).key(80, 0);
		// shot 3: behind and above, drifting right to left
		s.relFwd.key(30.5, -18).key(50, -16).key(50.1, 0);
		s.relRight.key(30.5, 3.5).key(49.9, -3.0).key(50.1, 0);
		s.relUp.key(30.5, 5.5).key(49.9, 4.6).key(50.1, 3.6);
		// shot 4: orbit from the right side (90 degrees) to front-right (20 degrees), radius about 14
		double[][] orb = {{50.1, 90}, {53, 74}, {56, 56}, {59, 40}, {62, 28}, {65, 20}};
		s.relRight.key(50.1, 14.0).key(53, 13.5).key(56, 11.6).key(59, 9.0).key(62, 6.6).key(64.9, 4.8);
		s.relFwd.key(50.1, 0.5).key(53, 3.8).key(56, 7.8).key(59, 10.7).key(62, 12.4).key(64.9, 13.2);
		s.relUp.key(50.1, 3.8).key(56, 3.6).key(64.9, 3.0);
		// shot 5: push in to the window
		s.relRight.key(65.0, 5.0).key(65.2, 11.0).key(73.2, 2.2);
		s.relFwd.key(65.0, 13.0).key(65.2, 4.0).key(73.2, 0.6);
		s.relUp.key(65.0, 3.0).key(65.2, 2.6).key(73.2, 2.3);
		// zoom, shake, look
		s.fov.key(0, 0).key(23.9, -3).key(24, -14).key(30.5, -10).key(30.6, -3).key(49.9, -3).key(50.1, 0).key(64.9, -6)
			.key(65.1, 2).key(73.2, -12).key(80, -12);
		s.shake.key(0, 0.04).key(23.9, 0.04).key(25, 0.4).key(29, 0.35).key(30.5, 0.1).key(49, 0.12).key(52, 0.18).key(65, 0.2)
			.key(73, 0.7).key(80, 0.7);

		// ---------------- picture treatment
		s.grain.key(0, 0.16);
		s.grade.key(0, 0.9);
		s.softVignette.key(0, 0.75);
		s.fade.key(0, 1).key(4, 1).key(7.2, 0).key(73.1, 0).key(73.4, 1).key(80, 1);
		s.flash.key(0, 0).key(73.0, 0).key(73.2, 1.0).key(73.6, 0);

		// ---------------- content warning on black
		s.title(1.0, 3.6, "THIS MISSION CONTAINS FEAR, DEATH AND LOUD SOUND.", 1.0f, 0x9A978F);

		// ---------------- document header and credits
		s.header(6.5, 11.5, "ARCHIVED AUDIO. PLANNING SESSION. SITE-██. ██/██/████.");
		s.credit(8.0, 12.5, "A DaVeR PRODUCTION");
		s.credit(14.0, 20.0, "Based on SCP-096 by Dr Dark and the SCP Wiki (CC BY-SA 3.0)");
		s.credit(36.0, 41.0, "Recovery team: ZULU 9-A");

		// ---------------- the old planning recording (subtitles only, our wording)
		// the planning recording: the S0 lines of the script (data file missions/mission1.json, built from mission-1-v2-script.md)
		for (var l : com.daver.scp.mission.SceneScript.lines("s0")) {
			var d = l.data();
			String text = d.get("text").getAsString();
			if (text.startsWith("[archived audio")) continue;   // the header above already says it
			s.sub(l.at(), l.at() + d.get("secs").getAsDouble(), d.get("who").getAsString(), text);
		}

		// (the five pixelated "archive stills" that used to cut in here were removed: players could not tell what they showed,
		// and they broke up the flight. The planning recording now plays over the mountains and the helicopter alone.)

		// ---------------- title card and stamp
		s.title(58.0, 64.5, "ZULU 9-A  /  ██████ MOUNTAINS  /  RECOVERY OF SCP-096", 1.2f, 0xE8E8E8);
		s.stamp(60.2, 62.4, "LEVEL 3 / RESTRICTED", 0xC8321E);

		// ---------------- sound
		Track wind = new Track().key(0, 0).key(5, 0.55).key(24, 0.5).key(30.5, 0.22).key(50, 0.25).key(72, 0.35).key(73.2, 0.6).key(73.4, 0);
		s.loop("wind_loop", 0, 74, wind);
		Track rotor = new Track().key(14, 0).key(24, 0.28).key(27.5, 0.95).key(31, 0.3).key(32, 0.5).key(50, 0.55).key(65, 0.75).key(73.2, 1.0).key(73.4, 0);
		s.loop("rotor_loop", 14, 74, rotor);
		s.loop("drone_loop", 3, 70, new Track().key(3, 0).key(10, 0.28).key(57, 0.3).key(64, 0.5).key(70, 0));
		s.loop("tape_hiss", 4, 78, new Track().key(4, 0).key(5, 0.13).key(76, 0.13).key(78, 0));
		for (double t : new double[] {5.7, 11.6, 28.6, 44.6, 61.6}) s.cue(t, "radio_static", 0.45f, 1.0f);
		s.cue(24.0, "boom", 0.9f, 1.0f);
		s.cue(24.2, "whoosh", 0.5f, 0.9f);
		s.cue(51.5, "riser", 0.7f, 1.0f);
		s.cue(59.6, "boom", 0.85f, 0.8f);
		s.cue(72.6, "riser", 0.45f, 1.6f);
		s.cue(73.1, "flare", 0.8f, 1.0f);
		return s;
	}
}
