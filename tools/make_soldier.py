# Generates the squad soldier model (GeckoLib / Bedrock geo) and one texture per soldier.
# Run: python make_soldier.py [preview_dir]
import json, random, os, sys, zlib
from PIL import Image
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import scp_logo

HERE = os.path.dirname(os.path.abspath(__file__))
RES = os.path.join(HERE, "..", "src", "main", "resources", "assets", "scp_recovery")
OUT_PREVIEW = sys.argv[1] if len(sys.argv) > 1 else HERE
S = 2
TW = TH = 256

P = {}
def part(name, bone, size, origin, kind):
    P[name] = dict(bone=bone, size=size, origin=origin, kind=kind)

# ------------------------------------------------------------------ parts (16 units = 1 block, 32 tall)
# bones: root > pelvis > chest > head / arm bones ; legs hang from pelvis
part("torso", "chest", (8, 12, 4), (-4, 12, -2), "uniform")
part("vest", "chest", (8.8, 9, 4.8), (-4.4, 14, -2.4), "vest")
for i, x in enumerate((-3.5, -0.5, 2.5)):
    part(f"mag{i}", "chest", (2.2, 3.2, 1.3), (x - 0.1, 15.2, -3.7), "pouch")
part("plate_tag", "chest", (2.6, 1.2, 0.3), (-1.3, 20.4, -3.0 - 0.3), "tag")
part("radio", "chest", (2, 3.2, 1.4), (2.0, 19.6, -3.8), "metal")
part("antenna", "chest", (0.4, 8, 0.4), (3.6, 21, -3.2), "metal")
part("pack", "chest", (7, 9, 2.6), (-3.5, 13.5, 2.4), "pack")
part("pack_top", "chest", (6, 1.6, 2.2), (-3, 22.5, 2.6), "pouch")
part("collar", "chest", (5.2, 1.6, 4.6), (-2.6, 23.6, -2.3), "uniform")
part("belt", "pelvis", (8.8, 1.6, 4.8), (-4.4, 10.4, -2.4), "vest")
part("dump", "pelvis", (4, 3, 1.6), (-2, 8.2, 2.3), "pouch")
part("pelvis", "pelvis", (8, 2, 4), (-4, 10, -2), "uniform")
for side, sx in (("r", -1), ("l", 1)):
    cx = 2 * sx
    part(f"thigh_{side}", f"thigh_{side}", (4, 6, 4), (cx - 2, 6, -2), "uniform")
    part(f"knee_{side}", f"thigh_{side}", (4.6, 2.8, 1.4), (cx - 2.3, 4.6, -3.3), "pad")
    part(f"shin_{side}", f"shin_{side}", (3.6, 2.4, 3.6), (cx - 1.8, 3.6, -1.8), "uniform")
    part(f"boot_{side}", f"shin_{side}", (4.2, 3.6, 4.6), (cx - 2.1, 0.6, -2.5), "boot")
    part(f"sole_{side}", f"shin_{side}", (4.5, 0.8, 5.6), (cx - 2.25, 0, -3.0), "sole")
    ax = 6 * sx
    part(f"upperarm_{side}", f"upperarm_{side}", (4, 6, 4), (ax - 2, 18, -2), "uniform")
    part(f"forearm_{side}", f"forearm_{side}", (3.8, 4.4, 3.8), (ax - 1.9, 13.8, -1.9), "uniform")
    part(f"elbow_{side}", f"forearm_{side}", (4.3, 1.8, 1.4), (ax - 2.15, 17.0, 1.7), "pad")
    part(f"glove_{side}", f"glove_{side}", (4, 2.6, 4), (ax - 2, 11.4, -2), "glove")
