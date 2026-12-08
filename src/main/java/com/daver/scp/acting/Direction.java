package com.daver.scp.acting;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * How each line is directed (assets/scp_recovery/acting/direction.json, keyed "SPEAKER|text" like the voices): the camera shot, who
 * does which gesture when, each face, and where eyes go if not to the speaker.
 */
public final class Direction {
	public record Act(String who, String clip, double at, double secs) {}
	/** A change of shot part-way through a line (usually to whoever the line lands on). */
	public record Cut(double at, String shot) {}
	/** mask: seconds into the line at which everybody pulls their mask up, or -1. */
	/** bump: the helicopter drops as this line appears. */
	public record Line(String shot, List<Act> acts, Map<String, String> mood, Map<String, String> look, double mask, List<Cut> cuts, boolean bump) {}

	private static Map<String, Line> lines = null;

	public static synchronized Line of(String key) {
		if (lines == null) lines = load();
		return lines.get(key);
	}

	public static synchronized Set<String> keys() {
		if (lines == null) lines = load();
		return lines.keySet();
	}

	/** A name's soldier number (0..3 the squad, 4 the player), or -1. */
	public static int number(String who) {
		return switch (who) { case "CAPTAIN" -> 0; case "WALKER" -> 1; case "TOMMO" -> 2; case "DANA" -> 3; case "FOUR" -> 4; default -> -1; };
	}

	private static Map<String, Line> load() {
		Map<String, Line> out = new HashMap<>();
		try (InputStream in = Direction.class.getResourceAsStream("/assets/scp_recovery/acting/direction.json")) {
			if (in == null) return out;
			JsonObject root = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
			for (var e : root.entrySet()) {
				if (e.getKey().startsWith("_")) continue;
				JsonObject o = e.getValue().getAsJsonObject();
				List<Act> acts = new ArrayList<>();
				if (o.has("do")) for (var a : o.getAsJsonArray("do")) {
					JsonArray v = a.getAsJsonArray();
					acts.add(new Act(v.get(0).getAsString(), v.get(1).getAsString(), v.size() > 2 ? v.get(2).getAsDouble() : 0, v.size() > 3 ? v.get(3).getAsDouble() : 0));
				}
				List<Cut> cuts = new ArrayList<>();
				if (o.has("cuts")) for (var c : o.getAsJsonArray("cuts")) cuts.add(new Cut(c.getAsJsonArray().get(0).getAsDouble(), c.getAsJsonArray().get(1).getAsString()));
				out.put(e.getKey(), new Line(o.has("shot") ? o.get("shot").getAsString() : "", acts, map(o, "mood"), map(o, "look"), o.has("mask") ? o.get("mask").getAsDouble() : -1, cuts, o.has("bump")));
			}
		} catch (Exception ex) {
			System.err.println("[scp] direction could not be read: " + ex);
		}
		return out;
	}

	private static Map<String, String> map(JsonObject o, String name) {
		Map<String, String> out = new HashMap<>();
		if (o.has(name)) for (var e : o.getAsJsonObject(name).entrySet()) out.put(e.getKey(), e.getValue().getAsString());
		return out;
	}
}
