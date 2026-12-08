# Writes every SCP-096 animation (GeckoLib / Bedrock format). Run: python make_scp096_anims.py
# Rotation sign rules (checked): x NEGATIVE swings an arm/leg forward; x POSITIVE leans a torso/neck/head forward, bends a knee (heel back) and opens the jaw.
import json, math, os
HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(HERE, "..", "src", "main", "resources", "assets", "scp_recovery", "animations", "entity", "scp096.animation.json")
TAU = 2 * math.pi
BONES = ["pelvis", "abdomen", "chest", "neck", "head", "jaw"] + [f"{b}_{s}" for b in ("thigh", "shin", "foot", "upperarm", "forearm", "hand") for s in ("l", "r")]

def r3(v): return [round(x, 3) for x in v]

def build(length, fn, loop=True, steps=None):
    """fn(t, p) -> {bone: {"rot": [x,y,z], "pos": [x,y,z]}}; sampled into linear keyframes."""
    n = steps or max(8, int(length * 16))
    tracks = {}
    for i in range(n + 1):
        t = length * i / n; p = i / n
        for b, d in fn(t, p).items():
            for kind in ("rot", "pos"):
                if kind in d: tracks.setdefault(b, {}).setdefault("rotation" if kind == "rot" else "position", {})[f"{t:.4f}".rstrip("0").rstrip(".")] = r3(d[kind])
    return {"loop": loop, "animation_length": length, "bones": tracks}

def smooth(a, b, t, t0, t1):
    if t <= t0: return a
    if t >= t1: return b
    x = (t - t0) / (t1 - t0); x = x * x * (3 - 2 * x); return a + (b - a) * x
def lerp3(a, b, f): return [a[i] + (b[i] - a[i]) * f for i in range(3)]

# ---------------------------------------------------------------- run: a lunging sprint, arms thrown forward, jaw wide
def run(t, p):
    s = math.sin(TAU * p); c = math.cos(TAU * p)
    knee = lambda ph: 62 * max(0.0, math.sin(TAU * p + ph)) + 6
    return {
        "pelvis": {"pos": [0, -1.0 + 1.6 * abs(c), 0], "rot": [8, 7 * s, 0]},
        "abdomen": {"rot": [20 + 3 * math.sin(2 * TAU * p), -9 * s, 3 * c]},
        "chest": {"rot": [10, -11 * s, -4 * c]},
        "neck": {"rot": [-4, 6 * s, 0]},
        "head": {"rot": [-22 + 5 * math.sin(2 * TAU * p + 1), 10 * s + 4 * math.sin(3 * TAU * p), 6 * c]},
        "jaw": {"rot": [38 + 5 * math.sin(4 * TAU * p), 0, 0]},
        "thigh_l": {"rot": [-52 * s + 8, 0, -3]}, "thigh_r": {"rot": [52 * s + 8, 0, 3]},
        "shin_l": {"rot": [knee(math.pi), 0, 0]}, "shin_r": {"rot": [knee(0), 0, 0]},
        "foot_l": {"rot": [-12 * s, 0, 0]}, "foot_r": {"rot": [12 * s, 0, 0]},
        # arms reach ahead and claw, one pumping while the other trails
        "upperarm_l": {"rot": [-72 - 28 * s, 6, -24 - 6 * c]}, "upperarm_r": {"rot": [-72 + 28 * s, -6, 24 + 6 * c]},
        "forearm_l": {"rot": [-18 - 22 * max(0, s), 0, 0]}, "forearm_r": {"rot": [-18 - 22 * max(0, -s), 0, 0]},
        "hand_l": {"rot": [20 + 12 * s, 0, 0]}, "hand_r": {"rot": [20 - 12 * s, 0, 0]},
    }

# ---------------------------------------------------------------- walk: slow, hunched, head hanging, arms swaying too long
def walk(t, p):
    s = math.sin(TAU * p); c = math.cos(TAU * p)
    twitch = max(0.0, math.sin(TAU * p * 2 + 0.6)) ** 12
    return {
        "pelvis": {"pos": [0, -0.4 + 0.6 * abs(c), 0], "rot": [3, 5 * s, 0]},
        "abdomen": {"rot": [13, -5 * s, 2 * c]},
        "chest": {"rot": [12 + 1.5 * math.sin(2 * TAU * p), -6 * s, 0]},
        "neck": {"rot": [12, 0, 0]},
        "head": {"rot": [22, 4 * s + 14 * twitch, 9 + 3 * c]},
        "jaw": {"rot": [6 + 4 * twitch, 0, 0]},
        "thigh_l": {"rot": [-26 * s + 4, 0, -2]}, "thigh_r": {"rot": [26 * s + 4, 0, 2]},
        "shin_l": {"rot": [30 * max(0.0, math.sin(TAU * p + math.pi)) + 3, 0, 0]}, "shin_r": {"rot": [30 * max(0.0, math.sin(TAU * p)) + 3, 0, 0]},
        "foot_l": {"rot": [-8 * s, 0, 0]}, "foot_r": {"rot": [8 * s, 0, 0]},
        "upperarm_l": {"rot": [8 + 14 * s, 0, -9 - 3 * c]}, "upperarm_r": {"rot": [8 - 14 * s, 0, 9 + 3 * c]},
        "forearm_l": {"rot": [-6 - 8 * max(0, s), 0, 0]}, "forearm_r": {"rot": [-6 - 8 * max(0, -s), 0, 0]},
        "hand_l": {"rot": [10 + 14 * twitch, 0, 0]}, "hand_r": {"rot": [10 + 14 * math.sin(TAU * p * 3), 0, 0]},
    }