part("patch", "upperarm_l", (0.2, 4, 4), (8.05, 19.2, -2), "patch")
part("patch_r", "upperarm_r", (0.2, 4, 4), (-8.25, 19.2, -2), "patch")
# rifle: long axis runs along y in the hanging pose, so when the arm is raised forward the muzzle points forward
RX = -6
part("gun_recv", "hand_r", (1.8, 8, 2.6), (RX - 0.9, 7.5, -1.6), "gun")
part("gun_stock", "hand_r", (1.4, 6, 2.2), (RX - 0.7, 15.5, -1.3), "gun")
part("gun_barrel", "hand_r", (0.9, 8, 0.9), (RX - 0.45, -0.5, -0.8), "gun")
part("gun_guard", "hand_r", (1.9, 5.5, 2.2), (RX - 0.95, 2.0, -1.5), "gun")
part("gun_mag", "hand_r", (1.2, 3.4, 1.6), (RX - 0.6, 7.6, 1.0), "gun")
part("gun_optic", "hand_r", (1.3, 4, 1.4), (RX - 0.65, 8, -3.0), "gun")
part("head", "head", (8, 8, 8), (-4, 24, -4), "face")
part("helmet", "head", (9.2, 4.2, 9.4), (-4.6, 30.4, -4.7), "helmet")
part("helmet_front", "head", (9.2, 1.0, 1.2), (-4.6, 29.6, -4.9), "helmet")
part("helmet_back", "head", (9.2, 3.0, 1.4), (-4.6, 28.2, 3.4), "helmet")
part("rail_r", "head", (1.0, 2.4, 3.6), (-5.4, 29.8, -1.6), "metal")
part("rail_l", "head", (1.0, 2.4, 3.6), (4.4, 29.8, -1.6), "metal")
part("nvg_mount", "head", (2.6, 1.8, 1.4), (-1.3, 31.6, -6.0), "metal")
part("nvg", "head", (5.4, 2.2, 2.4), (-2.7, 32.8, -6.6), "nvg")
part("neck", "head", (5.4, 2.0, 5.2), (-2.7, 23.0, -2.6), "uniform")
# the face (+x is the soldier's left). Each feature has its own bone so the game can blink, look, frown and talk with it.
for side, sx in (("l", 1), ("r", -1)):
    part(f"pupil_{side}", f"eye_{side}", (0.5, 1.0, 0.05), (1.5 if sx > 0 else -2.0, 27.5, -4.04), "pupil")
    part(f"lid_{side}", f"lid_{side}", (1.5, 1.0, 0.05), (1.0 if sx > 0 else -2.5, 27.5, -4.08), "lid")
    part(f"brow_{side}", f"brow_{side}", (2.0, 0.5, 0.3), (1.0 if sx > 0 else -3.0, 28.55, -4.28), "brow")
    part(f"smile_{side}", "smile", (0.5, 0.5, 0.05), (1.5 if sx > 0 else -2.0, 25.95, -4.06), "lipdark")
part("nose", "nose", (1.0, 1.4, 0.45), (-0.5, 26.35, -4.45), "nose")
part("mouth_open", "mouth", (2.5, 1.0, 0.05), (-1.25, 24.9, -4.05), "mouth")
part("beard", "beard", (5.0, 1.2, 0.35), (-2.5, 23.85, -4.35), "hair")
part("stache", "stache", (3.5, 0.55, 0.3), (-1.75, 26.0, -4.3), "hair")
part("bun", "hair_dana", (4.0, 3.0, 1.8), (-2.0, 25.0, 4.0), "hair")
part("lock_l", "hair_dana", (0.5, 4.0, 1.0), (3.95, 25.6, -4.1), "hair")
part("lock_r", "hair_dana", (0.5, 4.0, 1.0), (-4.45, 25.6, -4.1), "hair")
part("mask", "mask", (8.5, 6.5, 8.5), (-4.25, 23.75, -4.25), "mask")
# things held in the free left hand, shown only while they are being used
part("paper", "paper", (4.0, 5.0, 0.2), (4.0, 7.6, -3.1), "paper")
part("flask", "thermos", (2.5, 5.5, 2.5), (4.8, 8.4, -3.6), "flask")
part("flask_cap", "thermos", (2.0, 1.5, 2.0), (5.05, 13.9, -3.35), "metal")

