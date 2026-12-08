import com.daver.scp.acting.*;
import com.google.gson.*;
import java.io.*;
import java.nio.charset.StandardCharsets;

/** Reads pose requests (JSON array) from stdin and writes the poses the game would draw, starting from the seated animation. */
public class ActingDump {
	public static void main(String[] args) throws Exception {
		JsonArray reqs = JsonParser.parseReader(new InputStreamReader(System.in, StandardCharsets.UTF_8)).getAsJsonArray();
		JsonObject sit = JsonParser.parseReader(new InputStreamReader(ActingDump.class.getResourceAsStream("/assets/scp_recovery/animations/entity/soldier.animation.json"), StandardCharsets.UTF_8))
				.getAsJsonObject().getAsJsonObject("animations").getAsJsonObject("animation.soldier.sit").getAsJsonObject("bones");
		JsonArray out = new JsonArray();
		for (JsonElement e : reqs) {
			JsonObject q = e.getAsJsonObject();
			Pose p = new Pose();
			for (var b : sit.entrySet()) for (var ch : b.getValue().getAsJsonObject().entrySet()) {
				JsonElement v = ch.getValue();
				if (v.isJsonObject()) v = v.getAsJsonObject().entrySet().iterator().next().getValue();
				float[] to = ch.getKey().equals("rotation") ? p.get(b.getKey()).rot : p.get(b.getKey()).pos;
				for (int i = 0; i < 3; i++) to[i] = v.getAsJsonArray().get(i).getAsFloat();
			}
			if (q.has("base")) for (var b : q.getAsJsonObject("base").entrySet()) for (int i = 0; i < 3; i++) p.get(b.getKey()).rot[i] = b.getValue().getAsJsonArray().get(i).getAsFloat();   // (props start hidden unless a clip shows them)
			Performer.Input in = new Performer.Input();
			in.who = q.get("who").getAsInt(); in.time = num(q, "time", 1);
			in.gazeYaw = num(q, "gazeYaw", 0); in.gazePitch = num(q, "gazePitch", 0); in.gazeWeight = num(q, "gazeWeight", 1);
			in.loud = num(q, "loud", 0); in.speaking = in.loud > 0; in.mask = q.has("mask") && q.get("mask").getAsBoolean();
			if (q.has("mood")) { in.mood = q.get("mood").getAsString(); in.moodWeight = 1; }
			if (q.has("clips")) for (JsonElement c : q.getAsJsonArray("clips")) { JsonArray a = c.getAsJsonArray(); in.clips.add(new Performer.Active(a.get(0).getAsString(), a.get(1).getAsDouble(), a.size() > 2 ? a.get(2).getAsDouble() : 0)); }
			Performer.perform(in, p);
			if (q.has("show")) for (var s : q.getAsJsonArray("show")) p.get(s.getAsString()).hidden = false;
			JsonObject bones = new JsonObject();
			for (String n : p.names()) {
				Pose.Bone b = p.get(n); JsonObject o = new JsonObject();
				o.add("rot", arr(b.rot)); o.add("pos", arr(b.pos)); o.add("scale", arr(b.scale)); o.addProperty("hidden", b.hidden); bones.add(n, o);
			}
			out.add(bones);
		}
		System.out.println(out);
	}
	static float num(JsonObject o, String k, float d) { return o.has(k) ? o.get(k).getAsFloat() : d; }
	static JsonArray arr(float[] v) { JsonArray a = new JsonArray(); for (float f : v) a.add(f); return a; }
}
