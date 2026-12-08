package com.daver.scp.acting;

import java.util.ArrayList;
import java.util.List;

/**
 * Turns "who, what they are looking at, how loud they are, what they are doing" into bone positions, laid over the body animation
 * already in the pose. Each of the squad has their own habits. Plain Java: tools/tests/ActingTest.java and tools/acting_preview.py
 * run exactly this code.
 */
public final class Performer {
	private Performer() {}

	/** A gesture being played: clip name, seconds since it began, and how long it should last (0: as written). */
	public record Active(String clip, double time, double secs) {
		public Active(String clip, double time) { this(clip, time, 0); }
	}

	public static final class Input {
		/** 0 Captain, 1 Walker, 2 Tommo, 3 Dana, 4 the player's own soldier. */
		public int who;
		/** A running clock in seconds. */
		public double time;
		/** Where the thing looked at is, relative to the body: degrees to the right and downwards; weight 0..1. */
		public float gazeYaw, gazePitch, gazeWeight;
		/** Loudness 0..1 of this soldier's own voice right now. */
		public float loud;
		public boolean speaking, mask;
		/** Sitting in the cabin (posture and habits) rather than on foot. */
		public boolean seated = true;
		public String mood = "neutral";
		public float moodWeight = 0;
		/** How hard the helicopter is being thrown about, 0..1. */
		public float turb;
		public final List<Active> clips = new ArrayList<>();
	}

	private static final String[] FACE_COVERED = {"nose", "beard", "stache"};