BONES = {
 "root": (None, (0, 0, 0)), "pelvis": ("root", (0, 12, 0)), "chest": ("pelvis", (0, 12, 0)),
 "head": ("chest", (0, 24, 0)),
}
for side, sx in (("r", -1), ("l", 1)):
    BONES[f"thigh_{side}"] = ("pelvis", (2 * sx, 12, 0)); BONES[f"shin_{side}"] = (f"thigh_{side}", (2 * sx, 6, 0))
    BONES[f"upperarm_{side}"] = ("chest", (6 * sx, 22, 0)); BONES[f"forearm_{side}"] = (f"upperarm_{side}", (6 * sx, 18, 0))
    BONES[f"hand_{side}"] = (f"forearm_{side}", (6 * sx, 13.8, 0))
    BONES[f"glove_{side}"] = (f"hand_{side}", (6 * sx, 12.8, 0))
    BONES[f"eye_{side}"] = ("head", (1.75 * sx, 28.0, -4))
    BONES[f"lid_{side}"] = ("head", (1.75 * sx, 28.5, -4))     # closes downwards from the top of the eye
    BONES[f"brow_{side}"] = ("head", (2.0 * sx, 28.8, -4))
BONES.update({"mouth": ("head", (0, 25.9, -4)), "smile": ("head", (0, 25.9, -4)), "nose": ("head", (0, 27, -4)),
    "beard": ("head", (0, 24, -4)), "stache": ("head", (0, 26, -4)), "hair_dana": ("head", (0, 27, 0)), "mask": ("head", (0, 24, 0)),
    "paper": ("hand_l", (6, 12.4, -2)), "thermos": ("hand_l", (6, 12.4, -2))})

# ------------------------------------------------------------------ uv packing
def box_wh(sz): sx, sy, sz_ = sz; return int(2 * (sz_ + sx) * S + 1), int((sz_ + sy) * S + 1)
x = y = rowh = 0
for n in sorted(P, key=lambda k: -box_wh(P[k]["size"])[1]):
    w, h = box_wh(P[n]["size"])
    if x + w > TW: x, y, rowh = 0, y + rowh, 0
    P[n]["uv"] = (x, y); x += w; rowh = max(rowh, h)
assert y + rowh <= TH, f"texture too small {y+rowh}"
LOGO = 32                                   # the arm patch logo gets its own sharper 32x32 texture area
LOGO_UV = (TW - LOGO, y + rowh)
assert LOGO_UV[1] + LOGO <= TH, "no room for the logo"

def faces(n):
    sx, sy, sz = P[n]["size"]; u0, v0 = P[n]["uv"]
    w, h, d = int(sx * S), int(sy * S), int(sz * S)
    return {"up": (u0 + d, v0, w, d), "down": (u0 + d + w, v0, w, d), "east": (u0, v0 + d, d, h),
            "north": (u0 + d, v0 + d, w, h), "west": (u0 + d + w, v0 + d, d, h), "south": (u0 + d + w + d, v0 + d, w, h)}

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
            if n in ("patch", "patch_r") and k in ("east", "west"): uvd[k] = {"uv": list(LOGO_UV), "uv_size": [LOGO, LOGO]}
        cubes.append({"origin": list(p["origin"]), "size": list(p["size"]), "uv": uvd})
    if cubes: bd["cubes"] = cubes
    bones.append(bd)
geo = {"format_version": "1.12.0", "minecraft:geometry": [{"description": {
    "identifier": "geometry.scp_soldier", "texture_width": TW, "texture_height": TH,
    "visible_bounds_width": 2, "visible_bounds_height": 3, "visible_bounds_offset": [0, 1, 0]}, "bones": bones}]}
with open(os.path.join(RES, "geo", "entity", "soldier.geo.json"), "w") as f: json.dump(geo, f, indent=1)

# ------------------------------------------------------------------ textures
SHADE = {"up": 1.08, "north": 1.0, "east": 0.86, "west": 0.86, "south": 0.9, "down": 0.62}
def clamp(v): return max(0, min(255, int(v)))
def mul(c, f): return tuple(clamp(v * f) for v in c)

