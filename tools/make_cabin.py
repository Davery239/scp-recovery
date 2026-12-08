# Generates the helicopter cabin interior as a real model (GeckoLib / Bedrock geo): frame ribs, quilted wall panels, open windows,
# troop benches with sling backs and harnesses, cargo, lamps, a cockpit and a rear ramp door. Diagonals use rotated cubes.
# Units: 1/16 block. Entity origin = floor centre of the cabin; x east, y up, z south (entity is spawned with yaw 180 so model axes = world axes).
# Floor surface is at y=16 (the entity stands on a floor of barrier blocks one block below the cabin's standing height).
# Run: python make_cabin.py   (writes geo, textures, glow mask and animations)
import json, math, os, random, sys
import numpy as np
from PIL import Image, ImageDraw

HERE = os.path.dirname(os.path.abspath(__file__))
RES = os.path.join(HERE, "..", "src", "main", "resources", "assets", "scp_recovery")
TW = TH = 2048
rnd = random.Random(1160)
nr = np.random.default_rng(1160)

P = {}           # name -> part
ORDER = []
def B(name, bone, lo, hi, mat, ax=0.0, rz=0.0, pivot=None, face=None):
    """Box from lo to hi (x,y,z). ax/rz = rotation in degrees about x / z (math convention, standard right-handed) about pivot (default: box centre)."""
    P[name] = dict(bone=bone, o=tuple(lo), s=tuple(hi[i] - lo[i] for i in range(3)), mat=mat, ax=ax, rz=rz,
                   pivot=tuple(pivot) if pivot else tuple((lo[i] + hi[i]) / 2 for i in range(3)), face=face)
    ORDER.append(name)

X0, X1 = -72, 72          # inner length
ZW = 40                   # inner half width
FL = 16                   # floor surface
CE = 76                   # flat ceiling underside

# ------------------------------------------------------------ floor
B("floor", "body", (-80, 12, -46), (80, FL, 46), "floor")
for i, x in enumerate(range(-72, 73, 12)):
    B(f"frib{i}", "body", (x - 1, FL, -ZW), (x + 1, FL + 0.8, ZW), "dark")
for sgn, n in ((-1, "n"), (1, "s")):
    B(f"stripe_{n}", "body", (-70, FL, sgn * 19), (70, FL + 0.15, sgn * 21), "yellow")
for i, (x, z) in enumerate(((-64, -30), (-64, 30), (64, -30), (64, 30), (0, -30), (0, 30))):
    B(f"ring{i}", "body", (x - 2.5, FL, z - 2.5), (x + 2.5, FL + 1.2, z + 2.5), "steel")
    B(f"ringh{i}", "body", (x - 1.2, FL + 1.2, z - 1.2), (x + 1.2, FL + 2.4, z + 1.2), "dark")

# ------------------------------------------------------------ walls, ribs, windows, ceiling
for sgn, n in ((-1, "n"), (1, "s")):
    lo, hi = sorted((sgn * 40, sgn * 46))
    B(f"wall_low_{n}", "body", (X0, FL, lo), (X1, 40, hi), "quilt")
    lo2, hi2 = sorted((sgn * 37, sgn * 44))
    B(f"sill_{n}", "body", (X0, 38, lo2), (X1, 42, hi2), "dark")
    B(f"wall_hdr_{n}", "body", (X0, 58, lo), (X1, 66, hi), "hull")
    B(f"wall_hdr_in_{n}", "body", (X0, 58, sgn * 38 if sgn > 0 else -40), (X1, 61, sgn * 40 if sgn > 0 else -38), "steel")
    # sloping ceiling panel: from the wall top (z=40,y=66) up to the flat ceiling (z=20,y=76)
    L = math.hypot(20, 10); a = math.degrees(math.atan2(10, 20))
    cz, cy = sgn * 30, 71
    B(f"chamfer_{n}", "body", (X0, cy - 1.2, cz - L / 2), (X1, cy + 1.2, cz + L / 2), "quilt", ax=(a if sgn > 0 else -a))
    # window frames between the ribs
    for wi, wx in enumerate((-60, -36, -12, 12, 36, 60)):
        B(f"wfs_{n}{wi}", "body", (wx - 10, 42, lo2[0] if False else sorted((sgn * 38, sgn * 44))[0]), (wx + 10, 43.5, sorted((sgn * 38, sgn * 44))[1]), "steel")
        B(f"wfh_{n}{wi}", "body", (wx - 10, 56.5, sorted((sgn * 38, sgn * 44))[0]), (wx + 10, 58, sorted((sgn * 38, sgn * 44))[1]), "steel")

