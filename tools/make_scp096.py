# Generates the SCP-096 model (GeckoLib / Bedrock geo) and its textures. Run: python make_scp096.py
# Style: geometric and faceted (the Create look), never realistic. Proportions from SCP:CB's 096 (studied, not copied):
# 2.4 blocks tall, a small long skull with a big hanging jaw, a narrow ribcage and waist, long thin legs with knobbly
# knees, and arms that hang to the shins with long fingers. The bones and joints match make_scp096_anims.py.
# Units are 1/16 block; sizes are multiples of 0.5 so every face is a whole number of texels (2 texels per unit).
import json, random, os, sys, subprocess
from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
RES = os.path.join(HERE, "..", "src", "main", "resources", "assets", "scp_recovery")
S = 2
TW = TH = 512
rnd = random.Random(96)

P = {}   # name -> bone, lo, hi, tone, rot (x,y,z degrees about the box centre or pivot), face (part of the face, for censoring)
def B(name, bone, lo, hi, tone="skin", rot=None, pivot=None, face=False):
    P[name] = dict(bone=bone, lo=lo, hi=hi, tone=tone, rot=rot, pivot=pivot, face=face)

# ------------------------------------------------------------------ torso
B("hips", "pelvis", (-2.75, 18, -1.5), (2.75, 20.5, 1.5))
B("crest_r", "pelvis", (-3.0, 19.5, -1.0), (-2.0, 21.0, 0.5), "bone", rot=(0, 0, -20))
B("crest_l", "pelvis", (2.0, 19.5, -1.0), (3.0, 21.0, 0.5), "bone", rot=(0, 0, 20))
B("waist", "abdomen", (-2.0, 20.5, -1.0), (2.0, 25.5, 1.0), "sunken")
B("spine_low", "abdomen", (-0.5, 20.5, 1.0), (0.5, 25.5, 1.5), "bone")
B("ribcage", "chest", (-2.75, 25, -1.5), (2.75, 30, 1.5))
B("ribcage_top", "chest", (-3.25, 28, -1.25), (3.25, 30.5, 1.25))
for i, y in enumerate((25.5, 26.5, 27.5)):   # rib rows standing proud of the chest, front and sides
    B(f"rib_{i}", "chest", (-3.0 + 0.25 * (2 - i), y, -2.0), (3.0 - 0.25 * (2 - i), y + 0.5, 1.0), "bone")
B("sternum", "chest", (-0.5, 25.5, -2.0), (0.5, 30, -1.5), "bone")
B("collar_r", "chest", (-3.5, 30, -1.5), (-0.5, 30.5, -0.5), "bone", rot=(0, 0, 12))
B("collar_l", "chest", (0.5, 30, -1.5), (3.5, 30.5, -0.5), "bone", rot=(0, 0, -12))
B("blade_r", "chest", (-2.75, 26.5, 1.25), (-0.75, 29.5, 1.75), "bone", rot=(0, 0, -10))
B("blade_l", "chest", (0.75, 26.5, 1.25), (2.75, 29.5, 1.75), "bone", rot=(0, 0, 10))
B("spine_up", "chest", (-0.5, 25, 1.5), (0.5, 30, 2.0), "bone")
# neck: long and thin, leaning forward from the shoulders
B("neck", "neck", (-0.75, 29.5, -0.75), (0.75, 33.5, 0.75), rot=(-18, 0, 0), pivot=(0, 30, 0))
B("tendon_r", "neck", (-1.0, 30, -1.0), (-0.5, 33, -0.5), "sunken", rot=(-18, 0, 0), pivot=(0, 30, 0))
B("tendon_l", "neck", (0.5, 30, -1.0), (1.0, 33, -0.5), "sunken", rot=(-18, 0, 0), pivot=(0, 30, 0))
# head: a small skull, taller than wide, pushed forward; the jaw hangs long below it
B("skull", "head", (-1.75, 33.5, -2.5), (1.75, 38, 1.5), face=True)
B("skull_top", "head", (-1.25, 38, -2.0), (1.25, 38.5, 1.0))
B("skull_back", "head", (-1.5, 34, 1.5), (1.5, 37.5, 2.0))
B("brow", "head", (-2.0, 36, -3.0), (2.0, 36.5, -2.5), "bone", face=True)
B("cheek_r", "head", (-2.0, 34, -2.5), (-1.5, 35.5, -1.0), "bone", face=True)
B("cheek_l", "head", (1.5, 34, -2.5), (2.0, 35.5, -1.0), "bone", face=True)
B("nose", "head", (-0.5, 34.5, -3.0), (0.5, 35.5, -2.5), face=True)
B("jaw", "jaw", (-1.5, 31.5, -3.0), (1.5, 34, 1.0), face=True)
B("chin", "jaw", (-1.0, 31.0, -3.0), (1.0, 31.5, -1.5), face=True)

