import com.daver.scp.acting.*;
import com.google.gson.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Checks the acting engine without the game: faces, gaze, moods, gestures, and that every cabin line is directed. */
public class ActingTest {
	static int failed = 0, passed = 0;
	static void check(boolean ok, String what) { if (ok) passed++; else { failed++; System.out.println("FAIL: " + what); } }
	static Pose pose(Performer.Input in) { Pose p = new Pose(); Performer.perform(in, p); return p; }
	static Performer.Input in(int who, double time) { Performer.Input i = new Performer.Input(); i.who = who; i.time = time; return i; }

	public static void main(String[] args) throws Exception {
		// mouth
		Performer.Input q = in(2, 1.0);
		check(pose(q).get("mouth").scale[1] < 0.01f, "mouth closed when silent");
		q.speaking = true; q.loud = 1;
		check(pose(q).get("mouth").scale[1] > 0.8f, "mouth open on a loud syllable");
		// blinking: lids close now and then, and are open nearly all the time
		for (int who = 0; who < 5; who++) {
			int blinks = 0, open = 0, n = 0; boolean shut = false;
			for (double t = 0; t < 30; t += 1.0 / 60) {
				float lid = pose(in(who, t)).get("lid_l").scale[1]; n++;
				if (lid < 0.35f) open++;
				if (lid > 0.9f && !shut) { blinks++; shut = true; } else if (lid < 0.5f) shut = false;
			}
			check(blinks >= 4 && blinks <= 16, "soldier " + who + " blinks a natural number of times in 30 s, got " + blinks);
			check(open > n * 0.9, "soldier " + who + " has open eyes most of the time");
		}
		// gaze: something 40 degrees to the right turns the head right and the eyes further
		Performer.Input g = in(0, 2.0); Pose still = pose(g); g.gazeYaw = 40; g.gazeWeight = 1; Pose turned = pose(g);
		check(turned.get("head").rot[1] - still.get("head").rot[1] > 15, "head turns towards the right");
		check(turned.get("eye_l").pos[0] < still.get("eye_l").pos[0] - 0.05f, "pupils move towards the right (-x)");
		g.gazeYaw = -40; check(pose(g).get("head").rot[1] - still.get("head").rot[1] < -15, "head turns towards the left");
		// moods
		Performer.Input m = in(1, 3.0); m.mood = "angry"; m.moodWeight = 1; Pose angry = pose(m);
		check(angry.get("brow_l").rot[2] < -5 && angry.get("brow_r").rot[2] > 5, "angry brows slope down to the middle");
		m.mood = "worried"; Pose worried = pose(m);
		check(worried.get("brow_l").rot[2] > 5 && worried.get("brow_r").rot[2] < -5, "worried brows rise in the middle");
		m.mood = "smile"; check(!pose(m).get("smile").hidden, "a smile shows");
		check(pose(in(1, 3.0)).get("smile").hidden, "no smile by default");
		// what each of them wears
		for (int who = 0; who < 5; who++) {
			Performer.Input w = in(who, 1.0); Pose bare = pose(w); w.mask = true; Pose masked = pose(w);
			check(bare.get("mask").hidden && !masked.get("mask").hidden, "mask only when worn, soldier " + who);
			check(masked.get("nose").hidden && masked.get("beard").hidden && masked.get("stache").hidden, "nothing pokes through the mask " + who);
			check(bare.get("beard").hidden == (who != 1), "only Walker has the beard " + who);
			check(bare.get("stache").hidden == (who != 0), "only the Captain has the moustache " + who);
			check(bare.get("hair_dana").hidden == (who != 3), "only Dana has her hair out " + who);
			check(bare.get("paper").hidden && bare.get("thermos").hidden, "no props in idle hands " + who);
			check(bare.get("nose").hidden == false, "nose shows without a mask " + who);
		}
		check(pose(in(3, 1.0)).get("glove_l").scale[0] > 1.15f, "Dana's gloves are too big");
		check(pose(in(2, 1.0)).get("glove_l").scale[0] < 1.01f, "Tommo's gloves fit");
		// nobody moves alike
		float a = pose(in(0, 7.3)).get("chest").rot[0], b = pose(in(2, 7.3)).get("chest").rot[0];
		check(Math.abs(a - b) > 0.05f, "two soldiers do not sit identically");
		// on foot nobody slouches or sways
		Performer.Input f = in(2, 4.0); f.seated = false; f.turb = 1; Performer.Input f2 = in(2, 4.0); f2.seated = false;
		check(Math.abs(pose(f).get("chest").rot[2] - pose(f2).get("chest").rot[2]) < 0.01f, "no cabin sway on foot");
		check(Math.abs(pose(f2).get("chest").rot[0]) < 2f, "no slouch on foot");
		// nobody's helmet ever hides their face
		for (String name : Clips.names()) for (int who = 0; who < 5; who++) for (double t = 0; t < Clips.get(name).length(); t += 0.1) {
			Performer.Input d = in(who, 5 + t); d.gazePitch = 30; d.gazeWeight = 1; d.clips.add(new Performer.Active(name, t));
			Pose dp = pose(d);
			check(dp.get("head").rot[0] + Math.max(0, dp.get("chest").rot[0]) * 0.8f < 27, name + " keeps the face of " + who + " visible at " + t);
		}
		// gestures
		check(Clips.get("read") != null, "the reading clip loads");
		Performer.Input r = in(2, 1.0); r.clips.add(new Performer.Active("read", 1.0));
		Pose reading = pose(r);
		check(!reading.get("paper").hidden, "reading shows the paper");
		check(Math.abs(reading.get("forearm_l").rot[0] - pose(in(2, 1.0)).get("forearm_l").rot[0]) > 15, "reading moves the left arm");
		for (String name : Clips.names()) {
			Clips.Clip c = Clips.get(name);
			Performer.Input s = in(2, 1.0); s.clips.add(new Performer.Active(name, 0.0)); Pose start = pose(s), base = pose(in(2, 1.0));
			for (String bone : new String[] {"upperarm_l", "forearm_l", "chest", "head"})
				for (int k = 0; k < 3; k++) check(Math.abs(start.get(bone).rot[k] - base.get(bone).rot[k]) < 4, name + " starts smoothly on " + bone);
			if (!c.hold()) {
				s.clips.set(0, new Performer.Active(name, c.length()));
				Pose end = pose(s);
				for (String bone : new String[] {"upperarm_l", "forearm_l", "chest", "head"})
					for (int k = 0; k < 3; k++) check(Math.abs(end.get(bone).rot[k] - base.get(bone).rot[k]) < 4, name + " ends smoothly on " + bone);
			}
		}
		// direction: every spoken or narrated cabin line is directed, with clips that exist
		JsonObject script = JsonParser.parseReader(new InputStreamReader(ActingTest.class.getResourceAsStream("/assets/scp_recovery/missions/mission1.json"), StandardCharsets.UTF_8)).getAsJsonObject();
		Set<String> keys = new HashSet<>();
		for (JsonElement e : script.getAsJsonArray("s1")) {
			JsonObject o = e.getAsJsonObject();
			if (!o.get("do").getAsString().equals("sub")) continue;
			String key = o.get("who").getAsString() + "|" + o.get("text").getAsString(); keys.add(key);
			Direction.Line d = Direction.of(key);
			check(d != null, "directed: " + key);
			if (d == null) continue;
			check(d.shot() != null && !d.shot().isEmpty(), "has a shot: " + key);
			for (Direction.Act act : d.acts()) { check(Clips.get(act.clip()) != null, "clip exists: " + act.clip()); check(Direction.number(act.who()) >= 0, "actor exists: " + act.who()); }
			if (!o.get("who").getAsString().isEmpty() && !o.get("who").getAsString().equals("PILOT")) check(!d.acts().isEmpty(), "somebody does something on: " + key);
		}
		for (String k : Direction.keys()) check(keys.contains(k), "direction matches a script line: " + k);
		System.out.println(passed + " passed, " + failed + " failed");
		System.exit(failed == 0 ? 0 : 1);
	}
}