for i, x in enumerate(range(-72, 73, 24)):
    for sgn, n in ((-1, "n"), (1, "s")):
        lo, hi = sorted((sgn * 38, sgn * 44))
        B(f"post_{n}{i}", "body", (x - 2, FL, lo), (x + 2, 66, hi), "steel")
        # diagonal gusset where the post meets the chamfer
        L = math.hypot(20, 10); a = math.degrees(math.atan2(10, 20))
        B(f"rib_ch_{n}{i}", "body", (x - 2, 71 - 1.6, sgn * 30 - L / 2), (x + 2, 71 + 1.6, sgn * 30 + L / 2), "steel", ax=(a if sgn > 0 else -a))
    B(f"beam{i}", "body", (x - 2, 72.5, -21), (x + 2, CE, 21), "steel")
    B(f"beam_w{i}", "body", (x - 2.5, 73.5, -22), (x + 2.5, CE + 0.5, 22), "dark")
B("ceiling", "body", (X0, CE, -22), (X1, CE + 3, 22), "hull")
B("ceil_quilt", "body", (X0, CE - 0.8, -18), (X1, CE, 18), "quilt")

# overhead conduits (octagon = box + a second box turned 45 degrees), cable ties, lamps, red strip
for sgn, n in ((-1, "a"), (1, "b")):
    z = sgn * 12
    B(f"cond_{n}1", "body", (X0, 70.5, z - 1.8), (X1, 74.1, z + 1.8), "dark")
    B(f"cond_{n}2", "body", (X0, 70.5, z - 1.8), (X1, 74.1, z + 1.8), "dark", ax=45)
    for i, x in enumerate(range(-66, 67, 24)):
        B(f"clamp_{n}{i}", "body", (x - 1, 69, z - 2.6), (x + 1, 75.6, z + 2.6), "steel")
B("cable", "body", (X0, 68.5, -3), (X1, 70.2, -1), "strap")
B("cable2", "body", (X0, 68.5, 1), (X1, 70.2, 3), "dark")
B("redstrip", "body", (-66, CE - 0.9, -1.2), (66, CE - 0.2, 1.2), "red")
for i, x in enumerate((-48, -16, 16, 48)):
    B(f"lamp_cage{i}", "body", (x - 5, 71, -6), (x + 5, CE, 6), "dark")
    B(f"lamp_glow{i}", "body", (x - 3.6, 71.2, -4.4), (x + 3.6, 72.4, 4.4), "amber")
    for k in (-1, 1):
        B(f"lamp_bar{i}{k}", "body", (x - 5.4, 71, k * 4.6 - 0.5), (x + 5.4, CE - 1, k * 4.6 + 0.5), "steel")
B("static_line", "body", (X0, 62, -0.5), (X1, 63, 0.5), "steel")
for i, x in enumerate((-66, -22, 22, 66)):
    B(f"sl_hook{i}", "body", (x - 1, 62.2, -2), (x + 1, 64.5, 2), "steel")
# air vents / grills on the chamfers
for sgn, n in ((-1, "n"), (1, "s")):
    for i, x in enumerate((-30, 30)):
        B(f"vent_{n}{i}", "body", (x - 7, 68.6, sgn * 33 - 4), (x + 7, 70, sgn * 33 + 4), "dark", ax=(26.6 if sgn > 0 else -26.6))