# ---------------------------------------------------------------- idle: standing, calm, weeping, fingers twitching
def idle(t, p):
    s = math.sin(TAU * p); sob = max(0.0, math.sin(TAU * p * 3)) ** 8
    return {
        "chest": {"rot": [10 + 1.6 * s + 3 * sob, 0, 1.5 * sob]},
        "abdomen": {"rot": [8, 0, 0]},
        "neck": {"rot": [10, 0, 0]},
        "head": {"rot": [26 + 3 * s - 4 * sob, 6 * math.sin(TAU * p * 0.5), 8 + 2 * s]},
        "jaw": {"rot": [4 + 3 * sob, 0, 0]},
        "upperarm_l": {"rot": [5 + 2 * s, 0, -7 - sob * 3]}, "upperarm_r": {"rot": [4 - 2 * s, 0, 7 + sob * 3]},
        "forearm_l": {"rot": [-10, 0, 0]}, "forearm_r": {"rot": [-12, 0, 0]},
        "hand_l": {"rot": [14 + 12 * math.sin(TAU * p * 5), 0, 0]}, "hand_r": {"rot": [12 + 12 * math.sin(TAU * p * 4 + 1), 0, 0]},
    }

# ---------------------------------------------------------------- sit: face in hands, rocking, shoulders shaking
SIT_BASE = {"pelvis": [0, -16.5, 0], "thigh_l": [-120, -5, 0], "thigh_r": [-120, 5, 0], "shin_l": [83, 0, 0], "shin_r": [83, 0, 0], "foot_l": [37, 0, 0], "foot_r": [37, 0, 0]}
def sit_pose(p, rock=1.0, sob=0.0):
    s = math.sin(TAU * p)
    return {
        "pelvis": {"pos": [0, -16.5, 0]},
        "thigh_l": {"rot": [-120, -5, 0]}, "thigh_r": {"rot": [-120, 5, 0]},
        "shin_l": {"rot": [83, 0, 0]}, "shin_r": {"rot": [83, 0, 0]},
        "foot_l": {"rot": [37, 0, 0]}, "foot_r": {"rot": [37, 0, 0]},
        "abdomen": {"rot": [14 + 5 * s * rock, 0, 0]}, "chest": {"rot": [16 + 4 * s * rock + 2.5 * sob, 0, 1.5 * sob]},
        "neck": {"rot": [14, 0, 0]}, "head": {"rot": [34 + 2 * s * rock - 3 * sob, 0, 5]},
        "jaw": {"rot": [3 + 4 * sob, 0, 0]},
        "upperarm_l": {"rot": [-38, 8, -6]}, "upperarm_r": {"rot": [-38, -8, 6]},
        "forearm_l": {"rot": [-118 - 3 * sob, 0, 0]}, "forearm_r": {"rot": [-118 - 3 * sob, 0, 0]},
        "hand_l": {"rot": [10, 0, 0]}, "hand_r": {"rot": [10, 0, 0]},
    }
def sit(t, p):
    sob = max(0.0, math.sin(TAU * p * 4)) ** 6
    return sit_pose(p, 1.0, sob)

# ---------------------------------------------------------------- scream: standing, head back, jaw wide, arms spread and shaking
def scream_pose(p, k=1.0):
    s = math.sin(TAU * p); sh = math.sin(TAU * p * 14)
    return {
        "abdomen": {"rot": [-6 * k + sh * 1.2, 0, 0]}, "chest": {"rot": [-8 * k + sh * 1.4, 0, sh]},
        "neck": {"rot": [-16 * k, 0, 0]}, "head": {"rot": [-34 * k + 2 * s, sh * 2, 0]},
        "jaw": {"rot": [48 * k + 4 * math.sin(TAU * p * 7), 0, 0]},
        "upperarm_l": {"rot": [-24 * k, 14 * k, -58 * k + sh * 2]}, "upperarm_r": {"rot": [-24 * k, -14 * k, 58 * k - sh * 2]},
        "forearm_l": {"rot": [-30 * k, 0, 0]}, "forearm_r": {"rot": [-30 * k, 0, 0]},
        "hand_l": {"rot": [38 * k, 0, 0]}, "hand_r": {"rot": [38 * k, 0, 0]},
        "thigh_l": {"rot": [-6 * k, 0, -5 * k]}, "thigh_r": {"rot": [-6 * k, 0, 5 * k]},
    }
