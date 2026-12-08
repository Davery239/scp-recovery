# Generates the first-person rifle: an M4-style carbine with a red-dot sight, held by two gloved arms, as one GeckoLib model,
# plus its textures (flat, hand-placed pixel art, no noise), glow mask (sight dot, muzzle flash) and animations (fire, reload, idle).
#
# Everything is designed in CAMERA space, the way the player sees it: x right, y up, z towards the viewer, bore along -z.
# Units are 1/16 block. GeckoLib mirrors x when it loads Bedrock geometry, so x is flipped when the files are written
# (geometry x -> -x; rotations [rx, ry, rz] -> [-rx, -ry, rz]; positions [x, y, z] -> [-x, y, z]).
# The gun's local origin is the bore line at the middle of the receiver; the game places that origin in front of the eye.
# Run: python make_viewmodel.py
import json, math, os
from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
RES = os.path.join(HERE, "..", "src", "main", "resources", "assets", "scp_recovery")
for d in ("geo/item", "textures/item", "animations/item"): os.makedirs(os.path.join(RES, d), exist_ok=True)
TW = TH = 256
S = 2                                   # texels per unit
SIGHT_Y = 3.4                           # height of the red dot above the bore (the game aims down this line)

def clamp(v): return max(0, min(255, int(round(v))))
def mul(c, f): return tuple(clamp(x * f) for x in c)

# ------------------------------------------------------------------ parts (camera space)
P = []   # dict(name, bone, lo, hi, mat, rot, pivot)
def box(name, bone, lo, hi, mat, rot=None, pivot=None, px=None):
    # px = size of one texture pixel in model units; the rifle uses fine pixels (1/S), the arms use big Minecraft-sized ones
    P.append(dict(name=name, bone=bone, lo=lo, hi=hi, mat=mat, rot=rot, px=px, pivot=pivot or tuple((lo[i] + hi[i]) / 2 for i in range(3))))

# receiver group
box("upper", "gun", (-1.0, -0.3, -4.5), (1.0, 1.5, 5.5), "metal")
box("rail_r", "gun", (-0.8, 1.5, -4.5), (0.8, 1.9, 4.5), "rail")
box("lower", "gun", (-0.95, -1.7, -3.5), (0.95, -0.3, 3.8), "metal")
box("magwell", "gun", (-1.05, -2.5, -3.6), (1.05, -1.7, -0.8), "metal")
box("guard", "gun", (-0.25, -2.5, -0.4), (0.25, -2.2, 1.7), "metal")
box("trigger", "gun", (-0.15, -2.3, 0.1), (0.15, -1.7, 0.4), "metal_dark")
box("grip", "gun", (-0.7, -4.7, 1.6), (0.7, -1.6, 3.4), "polymer", rot=(-15, 0, 0), pivot=(0, -1.6, 2.5))
box("fwd_assist", "gun", (1.0, 0.6, 2.8), (1.5, 1.2, 3.8), "metal")
box("port", "gun", (1.0, -0.1, -1.6), (1.04, 1.0, 1.6), "metal_dark")
# stock
box("buffer", "gun", (-0.55, -0.2, 5.5), (0.55, 0.9, 9.0), "metal")
box("stock", "gun", (-0.85, -1.9, 8.0), (0.85, 1.1, 13.0), "polymer")
box("stock_cheek", "gun", (-0.7, 1.1, 9.0), (0.7, 1.4, 12.5), "polymer")
# front
box("handguard", "gun", (-1.2, -1.1, -14.5), (1.2, 1.3, -4.5), "guard")
box("rail_f", "gun", (-0.8, 1.3, -14.5), (0.8, 1.7, -4.5), "rail")
box("barrel", "gun", (-0.35, -0.15, -20.5), (0.35, 0.55, -14.5), "metal_dark")
box("gas_block", "gun", (-0.6, -0.3, -16.0), (0.6, 1.0, -15.0), "metal")
box("muzzle", "gun", (-0.55, -0.35, -22.0), (0.55, 0.75, -20.5), "metal_dark")
# red-dot sight on the top rail: a short round tube built as a blocky circle, with a tinted glass lens at the front and the
# dot glowing just behind it. Rows of the circle are merged into single boxes so the model stays light.
def ring(name, bone, cx, cy, z0, z1, rin, rout, mat, cell=0.24):
    n = int(math.ceil(rout / cell)); k = 0
    for gy in range(-n, n):
        run = None
        for gx in range(-n, n + 1):
            xc, yc = (gx + 0.5) * cell, (gy + 0.5) * cell
            inside = gx < n and rin <= math.hypot(xc, yc) <= rout
            if inside and run is None: run = gx
            if not inside and run is not None:
                box(f"{name}{k}", bone, (cx + run * cell, cy + gy * cell, z0), (cx + gx * cell, cy + (gy + 1) * cell, z1), mat); k += 1; run = None
def disc(name, bone, cx, cy, z0, z1, r, mats, cell=0.24):
    n = int(math.ceil(r / cell)); k = 0
    for gy in range(-n, n):
        xs = [gx for gx in range(-n, n) if math.hypot((gx + 0.5) * cell, (gy + 0.5) * cell) <= r]
        if not xs: continue
        mat = mats[min(len(mats) - 1, int((n - 1 - gy) / (2 * n) * len(mats)))]   # top rows first
        box(f"{name}{k}", bone, (cx + xs[0] * cell, cy + gy * cell, z0), (cx + (xs[-1] + 1) * cell, cy + (gy + 1) * cell, z1), mat); k += 1