# ------------------------------------------------------------ troop benches along both walls
for sgn, n in ((-1, "n"), (1, "s")):
    zs = lambda a, b: tuple(sorted((sgn * a, sgn * b)))
    zlo, zhi = zs(23, 38)
    B(f"seat_{n}", "body", (-63, 22, zlo), (63, 24.6, zhi), "seat")
    B(f"seat_under_{n}", "body", (-62, 17, zs(27, 38)[0]), (62, 21.6, zs(27, 38)[1]), "dark")
    for k, x in enumerate((-60, -30, 0, 30, 60)):
        B(f"bleg_{n}{k}", "body", (x - 1.5, FL, zs(24, 27)[0]), (x + 1.5, 22, zs(24, 27)[1]), "steel")
        B(f"bleg_b{n}{k}", "body", (x - 1.5, FL, zs(36, 38)[0]), (x + 1.5, 22, zs(36, 38)[1]), "steel")
    B(f"brail_{n}", "body", (-63, 20, zs(23, 25)[0]), (63, 22, zs(23, 25)[1]), "steel")
    for k, x in enumerate(range(-56, 57, 16)):
        B(f"stitch_{n}{k}", "body", (x - 0.4, 24.6, zlo), (x + 0.4, 24.9, zhi), "dark")
    # sling back: a net on a slightly leaning frame
    t = 4.2 / 34
    a = math.degrees(math.atan(t))
    zc = sgn * 36.8
    B(f"net_{n}", "body", (-62, 24, zc - 0.7), (62, 58, zc + 0.7), "net", ax=(a if sgn > 0 else -a))
    for k, x in enumerate((-62, -31, 0, 31, 62)):
        B(f"npost_{n}{k}", "body", (x - 1.2, 24, zc - 1.2), (x + 1.2, 59, zc + 1.2), "steel", ax=(a if sgn > 0 else -a))
    B(f"nrail_{n}", "body", (-63, 56.5, zc - 1.6), (63, 59, zc + 1.6), "steel", ax=(a if sgn > 0 else -a))
    # harnesses: two shoulder straps, a buckle and a lap strap hanging from the seat
    for k, x in enumerate(range(-48, 49, 16)):
        for j, dx in enumerate((-3.6, 3.6)):
            B(f"strap_{n}{k}{j}", "body", (x + dx - 1.1, 31, zc - 0.5 - (0 if sgn < 0 else 0) ), (x + dx + 1.1, 58, zc + 0.5 + 0), "strap", ax=(-5 if sgn > 0 else 5))
        B(f"buckle_{n}{k}", "body", (x - 1.8, 28.5, sgn * 32 - 1.2 if sgn > 0 else sgn * 32 - 1.2), (x + 1.8, 31.5, sgn * 32 + 1.2), "steel")
        B(f"lap_{n}{k}", "body", (x - 7, 24.6, zs(26, 28)[0]), (x - 1.8, 25.6, zs(26, 28)[1]), "strap")
        B(f"lap2_{n}{k}", "body", (x + 1.8, 24.6, zs(26, 28)[0]), (x + 7, 25.6, zs(26, 28)[1]), "strap")

# ------------------------------------------------------------ cockpit bulkhead and cockpit
for sgn, n in ((-1, "n"), (1, "s")):
    lo, hi = sorted((sgn * 14, sgn * 46))
    B(f"bulk_{n}", "body", (-82, FL, lo), (-72, CE, hi), "quilt", face="stencil" if sgn < 0 else None)
B("bulk_top", "body", (-82, 62, -14), (-72, CE, 14), "quilt")
B("door_frame_l", "body", (-83, FL, -15.5), (-71, 62, -13), "steel")
B("door_frame_r", "body", (-83, FL, 13), (-71, 62, 15.5), "steel")
B("door_frame_t", "body", (-83, 60.5, -15.5), (-71, 63, 15.5), "steel")
B("cp_floor", "body", (-122, 12, -46), (-80, FL, 46), "floor")
for sgn, n in ((-1, "n"), (1, "s")):
    lo, hi = sorted((sgn * 40, sgn * 46))
    B(f"cp_wall_{n}", "body", (-122, FL, lo), (-80, 38, hi), "hull")
    B(f"cp_hdr_{n}", "body", (-122, 62, lo), (-80, 70, hi), "hull")
    B(f"cp_post_{n}", "body", (-102, 38, sorted((sgn * 38, sgn * 44))[0]), (-98, 62, sorted((sgn * 38, sgn * 44))[1]), "steel")