	public static void perform(Input in, Pose p) {
		int who = Math.max(0, Math.min(4, in.who));
		double t = in.time, own = t + who * 1.73;
		Pose.Bone head = p.get("head"), chest = p.get("chest"), armL = p.get("upperarm_l"), foreL = p.get("forearm_l"), armR = p.get("upperarm_r");

		// ---- what they wear
		p.get("mask").hidden = !in.mask;
		for (String n : FACE_COVERED) p.get(n).hidden = in.mask;
		if (who != 1) p.get("beard").hidden = true;
		if (who != 0) p.get("stache").hidden = true;
		p.get("hair_dana").hidden = who != 3;
		p.get("paper").hidden = true; p.get("thermos").hidden = true;
		float glove = who == 3 ? 1.28f : 1f;
		for (String g : new String[] {"glove_l", "glove_r"}) { float[] s = p.get(g).scale; s[0] = s[1] = s[2] = glove; }

		// ---- how each of them sits: breathing, posture and habits
		float breath = (float) Math.sin(own * (1.5 + who * 0.11));
		chest.rot[0] += breath * 0.9f; head.rot[0] -= breath * 0.5f;
		if (in.seated) switch (who) {
			case 0 -> { chest.rot[0] -= 2.5f; head.rot[1] += wave(own * 0.23, 3) * 2f; }                          // upright and still
			case 1 -> { chest.rot[0] += 5f; head.rot[0] -= 3f; armL.rot[0] -= 4f; }                              // leaning on his knees
			case 2 -> {                                                                                         // slouched, restless, chewing
				chest.rot[0] -= 7f; chest.rot[1] += wave(own * 0.31, 1) * 5f; head.rot[0] += 6f; head.rot[2] += wave(own * 0.4, 2) * 5f;
				foreL.rot[0] += Math.max(0, wave(own * 0.9, 4)) * 7f;
			}
			case 3 -> {                                                                                         // hunched, hands never still
				chest.rot[0] += 6f; head.rot[0] += 3f;
				float busy = Math.max(0, wave(own * 0.55, 2));
				foreL.rot[0] += busy * wave(own * 7.0, 0) * 6f; foreL.rot[1] += busy * wave(own * 5.2, 1) * 5f;
				head.rot[1] += wave(own * 0.62, 5) * 4f;
			}
			default -> head.rot[1] += wave(own * 0.19, 2) * 1.5f;
		}
		// the helicopter throws everybody about, each a beat apart
		float roll = (float) (Math.sin(t * 2.3 + who * 0.8) * 0.7 + Math.sin(t * 5.1 + who) * 0.3) * in.turb;
		if (!in.seated) roll = 0;
		chest.rot[2] += roll * 3.5f; head.rot[2] -= roll * 2f; armL.rot[0] += roll * 3f; armR.rot[0] += roll * 2f;

		// ---- looking: the head goes most of the way, the shoulders a little, the eyes finish it
		float gy = in.gazeYaw * in.gazeWeight, gp = in.gazePitch * in.gazeWeight;
		float headYaw = clamp(gy * 0.72f, -62, 62), headPitch = clamp(gp * 0.75f, -20, 28), shoulder = clamp(gy * 0.14f, -11, 11);
		head.rot[1] += headYaw; head.rot[0] += headPitch; chest.rot[1] += shoulder;
		float flick = (float) (noise(Math.floor(own / 1.3), who) - 0.5) * 0.3f;                               // eyes never hold perfectly still
		float eyeX = -clamp((gy - headYaw - shoulder) / 20f + flick, -1, 1) * 0.5f;
		float eyeY = -clamp((gp - headPitch) / 14f, -1, 1) * 0.3f;

		// ---- talking: the head dips on the loud syllables, the mouth follows the voice
		float loud = in.speaking ? clamp(in.loud, 0, 1) : 0;
		head.rot[0] += loud * 7f; head.rot[1] += (float) Math.sin(t * 5.3 + who) * loud * 3.5f; chest.rot[0] += loud * 2.5f;
		if (!in.seated && in.speaking) { foreL.rot[0] -= loud * 16f; armL.rot[0] -= loud * 5f; }                // on foot the free hand beats time
		float mouth = loud < 0.05f ? 0 : 0.2f + loud * 1.05f;
		float wide = 0.82f + 0.22f * (float) Math.sin(t * 13.7 + who * 2);
		if (who == 2 && !in.speaking && !in.mask) mouth = Math.max(0, wave(own * 6.5, 1)) * 0.14f * (wave(own * 0.35, 3) > 0 ? 1 : 0);   // gum

		// ---- gestures
		for (Active a : in.clips) {
			Clips.Clip c = Clips.get(a.clip());
			if (c == null) continue;
			double secs = a.secs() > 0 ? a.secs() : c.length();
			float w = Clips.weight(c, a.time(), secs);
			if (w <= 0) continue;
			double at = Clips.local(c, a.time(), secs);
			c.set().forEach((bone, keys) -> { float[] v = Clips.sample(keys, at), r = p.get(bone).rot; for (int i = 0; i < 3; i++) r[i] += (v[i] - r[i]) * w; });
			c.add().forEach((bone, keys) -> { float[] v = Clips.sample(keys, at), r = p.get(bone).rot; for (int i = 0; i < 3; i++) r[i] += v[i] * w; });
			c.move().forEach((bone, keys) -> { float[] v = Clips.sample(keys, at), r = p.get(bone).pos; for (int i = 0; i < 3; i++) r[i] += v[i] * w; });
			if (w > 0.4f) for (String prop : c.show()) p.get(prop).hidden = false;
		}

		// looking down is mostly done with the eyes and lids: past this the helmet would hide the face
		float down = head.rot[0] + Math.max(0, chest.rot[0]) * 0.8f;
		if (down > 21) { float over = down - 21; head.rot[0] -= over * 0.85f; eyeY = Math.max(-0.3f, eyeY - over * 0.02f); }

		// ---- the face
		float mw = clamp(in.moodWeight, 0, 1), browTilt = 0, browLift = loud * 0.12f, squint = 0;
		boolean smile = false;
		switch (in.mood) {
			case "angry" -> { browTilt = 15; browLift -= 0.14f; squint = 0.22f; }
			case "stern" -> { browTilt = 8; browLift -= 0.1f; squint = 0.14f; }
			case "worried" -> { browTilt = -15; browLift += 0.16f; }
			case "sad" -> { browTilt = -9; squint = 0.3f; }
			case "surprised" -> { browLift += 0.38f; mouth = Math.max(mouth, 0.45f * mw); }
			case "smile" -> { smile = true; squint = 0.16f; browLift += 0.08f; }
			case "grin" -> { smile = true; squint = 0.2f; browLift += 0.14f; mouth = Math.max(mouth, 0.28f * mw); }
			default -> { }
		}
		p.get("smile").hidden = !(smile && mw > 0.4f) || in.mask;
		// positive tilt: inner ends down (the left brow turns one way, the right brow the other)
		p.get("brow_l").rot[2] -= browTilt * mw; p.get("brow_r").rot[2] += browTilt * mw;
		p.get("brow_l").pos[1] += browLift; p.get("brow_r").pos[1] += browLift;
		float lid = Math.max(squint * mw, blink(who, t));
		if (headPitch > 14 || down > 18) lid = Math.max(lid, 0.3f);                                                          // looking down lowers the lids
		for (String s : new String[] {"l", "r"}) {
			p.get("lid_" + s).scale[1] = lid;
			p.get("eye_" + s).pos[0] = eyeX; p.get("eye_" + s).pos[1] = eyeY;
		}
		p.get("mouth").scale[1] = mouth; p.get("mouth").scale[0] = wide;
	}

	/** 0 open .. 1 shut: a quick blink at an irregular moment in every few seconds. */
	static float blink(int who, double t) {
		double period = 3.4 + who * 0.31, clock = t + who * 1.37, n = Math.floor(clock / period);
		double x = clock - n * period - noise(n, who) * (period - 0.5);
		return x >= 0 && x < 0.16 ? (float) Math.sin(Math.PI * x / 0.16) : 0;
	}

	private static double noise(double n, int who) { double s = Math.sin(n * 12.9898 + who * 78.233 + 4.1) * 43758.5453; return s - Math.floor(s); }
	private static float wave(double x, int k) { return (float) (Math.sin(x + k * 2.1) * 0.65 + Math.sin(x * 2.37 + k) * 0.35); }
	private static float clamp(float v, float lo, float hi) { return v < lo ? lo : v > hi ? hi : v; }
}
