# Generates the SCP-096 model (GeckoLib / Bedrock geo) and its textures. Run: python make_scp096.py
import json, random, os, sys
from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
RES = os.path.join(HERE, "..", "src", "main", "resources", "assets", "scp_recovery")
OUT_PREVIEW = sys.argv[1] if len(sys.argv) > 1 else HERE
S = 2          # texels per model unit
TW = TH = 256
rnd = random.Random(96)

# name: (bone, size(x,y,z), origin(min corner))
P = {}
def part(name, bone, size, origin): P[name] = dict(bone=bone, size=size, origin=origin)

# torso
part("pelvis", "pelvis", (6, 3, 3.5), (-3, 18, -1.75))
part("abdomen", "abdomen", (5, 4, 3), (-2.5, 21, -1.5))
part("chest", "chest", (6, 5, 3.5), (-3, 25, -1.75))
part("neck", "neck", (2, 2, 2), (-1, 30, -1))
part("head", "head", (5, 4, 5), (-2.5, 34, -2.5))
part("jaw", "jaw", (4, 2, 4.5), (-2, 32, -2.5))
# legs & arms (R = -x, L = +x, like vanilla Bedrock)
for side, sx in (("r", -1), ("l", 1)):
    cx = 2 * sx
    part(f"thigh_{side}", f"thigh_{side}", (2, 9, 2), (cx - 1, 9, -1))
    part(f"shin_{side}", f"shin_{side}", (1.5, 7.5, 1.5), (cx - 0.75, 1.5, -0.75))
    part(f"foot_{side}", f"foot_{side}", (3, 1.5, 5), (cx - 1.5, 0, -3))
    ax = 3.75 * sx
    part(f"upperarm_{side}", f"upperarm_{side}", (1.5, 10, 1.5), (ax - 0.75, 19, -0.75))
    part(f"forearm_{side}", f"forearm_{side}", (1, 9, 1.5), (ax - 0.5, 10, -0.75))
    part(f"palm_{side}", f"hand_{side}", (1, 2.5, 2), (ax - 0.5, 7.5, -1))
    part(f"fingers_{side}", f"hand_{side}", (1, 2.5, 1.5), (ax - 0.5, 5, -0.75))

# pivots / parents
BONES = {
 "root": (None, (0, 0, 0)), "pelvis": ("root", (0, 18, 0)), "abdomen": ("pelvis", (0, 21, 0)),
 "chest": ("abdomen", (0, 25, 0)), "neck": ("chest", (0, 30, 0)), "head": ("neck", (0, 32, 0)),
 "jaw": ("head", (0, 34, 2)),
}
for side, sx in (("r", -1), ("l", 1)):
    BONES[f"thigh_{side}"] = ("pelvis", (2 * sx, 18, 0)); BONES[f"shin_{side}"] = (f"thigh_{side}", (2 * sx, 9, 0))
    BONES[f"foot_{side}"] = (f"shin_{side}", (2 * sx, 1.5, 0))
    BONES[f"upperarm_{side}"] = ("chest", (3.75 * sx, 29, 0)); BONES[f"forearm_{side}"] = (f"upperarm_{side}", (3.75 * sx, 19, 0))
    BONES[f"hand_{side}"] = (f"forearm_{side}", (3.75 * sx, 10, 0))

# pack UV boxes
def box_wh(sz): sx, sy, sz_ = sz; return int(2 * (sz_ + sx) * S), int((sz_ + sy) * S)
x = y = rowh = 0
for n in sorted(P, key=lambda k: -box_wh(P[k]["size"])[1]):
    w, h = box_wh(P[n]["size"])
    if x + w > TW: x, y, rowh = 0, y + rowh, 0
    P[n]["uv"] = (x, y); x += w; rowh = max(rowh, h)
assert y + rowh <= TH, "texture too small"

def faces(n):
    sx, sy, sz = P[n]["size"]; u0, v0 = P[n]["uv"]
    w, h, d = int(sx * S), int(sy * S), int(sz * S)
    return {"up": (u0 + d, v0, w, d), "down": (u0 + d + w, v0, w, d), "east": (u0, v0 + d, d, h),
            "north": (u0 + d, v0 + d, w, h), "west": (u0 + d + w, v0 + d, d, h), "south": (u0 + d + w + d, v0 + d, w, h)}

# geo
bones = []
for b, (par, piv) in BONES.items():
    bd = {"name": b, "pivot": list(piv)}
    if par: bd["parent"] = par
    cubes = []
    for n, p in P.items():
        if p["bone"] != b: continue
        f = faces(n); uvd = {}
        for k, (fx, fy, fw, fh) in f.items():
            uvd[k] = {"uv": [fx, fy + fh if k == "down" else fy], "uv_size": [fw, -fh if k == "down" else fh]}
        cubes.append({"origin": list(p["origin"]), "size": list(p["size"]), "uv": uvd})
    if cubes: bd["cubes"] = cubes
    bones.append(bd)
