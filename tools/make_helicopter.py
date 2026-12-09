# Generates the detailed helicopter (GeckoLib / Bedrock geo model, pixel-art texture, rotor animation).
# Units are 1/16 block, texture density 1 texel per unit (normal Minecraft pixel size). Front is -Z, up is +Y.
# Most curves are stepped boxes. Round parts (tyres, hubs) are true octagons from four boxes turned 0 and 45 degrees, and the
# windscreen is one slab tilted back (Create-style: geometric, faceted, never smooth).
import json, os, random
WS_SIGN = 1   # which way a positive x rotation tilts (checked with the preview)
import numpy as np
from PIL import Image, ImageDraw, ImageFont

HERE = os.path.dirname(os.path.abspath(__file__))
RES = os.path.join(HERE, "..", "src", "main", "resources", "assets", "scp_recovery")
TW = TH = 1024
rnd = random.Random(60)
nrng = np.random.default_rng(60)

P = {}          # name -> dict(bone, o=(x0,y0,z0), s=(sx,sy,sz), mat)
def box(name, bone, x0, x1, y0, y1, z0, z1, mat="hull", rot=None, pivot=None):
    P[name] = dict(bone=bone, o=(x0, y0, z0), s=(x1 - x0, y1 - y0, z1 - z0), mat=mat, rot=rot,
                   pivot=pivot or ((x0 + x1) / 2, (y0 + y1) / 2, (z0 + z1) / 2))
def octx(name, bone, x0, x1, yc, zc, W, mat):
    """An 8-sided wheel/hub turning on the x axis: four boxes, W across the flats and 0.414 W thick, at 0 and 45 degrees."""
    t = W * 0.4142
    for k, (h, d, ang) in enumerate(((W, t, 0), (t, W, 0), (W, t, 45), (t, W, 45))):
        box(f"{name}_{k}", bone, x0, x1, yc - h / 2, yc + h / 2, zc - d / 2, zc + d / 2, mat,
            rot=(ang, 0, 0) if ang else None, pivot=((x0 + x1) / 2, yc, zc))
def rbox(name, bone, x0, x1, y0, y1, z0, z1, s, mat="hull", zin=0.3):
    """Rounded box from three stepped boxes (an octagon-ish cross-section)."""
    box(name + "_a", bone, x0, x1, y0 + 2 * s, y1 - 2 * s, z0, z1, mat)
    box(name + "_b", bone, x0 + s, x1 - s, y0 + s, y1 - s, z0 + zin, z1 - zin, mat)
    box(name + "_c", bone, x0 + 2 * s, x1 - 2 * s, y0, y1, z0 + 2 * zin, z1 - 2 * zin, mat)

# ---------------- fuselage ----------------
rbox("cabin", "body", -22, 22, 20, 60, -28, 42, 4)
rbox("nose1", "body", -19, 19, 22, 44, -52, -28, 3.5)
rbox("nose2", "body", -15, 15, 24, 40, -62, -52, 3)
rbox("nose3", "body", -10, 10, 26, 37, -67, -62, 2.5, "hull")
# windscreen: a thick slab tilted back 32 degrees, its top face running from the cabin roof (z -28, y 60) down to the nose
# (z -60, y 40); its lower half is buried in the nose, its sides are the canopy's side windows
import math
_A, _B, _T = (-28.0, 60.0), (-60.0, 40.0), 12.0
_L = math.hypot(_A[0] - _B[0], _A[1] - _B[1]); _th = math.degrees(math.atan2(_A[1] - _B[1], _A[0] - _B[0]))
_nz, _ny = -(_A[1] - _B[1]) / _L, (_A[0] - _B[0]) / _L       # the top face's outward normal (up and forward)
_cz, _cy = (_A[0] + _B[0]) / 2 - _nz * _T / 2, (_A[1] + _B[1]) / 2 - _ny * _T / 2
box("wscreen", "body", -17, 17, _cy - _T / 2, _cy + _T / 2, _cz - _L / 2, _cz + _L / 2, "glassframe", rot=(WS_SIGN * _th, 0, 0))
# roof deck, engines, exhausts
rbox("deck", "body", -17, 17, 60, 68, -4, 38, 2)
rbox("eng_l", "body", -15, -4, 66, 78, 0, 34, 2.5, "metal")
rbox("eng_r", "body", 4, 15, 66, 78, 0, 34, 2.5, "metal")
box("exh_l", "body", -14, -7, 68, 75, 34, 41, "dark")
box("exh_r", "body", 7, 14, 68, 75, 34, 41, "dark")
box("intake_l", "body", -14, -5, 68, 76, -3, 0, "dark")
box("intake_r", "body", 5, 14, 68, 76, -3, 0, "dark")
# mast and hub
rbox("mast_fair", "body", -6, 6, 78, 86, 8, 22, 2)
box("mast", "body", -3, 3, 86, 92, 11, 17, "metal")
box("hub", "rotor", -8, 8, 92, 97, 6, 22, "dark")
box("hub2", "rotor", -6, 6, 97, 99, 8, 20, "metal")
# main rotor: four blades, each in two stepped segments (slight droop), yellow-tipped
def blade(name, x0, x1, z0, z1, y):
    box(name, "rotor", x0, x1, y, y + 1.5, z0, z1, "blade")
