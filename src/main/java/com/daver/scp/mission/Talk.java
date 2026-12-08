package com.daver.scp.mission;

import java.util.List;

/**
 * A scene's conversation as a clock. Lines fire as the talk time passes them. In a walking scene the clock runs only while a squad
 * member is near the player, so stray off and the talk waits; it also stops while the player is asked to do something (a choice,
 * an errand, reaching a spot, a shooting drill). Plain Java, so it can be tested without the game (tools/tests/TalkTest.java).
 */
public final class Talk {
	/** Line actions that stop the clock until the host calls the "done" it is given. */
	public static final java.util.Set<String> BLOCKING = java.util.Set.of("choice", "use", "gate", "targets");

	public interface Host {
		boolean squadNear();
		/** How long the voice of a line lasts, in seconds (0 for a line nobody speaks aloud). */
		default double speakSecs(SceneScript.Line line) { return 0; }
		boolean whenHolds(String condition);
		/** Show or play an ordinary line (subtitle, sound, card, giving the rifle). */
		void line(SceneScript.Line line);
		/** Start a blocking action and call done when it is over. */
		void block(SceneScript.Line line, Runnable done);
		void log(String message);
	}

	private final List<SceneScript.Line> lines;
	private final Host host;
	private final boolean needsSquad;
	private final double tail;
	private final Runnable finished;
	private int next = 0;
	private double time = 0, lastFired = 0, speaking = 0;
	/** Seconds left of the last voice; keeps counting down below zero, so a line can be timed from where that voice ends. */
	private double left = -999;
	private static final double BREATH = 0.25;
	private boolean blocked = false, over = false, waiting = false;

	/** needsSquad: a walking scene (false when everyone is seated together). tail: seconds after the last line before finished runs. */
	public Talk(List<SceneScript.Line> lines, Host host, boolean needsSquad, double tail, Runnable finished) {
		this.lines = lines; this.host = host; this.needsSquad = needsSquad; this.tail = tail; this.finished = finished;
	}

	public boolean over() { return over; }

	/** Advance by one game tick (1/20 s). */
	public void tick() {
		if (over || blocked) return;
		if (needsSquad && !host.squadNear()) {
			if (!waiting) { waiting = true; host.log("talk waits: no squad member within 12 blocks"); }
			return;
		}
		if (waiting) { waiting = false; host.log("talk resumes"); }
		if (speaking > 0) speaking -= 0.05;
		left -= 0.05;
		if (!timedFromVoice()) {
			// someone is still talking and the next line is due: the clock waits for them
			if (speaking > 1e-9 && (next >= lines.size() || lines.get(next).at() <= time + 0.05 + 1e-9)) return;
			time += 0.05;
		}
		while (!blocked && next < lines.size()) {
			SceneScript.Line l = lines.get(next);
			if (timedFromVoice()) { if (left > -l.data().get("after").getAsDouble() + 1e-9) break; }
			else if (speaking > 1e-9 || l.at() > time + 1e-9) break;
			next++;
			if (!l.when().isEmpty() && !host.whenHolds(l.when())) continue;
			time = Math.max(time, l.at());
			lastFired = time;
			if (BLOCKING.contains(l.type())) {
				blocked = true;
				host.block(l, this::unblock);
			} else {
				host.line(l);
				double secs = host.speakSecs(l);
				if (secs > 0) { speaking = secs + BREATH; left = secs; }
			}
		}
		if (!blocked && speaking <= 1e-9 && next >= lines.size() && time >= lastFired + tail) {
			over = true;
			finished.run();
		}
	}

	/** Whether the next line is timed from the voice before it ("after": seconds; negative cuts in) instead of by its slot. */
	private boolean timedFromVoice() { return next < lines.size() && lines.get(next).data().has("after"); }

	/** The blocking action is over: skip the dead air up to the next line. */
	private void unblock() {
		blocked = false;
		left = 0; speaking = 0;   // the decision is made now: an answer timed from the voice comes straight away
		if (next < lines.size()) time = Math.max(time, lines.get(next).at() - 0.3);
		lastFired = time;
	}
}