def scream(t, p): return scream_pose(p)

# ---------------------------------------------------------------- rise: from the sitting cry to standing in one stiff, jerking motion
def rise(t, p):
    L = 2.8
    a = sit_pose(0.2, 0.3, 0.0); b = scream_pose(0.0, 1.0)
    b["pelvis"] = {"pos": [0, 0, 0]}
    for k in ("thigh_l", "thigh_r", "shin_l", "shin_r", "foot_l", "foot_r"): b.setdefault(k, {"rot": [0, 0, 0]})
    stand = {"abdomen": [6, 0, 0], "chest": [8, 0, 0], "neck": [8, 0, 0], "head": [30, 0, 6], "jaw": [4, 0, 0],
             "upperarm_l": [6, 0, -7], "upperarm_r": [6, 0, 7], "forearm_l": [-8, 0, 0], "forearm_r": [-8, 0, 0], "hand_l": [14, 0, 0], "hand_r": [14, 0, 0],
             "thigh_l": [0, 0, 0], "thigh_r": [0, 0, 0], "shin_l": [0, 0, 0], "shin_r": [0, 0, 0], "foot_l": [0, 0, 0], "foot_r": [0, 0, 0]}
    out = {}
    # stage A 0-0.7: hands slide off the face, head stays down. stage B 0.7-1.9: stand up in two jerks. stage C 1.9-2.8: head snaps up and the body arches into the scream.
    ub = lambda x0, x1: smooth(0, 1, t, x0, x1)
    jerk = 1.0 if (0.95 < t < 1.05 or 1.45 < t < 1.55) else 0.0
    for bn in BONES:
        ra = a.get(bn, {}).get("rot", [0, 0, 0]); rs = stand.get(bn, ra); rb = b.get(bn, {}).get("rot", rs)
        if bn == "pelvis":
            y = smooth(-16.5, 0, t, 0.7, 1.9) + (0.4 * jerk); out[bn] = {"pos": [0, y, 0]}; continue
        # base: sit -> stand over stage B, then -> scream over stage C
        cur = lerp3(ra, rs, ub(0.5, 1.9) if bn not in ("forearm_l", "forearm_r", "upperarm_l", "upperarm_r") else ub(0.2, 1.0))
        cur = lerp3(cur, rb, ub(1.9, 2.8) ** 2)
        if bn == "head": cur[0] += -12 * ub(1.85, 2.0) * (1 - ub(2.0, 2.8)); cur[1] += 6 * jerk
        if bn in ("chest", "abdomen"): cur[0] += 2.5 * jerk
        out[bn] = {"rot": cur}
    return out

# ---------------------------------------------------------------- grab: lunge, seize, tear. loops while it reaches a victim
def grab(t, p):
    s = math.sin(TAU * p); c = math.cos(TAU * p); thr = math.sin(TAU * p * 3)
    return {
        "pelvis": {"pos": [0, -1.5, 0], "rot": [10, 0, 0]},
        "abdomen": {"rot": [30 + 6 * s, 0, 0]}, "chest": {"rot": [20 + 8 * s, 12 * thr, 0]},
        "neck": {"rot": [14, 0, 0]}, "head": {"rot": [-10 + 14 * s, 18 * thr, 6 * c]},
        "jaw": {"rot": [42 + 6 * thr, 0, 0]},
        "thigh_l": {"rot": [-30, 0, -6]}, "thigh_r": {"rot": [22, 0, 6]},
        "shin_l": {"rot": [30, 0, 0]}, "shin_r": {"rot": [12, 0, 0]},
        "upperarm_l": {"rot": [-80 + 38 * s, 0, -12]}, "upperarm_r": {"rot": [-80 - 38 * s, 0, 12]},
        "forearm_l": {"rot": [-30 - 40 * max(0, -s), 0, 0]}, "forearm_r": {"rot": [-30 - 40 * max(0, s), 0, 0]},
        "hand_l": {"rot": [34 + 20 * s, 0, 0]}, "hand_r": {"rot": [34 - 20 * s, 0, 0]},
    }

ANIMS = {
    "animation.scp096.run": build(0.62, run),
    "animation.scp096.walk": build(1.7, walk),
    "animation.scp096.idle": build(6.0, idle, steps=96),
    "animation.scp096.sit": build(4.0, sit, steps=96),
    "animation.scp096.scream": build(1.6, scream, steps=64),
    "animation.scp096.rise": build(2.8, rise, loop=False, steps=70),
    "animation.scp096.grab": build(0.8, grab, steps=24),
}
json.dump({"format_version": "1.8.0", "animations": ANIMS}, open(OUT, "w"), separators=(",", ":"))
print("written", list(ANIMS))
