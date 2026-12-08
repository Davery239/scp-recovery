package com.daver.scp.client.cinematic;

import java.util.ArrayList;
import java.util.List;

/** Everything that happens in one cinematic, written as data: camera shots, effects, subtitles, titles, sound. */
public final class Script {
	public record Sub(double start, double end, String speaker, String text) {}
	public record Title(double start, double end, String text, float scale, int rgb) {}
	/** Camera key: time, then position (right, up, forward), then yaw and pitch in degrees. */
	public record CamKey(double t, double right, double up, double forward, double yaw, double pitch) {}
	/** A hard-cut camera shot with its own keys (no blending with the shot before). */
	public record Shot(double start, double end, List<CamKey> keys) {}
	/** Lower-left credit that types itself in. */
	public record Credit(double start, double end, String text) {}
	/** Small top-left document header with a blinking REC dot. */
	public record Header(double start, double end, String text) {}
	/** A full-frame archive still (texture name without path) shown inside the letterbox. */
	public record Still(double start, double end, String texture) {}
	/** A rubber-stamp style label, rotated. */
	public record Stamp(double start, double end, String text, int rgb) {}
	/** One-shot sound at a time. */
	public record Cue(double t, String sound, float volume, float pitch) {}
	/** Looping sound with a volume that changes over time. */
	public record Loop(String sound, double start, double end, Track volume) {}

	public double duration;
	/** true: camera and helicopter coordinates are (east, up above ground, south) from where the player stood, yaw is absolute. */
	public boolean worldFrame = false;
	/** Added to every camera height: for scenes that play on ground lower (negative) or higher than where they started. */
	public double dy = 0;
	/** true: black bars so the picture is 2.39:1 on any screen. */
	public boolean scope = false;
	/** The mission's own lines (sent live by the server while this plays) are drawn as captions, so they stay in time with the voices. */
	public boolean liveCaptions = false;
	public String score = null;              // music file played from the start
	public final List<CamKey> camera = new ArrayList<>();
	public final List<Shot> shots = new ArrayList<>();
	public final List<CamKey> heli = new ArrayList<>();
	public final List<Sub> subs = new ArrayList<>();
	public final List<Title> titles = new ArrayList<>();
	public final List<Credit> credits = new ArrayList<>();
	public final List<Header> headers = new ArrayList<>();
	public final List<Still> stills = new ArrayList<>();
	public final List<Stamp> stamps = new ArrayList<>();
	public final List<Cue> cues = new ArrayList<>();
	public final List<Loop> loops = new ArrayList<>();
	public final List<Double> heartbeats = new ArrayList<>();
	/** 0 = clear, 1 = fully black. */
	public final Track fade = new Track();
	public final Track flash = new Track();           // white flash 0..1
	public final Track dazed = new Track();
	public final Track vignette = new Track();        // red edges
	public final Track softVignette = new Track();    // black round vignette
	public final Track grain = new Track();           // film grain strength 0..1
	public final Track grade = new Track();           // cold colour grade strength 0..1
	public final Track bars = new Track();
	public final Track walk = new Track();
	public final Track fov = new Track();             // degrees added to the field of view
	public final Track shake = new Track();           // camera shake 0..1
	public final Track aim = new Track();             // 0..1 how much the camera looks at the helicopter
	public final Track rel = new Track();             // 0..1 how much the camera is placed relative to the helicopter
	public final Track relRight = new Track(), relUp = new Track(), relFwd = new Track();
	public final Track relLag = new Track();          // seconds the chase camera trails behind the helicopter

	private List<CamKey> current = null;

	public Script beginShot(double start, double end) {
		current = new ArrayList<>();
		shots.add(new Shot(start, end, current));
		return this;
	}

	public Script cam(double t, double right, double up, double forward, double yaw, double pitch) {
		(current != null ? current : camera).add(new CamKey(t, right, up, forward, yaw, pitch));
		return this;
	}

	public Script heli(double t, double east, double clearance, double south) {
		heli.add(new CamKey(t, east, clearance, south, 0, 0));
		return this;
	}

	/** Draw the tape playback layer over this cinematic; from tapeStop on the tape shows STOP (negative = never). */
	public boolean tape = false; public double tapeStop = -1;

	/** Lift the picture's brightness while this plays (a helmet camera's low-light gain), so night scenes stay readable. */
	public boolean brighten = false;

	/**
	 * A shot that films a character wherever it actually is, instead of a fixed spot. subject / target: "tommo", "dana", "captain",
	 * "walker", "scp" or "player". Without a target the camera sits dist blocks back along world heading yaw (0 = looking south) and looks
	 * at the subject; with a target it stands behind the subject on the line to the target (over the shoulder) and looks at the target.
	 * up: camera height above the subject's feet; side: offset to the right; dolly: change of dist over the shot; lookUp: height looked at.
	 */
	public record Follow(double start, double end, String subject, String target, double yaw, double dist, double up, double side, double dolly, double lookUp) {}
	public final List<Follow> follows = new ArrayList<>();

	public Script follow(double start, double end, String subject, double yaw, double dist, double up, double dolly, double lookUp) {
		follows.add(new Follow(start, end, subject, null, yaw, dist, up, 0, dolly, lookUp)); return this;
	}
	public Script over(double start, double end, String subject, String target, double dist, double side, double up, double lookUp) {
		follows.add(new Follow(start, end, subject, target, 0, dist, up, side, 0, lookUp)); return this;
	}

	public Script sub(double start, double end, String speaker, String text) { subs.add(new Sub(start, end, speaker, text)); return this; }
	public Script title(double start, double end, String text, float scale, int rgb) { titles.add(new Title(start, end, text, scale, rgb)); return this; }
	public Script credit(double start, double end, String text) { credits.add(new Credit(start, end, text)); return this; }
	public Script header(double start, double end, String text) { headers.add(new Header(start, end, text)); return this; }
	public Script still(double start, double end, String texture) { stills.add(new Still(start, end, texture)); return this; }
	public Script stamp(double start, double end, String text, int rgb) { stamps.add(new Stamp(start, end, text, rgb)); return this; }
	public Script cue(double t, String sound, float volume, float pitch) { cues.add(new Cue(t, sound, volume, pitch)); return this; }
	public Script loop(String sound, double start, double end, Track volume) { loops.add(new Loop(sound, start, end, volume)); return this; }
}
