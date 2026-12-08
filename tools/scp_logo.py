# Draws the SCP Foundation logo (outer ring with three tabs, inner ring, three arrows pointing to the centre)
# as a coverage map in [0,1], supersampled so it stays readable at small pixel sizes.
import math
import numpy as np

def logo(N, ss=8):
    M = N * ss; c = (M - 1) / 2
    yy, xx = np.mgrid[0:M, 0:M]; X = (xx - c) / (M / 2); Y = -(yy - c) / (M / 2)
    r = np.hypot(X, Y)
    angs = (90, 210, 330)
    def axes(a):
        ca, sa = math.cos(math.radians(a)), math.sin(math.radians(a))
        return X * ca + Y * sa, np.abs(-X * sa + Y * ca)
    def tabs(w, reach):
        m = np.zeros_like(r, bool)
        for a in angs:
            al, ac = axes(a); m |= (al > 0) & (al < reach) & (ac < w / 2)
        return m
    ink = ((r < 0.90) | tabs(0.62, 0.995)) & ~((r < 0.81) | tabs(0.45, 0.91))   # outer outline with three tabs
    ink |= (r > 0.48) & (r < 0.64)                                                # inner ring
    for a in angs:
        al, ac = axes(a)
        ink |= (al > 0.20) & (al < 0.74) & (ac < 0.085)                          # arrow shaft
        ink |= (al > 0.02) & (al < 0.30) & (ac < (al - 0.02) * 0.62)             # arrow head, tip at the centre
    return ink.reshape(N, ss, N, ss).mean(axis=(1, 3))