cz = 14
for i, (a, b) in enumerate(((8, 70), (70, 134))):     # +X blade
    blade(f"bxp{i}", a, b, cz - 5.5, cz + 5.5, 93 - i * 1.2)
    blade(f"bxn{i}", -b, -a, cz - 5.5, cz + 5.5, 93 - i * 1.2)
    blade(f"bzp{i}", -5.5, 5.5, cz + a, cz + b, 94.7 - i * 1.2)
    blade(f"bzn{i}", -5.5, 5.5, cz - b, cz - a, 94.7 - i * 1.2)
# ---------------- tail ----------------
rbox("boom1", "body", -9, 9, 38, 58, 42, 72, 2.5)
rbox("boom2", "body", -7.5, 7.5, 42, 60, 72, 100, 2)
rbox("boom3", "body", -6, 6, 48, 66, 100, 118, 2)
box("fin_a", "body", -2, 2, 58, 94, 108, 124, "hull")
box("fin_b", "body", -2, 2, 94, 104, 112, 124, "hull")
box("fin_c", "body", -2, 2, 104, 110, 116, 124, "hull")
box("fin_tip", "body", -2.2, 2.2, 108, 112, 120, 125, "light_w")
box("stab", "body", -22, 22, 56, 59, 98, 112, "hull")
box("stab_pl", "body", -22.5, -22, 54, 62, 98, 112, "hull")
box("stab_pr", "body", 22, 22.5, 54, 62, 98, 112, "hull")
box("trhub", "tailrotor", 2, 7, 96, 101, 114, 119, "dark")
box("trb_v", "tailrotor", 4.5, 6, 82, 115, 115, 118, "blade")
box("trb_h", "tailrotor", 4.5, 6, 98.5, 100.5, 100, 133, "blade")
# tail wheel
box("tw_strut", "body", -1.5, 1.5, 22, 50, 94, 97, "metal")
octx("tw", "body", -2.5, 2.5, 17, 95.5, 10, "rubber")
octx("tw_hub", "body", -2.9, 2.9, 17, 95.5, 4, "metal")
# ---------------- main landing gear ----------------
for sx, tag in ((-1, "l"), (1, "r")):
    xs = 24 * sx
    box("gear_up_" + tag, "body", xs - 2, xs + 2, 34, 46, 10, 15, "metal")
    box("gear_low_" + tag, "body", xs - 1.5, xs + 1.5, 14, 34, 11, 14, "metal")
    octx("wheel_" + tag, "body", xs - 3, xs + 3, 7, 12.5, 14, "rubber")
    octx("whub_" + tag, "body", xs - 3.4, xs + 3.4, 7, 12.5, 6, "metal")
    box("axle_" + tag, "body", xs - 3.5 if sx > 0 else xs + 3, xs - 3 if sx > 0 else xs + 3.5, 5, 9, 11, 14, "dark")
    box("brace_" + tag, "body", xs * 0.85 - 1, xs * 0.85 + 1, 22, 40, 20, 22.5, "metal")
# ---------------- stub wings, tanks, lights, antennas, details ----------------
for sx, tag in ((-1, "l"), (1, "r")):
    wx0, wx1 = (22, 44) if sx > 0 else (-44, -22)
    box("wing_" + tag, "body", wx0, wx1, 38, 41, 6, 24, "hull")
    ex0, ex1 = (31, 40) if sx > 0 else (-40, -31)
    rbox("tank_" + tag, "body", ex0, ex1, 28, 38, 4, 28, 2, "tank")
    box("nav_" + tag, "body", wx1 - 1 if sx > 0 else wx0, wx1 if sx > 0 else wx0 + 1, 38.5, 40.5, 12, 15, "light_g" if sx > 0 else "light_r")