SY = SIGHT_Y
box("rd_mount", "gun", (-0.65, 1.9, -1.9), (0.65, 2.5, 0.0), "metal")
box("rd_clamp", "gun", (-1.0, 1.9, -1.7), (-0.65, 2.35, -0.9), "metal_dark")
ring("rd_tube", "gun", 0, SY, -1.9, -0.35, 0.84, 1.04, "sight")
ring("rd_front", "gun", 0, SY, -2.1, -1.9, 0.84, 1.12, "sight_rim")
ring("rd_rear", "gun", 0, SY, -0.35, -0.15, 0.84, 1.12, "sight_rim")
box("rd_turret_r", "gun", (1.0, SY - 0.3, -1.5), (1.42, SY + 0.3, -0.9), "sight")
box("rd_turret_t", "gun", (-0.3, SY + 1.0, -1.5), (0.3, SY + 1.4, -0.9), "sight")
disc("rd_lens", "lens", 0, SY, -1.99, -1.95, 0.86, ["lens_top", "lens_mid", "lens_mid", "lens_bot"])
# (the red dot itself is a smooth glowing disc drawn by the game on the glass, see GunClient.drawReticle)
# a soft reflection that slides across the glass as the gun sways (moved by the game, see GunClient)
box("rd_glint_a", "glint", (-0.55, SY + 0.25, -1.94), (-0.05, SY + 0.37, -1.93), "glint")
box("rd_glint_b", "glint", (-0.45, SY + 0.05, -1.94), (0.15, SY + 0.17, -1.93), "glint")
box("rd_glint_c", "glint", (-0.3, SY - 0.15, -1.94), (0.1, SY - 0.05, -1.93), "glint")
# moving parts
box("charge", "bolt", (-0.7, 1.0, 5.5), (0.7, 1.5, 6.3), "metal_dark")
box("carrier", "bolt", (1.04, 0.1, -1.2), (1.08, 0.8, 1.2), "bolt")
box("mag", "mag", (-0.75, -7.2, -3.4), (0.75, -2.2, -1.1), "mag")
box("mag_plate", "mag", (-0.85, -7.6, -3.6), (0.85, -7.2, -0.9), "polymer")
box("flash_a", "flash", (-2.2, -2.0, -22.4), (2.2, 2.6, -22.2), "flash")
box("flash_b", "flash", (-0.1, -1.4, -26.5), (0.1, 2.0, -22.4), "flash")
box("flash_c", "flash", (-1.6, 0.2, -26.0), (1.6, 0.4, -22.4), "flash")

# Arms and hands, posed the way a real shooter holds a carbine as seen from their own eyes (and the way BlockFront draws it):
# both forearms run BACK towards the shooter's body, so they are foreshortened and leave through the bottom of the screen
# instead of sticking out sideways. The left (support) hand cups the handguard from underneath, fingers curled up the far side and the
# thumb lying along the near side. The right hand wraps the pistol grip, thumb along the receiver, trigger finger on the far side.
# Hands are built from separate gun-aligned blocks (palm, finger row, thumb) so they read as hands; only the sleeve is a long arm block.
# hand_<side> moves the hand blocks (reload); arm_<side> turns the sleeve so it runs from the wrist back towards the elbow.
def _env(name, default):   # tweak values from the command line while designing the pose, no effect when unset
    v = os.environ.get(name)
    return tuple(float(t) for t in v.split(',')) if v else default
GRIP_ROT, GRIP_PIV = (-15, 0, 0), (0, -1.6, 2.5)
# A Minecraft arm is 4 wide x 12 long x 4 deep (1 texture pixel = ARM_PIX units here). Keep exactly that block, hand end to shoulder end.
ARM_PIX = _env('PIX', (1.2,))[0]
AW = 2 * ARM_PIX                      # half-width: 2 pixels
ARM_END = -2.4 + 12 * ARM_PIX         # shoulder end of the 12-pixel arm, measured along the arm from the wrist
GLOVE_LEN = _env('GL', (-2.4 + 4 * ARM_PIX,))[0]   # the hand end of the arm (4 pixels) is the glove
def forearm(side, wrist, direction, length=None):
    length = ARM_END if length is None else length
    dx, dy, dz = direction; n = math.sqrt(dx * dx + dy * dy + dz * dz); dx, dy, dz = dx / n, dy / n, dz / n
    a = math.degrees(math.acos(dy)); b = math.degrees(math.atan2(dx, dz))
    cx, cy, cz = wrist; geo = f"arm_{side}"
    def seg(name, y0, y1, mat): box(f"{name}_{side}", geo, (cx - AW, cy + y0, cz - AW), (cx + AW, cy + y1, cz + AW), mat, px=ARM_PIX)
    g = GLOVE_LEN   # the glove (long, tactical cuff) carries on up the forearm; the strap, rolled cuff and camo sleeve start near the screen edge
    seg("wristglove", -2.4, g, "glove_arm")
    seg("strap", g, g + ARM_PIX, "glove_strap")
    seg("cuff", g + ARM_PIX, g + 2 * ARM_PIX, "cuff")
    seg("sleeve", g + 2 * ARM_PIX, length, "sleeve")
    if side == "l": box("watch_l", geo, (cx - 0.9, cy + g + 2.6, cz - AW - 0.3), (cx + 0.9, cy + g + 3.6, cz - AW - 0.1), "watch")
    return (a, b)
def _rx(v, deg, piv):
    r = math.radians(deg); y, z = v[1] - piv[1], v[2] - piv[2]
    return (v[0], y * math.cos(r) - z * math.sin(r) + piv[1], y * math.sin(r) + z * math.cos(r) + piv[2])