# ------------------------------------------------------------------ legs and arms (R = -x, L = +x, like vanilla Bedrock)
for side, sx in (("r", -1), ("l", 1)):
    cx = 1.75 * sx
    def X(a, b): return (min(cx + a * sx, cx + b * sx), max(cx + a * sx, cx + b * sx))
    x0, x1 = cx - 1.0, cx + 1.0
    B(f"thigh_hi_{side}", f"thigh_{side}", (x0, 13, -1.0), (x1, 18.5, 1.0))
    B(f"thigh_lo_{side}", f"thigh_{side}", (cx - 0.75, 9.5, -0.75), (cx + 0.75, 13, 0.75))
    B(f"knee_{side}", f"shin_{side}", (cx - 1.0, 8.0, -1.25), (cx + 1.0, 10, 0.75), "joint")
    B(f"shin_{side}", f"shin_{side}", (cx - 0.5, 1.5, -0.5), (cx + 0.5, 8.5, 0.5))
    B(f"shinbone_{side}", f"shin_{side}", (cx - 0.25, 2.5, -1.0), (cx + 0.25, 8, -0.5), "bone")
    B(f"calf_{side}", f"shin_{side}", (cx - 0.5, 4.5, 0.5), (cx + 0.5, 7.5, 1.0))
    B(f"heel_{side}", f"foot_{side}", (cx - 0.75, 0, -0.5), (cx + 0.75, 1.5, 1.0), "joint")
    B(f"foot_{side}", f"foot_{side}", (cx - 1.0, 0, -3.5), (cx + 1.0, 1.0, -0.5))
    for t in range(3):   # three long toes
        tx = cx - 0.75 + t * 0.5 + (0.25 if t else 0)
        B(f"toe{t}_{side}", f"foot_{side}", (tx - 0.25, 0, -4.5 + 0.5 * abs(t - 1)), (tx + 0.25, 0.5, -3.5), "joint")

    ax = 3.75 * sx
    B(f"delt_{side}", f"upperarm_{side}", (ax - 1.0, 27, -1.0), (ax + 1.0, 29.5, 1.0))
    B(f"upperarm_{side}", f"upperarm_{side}", (ax - 0.5, 19.5, -0.5), (ax + 0.5, 27, 0.5))
    B(f"elbow_{side}", f"forearm_{side}", (ax - 0.75, 18, -0.75), (ax + 0.75, 20, 0.75), "joint")
    B(f"forearm_hi_{side}", f"forearm_{side}", (ax - 0.5, 14, -0.75), (ax + 0.5, 18, 0.75))
    B(f"forearm_lo_{side}", f"forearm_{side}", (ax - 0.5, 10, -0.5), (ax + 0.5, 14, 0.5))
    B(f"palm_{side}", f"hand_{side}", (ax - 0.5, 7.5, -1.0), (ax + 0.5, 10, 1.0))
    B(f"knuckles_{side}", f"hand_{side}", (ax - 0.5, 7.0, -1.0), (ax + 0.5, 7.5, 1.0), "joint")
    for k in range(4):   # four long fingers hanging from the knuckles
        fz = -1.0 + k * 0.5
        B(f"finger{k}_{side}", f"hand_{side}", (ax - 0.25, 2.5 + (0.5 if k in (0, 3) else 0), fz), (ax + 0.25, 7.0, fz + 0.5), "finger")
    B(f"thumb_{side}", f"hand_{side}", (ax - 0.25 - 0.5 * sx * 0, 5.5, -1.5), (ax + 0.25, 8.0, -1.0), "finger", rot=(-15, 0, 0))

# pivots / parents: the same joints the animations were written for
BONES = {
 "root": (None, (0, 0, 0)), "pelvis": ("root", (0, 18, 0)), "abdomen": ("pelvis", (0, 21, 0)),
 "chest": ("abdomen", (0, 25, 0)), "neck": ("chest", (0, 30, 0)), "head": ("neck", (0, 32, 0)),
 "jaw": ("head", (0, 34, 1)),
}
for side, sx in (("r", -1), ("l", 1)):
    BONES[f"thigh_{side}"] = ("pelvis", (1.75 * sx, 18, 0)); BONES[f"shin_{side}"] = (f"thigh_{side}", (1.75 * sx, 9, 0))
    BONES[f"foot_{side}"] = (f"shin_{side}", (1.75 * sx, 1.5, 0))
    BONES[f"upperarm_{side}"] = ("chest", (3.75 * sx, 29, 0)); BONES[f"forearm_{side}"] = (f"upperarm_{side}", (3.75 * sx, 19, 0))
    BONES[f"hand_{side}"] = (f"forearm_{side}", (3.75 * sx, 10, 0))

