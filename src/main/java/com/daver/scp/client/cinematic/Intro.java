package com.daver.scp.client.cinematic;

/**
 * The prologue: the recovery of SCP-096 goes wrong.
 * Pacing rule from the owner: slow. Every line stays on screen long enough to read comfortably
 * and there are real pauses between lines.
 */
public final class Intro {
	private Intro() {}

	public static Script build() {
		Script s = new Script();
		s.duration = 112;

		// --- Camera: the soldier walks slowly up a ridge, sees something, falls, and stares at the sky.
		// Positions are (right, eye height above ground, forward) from where the player stood.
		s.cam(0, 0.0, 1.62, 0.0, 0, 4);
		s.cam(14, 0.3, 1.62, 8.0, 3, 3);
		s.cam(28, -0.2, 1.62, 16.0, -4, 2);
		s.cam(42, 0.0, 1.62, 23.0, -6, 0);
		s.cam(46, 0.0, 1.62, 24.0, 20, -2);
		s.cam(49, 0.2, 1.62, 24.2, 75, 4);
		s.cam(52, 0.7, 1.50, 23.9, 125, 12);
		s.cam(55, 1.0, 0.95, 23.4, 165, 20);
		s.cam(59, 1.2, 0.35, 23.0, 205, -8);
		s.cam(68, 1.2, 0.30, 23.0, 210, -26);
		s.cam(82, 1.2, 0.28, 23.0, 220, -22);
		s.cam(112, 1.2, 0.28, 23.0, 220, -22);

		s.walk.key(0, 1).key(42, 1).key(45, 0);

		// --- Screen effects
		s.fade.key(0, 1).key(4, 0).key(82, 0).key(89, 1).key(112, 1);
		s.bars.key(0, 0.11);
		s.dazed.key(0, 0).key(48, 0).key(52, 0.15).key(58, 0.4).key(66, 0.7).key(80, 1.0);
		s.vignette.key(0, 0).key(46, 0).key(50, 0.5).key(58, 0.8).key(76, 1.0);

		// --- Heartbeat once the hit lands
		for (double t = 54; t < 87; t += 1.3) s.heartbeats.add(t);

		// --- Radio and voices. Names are redacted the way SCP documents do it.
		s.title(5, 10, "ZULU 9-A  /  ██████ MOUNTAINS  /  RECOVERY OF SCP-096", 1.2f, 0xE8E8E8);
		s.sub(12, 18.5, "CAPTAIN █████████", "Alright, listen up. Here is the plan: two teams, one hood, nobody looks at its face.");
		s.sub(21, 27.5, "CAPTAIN █████████", "Team A holds the ridge. Team B goes in with the bag. Questions? ...Good.");
		s.sub(31, 36, "SOLDIER", "...It's just sitting there, sir.");
		s.sub(38, 44.5, "CAPTAIN █████████", "Hold. I'm contacting Officer █████████ for the go-ahead.");
		s.sub(47, 52, "OFFICER █████████", "[static] ...proceed. Alpha priority. [static]");
		s.sub(54, 58, "SOLDIER", "Sir, it's turning its head—");
		s.sub(60, 65, "SOLDIER", "DON'T LOOK! DON'T LOOK AT IT!");
		s.sub(67, 73, "", "[gunfire]  [screaming]");
		s.sub(76, 83, "", "[the screaming is getting closer, then stops]");

		// --- Title card on black
		s.title(91, 96, "DaVeR presents", 1.5f, 0xBBBBBB);
		s.title(98, 109, "SCP: RECOVERY", 3.2f, 0xE8E8E8);
		return s;
	}
}