ROLES = {
 "captain": dict(hair=(122, 118, 112), brow=(104, 98, 92), lips=(128, 84, 72), iris=(76, 92, 112), face_skin=(188, 148, 124), cam=((196, 202, 208), (150, 158, 168), (226, 230, 234)), vest=(150, 156, 160), helmet=(176, 182, 188), tag=(200, 50, 40), skin=(150, 112, 90), glove=(60, 62, 66), face="mask", mask=(170, 176, 182)),
 "walker":   dict(hair=(104, 98, 94), brow=(76, 68, 62), lips=(134, 86, 76), iris=(80, 70, 58), face_skin=(180, 136, 112), cam=((70, 76, 72), (46, 52, 50), (96, 104, 98)), vest=(30, 32, 34), helmet=(38, 40, 42), tag=(220, 160, 40), skin=(168, 124, 100), glove=(40, 40, 42), face="scar", mask=(34, 36, 38)),
 "tommo":   dict(hair=(46, 32, 24), brow=(40, 28, 22), lips=(150, 96, 84), iris=(70, 44, 30), face_skin=(188, 138, 106), cam=((62, 66, 70), (40, 44, 48), (86, 90, 96)), vest=(34, 38, 36), helmet=(44, 48, 46), tag=(70, 190, 110), skin=(176, 132, 104), glove=(36, 36, 38), face="gum", mask=(40, 42, 44)),
 "dana":    dict(hair=(138, 70, 38), brow=(112, 62, 38), lips=(180, 96, 94), iris=(62, 108, 84), face_skin=(216, 170, 144), cam=((190, 196, 204), (148, 156, 166), (224, 228, 234)), vest=(138, 144, 150), helmet=(170, 176, 182), tag=(70, 140, 220), skin=(196, 150, 124), glove=(70, 72, 76), face="young", mask=(176, 182, 188)),
 "player":  dict(hair=(74, 54, 38), brow=(66, 48, 36), lips=(142, 92, 80), iris=(62, 84, 106), face_skin=(192, 146, 118), cam=((60, 64, 66), (38, 42, 44), (84, 88, 90)), vest=(28, 30, 32), helmet=(36, 38, 40), tag=(230, 230, 230), skin=(170, 128, 100), glove=(34, 34, 36), face="mask", mask=(30, 32, 34)),
}