def size(n): lo, hi = P[n]["lo"], P[n]["hi"]; return tuple(hi[i] - lo[i] for i in range(3))
bad = [(n, size(n)) for n in P if any(abs(v * S - round(v * S)) > 1e-6 or v <= 0 for v in size(n))]
assert not bad, bad

# ------------------------------------------------------------------ UV packing (box layout, 1 texel border between boxes)
def box_wh(n): sx, sy, sz = size(n); return int(2 * (sz + sx) * S) + 1, int((sz + sy) * S) + 1
x = y = rowh = 0
for n in sorted(P, key=lambda k: -box_wh(k)[1]):
    w, h = box_wh(n)
    if x + w > TW: x, y, rowh = 0, y + rowh, 0
    P[n]["uv"] = (x, y); x += w; rowh = max(rowh, h)
assert y + rowh <= TH, "texture too small"

def faces(n):
    sx, sy, sz = size(n); u0, v0 = P[n]["uv"]
    w, h, d = int(sx * S), int(sy * S), int(sz * S)
    return {"up": (u0 + d, v0, w, d), "down": (u0 + d + w, v0, w, d), "east": (u0, v0 + d, d, h),
            "north": (u0 + d, v0 + d, w, h), "west": (u0 + d + w, v0 + d, d, h), "south": (u0 + d + w + d, v0 + d, w, h)}

# ------------------------------------------------------------------ geo
bones = []
for b, (par, piv) in BONES.items():
    bd = {"name": b, "pivot": list(piv)}
    if par: bd["parent"] = par
    cubes = []
    for n, p in P.items():
        if p["bone"] != b: continue
        uvd = {}
        for k, (fx, fy, fw, fh) in faces(n).items():
            uvd[k] = {"uv": [fx, fy + fh if k == "down" else fy], "uv_size": [fw, -fh if k == "down" else fh]}
        c = {"origin": list(p["lo"]), "size": list(size(n)), "uv": uvd}
        if p["rot"]:
            piv2 = p["pivot"] or tuple((p["lo"][i] + p["hi"][i]) / 2 for i in range(3))
            c["pivot"] = list(piv2); c["rotation"] = list(p["rot"])
        cubes.append(c)
    if cubes: bd["cubes"] = cubes
    bones.append(bd)
geo = {"format_version": "1.12.0", "minecraft:geometry": [{"description": {
    "identifier": "geometry.scp096", "texture_width": TW, "texture_height": TH,
    "visible_bounds_width": 3, "visible_bounds_height": 4, "visible_bounds_offset": [0, 1.25, 0]}, "bones": bones}]}

# ------------------------------------------------------------------ texture: flat pale tones, a few shades per face, no gradients
TONE = {"skin": (212, 206, 196), "sunken": (178, 170, 162), "bone": (226, 221, 210), "joint": (190, 178, 172), "finger": (198, 190, 182)}
SHADE = {"up": 1.06, "north": 1.0, "east": 0.9, "west": 0.9, "south": 0.94, "down": 0.72}
img = Image.new("RGBA", (TW, TH), (0, 0, 0, 0)); px = img.load()
def clamp(v): return max(0, min(255, int(v)))
def put(x, y, c, a=1.0):
    o = px[x, y]; px[x, y] = tuple(clamp(o[i] * (1 - a) + c[i] * a) for i in range(3)) + (255,)