# left hand: a side C-grip. The back of the hand sits on the near (left) side of the handguard (x -1.2..1.2, y -1.1..1.3, z -14.5..-4.5),
# four fingers run under it and curl up the far side, the thumb lies along the top edge pointing forward.
PALM_L = (-0.4, -2.0, -7.6)                 # centre of the hand; the hand blocks and the reload targets are measured from here
WRIST_L = _env('WL', (-3.4, -1.3, -4.6))
L = forearm("l", WRIST_L, _env('DL', (-0.55, -0.55, 0.60)))
box("palm_l", "hand_l", (-4.6, -3.3, -9.4), (-1.25, 0.8, -5.6), "glove", px=ARM_PIX)        # back of the hand, flat against the near side
box("fingers_l", "hand_l", (-1.25, -3.3, -9.4), (2.4, -1.1, -5.6), "glove_f", px=ARM_PIX)   # fingers under the handguard...
box("tips_l", "hand_l", (1.25, -3.3, -9.2), (2.4, -0.2, -5.8), "glove_f", px=ARM_PIX)      # ...and curled up the far side
box("thumb_l", "hand_l", (-2.7, 0.8, -10.2), (-1.3, 2.0, -6.4), "glove_f", px=ARM_PIX)      # thumb lying along the top edge, pointing forward

# right hand: wrapped round the pistol grip (grip x -0.7..0.7, y -4.7..-1.6, z 1.6..3.4, tilted 15 degrees)
PALM_R = _rx(_env('WR', (0.8, -4.6, 6.4)), GRIP_ROT[0], GRIP_PIV)   # the wrist, behind and below the grip
R = forearm("r", PALM_R, _env('DR', (0.34, -0.55, 0.76)))
box("back_r", "hand_r", (-1.5, -5.0, 1.7), (1.7, -1.9, 5.8), "glove", rot=GRIP_ROT, pivot=GRIP_PIV, px=ARM_PIX)         # back of the hand behind the grip
box("fingers_r", "hand_r", (-1.5, -4.8, 0.55), (1.7, -2.7, 1.7), "glove_f", rot=GRIP_ROT, pivot=GRIP_PIV, px=ARM_PIX)   # three fingers round the front of the grip
box("thumb_r", "hand_r", (-1.95, -2.3, 1.2), (-0.95, -1.15, 4.2), "glove_f", px=ARM_PIX)                                  # thumb along the left of the receiver
box("index_r", "hand_r", (0.72, -1.85, -0.6), (1.25, -1.3, 1.6), "glove_dark", rot=GRIP_ROT, pivot=GRIP_PIV, px=ARM_PIX)  # trigger finger along the far side

# Reload targets, measured with the rifle in its rolled reload pose (it shifts about 1.5 left and 1.3 up)
SHIFT = (-1.5, 1.3, 0)
def rel(target): return (target[0] - PALM_L[0], target[1] - PALM_L[1], target[2] - PALM_L[2])
INSERT = rel((-1.5, -6.2, -2.2))          # hand holding the bottom of the magazine, under the well
POUCH = rel((-4.5, -17.0, -5.0))          # off the bottom of the screen
BOLT = rel(_env('BT', (-3.4, -0.4, -3.4)))             # hand slapping the bolt release on the left of the receiver
# the fresh magazine travels in the left hand; at the moment it is pushed in it sits where the old one was
box("mag_new", "mag_new", (-0.75 + SHIFT[0] - INSERT[0], -7.2 + SHIFT[1] - INSERT[1], -3.4 - INSERT[2]),
    (0.75 + SHIFT[0] - INSERT[0], -2.2 + SHIFT[1] - INSERT[1], -1.1 - INSERT[2]), "mag")

BONES = {   # name: (parent, pivot, static rotation in camera space)
    "root": (None, (0, 0, 0), None),
    "gun": ("root", (0, -2.6, 2.7), None),
    "bolt": ("gun", (0, 0, 0), None),
    "mag": ("gun", (0, -2.2, -2.2), (8, 0, 0)),
        "flash": ("gun", (0, 0.2, -22.2), None),
    "hand_r": ("gun", (0, -3.0, 3.0), None),
    "arm_r": ("hand_r", PALM_R, (R[0], R[1], 0)),
    "hand_l": ("root", PALM_L, None),
    "arm_l": ("hand_l", WRIST_L, (L[0], L[1], 0)),
    "mag_new": ("hand_l", PALM_L, None),
    "lens": ("gun", (0, SIGHT_Y, -1.97), None),
    "glint": ("gun", (0, SIGHT_Y, -1.93), None),
}

# ------------------------------------------------------------------ texture packing (per-face UV)
def size(p): return [p["hi"][i] - p["lo"][i] for i in range(3)]
def texdims(p):
    sx, sy, sz = size(p); u = p.get("px") or 1.0 / S
    return max(1, round(sx / u)), max(1, round(sy / u)), max(1, round(sz / u))
x = y = rowh = 0
for p in sorted(P, key=lambda p: -(texdims(p)[1] + texdims(p)[2])):
    w, h, d = texdims(p); W, H = 2 * (w + d), d + h
    if x + W > TW: x, y, rowh = 0, y + rowh, 0
    p["uv"] = (x, y); x += W; rowh = max(rowh, H)
assert y + rowh <= TH, f"texture too small: {y + rowh}"
def faces(p):
    w, h, d = texdims(p); u0, v0 = p["uv"]
    # Bedrock face names after the x mirror: "east" is the camera-left side, "west" the camera-right side
    return {"up": (u0 + d, v0, w, d), "down": (u0 + d + w, v0, w, d), "east": (u0, v0 + d, d, h),
            "north": (u0 + d, v0 + d, w, h), "west": (u0 + d + w, v0 + d, d, h), "south": (u0 + d + w + d, v0 + d, w, h)}