geo = {"format_version": "1.12.0", "minecraft:geometry": [{"description": {
    "identifier": "geometry.scp096", "texture_width": TW, "texture_height": TH,
    "visible_bounds_width": 3, "visible_bounds_height": 4, "visible_bounds_offset": [0, 1.25, 0]}, "bones": bones}]}

# ---------- texture ----------
SKIN = (214, 208, 198)
img = Image.new("RGBA", (TW, TH), (0, 0, 0, 0)); px = img.load()
SHADE = {"up": 1.05, "north": 1.0, "east": 0.88, "west": 0.88, "south": 0.92, "down": 0.68}
def clamp(v): return max(0, min(255, int(v)))
def put(x, y, c, a=1.0):
    if 0 <= x < TW and 0 <= y < TH:
        o = px[x, y]; px[x, y] = tuple(clamp(o[i] * (1 - a) + c[i] * a) for i in range(3)) + (255,)

def base(n):
    for k, (fx, fy, fw, fh) in faces(n).items():
        for j in range(fh):
            g = 1.0 - 0.10 * (j / max(1, fh - 1))
            for i in range(fw):
                s = SHADE[k] * g
                c = SKIN; nz = rnd.randint(-9, 9)
                px[fx + i, fy + j] = tuple(clamp(c[t] * s + nz) for t in range(3)) + (255,)
for n in P: base(n)

def F(n, k): return faces(n)[k]
def line(n, k, x0, y0, x1, y1, c, a=1.0):
    fx, fy, fw, fh = F(n, k); steps = max(abs(x1 - x0), abs(y1 - y0), 1)
    for t in range(steps + 1):
        xx = round(x0 + (x1 - x0) * t / steps); yy = round(y0 + (y1 - y0) * t / steps)
        if 0 <= xx < fw and 0 <= yy < fh: put(fx + xx, fy + yy, c, a)
def dot(n, k, x0, y0, c, a=1.0): line(n, k, x0, y0, x0, y0, c, a)
def rectf(n, k, x0, y0, w, h, c, a=1.0):
    for j in range(h):
        for i in range(w): dot(n, k, x0 + i, y0 + j, c, a)

DARK = (96, 84, 84); SHAD = (150, 140, 134)
# chest front: collarbones, sternum, ribs
line("chest", "north", 1, 1, 12, 1, SHAD, .9); line("chest", "north", 6, 1, 6, 9, SHAD, .8)
for r in (3, 5, 7, 9):
    line("chest", "north", 1, r, 5, r + 1, DARK, .55); line("chest", "north", 8, r + 1, 12, r, DARK, .55)
# chest back: spine and shoulder blades
for r in range(0, 10, 2): dot("chest", "south", 6, r, DARK, .8); dot("chest", "south", 7, r, DARK, .8)
line("chest", "south", 1, 2, 4, 5, SHAD, .7); line("chest", "south", 9, 5, 12, 2, SHAD, .7)
for r in (4, 6, 8): line("chest", "south", 2, r, 4, r, SHAD, .5); line("chest", "south", 9, r, 11, r, SHAD, .5)
# abdomen: sunken, hip bones, navel; spine behind
rectf("abdomen", "north", 2, 2, 6, 5, SHAD, .35); dot("abdomen", "north", 5, 5, DARK, .8)
for r in range(0, 8, 2): dot("abdomen", "south", 5, r, DARK, .8)
# head front: brow, sockets, pale eyes, nose
fx, fy, fw, fh = F("head", "north")
rectf("head", "north", 0, 2, 10, 1, SHAD, .8)
for ex in (1, 6):
    rectf("head", "north", ex, 3, 3, 3, (55, 42, 44), .9)
    rectf("head", "north", ex + 1, 4, 1, 1, (238, 236, 230))   # pale unpigmented eye
rectf("head", "north", 4, 4, 2, 3, SHAD, .7); dot("head", "north", 4, 6, DARK, .7); dot("head", "north", 5, 6, DARK, .7)
for k in ("east", "west"): rectf("head", k, 2, 2, 2, 3, SHAD, .6)    # ears
# jaw front: lip line, teeth, chin
rectf("jaw", "north", 0, 0, 8, 1, (70, 40, 44), .9)
for i in range(1, 8, 2): rectf("jaw", "north", i, 1, 1, 1, (228, 222, 205))
# mouth interior + teeth on jaw top and head underside (visible when the mouth opens)
for n, k in (("jaw", "up"), ("head", "down")):
    fx, fy, fw, fh = F(n, k)
    rectf(n, k, 0, 0, fw, fh, (52, 16, 20), .95)
    for i in range(0, fw, 2):
        dot(n, k, i, 0, (228, 222, 205)); dot(n, k, i, fh - 1, (228, 222, 205))
    for j in range(1, fh - 1, 2): dot(n, k, 0, j, (228, 222, 205)); dot(n, k, fw - 1, j, (228, 222, 205))
