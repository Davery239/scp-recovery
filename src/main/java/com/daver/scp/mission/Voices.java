package com.daver.scp.mission;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/**
 * The spoken lines (assets/scp_recovery/missions/voices.json, written by tools/make_voices.py), looked up by speaker and words:
 * the server uses the length so nobody talks over anybody, the client plays the sound and moves the speaker with its loudness.
 */
public final class Voices {
	/** sound: the sound event path; secs: length; loud: loudness 0..1, 20 values a second; reactWho/reactHow: a listener's reaction or "". */
	public record Voice(String sound, double secs, float[] loud, String reactWho, String reactHow) {
		/** Loudness at a time into the line. */
		public float at(double seconds) {
			int i = (int) (seconds * 20);
			return i >= 0 && i < loud.length ? loud[i] : 0f;
		}
	}

	private static Map<String, Voice> voices = null;

	public static synchronized Voice of(String who, String text) {
		if (voices == null) voices = load();
		return voices.get(who + "|" + text);
	}

	private static Map<String, Voice> load() {
		Map<String, Voice> out = new HashMap<>();
		try (InputStream in = Voices.class.getResourceAsStream("/assets/scp_recovery/missions/voices.json")) {
			if (in == null) return out;   // a build without voices: subtitles only
			JsonObject root = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
			for (var e : root.entrySet()) {
				JsonObject o = e.getValue().getAsJsonObject();
				var env = o.getAsJsonArray("env");
				float[] loud = new float[env.size()];
				for (int i = 0; i < loud.length; i++) loud[i] = env.get(i).getAsFloat();
				JsonObject r = o.has("react") ? o.getAsJsonObject("react") : null;
				out.put(e.getKey(), new Voice(o.get("sound").getAsString(), o.get("secs").getAsDouble(), loud,
						r == null ? "" : r.get("who").getAsString(), r == null ? "" : r.get("how").getAsString()));
			}
		} catch (Exception ex) {
			com.daver.scp.ScpMod.LOGGER.error("Voice list could not be read", ex);
		}
		return out;
	}
}