# ------------------------------------------------------------------ geometry file
def jrot(r): return [-r[0], -r[1], r[2]]
cubes = {}
for p in P:
    lo, hi = p["lo"], p["hi"]
    c = {"origin": [-hi[0], lo[1], lo[2]], "size": [max(0.01, v) for v in size(p)], "uv": {}}
    for k, (fx, fy, fw, fh) in faces(p).items():
        c["uv"][k] = {"uv": [fx, fy + fh if k == "down" else fy], "uv_size": [fw, -fh if k == "down" else fh]}
    if p["rot"]:
        c["pivot"] = [-p["pivot"][0], p["pivot"][1], p["pivot"][2]]; c["rotation"] = jrot(p["rot"])
    cubes.setdefault(p["bone"], []).append(c)
bones = []
for name, (parent, piv, rot) in BONES.items():
    b = {"name": name, "pivot": [-piv[0], piv[1], piv[2]]}
    if parent: b["parent"] = parent
    if rot: b["rotation"] = jrot(rot)
    if name in cubes: b["cubes"] = cubes[name]
    bones.append(b)
geo = {"format_version": "1.12.0", "minecraft:geometry": [{"description": {"identifier": "geometry.scp_viewmodel", "texture_width": TW, "texture_height": TH,
       "visible_bounds_width": 4, "visible_bounds_height": 4, "visible_bounds_offset": [0, 0, 0]}, "bones": bones}]}
json.dump(geo, open(os.path.join(RES, "geo", "item", "viewmodel.geo.json"), "w"), separators=(",", ":"))


# ---- arm texture: hand-placed pixel art at Minecraft pixel size (1 pixel = ARM_PIX units), no noise.
# Look: charcoal-green squad sleeve with a muted gold band (matches the soldiers in the world), black elastic cuff, khaki velcro strap,
# fingerless grey-olive tactical glove with a rubber knuckle guard, bare skin on the fingertips (the one warm colour against the black rifle).
# Side faces: i runs left to right as seen from outside, j runs from the shoulder end (0) to the hand end (fh - 1).
SKIN, SKIN_L, SKIN_D = (204, 152, 120), (224, 174, 140), (168, 120, 94)
GL, GL_L, GL_D, GL_PAD, GL_SEAM = (100, 96, 84), (120, 115, 99), (78, 74, 64), (44, 42, 39), (62, 58, 51)
SLV, SLV_L, SLV_D, SLV_SEAM = (60, 66, 58), (72, 79, 70), (49, 55, 49), (34, 38, 34)
GOLD, GOLD_D = (168, 132, 48), (122, 94, 33)
STRAP, STRAP_L, STRAP_D, BUCKLE = (86, 84, 73), (102, 100, 88), (66, 64, 56), (132, 130, 120)
ELASTIC, ELASTIC_L = (30, 32, 30), (43, 45, 43)
def arm_pixel(name, mat, k, i, j, fw, fh):
    side = k in ("north", "south", "east", "west")
    if mat == "sleeve":
        if k == "up": return SLV_SEAM                              # the cut end at the shoulder
        c = SLV
        if (i * 3 + j * 5) % 7 == 0: c = SLV_L                     # weave highlights
        elif (i * 5 + j * 3) % 11 == 2: c = SLV_D
        if side and j == fh - 1: c = SLV_D                         # shadow under the cuff
        if side and j == fh - 3: c = GOLD if (i + j) % 2 == 0 else GOLD_D   # the squad's gold band
        return c
    if mat == "cuff":
        return ELASTIC_L if side and i % 2 == 0 else ELASTIC
    if mat == "glove_strap":
        if not side: return STRAP_D
        if k == "north" and i in (1, 2) and fw >= 4: return BUCKLE      # buckle on the outside
        return STRAP_L if i % 2 == 0 else STRAP_D                       # velcro
    if mat == "glove_arm":
        if k in ("up", "down"): return GL_D
        c = GL
        if j == 0: return GL_D                                     # glove cuff edge
        if k in ("north", "south"):
            if j == fh - 1: return GL_PAD                          # rubber knuckle guard
            if j == fh - 2: return GL_L if i % 2 == 0 else GL      # tendons running to the knuckles
        elif j == fh - 1: return GL_D
        return c
    if mat in ("glove", "glove_dark"):
        base = GL if mat == "glove" else GL_D
        if k == "down": return GL_D
        c = base
        if side and j == 0: c = GL_L                               # catches the light
        if side and j == fh - 1: c = GL_D
        if k == "up" and fw >= 3 and fh >= 3 and i == fw // 2 and j == fh // 2: c = GL_PAD   # knuckle guard
        if k == "up" and i % 2 == 1: c = GL_L if mat == "glove" else GL
        return c
    if mat == "glove_f":
        thumb = name.startswith("thumb")
        if k == "north" and thumb: return SKIN_D if j == fh - 1 else SKIN          # thumb tip, bare skin
        if thumb and k == "up" and j == 0: return SKIN_L
        c = GL
        if side and fw >= 3 and i % 2 == 1: c = GL_SEAM          # seams between fingers
        if k == "up" and fw >= 3 and i % 2 == 1: c = GL_SEAM
        if side and j == 0: c = GL_L
        return c
    return None

# ------------------------------------------------------------------ textures: flat colours, one shade per face, hand-placed details
BASE = {"metal": (52, 54, 57), "metal_dark": (34, 35, 37), "rail": (46, 48, 51), "polymer": (40, 40, 41), "guard": (48, 50, 53),
        "mag": (58, 56, 50), "sight": (30, 31, 33), "sight_rim": (40, 41, 44), "dot": (255, 46, 40), "dot_halo": (255, 70, 60),
        "lens_top": (150, 200, 225), "lens_mid": (80, 130, 160), "lens_bot": (60, 100, 130), "glint": (235, 245, 255), "bolt": (88, 84, 74), "flash": (255, 226, 150),
        "glove": (132, 110, 80), "glove_dark": (104, 86, 62), "glove_f": (126, 104, 76), "glove_arm": (132, 110, 80), "glove_pad": (152, 130, 96), "glove_strap": (64, 62, 54), "cuff": (44, 48, 42), "sleeve": (64, 70, 60), "watch": (20, 20, 22)}