def paint_head(role, R, rnd, img, px, fill, rect, dot, F):
    skin, hair, brow, lips, iris, mask = R["face_skin"], R["hair"], R["brow"], R["lips"], R["iris"], R["mask"]
    def noisy(n, k, x, y, c, noise=4):
        j = rnd.randint(-noise, noise)
        dot(n, k, x, y, tuple(clamp(v + j) for v in c))
    # skin all round
    for k in ("north", "east", "west", "south", "up", "down"):
        fx, fy, fw, fh = F("head", k)
        for y in range(fh):
            for x in range(fw):
                shade = 1.0 - 0.06 * (y / max(1, fh - 1)) - (0.07 if x in (0, fw - 1) else 0)
                if k == "down": shade *= 0.7
                noisy("head", k, x, y, mul(skin, shade), 3)
    # hair: crown, back and sides (the face is column 15 on the east side and column 0 on the west side)
    def strand(n, k, x, y):
        f = 1.18 if (x * 7 + y * 3) % 5 == 0 else (0.82 if (x * 5 + y * 11) % 4 == 0 else 1.0)
        noisy(n, k, x, y, mul(hair, f), 5)
    for y in range(16):
        for x in range(16):
            strand("head", "up", x, y)
            if y <= 12 or (role == "dana" and y <= 14): strand("head", "south", x, y)
            back = 15 - x   # distance from the back edge on the east face is x, on the west face it is 15 - x
            for k, d in (("east", x), ("west", back)):
                if y <= 4 or (d <= 5 and y <= 12) or (role == "dana" and d <= 7 and y <= 14) or (d >= 12 and y <= 7): strand("head", k, x, y)
    # ears
    for k, x0 in (("east", 7), ("west", 6)):
        rect("head", k, x0, 7, 3, 4, mul(skin, 0.9)); rect("head", k, x0 + 1, 8, 1, 2, mul(skin, 0.66))
    # hairline and the shade the helmet rim throws on the forehead
    for x in range(16):
        for y in range(0, 4 + (1 if x in (0, 15) else 0)): strand("head", "north", x, y)
        rect("head", "north", x, 4, 1, 1, mul(skin, 0.82), 0.7)
    for y in range(4, 11): strand("head", "north", 0, y); strand("head", "north", 15, y)
    # eyes: whites with a shaded top row; the pupils are their own parts
    for x0 in (3, 10):
        rect("head", "north", x0, 7, 3, 1, (206, 200, 194)); rect("head", "north", x0, 8, 3, 1, (236, 232, 224))
        rect("head", "north", x0, 9, 3, 1, mul(skin, 0.84))
        rect("head", "north", x0, 6, 3, 1, mul(skin, 0.86))
    # nose and mouth
    rect("head", "north", 7, 9, 2, 2, mul(skin, 1.05)); dot("head", "north", 6, 11, mul(skin, 0.72)); dot("head", "north", 9, 11, mul(skin, 0.72))
    rect("head", "north", 5, 12, 6, 1, mul(lips, 0.86)); rect("head", "north", 6, 13, 4, 1, mul(lips, 1.08), 0.75)
    rect("head", "north", 3, 15, 10, 1, mul(skin, 0.82))
    if role in ("captain", "tommo", "player"):   # stubble
        for y in range(11, 16):
            for x in range(2, 14):
                if (y == 12 or y == 13) and 5 <= x <= 10: continue
                if rnd.random() < 0.55: dot("head", "north", x, y, mul(hair, 0.9), 0.45)
    if role == "captain":
        for x, y in ((2, 9), (3, 10), (13, 9), (12, 10), (7, 5), (8, 5)): dot("head", "north", x, y, mul(skin, 0.74), 0.8)   # lines
    if role == "walker":
        for y in range(11, 16):
            for x in range(1, 15):
                if y == 11 and 4 <= x <= 11: continue
                if (y == 12 or y == 13) and 5 <= x <= 10: continue
                strand("head", "north", x, y)
        for x, y in ((12, 5), (12, 6), (12, 9), (11, 10), (11, 11)): dot("head", "north", x, y, (212, 148, 130), 0.75)   # scar through the brow
        for x, y in ((3, 10), (4, 10), (11, 10)): dot("head", "north", x, y, mul(skin, 0.72), 0.8)
    if role == "dana":
        for x in (3, 4, 11, 12): dot("head", "north", x, 10, (226, 128, 122), 0.45)           # cold, flushed cheeks
        dot("head", "north", 2, 7, mul(hair, 0.5)); dot("head", "north", 13, 7, mul(hair, 0.5))   # lashes
        for x, y in ((5, 10), (10, 10), (4, 9), (11, 9)): dot("head", "north", x, y, mul(skin, 0.86), 0.7)   # freckles
    # moving features
    for side in ("l", "r"):
        fill(f"pupil_{side}", iris, 2); rect(f"pupil_{side}", "north", 0, 0, 1, 1, (20, 16, 14))
        fill(f"lid_{side}", mul(skin, 0.93), 2); rect(f"lid_{side}", "north", 0, 1, 3, 1, mul(skin, 0.5))
        fill(f"brow_{side}", brow, 6)
        fill(f"smile_{side}", mul(lips, 0.72), 2)
    fill("nose", mul(skin, 0.9), 3); rect("nose", "north", 0, 0, 2, 2, mul(skin, 1.06))
    fill("mouth_open", (58, 18, 20), 2); rect("mouth_open", "north", 0, 0, 5, 1, (214, 206, 194))
    for n in ("beard", "stache", "bun", "lock_l", "lock_r"):
        for k, (fx, fy, fw, fh) in faces(n).items():
            for y in range(fh):
                for x in range(fw): strand(n, k, x, y)
    # the knitted ski mask worn outdoors: a slit for the eyes, left see-through so the real eyes show
    fill("mask", mask, 4)
    for k in ("north", "east", "west", "south"):                 # knit ribbing: vertical lines
        fx, fy, fw, fh = F("mask", k)
        for i in range(0, fw, 2): rect("mask", k, i, 0, 1, fh, mul(mask, 0.84), .55)
    mx, my, mw, mh = F("mask", "north")
    for y in (3, 4, 5):
        for x in range(2, mw - 2): px[mx + x, my + y] = (0, 0, 0, 0)
    rect("mask", "north", 2, 2, mw - 4, 1, mul(mask, 0.7), .9); rect("mask", "north", 2, 6, mw - 4, 1, mul(mask, 0.7), .9)
    # props
    fill("paper", (226, 220, 204), 4)
    for y in (2, 4, 6, 7): rect("paper", "north", 1, y, 6 if y != 7 else 3, 1, (92, 90, 96), .8)
    rect("paper", "north", 6, 8, 1, 1, (190, 60, 60))
    fill("flask", (46, 82, 62), 5); rect("flask", "north", 0, 3, 5, 2, (200, 190, 150))