box("searchlight", "body", 8, 12, 24, 29, -62, -57, "dark")
box("pitot", "body", -12, -11, 54, 55, -76, -62, "metal")
box("wirecutter", "body", -1, 1, 58, 70, -50, -46, "metal")
box("antenna_top", "body", 8, 9, 68, 90, 30, 31, "metal")
box("antenna_belly", "body", -1, 1, 16, 21, 4, 14, "metal")
box("beacon_top", "body", -1.5, 1.5, 68, 72, 28, 31, "light_r")
box("beacon_belly", "body", -1.5, 1.5, 17, 20, -6, -3, "light_r")
box("rotor_brake", "body", -3, 3, 86, 90, 22, 27, "dark")

# ---------------- UV packing ----------------
def wh(n):
    sx, sy, sz = P[n]["s"]; return int(round(2 * (sz + sx))) + 2, int(round(sz + sy)) + 2
def alloc():
    x = y = rowh = 0
    for n in sorted(P, key=lambda k: -wh(k)[1]):
        w, h = wh(n)
        if x + w > TW: x, y, rowh = 0, y + rowh + 1, 0
        P[n]["uv"] = (x, y); x += w + 1; rowh = max(rowh, h)
    assert y + rowh <= TH, ("texture too small", y + rowh)
alloc()
def faces(n):
    sx, sy, sz = P[n]["s"]; u0, v0 = P[n]["uv"]
    w, h, d = max(1, round(sx)), max(1, round(sy)), max(1, round(sz))
    return {"up": (u0 + d, v0, w, d), "down": (u0 + d + w, v0, w, d), "east": (u0, v0 + d, d, h),
            "north": (u0 + d, v0 + d, w, h), "west": (u0 + d + w, v0 + d, d, h), "south": (u0 + d + w + d, v0 + d, w, h)}

PIV = {"root": (None, (0, 0, 0)), "body": ("root", (0, 0, 0)), "rotor": ("body", (0, 92, 14)), "tailrotor": ("body", (5, 99.5, 116.5))}
bones = []
for b, (par, piv) in PIV.items():
    bd = {"name": b, "pivot": list(piv)}
    if par: bd["parent"] = par
    cubes = []
    for n, p in P.items():
        if p["bone"] != b: continue
        uvd = {}
        for k, (fx, fy, fw, fh) in faces(n).items():
            uvd[k] = {"uv": [fx, fy + fh if k == "down" else fy], "uv_size": [fw, -fh if k == "down" else fh]}
        c = {"origin": list(p["o"]), "size": list(p["s"]), "uv": uvd}
        if p.get("rot"): c["pivot"] = list(p["pivot"]); c["rotation"] = list(p["rot"])
        cubes.append(c)
    if cubes: bd["cubes"] = cubes
    bones.append(bd)
geo = {"format_version": "1.12.0", "minecraft:geometry": [{"description": {
    "identifier": "geometry.scp_helicopter", "texture_width": TW, "texture_height": TH,
    "visible_bounds_width": 14, "visible_bounds_height": 9, "visible_bounds_offset": [0, 3, 0]}, "bones": bones}]}

# ---------------- texture ----------------
img = Image.new("RGBA", (TW, TH), (0, 0, 0, 0))
OLIVE = (66, 74, 58); OLIVE2 = (52, 60, 47); DARKG = (40, 47, 38)
MAT = {"glassframe": DARKG, "hull": OLIVE, "metal": (96, 100, 100), "dark": (30, 32, 34), "rubber": (24, 24, 25), "blade": (30, 31, 34),
       "tank": (82, 88, 78), "glass": (24, 34, 44), "light_r": (200, 30, 30), "light_g": (30, 190, 70), "light_w": (226, 226, 215)}
SHADE = {"up": 1.15, "north": 1.0, "east": 0.88, "west": 0.88, "south": 0.84, "down": 0.55}
FONT = ImageFont.load_default()
def clamp(a): return np.clip(a, 0, 255)