SHADE = {"up": 1.18, "north": 0.95, "south": 0.95, "east": 0.84, "west": 0.84, "down": 0.66}
EMISSIVE = {"dot", "dot_halo", "flash"}
ARM_MATS = {"glove", "glove_f", "glove_dark", "glove_arm", "glove_strap", "cuff", "sleeve"}
ALPHA = {"lens_top": 90, "lens_mid": 62, "lens_bot": 72, "glint": 110, "dot_halo": 45}
img = Image.new("RGBA", (TW, TH), (0, 0, 0, 0)); px = img.load()
glow = Image.new("RGBA", (TW, TH), (0, 0, 0, 0)); gx = glow.load()
for p in P:
    mat = p["mat"]; base = BASE[mat]
    for k, (fx, fy, fw, fh) in faces(p).items():
        for j in range(fh):
            for i in range(fw):
                c = base; s = SHADE[k]; a = 255
                side = k in ("east", "west", "north", "south")
                if side and j == 0 and mat not in EMISSIVE: s *= 1.12                        # top edge catches the light
                if side and j == fh - 1 and mat not in EMISSIVE: s *= 0.86                   # bottom edge in shadow
                if mat == "rail" and k == "up" and (j // 2) % 2 == 1: s *= 0.62               # picatinny slots
                if mat == "rail" and side and (j // 2) % 2 == 1 and k in ("east", "west"): s *= 0.75
                if mat == "guard" and k in ("east", "west") and 1 <= i % 6 <= 3 and 1 <= j <= fh - 2 and (j // 2) % 2 == 0: c = (22, 23, 25)  # vents
                if mat == "mag" and side and j % 4 == 2: s *= 0.82                           # ribs
                if mat == "polymer" and k == "north" and j % 3 == 2: s *= 0.85                 # grip grooves
                if mat == "sleeve" and k in ("east", "west", "north", "south") and i == fw // 2: s *= 0.88   # seam
                if mat == "sleeve" and side and (j + i // 2) % 9 == 0: s *= 0.82                     # creases
                if mat == "sleeve" and ((i // 2) * 3 + (j // 3) * 2) % 7 in (0, 1) and (j // 3) % 2 == 0: c = (50, 55, 46)    # dark blotches
                if mat == "sleeve" and ((i // 2) * 5 + (j // 4) * 3) % 11 == 4: c = (78, 82, 66)                          # light blotches
                if mat == "glove" and side and j >= fh - 2: s *= 0.84                            # fist end
                if mat == "glove" and k == "up" and fw >= 5 and j % 2 == 1 and i >= fw * 0.55: s *= 0.84   # tendons running to the knuckles
                if mat == "glove" and k == "up" and fw >= 5 and i >= fw - 2 and j % 2 == 0: s *= 1.14      # knuckles
                if mat == "glove_f" and side and i % 2 == 1 and fw >= 5: s *= 0.82               # seams between fingers
                if mat == "glove_f" and k in ("up", "down", "north", "south") and (i + j) % 2 == 0 and fw >= 4: s *= 0.94
                if mat == "glove_f" and side and j == 0: s *= 1.1                                 # knuckles catch the light
                if mat == "glove" and side and j >= fh * 0.5 and i % 3 == 2: s *= 0.86             # finger seams
                if mat == "glove" and side and abs(j - fh * 0.5) < 0.6: s *= 0.9                  # knuckle line
                if mat == "cuff" and side and (j == 0 or j == fh - 1): s *= 0.8                   # rolled edge
                if mat == "glove_dark" and side and j == 0: s *= 1.25                           # light catching the finger tops
                if mat == "glove_strap" and side and i % 4 == 1: s *= 0.8                       # velcro edge
                if mat == "watch" and k in ("north", "up") and 1 <= i <= fw - 2 and 1 <= j <= fh - 2: c = (96, 190, 140)
                if mat == "flash":
                    cx, cy = (i + 0.5) / fw - 0.5, (j + 0.5) / fh - 0.5; r = math.sqrt(cx * cx + cy * cy) * 2
                    star = abs(cx) < 0.08 or abs(cy) < 0.08
                    a = 255 if (r < 0.55 or (star and r < 1.0)) else 0
                    c = (255, 250, 230) if r < 0.25 else (255, 200, 110)
                    s = 1.0
                if mat in ("dot", "dot_halo", "glint") or mat.startswith("lens"): s = 1.0
                if mat in ALPHA: a = ALPHA[mat]
                if mat in ARM_MATS and not os.environ.get("DBGFACES"):
                    c = arm_pixel(p["name"], mat, k, i, j, fw, fh); s = SHADE[k]; a = 255
                if os.environ.get("DBGFACES") and mat in ARM_MATS:      # design aid: every face a different colour, corners marked
                    c = {"north": (230, 40, 40), "south": (40, 200, 60), "east": (50, 90, 240), "west": (240, 220, 40), "up": (220, 60, 220), "down": (40, 210, 220)}[k]; s = 1.0
                    if i == 0 and j == 0: c = (255, 255, 255)
                    if i == fw - 1 and j == 0: c = (0, 0, 0)
                    if j == fh - 1 and i == 0: c = (120, 120, 120)
                px[fx + i, fy + j] = tuple(clamp(c[t] * s) for t in range(3)) + (a,)
                if mat in EMISSIVE and a: gx[fx + i, fy + j] = tuple(clamp(c[t] * (0.45 if mat == "dot_halo" else 1)) for t in range(3)) + (255,)
img.save(os.path.join(RES, "textures", "item", "viewmodel.png"))
glow.save(os.path.join(RES, "textures", "item", "viewmodel_glowmask.png"))

# ------------------------------------------------------------------ animations (values in camera space, converted on write)
def kf(*pairs, kind="pos"):
    out = {}
    for t, v in pairs:
        if kind == "pos": out[str(round(t, 3))] = [-v[0], v[1], v[2]]
        elif kind == "rot": out[str(round(t, 3))] = [-v[0], -v[1], v[2]]
        else: out[str(round(t, 3))] = list(v)
    return out
HIDE, SHOW = [0, 0, 0], [1, 1, 1]
anims = {
    "animation.viewmodel.idle": {"loop": True, "animation_length": 1.0, "bones": {
        "flash": {"scale": HIDE}, "mag_new": {"scale": HIDE}}},
    "animation.viewmodel.fire": {"loop": False, "animation_length": 0.14, "bones": {
        "bolt": {"position": kf((0, [0, 0, 0]), (0.035, [0, 0, 1.4]), (0.1, [0, 0, 0]))},
        "flash": {"scale": HIDE},   # the muzzle flash is a flat sprite drawn by GunClient now, not model blocks
        
        "mag_new": {"scale": HIDE}}},
    "animation.viewmodel.reload": {"loop": False, "animation_length": 2.5, "bones": {
        # the rifle rolls to show the magazine well, bumps when the new magazine is slapped in, then rolls back
        "gun": {"rotation": kf((0, [0, 0, 0]), (0.3, [6, 8, -22]), (1.4, [6, 8, -22]), (1.5, [3, 8, -17]), (1.6, [7, 8, -23]),
                               (2.0, [6, 8, -20]), (2.4, [0, 0, 0]), (2.5, [0, 0, 0]), kind="rot"),
                "position": kf((0, [0, 0, 0]), (0.3, [-0.8, 0.8, 0]), (2.0, [-0.8, 0.8, 0]), (2.4, [0, 0, 0]), (2.5, [0, 0, 0]))},
        # old magazine drops out and falls away
        "mag": {"position": kf((0, [0, 0, 0]), (0.55, [0, 0, 0]), (0.62, [0, -2.5, 0.3]), (0.85, [0, -18, 2]), (0.86, [0, 0, 0]), (2.5, [0, 0, 0])),
                "rotation": kf((0, [0, 0, 0]), (0.62, [0, 0, 0]), (0.85, [24, 0, 12]), (0.86, [0, 0, 0]), (2.5, [0, 0, 0]), kind="rot"),
                "scale": kf((0, SHOW), (0.85, SHOW), (0.86, HIDE), (1.49, HIDE), (1.5, SHOW), (2.5, SHOW), kind="scale")},
        # left hand: to the magazine, down to the pouch, back with a fresh one, push, slap, hit the bolt release, back to the handguard
        "hand_l": {"position": kf((0, [0, 0, 0]), (0.25, [0, 0, 0]), (0.5, list(INSERT)), (0.58, list(INSERT)), (0.86, list(POUCH)),
                                  (1.08, list(POUCH)), (1.3, [INSERT[0], INSERT[1] - 3.4, INSERT[2]]), (1.44, list(INSERT)),
                                  (1.5, [INSERT[0], INSERT[1] + 0.5, INSERT[2]]), (1.72, list(BOLT)), (1.82, [BOLT[0] + 0.2, BOLT[1] - 0.2, BOLT[2]]),
                                  (1.9, list(BOLT)), (2.3, [0, 0, 0]), (2.5, [0, 0, 0])),
                   "rotation": kf((0, [0, 0, 0]), (0.5, [0, 0, -10]), (0.86, [25, 0, -10]), (1.08, [25, 0, -10]), (1.44, [0, 0, -10]),
                                  (1.72, [38, 14, 0]), (2.3, [0, 0, 0]), (2.5, [0, 0, 0]), kind="rot")},
        "mag_new": {"scale": kf((0, HIDE), (0.9, HIDE), (0.91, SHOW), (1.49, SHOW), (1.5, HIDE), (2.5, HIDE), kind="scale")},
        "bolt": {"position": kf((0, [0, 0, 1.2]), (1.82, [0, 0, 1.2]), (1.86, [0, 0, 0]), (2.5, [0, 0, 0]))},
        "flash": {"scale": HIDE}}},
}
json.dump({"format_version": "1.8.0", "animations": anims}, open(os.path.join(RES, "animations", "item", "viewmodel.animation.json"), "w"), separators=(",", ":"))
def smooth_disc(size, core, glow, path, core_col, glow_col):
    big = 8; N = size * big; im = Image.new("RGBA", (N, N), (0, 0, 0, 0)); q = im.load()
    for yy in range(N):
        for xx in range(N):
            r = math.hypot(xx + 0.5 - N / 2, yy + 0.5 - N / 2) / (N / 2)
            if r <= core: q[xx, yy] = core_col + (255,)
            elif r <= 1.0:
                a = (1 - (r - core) / (1 - core)) ** 2 * glow
                q[xx, yy] = glow_col + (clamp(255 * a),)
    im.resize((size, size), Image.LANCZOS).save(path)
os.makedirs(os.path.join(RES, "textures", "gui"), exist_ok=True)
def holo_reticle(size, path):
    # a holographic sight picture: a thin ring with a small dot at its centre, soft glow, nothing filled in
    big = 8; N = size * big; im = Image.new("RGBA", (N, N), (0, 0, 0, 0)); q = im.load()
    for yy in range(N):
        for xx in range(N):
            r = math.hypot(xx + 0.5 - N / 2, yy + 0.5 - N / 2) / (N / 2)
            a = 0.0
            if 0.80 <= r <= 0.90: a = 1.0                                     # the ring
            elif 0.72 < r < 0.80 or 0.90 < r < 0.98: a = 0.28                 # its soft edge
            if r <= 0.075: a = 1.0                                            # the dot
            elif r <= 0.15: a = max(a, 0.3 * (1 - (r - 0.075) / 0.075))
            if a > 0: q[xx, yy] = (255, 70, 58, clamp(255 * a))
    im.resize((size, size), Image.LANCZOS).save(path)
def muzzle_star(size, path):
    big = 4; N = size * big; im = Image.new("RGBA", (N, N), (0, 0, 0, 0)); q = im.load()
    for yy in range(N):
        for xx in range(N):
            dx = (xx + 0.5 - N / 2) / (N / 2); dy = (yy + 0.5 - N / 2) / (N / 2); r = math.hypot(dx, dy)
            ang = math.atan2(dy, dx)
            spikes = max(0.0, 1 - min(abs(dx), abs(dy)) / 0.07) * max(0.0, 1 - r) ** 0.8 if min(abs(dx), abs(dy)) < 0.07 else 0.0   # 4 long spikes
            diag = max(0.0, 1 - abs(abs(dx) - abs(dy)) / 0.10) * max(0.0, 1 - r) ** 1.4 * 0.6                                           # 4 short diagonals
            glow = max(0.0, 1 - r / 0.55) ** 2
            a = min(1.0, max(spikes, diag, glow))
            if a <= 0: continue
            core = r < 0.18
            q[xx, yy] = ((255, 252, 235) if core else (255, 205, 110)) + (clamp(255 * a),)
    im.resize((size, size), Image.LANCZOS).save(path)
holo_reticle(64, os.path.join(RES, "textures", "item", "reddot.png"))
muzzle_star(64, os.path.join(RES, "textures", "item", "muzzle_flash.png"))
smooth_disc(7, 0.42, 1.0, os.path.join(RES, "textures", "gui", "crosshair_dot.png"), (255, 255, 255), (255, 255, 255))
print("viewmodel ok:", len(P), "parts; sight line", SIGHT_Y, "units above the bore")

# ------------------------------------------------------------------ offline first-person preview (python make_viewmodel.py --preview)
# Draws what the player sees, using the same poses as client/gun/GunClient.java, so placement can be judged without the game.
import sys
def _rot(v, r, piv):
    rx, ry, rz = (math.radians(a) for a in r)
    x, y, z = v[0] - piv[0], v[1] - piv[1], v[2] - piv[2]
    y, z = y * math.cos(rx) - z * math.sin(rx), y * math.sin(rx) + z * math.cos(rx)
    x, z = x * math.cos(ry) + z * math.sin(ry), -x * math.sin(ry) + z * math.cos(ry)
    x, y = x * math.cos(rz) - y * math.sin(rz), x * math.sin(rz) + y * math.cos(rz)
    return (x + piv[0], y + piv[1], z + piv[2])
ANIM = {}   # bone -> (position, rotation, scale) in camera space, filled by sample() for the animated preview
def _chain(bone):
    out = []
    while bone:
        parent, piv, rot = BONES[bone]
        a = ANIM.get(bone)
        r = tuple((rot[i] if rot else 0) + (a[1][i] if a else 0) for i in range(3))
        pos = a[0] if a else (0, 0, 0)
        if any(r) or any(pos): out.append((r, piv, pos))
        bone = parent
    return out   # innermost first
def _sample_track(track, t):
    if isinstance(track, list): return list(track)      # constant value
    ks = sorted((float(k), v) for k, v in track.items())
    if t <= ks[0][0]: return list(ks[0][1])
    for (t0, v0), (t1, v1) in zip(ks, ks[1:]):
        if t <= t1:
            f = (t - t0) / (t1 - t0) if t1 > t0 else 1
            return [a + (b - a) * f for a, b in zip(v0, v1)]
    return list(ks[-1][1])
def sample(anim, t):
    """Pose of every animated bone at time t, converted back from file space to camera space (x and rotations are mirrored on write)."""
    ANIM.clear()
    for bone, tr in anims[anim]["bones"].items():
        pos = _sample_track(tr["position"], t) if "position" in tr else [0, 0, 0]
        rot = _sample_track(tr["rotation"], t) if "rotation" in tr else [0, 0, 0]
        scl = _sample_track(tr["scale"], t) if "scale" in tr else [1, 1, 1]
        ANIM[bone] = ((-pos[0], pos[1], pos[2]), (-rot[0], -rot[1], rot[2]), tuple(scl))
def _hidden_bone(bone):
    while bone:
        a = ANIM.get(bone)
        if a and max(abs(c) for c in a[2]) < 0.05: return True
        bone = BONES[bone][0]
    return False
def preview(pose, out, W=960, H=504, fov=70.0, hidden=("flash", "mag_new"), bg=None):
    # Per-pixel depth test (like the game's depth buffer), so overlapping parts meet in clean lines instead of zigzags.
    import numpy as np
    tex = np.asarray(img).astype(np.float32)
    if bg: canvas = np.asarray(Image.open(bg).convert("RGB").resize((W, H), Image.LANCZOS)).astype(np.float32)
    else:
        canvas = np.empty((H, W, 3), np.float32); canvas[: H // 2] = (150, 158, 168); canvas[H // 2:] = (196, 198, 200)
    zbuf = np.full((H, W), np.inf, np.float32)
    T, (prx, pry, prz) = pose[:3], pose[3:]
    f = 1 / math.tan(math.radians(fov) / 2); asp = W / H
    def to_cam(v, p):
        if p["rot"]: v = _rot(v, p["rot"], p["pivot"])
        for rot, piv, pos in _chain(p["bone"]):
            v = _rot(v, rot, piv); v = (v[0] + pos[0], v[1] + pos[1], v[2] + pos[2])
        v = _rot(v, (prx, pry, prz), (0, 0, 0))
        return np.array((v[0] + T[0], v[1] + T[1], v[2] + T[2]))
    # every pixel's view ray (camera looks down -z)
    xs = (np.arange(W) + 0.5 - W / 2) / (f / asp * W / 2); ys = -(np.arange(H) + 0.5 - H / 2) / (f * H / 2)
    DX, DY = np.meshgrid(xs, ys); D = np.stack([DX, DY, -np.ones_like(DX)], -1)
    def project(q): return (q[0] / -q[2] * f / asp * W / 2 + W / 2, -(q[1] / -q[2]) * f * H / 2 + H / 2)
    faces_list = []
    for p in P:
        if p["bone"] in hidden or _hidden_bone(p["bone"]): continue
        lo, hi = p["lo"], p["hi"]
        for k, (fx, fy, fw, fh) in faces(p).items():
            L = lambda a_, b_, t: a_ + (b_ - a_) * t
            if k in ("up", "down"):
                yv = hi[1] if k == "up" else lo[1]; pt = lambda uu, vv: (L(lo[0], hi[0], uu), yv, L(lo[2], hi[2], vv))
            elif k in ("north", "south"):
                zv = lo[2] if k == "north" else hi[2]; pt = lambda uu, vv: (L(lo[0], hi[0], uu), L(hi[1], lo[1], vv), zv)
            else:
                xv = lo[0] if k == "east" else hi[0]; pt = lambda uu, vv: (xv, L(hi[1], lo[1], vv), L(lo[2], hi[2], uu))
            O, A, B, C = (to_cam(pt(*uv), p) for uv in ((0, 0), (1, 0), (0, 1), (1, 1)))
            faces_list.append((O, A - O, B - O, (fx, fy, fw, fh), [O, A, B, C]))
    trans = []
    for O, U, V, (fx, fy, fw, fh), corners in faces_list:
        if any(c[2] > -0.8 for c in corners):   # crosses the near plane: clip by skipping pixels behind it below
            pass
        pts = [project(c) for c in corners if c[2] < -0.05]
        if not pts: continue
        x0 = max(0, int(min(q[0] for q in pts)) - 1); x1 = min(W, int(max(q[0] for q in pts)) + 2)
        y0 = max(0, int(min(q[1] for q in pts)) - 1); y1 = min(H, int(max(q[1] for q in pts)) + 2)
        if any(c[2] >= -0.05 for c in corners): x0, x1, y0, y1 = 0, W, 0, H
        if x1 <= x0 or y1 <= y0: continue
        n = np.cross(U, V); nn = np.dot(n, n)
        if nn < 1e-12: continue
        d = D[y0:y1, x0:x1]
        den = d @ n
        with np.errstate(divide="ignore", invalid="ignore"):
            t = np.dot(O, n) / den
        P3 = d * t[..., None]
        rel = P3 - O
        a_ = (np.cross(rel, V) @ n) / nn; b_ = (np.cross(U, rel) @ n) / nn
        depth = -P3[..., 2]
        ok = (t > 0) & (a_ >= 0) & (a_ < 1) & (b_ >= 0) & (b_ < 1) & (depth > 0.8) & np.isfinite(t)
        if not ok.any(): continue
        tu = np.clip((a_ * fw).astype(int), 0, fw - 1) + fx; tv = np.clip((b_ * fh).astype(int), 0, fh - 1) + fy
        col = tex[tv, tu]
        alpha = col[..., 3]
        zsub = zbuf[y0:y1, x0:x1]; csub = canvas[y0:y1, x0:x1]
        opaque = ok & (alpha >= 254) & (depth < zsub)
        csub[opaque] = col[..., :3][opaque]; zsub[opaque] = depth[opaque]
        tr = ok & (alpha > 0) & (alpha < 254)
        if tr.any(): trans.append((y0, y1, x0, x1, tr, depth, col))
    for y0, y1, x0, x1, tr, depth, col in sorted(trans, key=lambda q: -float(np.nanmean(np.where(q[4], q[5], np.nan)))):
        zsub = zbuf[y0:y1, x0:x1]; csub = canvas[y0:y1, x0:x1]
        m = tr & (depth < zsub); al = (col[..., 3] / 255.0)[..., None]
        csub[m] = (csub * (1 - al) + col[..., :3] * al)[m]
    cx, cy = W // 2, H // 2
    canvas[cy, cx - 6:cx + 7] = (255, 255, 0); canvas[cy - 6:cy + 7, cx] = (255, 255, 0)
    Image.fromarray(np.clip(canvas, 0, 255).astype(np.uint8)).save(out)
if "--preview" in sys.argv:
    o = sys.argv[sys.argv.index("--preview") + 1]
    HIP_POSE = (4.3, -3.1, -13.0, 0.8, 2.6, 0); ADS_POSE = (0, -SIGHT_Y, -5.2, 0, 0, 0)
    bg = sys.argv[sys.argv.index("--bg") + 1] if "--bg" in sys.argv else None
    W, H = (1920, 1009) if bg else (960, 504)
    preview(HIP_POSE, o + "_hip.png", W, H, bg=bg); preview(ADS_POSE, o + "_ads.png", W, H, bg=bg)
    SPRINT_POSE = (3.9 - 1.2, -3.7 - 1.6, -11.5 + 1.2, 0.8 - 18, 2.6 + 34, 12)
    preview(SPRINT_POSE, o + "_sprint.png", W, H, bg=bg)
    if "--reload" in sys.argv:
        hide = tuple(os.environ.get("HIDE", "").split(",")) + ("flash",)
        for i, t in enumerate((0.3, 0.55, 0.7, 0.86, 1.15, 1.3, 1.45, 1.6, 1.8, 2.0, 2.3)):
            sample("animation.viewmodel.reload", t)
            preview(HIP_POSE, f"{o}_reload{i:02d}.png", W, H, hidden=hide, bg=bg)
        ANIM.clear()
    print("preview written")