# hands and fingers
for s in ("r", "l"):
    for i in range(0, 3, 1): line(f"fingers_{s}", "north", i, 0, i, 4, DARK, .5)
    rectf(f"fingers_{s}", "down", 0, 0, 3, 3, (70, 62, 56), .8)
    rectf(f"fingers_{s}", "north", 0, 4, 3, 1, (70, 62, 56), .7)
    line(f"palm_{s}", "south", 1, 1, 3, 3, DARK, .5)
# feet toes
for s in ("r", "l"): [line(f"foot_{s}", "north", i, 0, i, 2, DARK, .4) for i in (1, 3, 5)]
# veins and bruises (deterministic scatter)
for n in P:
    if n in ("head", "jaw"): continue
    for _ in range(2):
        k = rnd.choice(["north", "south", "east", "west"]); fx, fy, fw, fh = F(n, k)
        if fw < 3 or fh < 4: continue
        x0, y0 = rnd.randrange(fw), rnd.randrange(fh // 2)
        line(n, k, x0, y0, min(fw - 1, x0 + rnd.randint(-2, 2)), min(fh - 1, y0 + rnd.randint(3, max(3, fh // 2))), (160, 164, 186), .55)
for n, k, x0, y0 in (("chest", "north", 9, 5), ("upperarm_l", "west", 0, 8), ("thigh_r", "north", 1, 6), ("forearm_r", "east", 0, 6)):
    rectf(n, k, x0, y0, 2, 2, (150, 112, 128), .55)
img.save(os.path.join(RES, "textures", "entity", "scp096.png"))

# censored version: gray mosaic over the face
cen = img.copy(); cp = cen.load(); cr = random.Random(7)
for n, k in (("head", "north"), ("jaw", "north")):
    fx, fy, fw, fh = F(n, k)
    for bj in range(0, fh, 2):
        for bi in range(0, fw, 2):
            g = cr.randint(30, 125)
            for j in range(bj, min(fh, bj + 2)):
                for i in range(bi, min(fw, bi + 2)): cp[fx + i, fy + j] = (g, g, g + 4, 255)
cen.save(os.path.join(RES, "textures", "entity", "scp096_censored.png"))
with open(os.path.join(RES, "geo", "entity", "scp096.geo.json"), "w") as f: json.dump(geo, f, indent=1)

# ---------- preview (orthographic, uses the same UV layout) ----------
def render(tex, view, sc=12):
    W, H = 14 * sc, 40 * sc; im = Image.new("RGBA", (W, H), (28, 30, 34, 255))
    items = list(P.items())
    face = {"front": "north", "side": "east", "back": "south"}[view]
    key = {"front": lambda it: -(it[1]["origin"][2] + it[1]["size"][2] / 2), "back": lambda it: it[1]["origin"][2],
           "side": lambda it: it[1]["origin"][0]}[view]
    for n, p in sorted(items, key=key):
        ox, oy, oz = p["origin"]; sx, sy, sz = p["size"]
        fx, fy, fw, fh = faces(n)[face]; crop = tex.crop((fx, fy, fx + fw, fy + fh))
        if view == "front": u0, uw = -(ox + sx), sx
        elif view == "back": u0, uw = ox, sx
        else: u0, uw = -(oz + sz), sz
        crop = crop.resize((int(uw * sc), int(sy * sc)), Image.NEAREST)
        im.alpha_composite(crop, (int((u0 + 7) * sc), int((39 - oy - sy) * sc)))
    return im
tex = Image.open(os.path.join(RES, "textures", "entity", "scp096.png")); cen = Image.open(os.path.join(RES, "textures", "entity", "scp096_censored.png"))
views = [render(tex, "front"), render(tex, "side"), render(tex, "back"), render(cen, "front")]
sheet = Image.new("RGBA", (sum(v.width for v in views), views[0].height)); xx = 0
for v in views: sheet.paste(v, (xx, 0)); xx += v.width
sheet.convert("RGB").save(os.path.join(OUT_PREVIEW, "scp096-preview.png"))
tex.resize((TW * 3, TH * 3), Image.NEAREST).save(os.path.join(OUT_PREVIEW, "scp096-texture-3x.png"))
print("ok", len(P), "parts")
