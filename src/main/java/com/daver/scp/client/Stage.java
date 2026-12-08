package com.daver.scp.client;

import com.daver.scp.ScpMod;
import com.daver.scp.acting.Direction;
import com.daver.scp.acting.Performer;
import com.daver.scp.entity.SoldierEntity;
import com.daver.scp.mission.Voices;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.client.sound.SoundInstance;
import net.minecraft.entity.Entity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.random.Random;

import java.util.ArrayList;
import java.util.List;

/**
 * Who is speaking right now and how the line is directed. A spoken subtitle plays its voice from the speaker's place; the squad's
 * acting (SoldierActing) and the film camera (cinematic/Director) read from here.
 */
public final class Stage {
	private Stage() {}

	/** Speaker numbers: the squad's SoldierEntity variants, then these. */
	public static final int PLAYER = 4, OTHER = 5, GROUP = 6, NOBODY = -1;

	private static int speaker = NOBODY, addressee = NOBODY, previous = NOBODY;
	private static long since = 0, lineSince = 0, maskAt = Long.MAX_VALUE;
	private static Voices.Voice voice = null;
	private static SoundInstance playing = null, otherPlaying = null;
	/** Somebody still talking underneath the newest line (people cut each other off). */
	private static int otherSpeaker = NOBODY;
	private static long otherSince = 0;
	private static Voices.Voice otherVoice = null;
	private static Direction.Line directed = null;
	private static int serial = 0;
	/** A gesture somebody is in the middle of: who, which, when it began and when it ends (milliseconds). */
	private static final class Running { int who; String clip; long start, end; double secs; }
	private static final List<Running> running = new ArrayList<>();

	private static long clock = 0, realLast = 0;

	/** Milliseconds on a clock that stops while the game is paused (as the voices do), so lips, gestures and cuts stay in step. */
	public static long now() { return clock; }

	/** Called once a frame. */
	public static void runClock() {
		long real = System.currentTimeMillis();
		if (realLast != 0 && !MinecraftClient.getInstance().isPaused()) clock += Math.min(250, real - realLast);
		realLast = real;
	}

	public static int speaker() { return speaker; }
	public static int addressee() { return addressee; }
	public static Voices.Voice voice() { return voice; }
	/** Seconds since the current spoken line began. */
	public static double time() { return (now() - since) / 1000.0; }
	/** Whether the line is still being spoken (or only just over). */
	public static boolean live(double after) { return voice != null && time() < voice.secs() + after; }
	/** Whether this soldier's own voice is sounding now, on the newest line or on one being talked over. */
	public static boolean speaking(int who) {
		return (speaker == who && live(0)) || (otherSpeaker == who && otherVoice != null && (now() - otherSince) / 1000.0 < otherVoice.secs());
	}
	/** How loud this soldier's voice is right now, 0..1. */
	public static float loudness(int who) {
		if (speaker == who && live(0)) return voice.at(time());
		if (speaking(who)) return otherVoice.at((now() - otherSince) / 1000.0);
		return 0;
	}

	/** The direction of the newest directed line (null before the first), and a number that changes with each one. */
	public static Direction.Line directed() { return directed; }
	public static int serial() { return serial; }
	public static double directedTime() { return (now() - lineSince) / 1000.0; }
	/** Whether the squad have pulled their masks up. */
	public static boolean masked() { return now() >= maskAt; }

	/** A new scene begins with bare faces. */
	public static void clearMasks() { maskAt = Long.MAX_VALUE; }

	/** The face this soldier wears for the current line. */
	public static String mood(int who) {
		return directed == null || directedTime() > 8 ? "neutral" : directed.mood().getOrDefault(name(who), "neutral");
	}

	/** Where the direction says this soldier looks ("DOWN", "HAND", "COCKPIT" or a name), or null to follow the talk. */
	public static String look(int who) { return directed == null || directedTime() > 7 ? null : directed.look().get(name(who)); }

	/** The gestures this soldier is performing now. */
	public static List<Performer.Active> gestures(int who) {
		long now = now();
		running.removeIf(r -> now > r.end + 100);
		List<Performer.Active> out = new ArrayList<>();
		for (Running r : running) if (r.who == who && now >= r.start)
			out.add(new Performer.Active(r.clip, (now - r.start) / 1000.0, r.secs));
		return out;
	}