def build(role):
    R = ROLES[role]; rnd = random.Random(zlib.crc32(role.encode()))   # the same texture every run
    img = Image.new("RGBA", (TW, TH), (0, 0, 0, 0)); px = img.load()
    def put(x, y, c, a=1.0):
        if 0 <= x < TW and 0 <= y < TH:
            o = px[x, y]; px[x, y] = tuple(clamp(o[i] * (1 - a) + c[i] * a) for i in range(3)) + (255,)
    def F(n, k): return faces(n)[k]
    def dot(n, k, x0, y0, c, a=1.0):
        fx, fy, fw, fh = F(n, k)
        if 0 <= x0 < fw and 0 <= y0 < fh: put(fx + x0, fy + y0, c, a)
    def rect(n, k, x0, y0, w, h, c, a=1.0):
        for j in range(h):
            for i in range(w): dot(n, k, x0 + i, y0 + j, c, a)
    def fill(n, base, noise=7, camo=False):
        for k, (fx, fy, fw, fh) in faces(n).items():
            for j in range(fh):
                g = 1.0 - 0.14 * (j / max(1, fh - 1))
                for i in range(fw):
                    px[fx + i, fy + j] = tuple(clamp(base[t] * SHADE[k] * g + rnd.randint(-noise, noise)) for t in range(3)) + (255,)
            if camo:   # blocky pixel camo: chunky blotches, like arctic digital camo
                for _ in range(max(3, fw * fh // 40)):
                    bw, bh = rnd.choice((2, 3, 4)), rnd.choice((2, 3)); bx, by = rnd.randrange(fw), rnd.randrange(fh)
                    col = rnd.choice(R["cam"][1:])
                    for j in range(bh):
                        for i in range(bw):
                            if 0 <= bx + i < fw and 0 <= by + j < fh:
                                g = 1.0 - 0.14 * ((by + j) / max(1, fh - 1))
                                px[fx + bx + i, fy + by + j] = tuple(clamp(col[t] * SHADE[k] * g + rnd.randint(-5, 5)) for t in range(3)) + (255,)
    for n, p in P.items():
        kd = p["kind"]
        if kd == "uniform": fill(n, R["cam"][0], camo=True)
        elif kd == "vest": fill(n, R["vest"], 6)
        elif kd == "pouch": fill(n, mul(R["vest"], 0.82), 6)
        elif kd == "pack": fill(n, mul(R["vest"], 0.9), 6)
        elif kd == "pad": fill(n, mul(R["vest"], 0.7), 5)
        elif kd == "helmet": fill(n, R["helmet"], 7, camo=(role in ("captain", "dana")))
        elif kd == "metal": fill(n, (52, 54, 58), 5)
        elif kd == "nvg": fill(n, (34, 36, 40), 4)
        elif kd == "gun": fill(n, (44, 46, 48), 5)
        elif kd == "glove": fill(n, R["glove"], 6)
        elif kd == "boot": fill(n, (34, 30, 28), 5)
        elif kd == "sole": fill(n, (18, 18, 18), 3)
        elif kd == "tag": fill(n, R["tag"], 3)
        elif kd == "patch": fill(n, (22, 24, 26), 2)
        elif kd == "face": fill(n, (34, 36, 38), 5)
    # webbing on the vest (MOLLE rows) and pouch flaps
    for n in ("vest", "belt"):
        for k in ("north", "south", "east", "west"):
            fx, fy, fw, fh = F(n, k)
            for j in range(1, fh, 3): rect(n, k, 0, j, fw, 1, mul(R["vest"], 0.62), .8)
            for i in range(2, fw, 5): rect(n, k, i, 0, 1, fh, mul(R["vest"], 0.7), .5)
    for n in P:
        if n.startswith("mag"):
            rect(n, "north", 0, 0, 5, 2, mul(R["vest"], 0.55)); rect(n, "north", 1, 2, 1, 2, (150, 150, 140))   # flap and buckle
            for i in range(0, 5, 2): rect(n, "north", i, 5, 1, 4, mul(R["vest"], 0.5), .8)                       # mag ribs
    # plate carrier front plate (darker panel) with unit tag
    rect("vest", "north", 3, 3, 12, 13, mul(R["vest"], 0.78), .9)
    # helmet: strap and a coloured band on the back
    rect("helmet_back", "south", 0, 3, 18, 2, R["tag"], .9)
    for i in range(0, 18, 3): rect("helmet", "north", i, 0, 2, 2, mul(R["helmet"], 0.8), .8)
    # NVG: two tubes and a green lens
    rect("nvg", "north", 1, 2, 4, 6, (14, 14, 16)); rect("nvg", "north", 6, 2, 4, 6, (14, 14, 16))
    rect("nvg", "north", 2, 3, 2, 3, (66, 210, 130)); rect("nvg", "north", 7, 3, 2, 3, (66, 210, 130))
    paint_head(role, R, rnd, img, px, fill, rect, dot, F)
    # mask hem tucked into the collar, and a cold-weather neck gaiter over it
    rect("neck", "north", 0, 0, 11, 4, mul(R["mask"], 0.9), 1.0)
    # tag colour on chest rig and radio light
    dot("radio", "north", 1, 1, (70, 220, 90)); dot("radio", "north", 2, 1, R["tag"])
    # arm patches: SCP Foundation logo printed straight onto the sleeve, no backing (transparent around the logo).
    # Dark ink on the white arctic camo, light ink on the dark camo, so it stays visible on everyone.
    cov = scp_logo.logo(LOGO)
    ink = (24, 24, 26) if sum(R["cam"][0]) > 450 else (214, 214, 208)
    for j in range(LOGO):
        for i in range(LOGO):
            if cov[j, i] > 0.45: px[LOGO_UV[0] + i, LOGO_UV[1] + j] = tuple(clamp(ink[t] + rnd.randint(-5, 5)) for t in range(3)) + (255,)
            else: px[LOGO_UV[0] + i, LOGO_UV[1] + j] = (0, 0, 0, 0)
    for pn in ("patch", "patch_r"):
        for fk in ("north", "south", "up", "down"):
            fx, fy, fw, fh = F(pn, fk)
            for j in range(fh):
                for i in range(fw): px[fx + i, fy + j] = (0, 0, 0, 0)
    return img

# ------------------------------------------------------------------ build all + preview
for role in ROLES:
    img = build(role); img.save(os.path.join(RES, "textures", "entity", f"soldier3d_{role}.png"))
print("ok", len(P), "parts")

# ------------------------------------------------------------------ animations
def kf(*pairs): return {str(t): v for t, v in pairs}
def anim(length, loop, bones): return {"loop": loop, "animation_length": length, "bones": bones}
def rot(**b): return {k: {"rotation": v} for k, v in b.items()}
def swing(bone, amp, length, phase=0.0, axis=0):
    a = [0, 0, 0]; b = [0, 0, 0]; c = [0, 0, 0]
    a[axis] = amp * phase; b[axis] = -amp * phase
    return kf((0, a), (length / 2, [-amp if i == axis else 0 for i in range(3)] if phase == 0 else b), (length, a))
# arm poses: low ready (rifle carried across the front) and aimed (rifle at the shoulder)
LOW = {"upperarm_r": [-48, -18, 0], "forearm_r": [-52, 0, 0], "upperarm_l": [-62, 28, 0], "forearm_l": [-34, 0, 0], "hand_r": [8, 0, 0]}
AIM = {"upperarm_r": [-74, -14, 0], "forearm_r": [-34, 0, 0], "upperarm_l": [-84, 26, 0], "forearm_l": [-14, 0, 0], "hand_r": [0, 0, 0]}
def armset(pose): return {k: {"rotation": v} for k, v in pose.items()}
def with_arms(base, pose):
    out = dict(base)
    for k, v in armset(pose).items(): out[k] = v
    return out
def walk_legs(L, amp=34):
    return {"head": {"rotation": [0, 0, 0]},
            "thigh_l": {"rotation": kf((0, [amp, 0, 0]), (L / 2, [-amp, 0, 0]), (L, [amp, 0, 0]))},
            "thigh_r": {"rotation": kf((0, [-amp, 0, 0]), (L / 2, [amp, 0, 0]), (L, [-amp, 0, 0]))},
            "shin_l": {"rotation": kf((0, [0, 0, 0]), (L / 4, [-8, 0, 0]), (L / 2, [0, 0, 0]), (L * 3 / 4, [-38, 0, 0]), (L, [0, 0, 0]))},
            "shin_r": {"rotation": kf((0, [-38, 0, 0]), (L / 4, [0, 0, 0]), (L / 2, [-8, 0, 0]), (L * 3 / 4, [0, 0, 0]), (L, [-38, 0, 0]))},
            "chest": {"rotation": kf((0, [1.5, 1.5, 0]), (L / 2, [1.5, -1.5, 0]), (L, [1.5, 1.5, 0]))},
            "pelvis": {"position": kf((0, [0, 0, 0]), (L / 4, [0, -0.5, 0]), (L / 2, [0, 0, 0]), (L * 3 / 4, [0, -0.5, 0]), (L, [0, 0, 0]))}}
import math
def shiver(length, amp=1.0, hz=9, base=None):
    """Cold shaking: a fast small tremor of chest, head and shoulders, with slow gusts of wind leaning the body."""
    n = int(length * 24); ch, hd, ua = {}, {}, {}
    for i in range(n + 1):
        t = length * i / n; ph = 2 * math.pi * hz * t; gust = math.sin(2 * math.pi * t / length * 2)
        b = base or {}
        bc = b.get("chest", [0.5, 0, 0]); bh = b.get("head", [0, 0, 0])
        ch[f"{t:.3f}"] = [bc[0] + 0.7 * amp * math.sin(ph) + 1.0 * gust, bc[1] + 0.5 * amp * math.sin(ph * 0.9), bc[2] + 0.9 * amp * math.sin(ph * 1.1) + 1.2 * gust]
        hd[f"{t:.3f}"] = [bh[0] + 0.8 * amp * math.sin(ph * 1.2 + 1), bh[1] + 1.0 * amp * math.sin(ph * 0.8) + 2 * math.sin(2 * math.pi * t / length), bh[2] + 0.6 * amp * math.sin(ph + 2)]
    return {"chest": {"rotation": ch}, "head": {"rotation": hd}}
idle_body = shiver(5, 1.0)
sit_body = dict(shiver(6, 1.1, 9, {"chest": [-2.5, 0, 0]}))
sit_body.update({"pelvis": {"position": [0, -5.5, 0]},
            "thigh_l": {"rotation": [-88, -4, 0]}, "thigh_r": {"rotation": [-88, 4, 0]},
            "shin_l": {"rotation": [88, 0, 0]}, "shin_r": {"rotation": [88, 0, 0]}})
ANIMS = {
 "animation.soldier.idle": anim(5, True, with_arms(idle_body, LOW)),
 "animation.soldier.walk": anim(1.0, True, with_arms(walk_legs(1.0), LOW)),
 "animation.soldier.aim": anim(5, True, with_arms(shiver(5, 0.5, 9, {"chest": [1, 0, 0]}), AIM)),
 "animation.soldier.aim_walk": anim(1.0, True, with_arms(walk_legs(1.0, 26), AIM)),
 # seated: the rifle rests across the lap and the free hand on the thigh, so faces and gestures are never behind it
 "animation.soldier.sit": anim(6, True, with_arms(sit_body, {"upperarm_r": [-14, -8, 0], "forearm_r": [-62, -8, 0], "upperarm_l": [-24, 10, 0], "forearm_l": [-48, 10, 0], "hand_r": [4, 0, 0]})),
}
with open(os.path.join(RES, "animations", "entity", "soldier.animation.json"), "w") as f:
    json.dump({"format_version": "1.8.0", "animations": ANIMS}, f, indent=1)
print("animations ok")
