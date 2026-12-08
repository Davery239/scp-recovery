package com.daver.scp.client.cinematic;

import java.util.ArrayList;
import java.util.List;

/** A number that changes over time, defined by (time, value) keyframes with smooth easing between them. */
public final class Track {
	private final List<double[]> keys = new ArrayList<>();

	public Track key(double t, double v) {
		keys.add(new double[] {t, v});
		return this;
	}

	public double at(double t) {
		if (keys.isEmpty()) return 0;
		if (t <= keys.get(0)[0]) return keys.get(0)[1];
		for (int i = 1; i < keys.size(); i++) {
			double[] a = keys.get(i - 1);
			double[] b = keys.get(i);
			if (t <= b[0]) {
				double span = b[0] - a[0];
				double f = span <= 0 ? 1 : (t - a[0]) / span;
				f = f * f * (3 - 2 * f); // smoothstep
				return a[1] + (b[1] - a[1]) * f;
			}
		}
		return keys.get(keys.size() - 1)[1];
	}
}