	public static void speak(String who, String text) {
		Direction.Line d = Direction.of(who + "|" + text);
		Voices.Voice v = Voices.of(who, text);
		long now = now();
		if (d != null) {
			directed = d; lineSince = now; serial++;
			if (d.mask() >= 0) maskAt = now + (long) (d.mask() * 1000);
			if (d.bump()) MissionClient.jolt();
			for (Direction.Act a : d.acts()) gesture(Direction.number(a.who()), a.clip(), now + (long) (a.at() * 1000), a.secs());
		}
		if (v == null) return;
		MinecraftClient mc = MinecraftClient.getInstance();
		int s = number(who);
		if (speaker >= 0 && speaker != s) previous = speaker;
		if (live(0) && speaker != s) { otherSpeaker = speaker; otherVoice = voice; otherSince = since; otherPlaying = playing; }
		speaker = s; voice = v; since = now;
		// spoken to: the new man when he is named, otherwise whoever spoke before
		addressee = s != PLAYER && (text.contains("Hale") || text.contains("Sam") || text.toLowerCase().contains("new guy")) ? PLAYER
				: s == SoldierEntity.CAPTAIN ? GROUP : previous;   // the Captain speaks to all of them
		Identifier id = new Identifier(ScpMod.MOD_ID, v.sound());
		// in the cabin everyone is on the intercom: equally clear from every camera; outdoors a voice comes from its speaker
		SoldierEntity from = s == PLAYER || com.daver.scp.client.cinematic.Director.active() ? null : soldier(mc, s);
		playing = from != null
				? new PositionedSoundInstance(id, SoundCategory.VOICE, 1f, 1f, Random.create(), false, 0, SoundInstance.AttenuationType.LINEAR, from.getX(), from.getEyeY(), from.getZ(), false)
				: new PositionedSoundInstance(id, SoundCategory.VOICE, s == PLAYER ? 0.85f : 1f, 1f, Random.create(), false, 0, SoundInstance.AttenuationType.NONE, 0, 0, 0, true);
		mc.getSoundManager().play(playing);
	}

	private static void gesture(int who, String clip, long start, double secs) {
		var c = com.daver.scp.acting.Clips.get(clip);
		if (who < 0 || c == null) return;
		// a new gesture takes over from the one before: the old one lets go as this one comes in
		for (Running r : running) if (r.who == who && r.start < start && r.end > start + 400) {   // never one that is still to come
			r.secs = Math.max(0.5, (start + 400 - r.start) / 1000.0); r.end = r.start + (long) (r.secs * 1000);
		}
		Running r = new Running(); r.who = who; r.clip = clip; r.start = start; r.secs = secs > 0 ? secs : c.length(); r.end = start + (long) (r.secs * 1000);
		running.add(r);
	}

	public static void reset() {
		if (playing != null) MinecraftClient.getInstance().getSoundManager().stop(playing);
		if (otherPlaying != null) MinecraftClient.getInstance().getSoundManager().stop(otherPlaying);
		playing = null; otherPlaying = null; voice = null; otherVoice = null; speaker = addressee = previous = otherSpeaker = NOBODY;
		directed = null; running.clear(); maskAt = Long.MAX_VALUE;
	}

	private static int number(String who) {
		int n = Direction.number(who);
		return n >= 0 ? n : OTHER;
	}

	private static String name(int who) {
		return switch (who) { case 0 -> "CAPTAIN"; case 1 -> "WALKER"; case 2 -> "TOMMO"; case 3 -> "DANA"; case 4 -> "FOUR"; default -> ""; };
	}

	/** The nearby soldier with that number (4: the player's stand-in in film shots), or null. */
	public static SoldierEntity soldier(MinecraftClient mc, int variant) {
		if (mc.world == null || mc.player == null || variant < 0 || variant > 4) return null;
		SoldierEntity best = null;
		for (Entity e : mc.world.getEntities())
			if (e instanceof SoldierEntity s && s.getVariant() == variant && (best == null || s.squaredDistanceTo(mc.player) < best.squaredDistanceTo(mc.player))) best = s;
		return best != null && best.squaredDistanceTo(mc.player) < 40 * 40 ? best : null;
	}
}