B("cp_roof", "body", (-122, 70, -46), (-80, 74, 46), "hull")
B("cp_roof_in", "body", (-122, 68.8, -40), (-80, 70, 40), "quilt")
# slanted windscreen frame: two uprights and a cross rail leaning back
for z, nm in ((-36, "a"), (-12, "b"), (12, "c"), (36, "d")):
    B(f"ws_post_{nm}", "body", (-122, 30, z - 2), (-118, 70, z + 2), "steel", rz=0)
B("ws_sill", "body", (-124, 28, -42), (-114, 34, 42), "dark")
B("ws_head", "body", (-122, 66, -44), (-112, 72, 44), "hull")
# instrument panel with glowing screens
B("dash", "body", (-114, 34, -40), (-104, 50, 40), "dark")
B("dash_top", "body", (-116, 50, -40), (-104, 54, 40), "dark", rz=0)
for i, (z, mat) in enumerate(((-30, "scr_g"), (-18, "scr_a"), (-6, "scr_c"), (6, "scr_g"), (18, "scr_a"), (30, "scr_c"))):
    B(f"scr{i}", "body", (-104.6, 38, z - 4.5), (-104, 47, z + 4.5), mat)
    B(f"scr_fr{i}", "body", (-105.2, 37, z - 5.5), (-104.6, 48, z + 5.5), "steel")
for i, z in enumerate((-34, -26, -10, -2, 2, 10, 26, 34)):
    B(f"knob{i}", "body", (-104.8, 49, z - 1), (-103, 52, z + 1), "steel")
# centre pedestal with levers, pilot and co-pilot seats
B("pedestal", "body", (-100, FL, -5), (-88, 42, 5), "dark")
B("pedestal_top", "body", (-100, 42, -6), (-86, 45, 6), "steel")
B("lever1", "body", (-96, 45, -2), (-94.5, 54, -0.5), "steel", rz=-25)
B("lever2", "body", (-92, 45, 0.5), (-90.5, 52, 2), "steel", rz=-25)
for z, nm in ((-18, "p"), (18, "c")):
    B(f"pseat_{nm}", "body", (-98, 22, z - 7), (-84, 25, z + 7), "seat")
    B(f"pseat_base_{nm}", "body", (-95, FL, z - 5), (-87, 22, z + 5), "steel")
    B(f"pseat_back_{nm}", "body", (-87, 25, z - 7), (-83, 55, z + 7), "seat", rz=-8, pivot=(-85, 25, z))
    B(f"pseat_head_{nm}", "body", (-87, 55, z - 4), (-83.5, 63, z + 4), "seat", rz=-8, pivot=(-85, 25, z))
    B(f"pseat_arm_{nm}", "body", (-96, 25, z + (6 if z > 0 else -8.5)), (-86, 29, z + (8.5 if z > 0 else -6)), "dark")
    B(f"yoke_{nm}", "body", (-104, 40, z - 1), (-100, 42, z + 1), "dark")
    B(f"yoke_w_{nm}", "body", (-104.6, 40.4, z - 5), (-103.4, 41.6, z + 5), "dark")
    B(f"yoke_s_{nm}", "body", (-104, 28, z - 0.8), (-101.8, 41, z + 0.8), "steel", rz=-50, pivot=(-102, 40, z))

# ------------------------------------------------------------ rear frame, cargo, fittings
for sgn, n in ((-1, "n"), (1, "s")):
    lo, hi = sorted((sgn * 38, sgn * 46))
    B(f"rear_post_{n}", "body", (70, FL, lo), (82, CE, hi), "hull")
