package com.daver.scp.mission;

import com.daver.scp.ScpMod;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The timed lines of the mission (subtitles, sounds, cards, hints) live in a plain data file, assets/scp_recovery/missions/mission1.json,
 * so timing and wording can be changed without touching the game code. This class only loads and validates that file;
 * MissionController.script(scene) plays one scene's lines. Anything that needs game logic (kills, spawns, choices) stays in code.
 */
public final class SceneScript {
	public record Line(double at, String type, String when, JsonObject data) {}

	private static final String PATH = "/assets/scp_recovery/missions/mission1.json";
	private static final java.util.Set<String> TYPES = java.util.Set.of("sub", "subR", "snd", "card", "hint", "ui", "fade", "choice", "use", "gate", "rifle", "targets");
	private static Map<String, List<Line>> scenes = null;
	private static final Map<String, String> places = new HashMap<>();

	/** Hale's thought for a place on the escape route ("hiker", "truck"), or "" (from the script's {near place} lines). */
	public static synchronized String place(String id) { if (scenes == null) scenes = load(); return places.getOrDefault(id, ""); }

	public static synchronized List<Line> lines(String scene) {
		if (scenes == null) scenes = load();
		return scenes.getOrDefault(scene, List.of());
	}

	/** Re-reads the file (used when the mission is restarted). */
	public static synchronized void reload() { scenes = null; }

	private static Map<String, List<Line>> load() {
		Map<String, List<Line>> out = new HashMap<>();
		try (InputStream in = SceneScript.class.getResourceAsStream(PATH)) {
			if (in == null) { ScpMod.LOGGER.error("Mission script missing: {}", PATH); return out; }
			JsonObject root = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
			int count = 0;
			for (Map.Entry<String, JsonElement> e : root.entrySet()) {
				if (e.getKey().equals("_places")) { places.clear(); for (var p : e.getValue().getAsJsonObject().entrySet()) places.put(p.getKey(), p.getValue().getAsString()); continue; }
				if (e.getKey().startsWith("_")) continue;   // comments
				List<Line> list = new ArrayList<>();
				JsonArray arr = e.getValue().getAsJsonArray();
				for (int i = 0; i < arr.size(); i++) {
					JsonObject o = arr.get(i).getAsJsonObject();
					String type = o.get("do").getAsString();
					if (!TYPES.contains(type)) { ScpMod.LOGGER.error("Mission script: scene {} line {} has unknown action '{}'", e.getKey(), i, type); continue; }
					list.add(new Line(o.get("at").getAsDouble(), type, o.has("when") ? o.get("when").getAsString() : "", o));
					count++;
				}
				out.put(e.getKey(), list);
			}
			ScpMod.LOGGER.info("Mission script loaded: {} scenes, {} lines", out.size(), count);
		} catch (Exception ex) {
			ScpMod.LOGGER.error("Mission script could not be read", ex);
		}
		return out;
	}
}
