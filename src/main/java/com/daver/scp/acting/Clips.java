package com.daver.scp.acting;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The gestures (assets/scp_recovery/acting/clips.json). In a clip, "set" bones are posed to the given angles (arms), "add" bones are
 * turned by that much on top of how they sit (chest, head), "move" bones are shifted, and "show" names props in the hand.
 */
public final class Clips {
	/** One key: time in seconds, then the three numbers. */
	public record Key(double t, float x, float y, float z) {}
	public record Clip(String name, double length, boolean hold, Map<String, List<Key>> set, Map<String, List<Key>> add, Map<String, List<Key>> move,
			List<String> show) {}

	private static final double IN = 0.35, OUT = 0.45;
	private static Map<String, Clip> clips = null;

	public static synchronized Clip get(String name) {
		if (clips == null) clips = load();
		return clips.get(name);
	}

	public static synchronized Set<String> names() {
		if (clips == null) clips = load();
		return clips.keySet();
	}

	/** How strongly a clip shows at a moment: it eases in, and (unless it holds) eases out again before its end. */
	public static float weight(Clip c, double t, double secs) {
		if (t <= 0) return 0;
		double w = Math.min(1, t / IN);
		if (!c.hold()) w = Math.min(w, Math.max(0, (secs - t) / OUT));
		return (float) smooth(w);
	}

	/** The clip's own clock: a clip played for longer than it is written holds its middle. */
	public static double local(Clip c, double t, double secs) {
		if (secs <= c.length()) return t * c.length() / Math.max(0.01, secs);
		double half = c.length() / 2;
		if (t < half) return t;
		if (t > secs - half) return c.length() - (secs - t);
		return half;
	}

	public static float[] sample(List<Key> keys, double t) {
		Key a = keys.get(0);
		if (t <= a.t()) return new float[] {a.x(), a.y(), a.z()};
		for (int i = 1; i < keys.size(); i++) {
			Key b = keys.get(i);
			if (t <= b.t()) {
				float f = (float) smooth((t - a.t()) / Math.max(1e-6, b.t() - a.t()));
				return new float[] {a.x() + (b.x() - a.x()) * f, a.y() + (b.y() - a.y()) * f, a.z() + (b.z() - a.z()) * f};
			}
			a = b;
		}
		return new float[] {a.x(), a.y(), a.z()};
	}

	private static double smooth(double f) { f = Math.max(0, Math.min(1, f)); return f * f * (3 - 2 * f); }

	private static Map<String, Clip> load() {
		Map<String, Clip> out = new LinkedHashMap<>();
		try (InputStream in = Clips.class.getResourceAsStream("/assets/scp_recovery/acting/clips.json")) {
			if (in == null) return out;
			JsonObject root = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
			for (var e : root.entrySet()) {
				if (e.getKey().startsWith("_")) continue;
				JsonObject o = e.getValue().getAsJsonObject();
				List<String> show = new ArrayList<>();
				if (o.has("show")) for (var s : o.getAsJsonArray("show")) show.add(s.getAsString());
				out.put(e.getKey(), new Clip(e.getKey(), o.get("length").getAsDouble(), o.has("hold") && o.get("hold").getAsBoolean(),
						channels(o, "set"), channels(o, "add"), channels(o, "move"), show));
			}
		} catch (Exception ex) {
			System.err.println("[scp] acting clips could not be read: " + ex);
		}
		return out;
	}

	private static Map<String, List<Key>> channels(JsonObject clip, String kind) {
		Map<String, List<Key>> out = new LinkedHashMap<>();
		if (!clip.has(kind)) return out;
		for (var bone : clip.getAsJsonObject(kind).entrySet()) {
			List<Key> keys = new ArrayList<>();
			for (var k : bone.getValue().getAsJsonArray()) {
				JsonArray a = k.getAsJsonArray();
				keys.add(new Key(a.get(0).getAsDouble(), a.get(1).getAsFloat(), a.get(2).getAsFloat(), a.get(3).getAsFloat()));
			}
			out.put(bone.getKey(), keys);
		}
		return out;
	}
}