B("rear_hdr", "body", (70, 64, -40), (82, CE, 40), "hull")
B("rear_hdr_in", "body", (68, 61, -40), (72, 65, 40), "steel")
B("rear_sill", "body", (70, FL, -40), (82, 19, 40), "steel")
# cargo behind the benches near the ramp, strapped down
B("crate1", "body", (50, FL, -38), (66, 33, -22), "crate")
B("crate2", "body", (50, 33, -38), (62, 47, -26), "crate")
B("crate3", "body", (52, FL, 22), (68, 28, 36), "crate")
for i, (x, z, h) in enumerate(((58, -30, 33), (58, 30, 28))):
    B(f"cstrap{i}", "body", (x - 0.8, FL, z - 9), (x + 0.8, h + 0.4, z + 9), "strap")
B("cstrap_h", "body", (50, 31.5, -38.4), (66, 33.4, -21.6), "strap")
B("ext_body", "body", (-68, 24, -39), (-64, 40, -35), "red")
B("ext_neck", "body", (-67, 40, -38), (-65, 43, -36), "steel")
B("ext_hose", "body", (-66, 32, -35), (-65, 40, -34), "dark", ax=18)
B("aid_box", "body", (60, 36, 38), (70, 46, 40), "white")
B("aid_cross_v", "body", (64, 38, 37.4), (66, 44, 38), "redg")
B("aid_cross_h", "body", (62, 40, 37.4), (68, 42, 38), "redg")
B("intercom", "body", (-70, 48, 39), (-62, 54, 40), "dark")
B("intercom_l", "body", (-68, 52, 38.6), (-66, 53, 39), "scr_g")

# ------------------------------------------------------------ rear ramp: four poses, shown one at a time (sign-proof and easy to animate)
HINGE = (76, FL, 0)
for pose, ang in enumerate((0, 22, 50, 78)):
    bone = f"ramp_{pose}"
    z_ap = -ang      # applied rotation about z: negative = the top swings out towards +x
    B(f"ramp{pose}_panel", bone, (72, FL, -40), (76, 70, 40), "hull", rz=z_ap, pivot=HINGE)
    B(f"ramp{pose}_quilt", bone, (70.6, 20, -36), (72, 66, 36), "quilt", rz=z_ap, pivot=HINGE)
    for k, y in enumerate((26, 44, 60)):
        B(f"ramp{pose}_rib{k}", bone, (68.6, y, -38), (70.6, y + 2, 38), "steel", rz=z_ap, pivot=HINGE)
    for k, z in enumerate((-30, 0, 30)):
        B(f"ramp{pose}_vrib{k}", bone, (68.6, 20, z - 1), (70.6, 66, z + 1), "steel", rz=z_ap, pivot=HINGE)
    B(f"ramp{pose}_lock", bone, (68, 40, -3), (71, 46, 3), "dark", rz=z_ap, pivot=HINGE)
    B(f"ramp{pose}_chev", bone, (76, 20, -36), (77, 24, 36), "yellow", rz=z_ap, pivot=HINGE)

# ============================================================ UV packing
def box_wh(p): sx, sy, sz = p["s"]; return int(2 * (sz + sx)) + 2, int(sz + sy) + 2
x = y = rowh = 0
for n in sorted(P, key=lambda k: -box_wh(P[k])[1]):
    w, h = box_wh(P[n])
    if x + w > TW: x, y, rowh = 0, y + rowh, 0
    P[n]["uv"] = (x, y); x += w; rowh = max(rowh, h)
assert y + rowh <= TH, f"texture too small {y + rowh}"

def faces(n):
    sx, sy, sz = P[n]["s"]; u0, v0 = P[n]["uv"]
    w, h, d = int(sx), int(sy), int(sz)
    w, h, d = max(1, w), max(1, h), max(1, d)
    return {"up": (u0 + d, v0, w, d), "down": (u0 + d + w, v0, w, d), "east": (u0, v0 + d, d, h),
            "north": (u0 + d, v0 + d, w, h), "west": (u0 + d + w, v0 + d, d, h), "south": (u0 + d + w + d, v0 + d, w, h)}