def base_face(n, k, fw, fh):
    mat = P[n]["mat"]; c = np.array(MAT[mat], float)
    yy, xx = np.mgrid[0:fh, 0:fw]
    arr = np.zeros((fh, fw, 3))
    arr[:] = c
    if mat == "hull":
        # two-tone camo blotches that are the same on both sides of the model, plus weathering
        blot = (np.sin(xx * 0.21 + yy * 0.13 + len(n)) + np.sin(xx * 0.09 - yy * 0.17 + 2)) > 0.9
        arr[blot] = OLIVE2
        arr *= (1.0 - 0.12 * (yy / max(1, fh - 1)))[..., None]
    arr *= SHADE[k]
    arr += nrng.integers(-6, 7, size=(fh, fw, 1))
    # pixel-art bevel: darker one-texel border, lighter on the upper edge
    if fw > 4 and fh > 4:
        arr[0, :] *= 1.10; arr[-1, :] *= 0.80; arr[:, 0] *= 0.90; arr[:, -1] *= 0.84
    return clamp(arr).astype("uint8")

def line(d, p0, p1, col, w=1): d.line([p0, p1], fill=col, width=w)
def front_u(face, W, f, w=0):
    """x position inside an east/west face for something that sits f texels from the front, w wide."""
    return W - f - w if face == "east" else f

