import com.daver.scp.mission.SceneScript;
import com.daver.scp.mission.Talk;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;

/** Plain-Java test of the conversation clock: pause when the squad is far, blocking actions, branching lines, finishing once. */
public class TalkTest {
	static int failures = 0;
	static void check(boolean ok, String what) { if (!ok) { failures++; System.out.println("  FAIL " + what); } }

	static SceneScript.Line line(double at, String type, String when, String text) {
		JsonObject o = new JsonObject(); o.addProperty("text", text); o.addProperty("id", "c1");
		return new SceneScript.Line(at, type, when, o);
	}

	/** A line timed from the end of the voice before it: positive waits, negative cuts in. */
	static SceneScript.Line after(double at, double gap, String when, String text) {
		SceneScript.Line l = line(at, "sub", when, text); l.data().addProperty("after", gap); return l;
	}

	static class Host implements Talk.Host {
		boolean near = true; int choice = 0; Runnable done = null; final List<String> shown = new ArrayList<>(); int finished = 0;
		java.util.Map<String, Double> voice = new java.util.HashMap<>();
		public double speakSecs(SceneScript.Line l) { return voice.getOrDefault(l.data().get("text").getAsString(), 0.0); }
		public boolean squadNear() { return near; }
		public boolean whenHolds(String c) { return c.isEmpty() || c.equals("c1=" + choice); }
		public void line(SceneScript.Line l) { shown.add(l.data().get("text").getAsString()); }
		public void block(SceneScript.Line l, Runnable d) { done = d; }
		public void log(String s) { }
	}

	/** A scene's lines read straight from the mission data, the way SceneScript reads them (SceneScript itself needs the game running). */
	static List<SceneScript.Line> scene(String id) {
		try (var r = new java.io.InputStreamReader(new java.io.FileInputStream("src/main/resources/assets/scp_recovery/missions/mission1.json"), java.nio.charset.StandardCharsets.UTF_8)) {
			var arr = com.google.gson.JsonParser.parseReader(r).getAsJsonObject().getAsJsonArray(id);
			List<SceneScript.Line> out = new ArrayList<>();
			for (var e : arr) { JsonObject o = e.getAsJsonObject(); out.add(new SceneScript.Line(o.get("at").getAsDouble(), o.get("do").getAsString(), o.has("when") ? o.get("when").getAsString() : "", o)); }
			return out;
		} catch (Exception ex) { throw new RuntimeException(ex); }
	}

	static String last(List<String> l) { return l.isEmpty() ? "(none)" : l.get(l.size() - 1); }

	static void run(Talk t, double seconds) { for (int i = 0; i < Math.round(seconds * 20); i++) t.tick(); }