bones = {}
for n in ORDER:
    p = P[n]; b = p["bone"]
    bones.setdefault(b, [])
    uvd = {}
    for k, (fx, fy, fw, fh) in faces(n).items():
        uvd[k] = {"uv": [fx, fy + fh if k == "down" else fy], "uv_size": [fw, -fh if k == "down" else fh]}
    cube = {"origin": list(p["o"]), "size": [max(0.01, v) for v in p["s"]], "uv": uvd}
    if p["ax"] or p["rz"]:
        cube["pivot"] = list(p["pivot"])
        cube["rotation"] = [-p["ax"], 0, p["rz"]]     # json x is negated by the loader; z is used as is
    bones[b].append(cube)
bone_list = [{"name": "body", "pivot": [0, 0, 0], "cubes": bones["body"]}]
for pose in range(4): bone_list.append({"name": f"ramp_{pose}", "pivot": [0, 0, 0], "cubes": bones[f"ramp_{pose}"]})
geo = {"format_version": "1.12.0", "minecraft:geometry": [{"description": {
    "identifier": "geometry.scp_cabin", "texture_width": TW, "texture_height": TH,
    "visible_bounds_width": 12, "visible_bounds_height": 6, "visible_bounds_offset": [0, 2, 0]}, "bones": bone_list}]}
with open(os.path.join(RES, "geo", "entity", "cabin.geo.json"), "w") as f: json.dump(geo, f, separators=(",", ":"))

# ============================================================ textures
img = Image.new("RGBA", (TW, TH), (0, 0, 0, 0)); px = img.load()
glow = Image.new("RGBA", (TW, TH), (0, 0, 0, 0)); gx = glow.load()
SHADE = {"up": 1.08, "north": 1.0, "east": 0.9, "west": 0.9, "south": 0.94, "down": 0.66}
def clamp(v): return max(0, min(255, int(v)))
OLIVE = (74, 80, 66); STEEL = (118, 124, 130); DARK = (30, 32, 34); QUILT = (92, 98, 90); FLOORC = (62, 64, 66)
BASE = {"hull": OLIVE, "steel": STEEL, "dark": DARK, "quilt": QUILT, "floor": FLOORC, "seat": (36, 38, 40), "strap": (66, 70, 54), "net": (60, 64, 52),
        "yellow": (214, 178, 38), "crate": (84, 80, 60), "white": (214, 216, 210), "redg": (186, 30, 24), "red": (200, 30, 24), "amber": (255, 150, 30),
        "scr_g": (60, 235, 130), "scr_a": (255, 176, 40), "scr_c": (80, 200, 240)}
EMISSIVE = {"red", "amber", "scr_g", "scr_a", "scr_c", "redg_glow"}
def shade_noise(mat): return {"hull": 7, "steel": 6, "dark": 4, "quilt": 5, "floor": 5, "seat": 3, "strap": 4, "net": 3, "crate": 7, "yellow": 5, "white": 3}.get(mat, 2)

def paint(n):
    p = P[n]; mat = p["mat"]; base = BASE[mat]; noise = shade_noise(mat)
    for k, (fx, fy, fw, fh) in faces(n).items():
        for j in range(fh):
            g = 1.0 - 0.10 * (j / max(1, fh - 1))
            for i in range(fw):
                s = SHADE[k] * g; c = base
                a = 255
                nz = rnd.randint(-noise, noise)
                if mat == "floor":
                    # diamond tread plate
                    if (i + j) % 6 < 2 and (i - j) % 6 < 3: nz += 22
                elif mat == "quilt":
                    # quilted insulation: stitched squares with raised pads
                    if i % 14 == 0 or j % 14 == 0: s *= 0.55
                    elif i % 14 in (1, 13) or j % 14 in (1, 13): s *= 0.85
                    else:
                        s *= 1.0 + 0.06 * math.sin(i * 0.9) * math.sin(j * 0.9)
                elif mat == "seat":
                    if (i + j) % 4 == 0: nz += 8
                    if i % 16 == 0: s *= 0.6
                elif mat == "strap":
                    if j % 6 == 0: s *= 0.7
                    if i % 8 in (0, 7): s *= 0.8
                elif mat == "net":
                    # open mesh: strap lines with transparent holes
                    if i % 6 not in (0, 1) and j % 6 not in (0, 1): a = 0
                elif mat == "hull":
                    if rnd.random() < 0.012: nz += 40            # chipped paint
                    if i % 40 == 0 or j % 40 == 0: s *= 0.82       # panel seams
                elif mat == "steel":
                    nz += 5 * math.sin(j * 0.7)
                elif mat == "crate":
                    if j % 8 == 0: s *= 0.78
                    if i % 24 < 2: s *= 0.74
                px[fx + i, fy + j] = tuple(clamp(c[t] * s + nz) for t in range(3)) + (a,)
                if mat in EMISSIVE or (mat == "redg"):
                    gx[fx + i, fy + j] = tuple(clamp(c[t]) for t in range(3)) + (255,)