for n, p in P.items():
    base = TONE[p["tone"]]
    for k, (fx, fy, fw, fh) in faces(n).items():
        for j in range(fh):
            for i in range(fw):
                s = SHADE[k]
                if k not in ("up", "down") and fh >= 4 and j >= fh - max(1, fh // 6): s *= 0.9   # a darker band at the foot of each side
                nz = rnd.choice((-5, -2, 0, 0, 0, 2, 5))   # a little pixel grain, in steps (no smooth noise)
                px[fx + i, fy + j] = tuple(clamp(base[t] * s + nz) for t in range(3)) + (255,)

def F(n, k): return faces(n)[k]
def rect(n, k, x0, y0, w, h, c, a=1.0):
    fx, fy, fw, fh = F(n, k)
    for j in range(h):
        for i in range(w):
            if 0 <= x0 + i < fw and 0 <= y0 + j < fh: put(fx + x0 + i, fy + y0 + j, c, a)

DARK = (92, 80, 82); MOUTH = (58, 20, 24); TEETH = (232, 226, 210); VEIN = (150, 156, 184); BRUISE = (152, 112, 126)
# face: deep dark sockets with small pale eyes, nostrils, a lip line and teeth (the face is never shown up close in the game)
fx, fy, fw, fh = F("skull", "north")   # 7 x 9
rect("skull", "north", 0, 3, 3, 3, (52, 40, 42), .95); rect("skull", "north", 4, 3, 3, 3, (52, 40, 42), .95)
rect("skull", "north", 1, 4, 1, 1, (236, 234, 228)); rect("skull", "north", 5, 4, 1, 1, (236, 234, 228))
rect("nose", "north", 0, 1, 1, 1, DARK, .8); rect("nose", "north", 1, 1, 1, 1, DARK, .8)
rect("jaw", "north", 0, 0, 6, 1, (80, 44, 48), .9)
for i in range(0, 6, 2): rect("jaw", "north", i, 1, 1, 1, TEETH)
for n, k in (("jaw", "up"), ("skull", "down")):   # mouth inside, seen when the jaw drops
    fx, fy, fw, fh = F(n, k); rect(n, k, 0, 0, fw, fh, MOUTH, .95)
    for i in range(0, fw, 2): rect(n, k, i, 0, 1, 1, TEETH)
# ribs and sternum get a shadow line under them; the waist a shadow under the ribcage
for i in range(3):
    fx, fy, fw, fh = F(f"rib_{i}", "down"); rect(f"rib_{i}", "down", 0, 0, fw, fh, (140, 132, 126), .7)
rect("waist", "north", 0, 0, 8, 1, (140, 132, 126), .8)
# fingertips and toes: dark nails
for side in ("r", "l"):
    for k in range(4):
        fx, fy, fw, fh = F(f"finger{k}_{side}", "north"); rect(f"finger{k}_{side}", "north", 0, fh - 1, fw, 1, (110, 96, 92), .9)
        rect(f"finger{k}_{side}", "down", 0, 0, 1, 1, (110, 96, 92), .9)
    for t in range(3): rect(f"toe{t}_{side}", "north", 0, 0, 1, 1, (120, 104, 100), .8)
# a few veins and bruises, sparse, as straight pixel lines and squares
for n, k, x0, y0, h in (("thigh_hi_r", "north", 1, 2, 6), ("forearm_hi_l", "east", 1, 1, 5), ("upperarm_r", "west", 0, 3, 7), ("shin_l", "north", 1, 3, 6)):
    rect(n, k, x0, y0, 1, h, VEIN, .55)
for n, k, x0, y0 in (("ribcage", "north", 7, 2), ("thigh_hi_l", "east", 1, 5), ("forearm_lo_r", "north", 0, 3)):
    rect(n, k, x0, y0, 2, 2, BRUISE, .55)

os.makedirs(os.path.join(RES, "textures", "entity"), exist_ok=True)
img.save(os.path.join(RES, "textures", "entity", "scp096.png"))
# censored version: a grey mosaic over every part of the face
cen = img.copy(); cp = cen.load(); cr = random.Random(7)
for n, p in P.items():
    if not p["face"]: continue
    for k in (("north",) if n == "skull" else ("north", "east", "west", "down", "up")):
        fx, fy, fw, fh = F(n, k)
        for bj in range(0, fh, 2):
            for bi in range(0, fw, 2):
                g = cr.randint(30, 125)
                for j in range(bj, min(fh, bj + 2)):
                    for i in range(bi, min(fw, bi + 2)): cp[fx + i, fy + j] = (g, g, g + 4, 255)
cen.save(os.path.join(RES, "textures", "entity", "scp096_censored.png"))
with open(os.path.join(RES, "geo", "entity", "scp096.geo.json"), "w") as f: json.dump(geo, f, indent=1)
print("ok", len(P), "parts, height", max(p["hi"][1] for p in P.values()) / 16, "blocks")

if len(sys.argv) > 1:   # preview sheet from all sides (censored), with the turntable renderer
    subprocess.run([sys.executable, os.path.join(HERE, "render_model.py"), os.path.join(RES, "geo", "entity", "scp096.geo.json"),
                    os.path.join(RES, "textures", "entity", "scp096_censored.png"), sys.argv[1], "--label", "SCP-096", "--size", "420"], check=True)
