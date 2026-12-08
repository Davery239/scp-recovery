package com.daver.scp.acting;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * A soldier's bones at one moment, in the same numbers an animation file uses (degrees, model pixels; positive x turns the head
 * down or leans forward, positive y turns to the soldier's right). Plain Java, so poses can be tested and drawn without the game.
 */
public final class Pose {
	public static final class Bone {
		public final float[] rot = new float[3], pos = new float[3], scale = {1, 1, 1};
		public boolean hidden = false;
	}

	private final Map<String, Bone> bones = new LinkedHashMap<>();

	public Bone get(String name) { return bones.computeIfAbsent(name, k -> new Bone()); }
	public Set<String> names() { return bones.keySet(); }
}