def decal(n, k, im, W, H):
    d = ImageDraw.Draw(im)
    mat = P[n]["mat"]
    seam = tuple(int(v * 0.62) for v in OLIVE)
    if mat == "hull" and W > 12 and H > 6:
        for x in range(10, W, 22): line(d, (x, 0), (x, H - 1), seam + (255,))              # panel lines
        for y in range(11, H, 17): line(d, (0, y), (W - 1, y), seam + (255,))
        for x in range(10, W, 22):
            for y in range(11, H, 17):
                if rnd.random() < .6: d.point((x + 2, y + 2), fill=(100, 106, 92, 255))     # rivets
    if n == "cabin_a" and k in ("east", "west"):
        # side cargo door with window, rail, handle; cockpit door window at the front
        for fu, wd in ((8, 14), (26, 13)):
            u = front_u(k, W, fu, wd); d.rectangle([u, 6, u + wd, H - 8], fill=(10, 12, 14, 255), outline=(14, 16, 15, 255))
            d.rectangle([u + 1, 7, u + wd - 1, H - 9], fill=(24, 36, 48, 255)); line(d, (u + 2, 8), (u + wd - 2, H - 11), (86, 108, 128, 255))
        u = front_u(k, W, 42, 22); d.rectangle([u, 3, u + 22, H - 3], outline=seam + (255,))      # sliding door outline
        d.rectangle([u + 4, 7, u + 18, H - 9], fill=(24, 36, 48, 255), outline=(14, 16, 15, 255)); line(d, (u + 6, 8), (u + 14, H - 11), (86, 108, 128, 255))
        d.rectangle([u + 18, H // 2 - 1, u + 21, H // 2 + 1], fill=(120, 124, 118, 255))        # handle
        line(d, (front_u(k, W, 2, 0), H - 4), (front_u(k, W, 2, 0) + (60 if k == "west" else -60), H - 4), (30, 34, 30, 255))   # door rail
    # (the cockpit glass is on the tilted windscreen slab now, not on the nose blocks)
    if n == "wscreen" and k == "up":
        d.rectangle([0, 0, W - 1, H - 1], fill=DARKG + (255,))
        for x0, x1 in ((2, W // 2 - 2), (W // 2 + 1, W - 3)):
            d.rectangle([x0, 2, x1, H - 3], fill=(22, 32, 42, 255)); line(d, (x0 + 2, 3), (x0 + 7, H - 4), (96, 118, 138, 255))
    if n == "wscreen" and k in ("east", "west"):
        d.rectangle([0, 0, W - 1, H - 1], fill=OLIVE + (255,))
        d.rectangle([3, 1, W - 5, max(2, H // 2 - 1)], fill=(22, 32, 42, 255), outline=(14, 16, 15, 255))
    if n == "nose3_c" and k == "north": d.rectangle([W // 2 - 2, H // 2 - 1, W // 2 + 2, H // 2 + 1], fill=(18, 20, 22, 255))
    if n.startswith("eng_") and k in ("east", "west", "up"):
        for x in range(3, W, 6): line(d, (x, 0), (x, H - 1), (60, 62, 62, 255))
    if n.startswith("intake") and k == "north":
        for y in range(1, H, 2): line(d, (0, y), (W - 1, y), (70, 72, 72, 255))
    if n.startswith("exh") and k in ("south", "north"): d.ellipse([1, 1, W - 2, H - 2], fill=(8, 8, 8, 255))
    if n.startswith("exh"):                                           # soot
        for y in range(0, H):
            for x in range(0, W):
                if rnd.random() < .25: d.point((x, y), fill=(14, 14, 14, 255))
    if n in ("boom2_a", "boom2_b", "boom1_a") and k in ("east", "west") and n == "boom2_a":
        t = "Z9A"; d.text((4, max(0, H // 2 - 6)), t, fill=(222, 222, 214, 255), font=FONT)
    if n == "boom1_a" and k in ("east", "west"):
        u = front_u(k, W, 4, 18); d.rectangle([u, 2, u + 18, 6], fill=(205, 192, 70, 255)); d.rectangle([u, 8, u + 18, 11], fill=(205, 192, 70, 255))
    if n.startswith("fin_") and k in ("east", "west"):
        for y in range(0, H, 8): d.rectangle([0, y, W - 1, y + 3], fill=(205, 192, 70, 255)) if n == "fin_a" else None
    if mat == "blade":
        if k in ("up", "down"):
            tip = 8
            if W >= H: d.rectangle([W - tip, 0, W - 1, H - 1], fill=(200, 175, 40, 255)); d.rectangle([W - tip - 4, 0, W - tip - 3, H - 1], fill=(230, 230, 224, 255))
            else: d.rectangle([0, H - tip, W - 1, H - 1], fill=(200, 175, 40, 255)); d.rectangle([0, H - tip - 4, W - 1, H - tip - 3], fill=(230, 230, 224, 255))
    if mat == "rubber" and k in ("east", "west", "north", "south"):
        for x in range(0, W, 3): line(d, (x, 0), (x, H - 1), (14, 14, 15, 255))                         # tyre tread
    if mat == "tank":
        for x in range(6, W, 14): line(d, (x, 0), (x, H - 1), (52, 56, 50, 255))
        if k in ("east", "west") and W > 20: d.rectangle([4, 2, 16, 4], fill=(205, 192, 70, 255))
    if n.startswith("deck") and k == "up":
        for y in range(3, H, 7): line(d, (0, y), (W - 1, y), (46, 52, 44, 255))
    if n in ("rotor_brake", "hub", "hub2") and k in ("north", "south", "east", "west"):
        for x in range(0, W, 4): line(d, (x, 0), (x, H - 1), (60, 62, 62, 255))
    if n == "wing_l" or n == "wing_r":
        line(d, (0, 0), (W - 1, 0), seam + (255,))
    # grime: vertical streaks and a dirty belly
    if mat in ("hull", "tank", "metal") and W > 8 and H > 8:
        for _ in range(max(1, W // 14)):
            x = rnd.randrange(W); L = rnd.randrange(2, max(3, H // 2)); y0 = rnd.randrange(0, H)
            for y in range(y0, min(H, y0 + L)):
                px = im.getpixel((x, y)); im.putpixel((x, y), tuple(int(c * 0.82) for c in px[:3]) + (255,))

for n in P:
    for k, (fx, fy, fw, fh) in faces(n).items():
        a = base_face(n, k, fw, fh)
        im = Image.fromarray(a, "RGB").convert("RGBA")
        decal(n, k, im, fw, fh)
        img.paste(im, (fx, fy))
img.save(os.path.join(RES, "textures", "entity", "scp_helicopter.png"))
os.makedirs(os.path.join(RES, "geo", "entity"), exist_ok=True)
json.dump(geo, open(os.path.join(RES, "geo", "entity", "scp_helicopter.geo.json"), "w"), indent=1)
anim = {"format_version": "1.8.0", "animations": {"animation.scp_helicopter.fly": {"loop": True, "animation_length": 0.2, "bones": {
    "rotor": {"rotation": {"0": [0, 0, 0], "0.2": [0, 360, 0]}},
    "tailrotor": {"rotation": {"0": [0, 0, 0], "0.2": [360, 0, 0]}}}}}}
json.dump(anim, open(os.path.join(RES, "animations", "entity", "scp_helicopter.animation.json"), "w"), indent=1)
print("helicopter ok", len(P), "cubes")