	public static void main(String[] a) {
		// 1. lines fire at their times
		Host h = new Host();
		Talk t = new Talk(List.of(line(1, "sub", "", "a"), line(3, "sub", "", "b")), h, true, 2.0, () -> h.finished++);
		run(t, 1.5); check(h.shown.equals(List.of("a")), "first line after 1.5 s: " + h.shown);
		// 2. squad far: the clock stops; resume without repeating
		h.near = false; run(t, 30); check(h.shown.equals(List.of("a")), "nothing while the squad is away: " + h.shown);
		h.near = true; run(t, 2); check(h.shown.equals(List.of("a", "b")), "resumes where it stopped: " + h.shown);
		check(h.finished == 0, "not finished before the tail");
		run(t, 3); check(h.finished == 1, "finished once: " + h.finished);
		run(t, 10); check(h.finished == 1 && h.shown.size() == 2, "never repeats after finishing");
		// 3. a solo scene (cabin) ignores the squad distance
		Host c = new Host(); c.near = false;
		Talk ct = new Talk(List.of(line(1, "sub", "", "x")), c, false, 1.0, () -> c.finished++);
		run(ct, 1.5); check(c.shown.size() == 1, "a seated scene needs no squad");
		// 4. a choice blocks the clock; only the chosen answer plays; the clock jumps to the answer
		Host k = new Host();
		Talk kt = new Talk(List.of(line(1, "sub", "", "q"), line(2, "choice", "", ""), line(20, "sub", "c1=1", "A"), line(20, "sub", "c1=2", "B"), line(22, "sub", "", "after")), k, true, 1.0, () -> k.finished++);
		run(kt, 60); check(k.shown.equals(List.of("q")), "blocked while choosing: " + k.shown);
		k.choice = 2; k.done.run(); run(kt, 1.0); check(k.shown.equals(List.of("q", "B")), "answer plays at once, only the chosen one: " + k.shown);
		run(kt, 5); check(k.shown.equals(List.of("q", "B", "after")) && k.finished == 1, "continues after: " + k.shown);
		// 5. a spoken line holds the clock until its voice is over: nobody talks over anybody
		Host v = new Host(); v.voice.put("long", 3.0); v.voice.put("last", 2.0);
		Talk vt = new Talk(List.of(line(1, "sub", "", "long"), line(2, "sub", "", "next"), line(6, "sub", "", "last")), v, false, 0.5, () -> v.finished++);
		run(vt, 3.9); check(v.shown.equals(List.of("long")), "next line waits for the voice: " + v.shown);
		run(vt, 0.6); check(v.shown.equals(List.of("long", "next")), "then follows after a short breath: " + v.shown);
		run(vt, 4.5); check(v.shown.equals(List.of("long", "next", "last")), "the gaps after an unvoiced line are kept: " + v.shown);
		check(v.finished == 0, "not finished while the last voice is still speaking");
		run(vt, 2.5); check(v.finished == 1, "finished once the last voice is over: " + v.finished);
		// 6. a line timed from the voice before it: it can cut in before that voice ends, or leave a beat, whatever its slot says
		Host o = new Host(); o.voice.put("a", 3.0); o.voice.put("cut", 1.0); o.voice.put("beat", 1.0);
		Talk ot = new Talk(List.of(line(1, "sub", "", "a"), after(30, -0.5, "", "cut"), after(60, 0.8, "", "beat"), line(63, "sub", "", "end")), o, false, 0.5, () -> o.finished++);
		run(ot, 3.4); check(o.shown.equals(List.of("a")), "not before the cut-in point: " + o.shown);
		run(ot, 0.2); check(o.shown.equals(List.of("a", "cut")), "cuts in half a second before the first voice ends: " + o.shown);
		run(ot, 1.6); check(o.shown.equals(List.of("a", "cut")), "waits out its beat after the cut-in: " + o.shown);
		run(ot, 0.3); check(o.shown.equals(List.of("a", "cut", "beat")), "then speaks, long before its old slot: " + o.shown);
		run(ot, 4.5); check(o.shown.size() == 4, "a plain line afterwards keeps its old slot spacing: " + o.shown);
		// 7. after a decision the answer comes at once, and only the chosen answer's reply follows it
		Host q = new Host(); q.voice.put("ask", 2.0); q.voice.put("A", 1.0); q.voice.put("B", 1.0); q.voice.put("replyA", 1.0); q.voice.put("replyB", 1.0);
		Talk qt = new Talk(List.of(line(1, "sub", "", "ask"), line(2, "choice", "", ""), after(20, 0.15, "c1=1", "A"), after(20, 0.15, "c1=2", "B"),
				after(24, 0.1, "c1=1", "replyA"), after(24, 0.1, "c1=2", "replyB")), q, false, 0.5, () -> q.finished++);
		run(qt, 8); check(q.shown.equals(List.of("ask")), "held at the decision: " + q.shown);
		q.choice = 2; q.done.run(); run(qt, 0.3); check(q.shown.equals(List.of("ask", "B")), "the answer follows the decision at once: " + q.shown);
		run(qt, 1.3); check(q.shown.equals(List.of("ask", "B", "replyB")), "and the reply follows the answer: " + q.shown);
		run(qt, 3); check(q.finished == 1, "finished: " + q.finished);
		// 8. the real overwatch (S6): the choice "And you? / Understood. / Nod." holds the talk, then your answer and Walker's matching reply follow at once
		for (int pick = 1; pick <= 3; pick++) {
			final int p = pick;
			Host w = new Host() { @Override public boolean whenHolds(String c) { return c.isEmpty() || c.equals("c5=" + p); } };
			List<SceneScript.Line> s6 = scene("s6");
			check(!s6.isEmpty(), "the overwatch has lines");
			Talk wt = new Talk(s6, w, false, 1.5, () -> w.finished++);
			run(wt, 120); check(w.done != null && w.shown.get(w.shown.size() - 1).startsWith("Hale. If I ever say"), "held at the overwatch choice: " + last(w.shown));
			int before = w.shown.size(); w.choice = p; w.done.run(); run(wt, 0.5);
			String answer = p == 1 ? "And you?" : p == 2 ? "Understood." : "[you nod.]";
			check(w.shown.size() == before + 1 && w.shown.get(before).equals(answer), "answer " + p + " comes at once: " + last(w.shown));
			run(wt, 4);
			String reply = p == 1 ? "I am old. Old men walk." : "Good.";   // the script has Walker answer a nod with "Good." too
			if (reply != null) check(w.shown.contains(reply), "Walker's reply to answer " + p + ": " + w.shown.subList(before, w.shown.size()));
			for (String other : new String[] {"And you?", "Understood.", "[you nod.]", "I am old. Old men walk.", "Good."})
				if (!other.equals(answer) && !other.equals(reply)) check(!w.shown.contains(other), "answer " + p + " never shows \"" + other + "\"");
			run(wt, 120); check(w.finished == 1 && last(w.shown).startsWith("Yeah. Yeah, bagging it"), "the overwatch ends on Tommo bagging the camera: " + last(w.shown));
		}
		System.out.println(failures == 0 ? "all talk tests passed" : failures + " failures");
		System.exit(failures == 0 ? 0 : 1);
	}
}
