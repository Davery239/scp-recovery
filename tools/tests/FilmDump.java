import com.daver.scp.film.CabinLayout;
import com.daver.scp.film.ShotMath;
import com.google.gson.*;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

/** Reads [{spec, t, look}] and writes the camera for each, plus everyone's seat, from the game's own film code. */
public class FilmDump {
	public static void main(String[] args) {
		JsonArray in = JsonParser.parseReader(new InputStreamReader(System.in, StandardCharsets.UTF_8)).getAsJsonArray();
		JsonObject out = new JsonObject(); JsonArray cams = new JsonArray(), seats = new JsonArray();
		for (JsonElement e : in) {
			JsonObject q = e.getAsJsonObject();
			ShotMath.Vec look = q.has("lookWho") ? CabinLayout.head(q.get("lookWho").getAsInt()) : q.has("cockpit") ? new ShotMath.Vec(-0.5, 2.2, 3.5) : null;
			ShotMath.Cam c = ShotMath.shot(q.get("spec").getAsString(), q.get("t").getAsDouble(), look);
			JsonObject o = new JsonObject(); o.add("pos", vec(c.pos())); o.add("look", vec(c.look())); o.addProperty("fov", c.fov()); cams.add(o);
		}
		for (int w = 0; w < 5; w++) {
			JsonObject s = new JsonObject(); s.addProperty("x", CabinLayout.seatX(w)); s.addProperty("y", CabinLayout.SOLDIER_Y); s.addProperty("z", CabinLayout.seatZ(w));
			s.addProperty("yaw", CabinLayout.seatYaw(w)); s.add("head", vec(CabinLayout.head(w))); seats.add(s);
		}
		out.add("cams", cams); out.add("seats", seats); System.out.println(out);
	}
	static JsonArray vec(ShotMath.Vec v) { JsonArray a = new JsonArray(); a.add(v.x()); a.add(v.y()); a.add(v.z()); return a; }
}