for n in ORDER: paint(n)

# markings: stencils on the cockpit bulkhead (inside face), the crates and the ramp
def stencil(n, face, text, scale, color, xoff=0, yoff=0):
    fx, fy, fw, fh = faces(n)[face]
    tmp = Image.new("RGBA", (fw, fh), (0, 0, 0, 0)); d = ImageDraw.Draw(tmp)
    try:
        from PIL import ImageFont
        font = ImageFont.load_default(size=int(scale))
    except Exception:
        font = None
    d.text((xoff, yoff), text, fill=color + (230,), font=font)
    for j in range(fh):
        for i in range(fw):
            r = tmp.getpixel((i, j))
            if r[3] > 40: px[fx + i, fy + j] = (r[0], r[1], r[2], 255)
stencil("bulk_n", "east", "ZULU 9-A", 7, (230, 226, 210), 1, 14)
stencil("bulk_n", "east", "TRANSPORT", 4, (230, 226, 210), 1, 28)
stencil("bulk_s", "east", "SECURE GEAR", 4, (214, 178, 38), 1, 14)
stencil("crate1", "south", "AMMO 5.56", 5, (230, 226, 210), 2, 4)
stencil("crate1", "north", "FRAGILE", 5, (200, 40, 30), 2, 4)
stencil("crate3", "south", "MED", 6, (230, 226, 210), 2, 3)
for pose in range(4): stencil(f"ramp{pose}_panel", "west", "EXIT", 8, (230, 226, 210), 12, 24) if False else None
for n in ORDER:
    if n.startswith("lamp_glow") or n == "redstrip": pass
img.save(os.path.join(RES, "textures", "entity", "cabin.png"))
glow.save(os.path.join(RES, "textures", "entity", "cabin_glowmask.png"))

# ============================================================ animations: the ramp opens through four poses
def sc(*pairs): return {str(t): [v, v, v] for t, v in pairs}
anims = {
 "animation.cabin.closed": {"loop": True, "animation_length": 1, "bones": {
     "ramp_1": {"scale": [0, 0, 0]}, "ramp_2": {"scale": [0, 0, 0]}, "ramp_3": {"scale": [0, 0, 0]}}},
 "animation.cabin.open": {"loop": "hold_on_last_frame", "animation_length": 1.6, "bones": {
     "ramp_0": {"scale": sc((0, 1), (0.3, 1), (0.31, 0), (1.6, 0))},
     "ramp_1": {"scale": sc((0, 0), (0.3, 0), (0.31, 1), (0.7, 1), (0.71, 0), (1.6, 0))},
     "ramp_2": {"scale": sc((0, 0), (0.7, 0), (0.71, 1), (1.1, 1), (1.11, 0), (1.6, 0))},
     "ramp_3": {"scale": sc((0, 0), (1.1, 0), (1.11, 1), (1.6, 1))}}},
}
json.dump({"format_version": "1.8.0", "animations": anims}, open(os.path.join(RES, "animations", "entity", "cabin.animation.json"), "w"), separators=(",", ":"))
print("cabin ok:", len(P), "parts")
