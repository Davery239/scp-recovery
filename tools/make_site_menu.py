# Generates the main-menu scene: a Foundation site break room (blast door, coffee station, terminal desk, memorial board,
# exit door), three scientist skins with walk/idle/drink/talk animations, and SCP-999 with crawl/idle/happy animations.
# All GeckoLib / Bedrock geo. Units: 1/16 block. Room origin = floor centre; the menu camera sits near z=+24 looking towards -z.
# Run: python make_site_menu.py
import json, math, os, random, sys
import numpy as np
from PIL import Image, ImageDraw, ImageFont

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
import scp_logo
RES = os.path.join(HERE, "..", "src", "main", "resources", "assets", "scp_recovery")
for d in ("geo/menu", "textures/menu", "animations/menu"): os.makedirs(os.path.join(RES, d), exist_ok=True)
SHADE = {"up": 1.06, "north": 1.0, "east": 0.88, "west": 0.88, "south": 0.96, "down": 0.6}
def clamp(v): return max(0, min(255, int(v)))
def mul(c, f): return tuple(clamp(v * f) for v in c)

# ====================================================================== generic box model builder
class Model:
    def __init__(self, tw, th, seed):
        self.P = {}; self.order = []; self.tw, self.th = tw, th; self.rnd = random.Random(seed)
    def B(self, name, bone, lo, hi, mat, ax=0.0, ry=0.0, rz=0.0, pivot=None):
        self.P[name] = dict(bone=bone, o=tuple(lo), s=tuple(hi[i] - lo[i] for i in range(3)), mat=mat, ax=ax, ry=ry, rz=rz,
                            pivot=tuple(pivot) if pivot else tuple((lo[i] + hi[i]) / 2 for i in range(3)))
        self.order.append(name)
    def pack(self, S):
        self.S = S
        def wh(p): sx, sy, sz = p["s"]; return int(2 * (sz + sx) * S) + 2, int((sz + sy) * S) + 2
        x = y = rowh = 0
        for n in sorted(self.P, key=lambda k: -wh(self.P[k])[1]):
            w, h = wh(self.P[n])
            if x + w > self.tw: x, y, rowh = 0, y + rowh, 0
            self.P[n]["uv"] = (x, y); x += w; rowh = max(rowh, h)
        assert y + rowh <= self.th, f"texture too small {y + rowh} > {self.th}"
    def faces(self, n):
        S = self.S; sx, sy, sz = self.P[n]["s"]; u0, v0 = self.P[n]["uv"]
        w, h, d = max(1, int(sx * S)), max(1, int(sy * S)), max(1, int(sz * S))
        return {"up": (u0 + d, v0, w, d), "down": (u0 + d + w, v0, w, d), "east": (u0, v0 + d, d, h),
                "north": (u0 + d, v0 + d, w, h), "west": (u0 + d + w, v0 + d, d, h), "south": (u0 + d + w + d, v0 + d, w, h)}
    def geo(self, ident, bones_def, path, bounds=(4, 4)):
        cubes = {}
        for n in self.order:
            p = self.P[n]; uvd = {}
            for k, (fx, fy, fw, fh) in self.faces(n).items():
                uvd[k] = {"uv": [fx, fy + fh if k == "down" else fy], "uv_size": [fw, -fh if k == "down" else fh]}
            c = {"origin": list(p["o"]), "size": [max(0.01, v) for v in p["s"]], "uv": uvd}
            if p["ax"] or p["ry"] or p["rz"]:
                c["pivot"] = list(p["pivot"]); c["rotation"] = [-p["ax"], -p["ry"], p["rz"]]
            cubes.setdefault(p["bone"], []).append(c)
        bl = []
        for name, (parent, piv) in bones_def.items():
            b = {"name": name, "pivot": list(piv)}
            if parent: b["parent"] = parent
            if name in cubes: b["cubes"] = cubes[name]
            bl.append(b)
        g = {"format_version": "1.12.0", "minecraft:geometry": [{"description": {"identifier": ident, "texture_width": self.tw, "texture_height": self.th,
             "visible_bounds_width": bounds[0], "visible_bounds_height": bounds[1], "visible_bounds_offset": [0, bounds[1] / 2, 0]}, "bones": bl}]}
        with open(os.path.join(RES, path), "w") as f: json.dump(g, f, separators=(",", ":"))

def write_anims(path, anims):
    json.dump({"format_version": "1.8.0", "animations": anims}, open(os.path.join(RES, path), "w"), separators=(",", ":"))
def kf(*pairs): return {str(round(t, 3)): v for t, v in pairs}

# ---- Minecraft's own pixel font (read from the game jar at run time, never copied into the project) for every sign in the room
import zipfile, glob, io
def _load_mc_font():
    jars = glob.glob(os.path.join(HERE, "..", ".gradle", "loom-cache", "minecraftMaven", "net", "minecraft", "minecraft-merged-*", "1.20.1*", "*.jar"))
    return Image.open(io.BytesIO(zipfile.ZipFile(jars[0]).read("assets/minecraft/textures/font/ascii.png"))).convert("RGBA")
MCFONT = _load_mc_font()
def mc_glyph(ch):
    c = ord(ch); cx, cy = (c % 16) * 8, (c // 16) * 8
    g = MCFONT.crop((cx, cy, cx + 8, cy + 8))
    cols = [x for x in range(8) if any(g.getpixel((x, y))[3] > 0 for y in range(8))]
    return g, ((max(cols) + 1) if cols else 3)          # blank glyphs (space) are 3 wide; every glyph advances by width + 1
def mc_width(text, scale=1): return (sum(mc_glyph(ch)[1] + 1 for ch in text) - 1) * scale

# ====================================================================== the room
R = Model(2048, 2048, 19)
B = R.B
def octo(name, bone, axis, c, W, a0, a1, mat):
    """An 8-sided bar (pipe, tyre) the Create way: four boxes, W across the flats and (W * 0.414) thick, at 0, 45, 90 and 135
    degrees round the bar's own axis. Their union is a regular octagon. axis: 'x' or 'z'; c: the centre in the other two axes."""
    t = W * 0.4142
    for k, (w, h, ang) in enumerate(((W, t, 0), (t, W, 0), (W, t, 45), (t, W, 45))):
        if axis == "z":
            lo, hi = (c[0] - w / 2, c[1] - h / 2, a0), (c[0] + w / 2, c[1] + h / 2, a1); piv = (c[0], c[1], (a0 + a1) / 2)
            B(f"{name}_{k}", bone, lo, hi, mat, rz=ang, pivot=piv)
        else:
            lo, hi = (a0, c[1] - h / 2, c[0] - w / 2), (a1, c[1] + h / 2, c[0] + w / 2); piv = ((a0 + a1) / 2, c[1], c[0])
            B(f"{name}_{k}", bone, lo, hi, mat, ax=ang, pivot=piv)
XL, XR, ZB, ZF, CH = -112, 112, -144, 40, 72          # walls, back, front, ceiling height
# floor, ceiling, walls
B("floor", "body", (XL, -4, ZB), (XR, 0, ZF), "floor")
B("ceiling", "body", (XL, CH, ZB), (XR, CH + 4, ZF), "ceil")
B("wall_l", "body", (XL - 4, 0, ZB), (XL, CH, ZF), "wall")
B("wall_r", "body", (XR, 0, ZB), (XR + 4, CH, ZF), "wall")
B("wall_bl", "body", (XL, 0, ZB - 4), (-40, CH, ZB), "wall")
B("wall_br", "body", (40, 0, ZB - 4), (XR, CH, ZB), "wall")
B("wall_bt", "body", (-40, 66, ZB - 4), (40, CH, ZB), "wall")
for n, lo, hi in (("wain_l", (XL, 0, ZB), (XL + 1, 18, ZF)), ("wain_r", (XR - 1, 0, ZB), (XR, 18, ZF)),
                  ("wain_bl", (XL, 0, ZB), (-40, 18, ZB + 1)), ("wain_br", (40, 0, ZB), (XR, 18, ZB + 1))):
    B(n, "body", lo, hi, "walldark")
for n, lo, hi in (("trim_l", (XL, 18, ZB), (XL + 1.4, 20, ZF)), ("trim_r", (XR - 1.4, 18, ZB), (XR, 20, ZF)),
                  ("trim_bl", (XL, 18, ZB), (-40, 20, ZB + 1.4)), ("trim_br", (40, 18, ZB), (XR, 20, ZB + 1.4))):
    B(n, "body", lo, hi, "stripe")
# --- blast door (PLAY): recessed, two leaves, hazard frame, sign and warning lamps
B("door_recess", "body", (-40, 0, ZB - 12), (40, 66, ZB - 10), "dark")
B("door_l", "door", (-32, 0, ZB - 8), (0, 58, ZB - 4), "blast")
B("door_r", "door", (0, 0, ZB - 8), (32, 58, ZB - 4), "blast")
B("door_seam", "door", (-0.5, 0, ZB - 4.2), (0.5, 58, ZB - 3.6), "dark")
# interlocking teeth down the join, painted like the hazard frame: yellow diamonds from one leaf, black from the other,
# each set at its own depth so the overlaps never flicker. Together they read as one yellow-and-black zig-zag.
for i, y in enumerate(range(3, 58, 5)):
    side = -1 if i % 2 else 1
    B(f"door_tooth{i}", "door", (side * 1.25 - 2.25, y - 2.25, ZB - 4.0), (side * 1.25 + 2.25, y + 2.25, ZB - (3.4 if side > 0 else 3.1)),
      "tooth_l" if side > 0 else "tooth_r", rz=45)
for i, y in enumerate((10, 26, 42)):
    B(f"door_bar{i}", "door", (-30, y, ZB - 4), (30, y + 3, ZB - 2.8), "steel")
B("door_wheel", "door", (-5, 28, ZB - 3), (5, 38, ZB - 2), "steel")
B("door_wheel2", "door", (-5, 28, ZB - 3), (5, 38, ZB - 2), "steel", rz=45)
B("door_frame_l", "body", (-40, 0, ZB - 10), (-32, 62, ZB), "steel")
B("door_frame_r", "body", (32, 0, ZB - 10), (40, 62, ZB), "steel")
B("door_frame_t", "body", (-40, 58, ZB - 10), (40, 66, ZB), "steel")
B("haz_l", "body", (-44, 0, ZB), (-40, 66, ZB + 0.6), "hazard")
B("haz_r", "body", (40, 0, ZB), (44, 66, ZB + 0.6), "hazard")
B("haz_t", "body", (-44, 66, ZB), (44, 68, ZB + 0.6), "hazard")
# the door's name sign is painted on the top of the frame (door_frame_t, 80 x 8) in Minecraft lettering
for sgn in (-1, 1):
    B(f"floorline{sgn}", "body", (sgn * 30 - 1.5, 0, ZB), (sgn * 30 + 1.5, 0.2, -50), "yellow")
B("floorline_x", "body", (-31.5, 0, -52), (31.5, 0.2, -49), "yellow")
# --- back wall left: memorial / notice board (CREDITS) with a brass plaque above
B("board", "body", (-102, 22, ZB), (-56, 48, ZB + 1), "cork")
B("board_frame_t", "body", (-103, 48, ZB), (-55, 49.5, ZB + 1.6), "wood")
B("board_frame_b", "body", (-103, 20.5, ZB), (-55, 22, ZB + 1.6), "wood")
B("board_frame_l", "body", (-103, 20.5, ZB), (-101.5, 49.5, ZB + 1.6), "wood")
B("board_frame_r", "body", (-56.5, 20.5, ZB), (-55, 49.5, ZB + 1.6), "wood")
for i, (x, y, w_, h_, m) in enumerate(((-98, 34, 8, 10, "paper"), (-88, 36, 9, 8, "photo"), (-77, 33, 7, 11, "paper"), (-67, 35, 8, 9, "photo2"),
                                       (-97, 24, 10, 8, "paper"), (-84, 25, 8, 7, "photo"), (-72, 24, 12, 8, "paper"))):
    B(f"note{i}", "body", (x, y, ZB + 1), (x + w_, y + h_, ZB + 1.3), m)
B("plaque", "body", (-103, 50.5, ZB), (-55, 58.5, ZB + 1.2), "brass")
# --- back wall, next to the door: the TERMINAL (SETTINGS) as a desk against the wall with a big monitor. Its screen is drawn by code every frame.
B("tdesk_top", "body", (46, 22, ZB), (78, 24, ZB + 20), "deskwood")
B("tdesk_l", "body", (46, 0, ZB), (48, 22, ZB + 20), "cabinet")
B("tdesk_r", "body", (76, 0, ZB), (78, 22, ZB + 20), "cabinet")
B("tdesk_back", "body", (48, 4, ZB), (76, 22, ZB + 2), "cabinet2")
B("tdrawer", "body", (60, 8, ZB + 2), (76, 22, ZB + 19), "cabinet2")
B("tdrawer_h", "body", (66, 14, ZB + 19), (70, 15, ZB + 19.6), "steel")
B("tmon_stand", "body", (59, 24, ZB + 8), (65, 26, ZB + 12), "dark")
B("tmon", "body", (47.5, 26, ZB + 10), (76.5, 46, ZB + 13), "machine")
B("tmon_chin", "body", (47.5, 26, ZB + 13), (76.5, 28, ZB + 13.5), "dark")
B("tkeyboard", "body", (52, 24, ZB + 14), (70, 24.8, ZB + 19), "dark")
B("tmouse", "body", (73, 24, ZB + 15), (75, 24.8, ZB + 17), "dark")
B("tpapers", "body", (48, 24, ZB + 13), (52, 24.5, ZB + 19), "paper")
B("tmug", "body", (49, 24.5, ZB + 5), (52, 28, ZB + 8), "white")
# --- back wall, far side: the Foundation logo painted on the wall, with the site name above it
B("logo", "body", (82, 22, ZB), (110, 50, ZB + 0.5), "logo")
B("site_plate", "body", (70, 52, ZB), (112, 61, ZB + 0.8), "signdark")
# --- coffee station on the left wall (deep in the room so the camera sees it)
B("counter", "body", (XL, 0, -138), (XL + 16, 26, -90), "cabinet")
B("countertop", "body", (XL, 26, -139), (XL + 18, 28, -89), "steel")
for i, z in enumerate((-136, -124, -112, -100)):
    B(f"cab_door{i}", "body", (XL + 16, 3, z), (XL + 16.4, 23, z + 11), "cabinet2")
    B(f"cab_knob{i}", "body", (XL + 16.4, 19, z + 9), (XL + 17, 20, z + 10), "steel")
B("coffee", "body", (XL + 1, 28, -124), (XL + 13, 52, -108), "machine")
B("coffee_top", "body", (XL + 1, 52, -124), (XL + 13, 54, -108), "steel")
B("coffee_tray", "body", (XL + 13, 28, -120), (XL + 15, 29, -112), "steel")
B("coffee_spout", "body", (XL + 13, 37, -117), (XL + 15, 39, -115), "steel")
B("coffee_panel", "body", (XL + 13, 42, -122), (XL + 13.4, 50, -110), "dark")
B("led_g", "body", (XL + 13.4, 47, -121), (XL + 13.8, 48, -120), "green")
B("coffee_screen", "body", (XL + 13.4, 43, -117), (XL + 13.7, 46, -112), "screen")
for i, z in enumerate((-104, -100, -96)):
    B(f"cup{i}", "body", (XL + 6, 28, z), (XL + 9, 32, z + 3), "white")
B("kettle", "body", (XL + 3, 28, -136), (XL + 10, 36, -129), "dark")
B("cooler", "body", (XL, 0, -84), (XL + 10, 36, -74), "white")
B("cooler_bottle", "body", (XL + 1.5, 36, -82.5), (XL + 8.5, 46, -75.5), "water")
B("cooler_tap", "body", (XL + 10, 24, -80), (XL + 11.5, 26, -78), "blue")
B("bin", "body", (XL + 2, 0, -70), (XL + 10, 12, -62), "dark")
# --- right wall: filing cabinets (the old desk moved to the back wall so the terminal is on screen)
for i, z in enumerate((-68, -54)):
    B(f"filing{i}", "body", (XR - 14, 0, z), (XR, 36, z + 13), "filing")
    for j, y in enumerate((4, 13, 22, 31)):
        B(f"filing_h{i}{j}", "body", (XR - 14.6, y, z + 5), (XR - 14, y + 1, z + 8), "steel")
# --- exit door (QUIT) on the right wall, back corner
B("exit_frame", "body", (XR - 2, 0, -142), (XR, 52, -114), "steel")
B("exit_door", "body", (XR - 2.5, 0, -139), (XR - 1.5, 48, -117), "doorgrey")
B("exit_bar", "body", (XR - 4, 22, -137), (XR - 2.5, 24, -119), "steel")
B("exit_window", "body", (XR - 2.7, 32, -132), (XR - 2.5, 44, -124), "glass")
B("exit_sign", "body", (XR - 5, 54, -139), (XR - 1, 62, -117), "exitsign")
# --- table and chairs, middle-left
B("table_top", "body", (-76, 18, -78), (-44, 20, -54), "deskwood")
B("table_leg", "body", (-61, 0, -67), (-59, 18, -65), "dark")
B("table_foot", "body", (-68, 0, -70), (-52, 1, -62), "dark")
for i, (x, z) in enumerate(((-82, -70), (-38, -66))):
    B(f"tchair_s{i}", "body", (x - 5, 11, z - 5), (x + 5, 12.5, z + 5), "plastic")
    for dx in (-4, 4):
        for dz in (-4, 4): B(f"tchair_l{i}{dx}{dz}", "body", (x + dx - 0.5, 0, z + dz - 0.5), (x + dx + 0.5, 11, z + dz + 0.5), "steel")
B("tchair_b0", "body", (-88, 12.5, -75), (-86.5, 24, -65), "plastic")
B("tchair_b1", "body", (-32.5, 12.5, -71), (-31, 24, -61), "plastic")
B("table_paper", "body", (-68, 20, -72), (-60, 20.2, -66), "paper")
B("table_cup", "body", (-54, 20, -62), (-51, 24, -59), "white")
# --- ceiling: light panels, pipes, duct, security camera
for i, (x, z) in enumerate(((-56, -110), (0, -110), (56, -110), (-56, -60), (0, -60), (56, -60), (-56, -10), (0, -10), (56, -10))):
    B(f"light{i}", "body", (x - 14, CH - 1.5, z - 7), (x + 14, CH, z + 7), "lightpanel")
    B(f"light_rim{i}", "body", (x - 15, CH - 1, z - 8), (x + 15, CH, z + 8), "steel")
octo("pipe1", "body", "z", (XR - 20, CH - 6), 4, ZB, ZF, "piperd")
octo("pipe2", "body", "z", (XR - 28.5, CH - 5.5), 3, ZB, ZF, "steel")
octo("pipe3", "body", "x", (ZB + 3, CH - 3), 3.5, XL + 22, XR - 31, "steel")
octo("pipe4", "body", "x", (ZB + 7, CH - 2.5), 2.5, XL + 22, XR - 31, "pipeyel")
for i, x in enumerate(range(-80, 80, 32)):
    B(f"bclamp{i}", "body", (x, CH - 5.5, ZB), (x + 2, CH, ZB + 9), "dark")
# 45-degree strips where the walls meet the floor and the ceiling (as in the Foundation corridors); square bars turned 45
# degrees on the corner line, so only a slanted face shows. The right floor strip stops short of the exit door.
def bevel(name, axis, c, a0, a1, mat, r=2.0):
    if axis == "z": B(name, "body", (c[0] - r, c[1] - r, a0), (c[0] + r, c[1] + r, a1), mat, rz=45, pivot=(c[0], c[1], (a0 + a1) / 2))
    else: B(name, "body", (a0, c[1] - r, c[0] - r), (a1, c[1] + r, c[0] + r), mat, ax=45, pivot=((a0 + a1) / 2, c[1], c[0]))
bevel("bev_fl", "z", (XL, 0), ZB, ZF, "walldark"); bevel("bev_fr", "z", (XR, 0), -114, ZF, "walldark")
bevel("bev_fbl", "x", (ZB, 0), XL, -44, "walldark"); bevel("bev_fbr", "x", (ZB, 0), 44, XR, "walldark")
bevel("bev_cr", "z", (XR, CH), ZB, ZF, "concrete", 3.0)
bevel("bev_cb", "x", (ZB, CH), XL + 22, XR, "concrete", 3.0)
for i, z in enumerate(range(-136, 40, 32)):
    B(f"pclamp{i}", "body", (XR - 31, CH - 8.5, z), (XR - 17, CH, z + 2), "dark")
B("duct", "body", (XL, CH - 12, ZB), (XL + 22, CH, ZF), "duct")
B("cam_mount", "body", (XR - 12, CH - 6, ZB), (XR - 8, CH, ZB + 4), "dark")
B("cam_body", "cam", (XR - 16, CH - 12, ZB + 2), (XR - 4, CH - 6, ZB + 12), "white")
B("cam_lens", "cam", (XR - 13, CH - 11, ZB + 12), (XR - 7, CH - 7, ZB + 13), "dark")
B("cam_led", "cam", (XR - 6, CH - 8, ZB + 12), (XR - 5, CH - 7, ZB + 13), "red")
# wet-floor sign, because people spill coffee
B("wet_a", "body", (-92, 0, -96), (-84, 18, -95), "yellowsign", ax=12, pivot=(-88, 0, -95.5))
B("wet_b", "body", (-92, 0, -93), (-84, 18, -92), "yellowsign", ax=-12, pivot=(-88, 0, -92.5))

R.pack(1)
RB = {"body": (None, (0, 0, 0)), "door": ("body", (0, 0, 0)), "warn_l": ("body", (-49, 55, ZB + 3)), "warn_r": ("body", (49, 55, ZB + 3)),
      "cam": ("body", (XR - 10, CH - 6, ZB + 4))}
R.geo("geometry.scp_site_room", RB, "geo/menu/site_room.geo.json", (16, 6))

BASE = {"floor": (136, 138, 138), "ceil": (122, 124, 126), "concrete": (104, 106, 108), "pipeyel": (200, 162, 40),
        "tooth_l": (220, 180, 30), "tooth_r": (30, 32, 34), "wall": (196, 196, 190), "walldark": (78, 84, 88), "stripe": (196, 160, 40),
        "dark": (34, 36, 38), "blast": (98, 108, 118), "steel": (138, 142, 146), "hazard": (220, 180, 30), "signdark": (40, 44, 48),
        "amber": (255, 160, 40), "yellow": (222, 186, 40), "logo": (226, 226, 220), "cabinet": (112, 118, 124), "cabinet2": (124, 130, 136),
        "machine": (40, 40, 44), "green": (60, 240, 120), "red": (210, 40, 30), "screen": (90, 200, 255), "white": (226, 226, 222),
        "water": (120, 170, 220), "blue": (60, 110, 200), "cork": (170, 120, 70), "wood": (110, 74, 44), "paper": (232, 230, 220),
        "photo": (150, 150, 140), "photo2": (120, 128, 136), "brass": (176, 140, 60), "deskwood": (124, 92, 60), "terminal": (40, 230, 150),
        "seat": (40, 42, 46), "filing": (108, 116, 104), "doorgrey": (120, 128, 134), "glass": (150, 190, 210), "exitsign": (40, 220, 110),
        "plastic": (70, 90, 120), "lightpanel": (250, 248, 238), "piperd": (180, 40, 30), "duct": (150, 154, 156), "yellowsign": (230, 200, 40)}
EMISSIVE = {"amber", "green", "red", "screen", "terminal", "exitsign", "lightpanel"}
LIGHTS = ((-56, -110), (0, -110), (56, -110), (-56, -60), (0, -60), (56, -60), (-56, -10), (0, -10), (56, -10))
def floor_light(x, z):
    d = min(((x - lx) ** 2 + (z - lz) ** 2) ** 0.5 for lx, lz in LIGHTS)
    f = 1.14 if d < 13 else 1.04 if d < 22 else 0.92 if d < 30 else 0.82   # three hard steps, no smooth gradient
    if x < XL + 3 or x > XR - 3 or z < ZB + 3: f *= 0.8                     # a dark band along the walls
    return f
def paint_room():
    # Flat, deliberate Minecraft-style pixels at 16 texels per block: base colour, one face shade, and hand-placed pattern lines. No random noise.
    img = Image.new("RGBA", (R.tw, R.th), (0, 0, 0, 0)); px = img.load()
    glow = Image.new("RGBA", (R.tw, R.th), (0, 0, 0, 0)); gx = glow.load()
    for n in R.order:
        p = R.P[n]; mat = p["mat"]; base = BASE[mat]
        for k, (fx, fy, fw, fh) in R.faces(n).items():
            for j in range(fh):
                for i in range(fw):
                    s = SHADE[k]; a = 255; c = base
                    if mat == "floor":
                        if i % 16 == 0 or j % 16 == 0: s *= 0.80                   # tile grout
                        elif ((i // 16) + (j // 16)) % 2: s *= 0.94                # checker
                        if k == "up": s *= floor_light(XR - i - 0.5, ZB + j + 0.5)  # stepped pools of light under the lamps
                    elif mat == "ceil":
                        if i % 24 == 0 or j % 24 == 0: s *= 0.84
                    elif mat == "wall":
                        if i % 32 == 0 or j % 24 == 0: s *= 0.88                   # panel seams
                    elif mat in ("piperd", "pipeyel", "steel") and k in ("up", "down") and fh > 40:
                        if j % 32 < 2: s *= 0.78                                   # pipe joints
                    elif mat == "hazard":
                        if ((i + j) // 3) % 2: c = (24, 24, 24)
                    elif mat == "blast":
                        if i % 16 == 0 or j % 20 == 0: s *= 0.82
                        elif i % 16 == 2 and j % 20 == 2: s *= 1.18                # rivets
                    elif mat == "cork":
                        if (i // 2 + j // 2) % 2: s *= 0.95
                    elif mat in ("cabinet", "cabinet2", "filing"):
                        if j % 9 == 0: s *= 0.82
                    elif mat == "deskwood":
                        if j % 4 == 0: s *= 0.92
                    elif mat == "paper":
                        if j % 2 == 0 and 1 < i < fw - 1 and 1 < j < fh - 2 and (i * 5 + j * 3) % 9 != 0: c = (96, 96, 102)   # typed lines
                    elif mat in ("photo", "photo2"):
                        if i in (0, fw - 1) or j in (0, fh - 1): c = (236, 236, 230)
                        elif j < fh // 2: c = (112, 142, 172) if mat == "photo" else (150, 140, 120)
                        else: c = (86, 112, 84) if mat == "photo" else (96, 96, 104)
                    elif mat == "lightpanel":
                        if i % 7 == 0 or j % 7 == 0: s *= 0.92
                    elif mat == "duct":
                        if i % 12 == 0: s *= 0.82
                    elif mat == "machine":
                        if k == "east" and 6 < j < 11 and 3 < i < fh - 3: c = (16, 16, 18)
                    elif mat == "logo":
                        a = 0                                                      # the painted logo is added below; everything else is see-through wall
                    px[fx + i, fy + j] = tuple(clamp(c[t] * s) for t in range(3)) + (a,)
                    if mat in EMISSIVE:
                        gx[fx + i, fy + j] = tuple(clamp(c[t] * (1.0 if mat != "lightpanel" else 0.9)) for t in range(3)) + (255,)

    # ---- the Foundation logo, painted straight onto the wall: ink pixels only, no background plate
    fx, fy, fw, fh = R.faces("logo")["south"]
    cov = scp_logo.logo(fw, 8)
    for j in range(fh):
        for i in range(fw):
            if cov[j, i] > 0.5: px[fx + i, fy + j] = (28, 28, 32, 255)

    # ---- signs in Minecraft's own font. Text is placed by face pixels; scale doubles every pixel.
    def sign(n, face, text, color, shadow=None, bg=None, scale=1, x=None, y=None, glow_too=False):
        fx, fy, fw, fh = R.faces(n)[face]
        if bg is not None:
            for j in range(fh):
                for i in range(fw): px[fx + i, fy + j] = tuple(bg) + (255,)
        tw = mc_width(text, scale)
        x0 = (fw - tw) // 2 if x is None else x
        y0 = max(0, (fh - 7 * scale) // 2) if y is None else y
        for pass_color, off in (((shadow, scale),) if shadow else ()) + ((color, 0),):
            cx = x0
            for ch in text:
                g, w = mc_glyph(ch)
                for gy in range(8):
                    for gxx in range(w):
                        if g.getpixel((gxx, gy))[3] > 0:
                            for dy in range(scale):
                                for dx in range(scale):
                                    X = cx + gxx * scale + dx + (off if pass_color is shadow else 0)
                                    Y = y0 + gy * scale + dy + (off if pass_color is shadow else 0)
                                    if 0 <= X < fw and 0 <= Y < fh:
                                        px[fx + X, fy + Y] = tuple(pass_color) + (255,)
                                        if glow_too and pass_color is color: gx[fx + X, fy + Y] = tuple(pass_color) + (255,)
                cx += (w + 1) * scale
    sign("door_frame_t", "south", "SECTOR A", (240, 200, 50), shadow=(14, 14, 16), bg=(34, 36, 40))
    title = "SITE-19"
    sign("site_plate", "south", title, (232, 232, 226), shadow=(14, 14, 16), bg=(34, 36, 40))
    sign("exit_sign", "west", "EXIT", (236, 255, 236), shadow=(10, 70, 30), bg=(26, 150, 70), glow_too=True)
    sign("plaque", "south", "ZULU 9-A", (52, 38, 12), shadow=(214, 178, 96), bg=(176, 140, 60))
    sign("door_l", "south", "B2", (240, 200, 50), shadow=(14, 14, 16), scale=2, x=5, y=38)
    img.save(os.path.join(RES, "textures", "menu", "site_room.png"))
    glow.save(os.path.join(RES, "textures", "menu", "site_room_glowmask.png"))
paint_room()

write_anims("animations/menu/site_room.animation.json", {
    "animation.site_room.idle": {"loop": True, "animation_length": 4, "bones": {
        # the two door lamps pulse in place (their pivots are at their own centres)
        "warn_l": {"scale": kf((0, [1, 1, 1]), (1, [0.55, 0.55, 0.55]), (2, [1, 1, 1]), (3, [0.55, 0.55, 0.55]), (4, [1, 1, 1]))},
        "warn_r": {"scale": kf((0, [0.55, 0.55, 0.55]), (1, [1, 1, 1]), (2, [0.55, 0.55, 0.55]), (3, [1, 1, 1]), (4, [0.55, 0.55, 0.55]))},
        "cam": {"rotation": kf((0, [0, -25, 0]), (1.5, [0, 25, 0]), (2, [0, 25, 0]), (3.5, [0, -25, 0]), (4, [0, -25, 0]))}}}})
print("room ok:", len(R.P), "parts; SITE-19 width", mc_width("SITE-19"), "ZULU 9-A width", mc_width("ZULU 9-A"), "EXIT", mc_width("EXIT"), "SECTOR A", mc_width("SECTOR A"))

# ====================================================================== scientists
# Real Minecraft player proportions and the standard 64x64 skin layout (box UV), one texel per model unit, so they read as
# Minecraft characters. Skins are flat, hand-placed pixel art: base colours plus deliberate 2-3 tone shading, no noise.
SKIN_PARTS = {   # name: (u, v, w, h, d)
    "head": (0, 0, 8, 8, 8), "hat": (32, 0, 8, 8, 8), "body": (16, 16, 8, 12, 4), "jacket": (16, 32, 8, 12, 4),
    "arm_r": (40, 16, 4, 12, 4), "sleeve_r": (40, 32, 4, 12, 4), "arm_l": (32, 48, 4, 12, 4), "sleeve_l": (48, 48, 4, 12, 4),
    "leg_r": (0, 16, 4, 12, 4), "pants_r": (0, 32, 4, 12, 4), "leg_l": (16, 48, 4, 12, 4), "pants_l": (0, 48, 4, 12, 4)}
PATCH = {"cup": (0, 0), "lid": (1, 0), "board": (2, 0), "paper": (3, 0), "bun": (4, 0), "clipm": (5, 0)}   # flat 1x1 colours in an unused corner

def skin_faces(part):
    u, v, w, h, d = SKIN_PARTS[part]
    return {"top": (u + d, v, w, d), "bottom": (u + d + w, v, w, d), "right": (u, v + d, d, h), "front": (u + d, v + d, w, h),
            "left": (u + d + w, v + d, d, h), "back": (u + 2 * d + w, v + d, w, h)}

def sci_geo():
    def cube(o, s, uv, inflate=0.0):
        c = {"origin": list(o), "size": list(s), "uv": list(uv)}
        if inflate: c["inflate"] = inflate
        return c
    def patch_cube(o, s, key):
        px, py = PATCH[key]
        return {"origin": list(o), "size": list(s), "uv": {f: {"uv": [px, py], "uv_size": [1, 1]} for f in ("north", "south", "east", "west", "up", "down")}}
    bones = [
        {"name": "root", "pivot": [0, 0, 0]},
        {"name": "body", "parent": "root", "pivot": [0, 24, 0], "cubes": [cube((-4, 12, -2), (8, 12, 4), (16, 16)), cube((-4, 12, -2), (8, 12, 4), (16, 32), 0.25)]},
        {"name": "head", "parent": "body", "pivot": [0, 24, 0], "cubes": [cube((-4, 24, -4), (8, 8, 8), (0, 0)), cube((-4, 24, -4), (8, 8, 8), (32, 0), 0.5),
                                                                         patch_cube((-1.5, 28.5, 4.4), (3, 3, 2), "bun")]},
        {"name": "arm_r", "parent": "body", "pivot": [-5, 22, 0], "cubes": [cube((-8, 12, -2), (4, 12, 4), (40, 16)), cube((-8, 12, -2), (4, 12, 4), (40, 32), 0.25)]},
        {"name": "arm_l", "parent": "body", "pivot": [5, 22, 0], "cubes": [cube((4, 12, -2), (4, 12, 4), (32, 48)), cube((4, 12, -2), (4, 12, 4), (48, 48), 0.25)]},
        {"name": "leg_r", "parent": "root", "pivot": [-1.9, 12, 0], "cubes": [cube((-3.9, 0, -2), (4, 12, 4), (0, 16)), cube((-3.9, 0, -2), (4, 12, 4), (0, 32), 0.25)]},
        {"name": "leg_l", "parent": "root", "pivot": [1.9, 12, 0], "cubes": [cube((-0.1, 0, -2), (4, 12, 4), (16, 48)), cube((-0.1, 0, -2), (4, 12, 4), (0, 48), 0.25)]},
        {"name": "cup", "parent": "arm_r", "pivot": [-6, 12, -2], "cubes": [patch_cube((-7, 10, -4.5), (2, 3, 2), "cup"), patch_cube((-7.2, 13, -4.7), (2.4, 0.6, 2.4), "lid")]},
        {"name": "clip", "parent": "arm_l", "pivot": [6, 12, 0], "cubes": [patch_cube((8.2, 6, -4), (0.6, 8, 6), "board"), patch_cube((8.8, 6.6, -3.4), (0.1, 6.6, 4.8), "paper"),
                                                                          patch_cube((8.8, 12.6, -2), (0.3, 0.8, 2), "clipm")]},
    ]
    g = {"format_version": "1.12.0", "minecraft:geometry": [{"description": {"identifier": "geometry.scp_scientist", "texture_width": 64, "texture_height": 64,
         "visible_bounds_width": 2, "visible_bounds_height": 3, "visible_bounds_offset": [0, 1.5, 0]}, "bones": bones}]}
    with open(os.path.join(RES, "geo/menu/scientist.geo.json"), "w") as f: json.dump(g, f, separators=(",", ":"))
sci_geo()

COAT, COAT_S, COAT_D = (236, 236, 230), (212, 213, 208), (182, 184, 182)   # lab coat: white, side shade, seam/fold
SCI = {
 # a: brown side-parted hair, glasses, blue shirt, red tie
 "a": dict(skin=(226, 183, 146), hair=(96, 62, 36), style="part", eyes=(58, 92, 130), shirt=(132, 166, 204), tie=(150, 34, 40),
           trousers=(52, 56, 66), shoes=(34, 30, 28), glasses=(30, 30, 34), beard=False),
 # b: dark skin, black hair in a bun, cream shirt, no tie
 "b": dict(skin=(140, 96, 68), hair=(26, 22, 24), style="bun", eyes=(48, 32, 22), shirt=(222, 214, 190), tie=None,
           trousers=(40, 42, 52), shoes=(60, 40, 30), glasses=None, beard=False),
 # c: older, grey receding hair, grey beard, glasses, green shirt, navy tie
 "c": dict(skin=(232, 196, 166), hair=(170, 170, 166), style="bald", eyes=(70, 90, 70), shirt=(150, 176, 140), tie=(40, 58, 110),
           trousers=(84, 74, 62), shoes=(30, 28, 28), glasses=(70, 54, 40), beard=True),
}

def paint_sci(key):
    V = SCI[key]
    img = Image.new("RGBA", (64, 64), (0, 0, 0, 0)); px = img.load()
    def fill(part, face, x0, y0, w, h, c):
        fx, fy, fw, fh = skin_faces(part)[face]
        for j in range(max(0, y0), min(fh, y0 + h)):
            for i in range(max(0, x0), min(fw, x0 + w)):
                px[fx + i, fy + j] = (tuple(c) + (255,)) if c is not None else (0, 0, 0, 0)
    def dot(part, face, x, y, c): fill(part, face, x, y, 1, 1, c)
    def whole(part, c, side=0.9, bottom_row=None):
        for f in ("top", "bottom", "right", "front", "left", "back"):
            fx, fy, fw, fh = skin_faces(part)[f]
            cc = mul(c, side) if f in ("left", "right") else mul(c, 0.8) if f == "bottom" else c
            fill(part, f, 0, 0, fw, fh, cc)
    sk, hr = V["skin"], V["hair"]
    sk_s, hr_s, hr_h = mul(sk, 0.88), mul(hr, 0.8), mul(hr, 1.18)

    # ---------------- head
    whole("head", sk, 0.94)
    fill("head", "top", 0, 0, 8, 8, hr)
    if V["style"] == "bald":   # receding: hair only round the back and sides, scalp on top with a few strands
        fill("head", "top", 0, 0, 8, 8, mul(sk, 0.96)); fill("head", "top", 0, 5, 8, 3, hr); fill("head", "top", 0, 0, 1, 8, hr); fill("head", "top", 7, 0, 1, 8, hr)
        for f in ("left", "right"): fill("head", f, 0, 1, 8, 4, hr); fill("head", f, 0, 0, 2, 1, hr)
        fill("head", "back", 0, 0, 8, 6, hr); fill("head", "back", 0, 6, 8, 1, hr_s)
    else:
        for f in ("left", "right"): fill("head", f, 0, 0, 8, 3, hr); fill("head", f, 0, 3, 3 if f == "right" else 8, 1, hr)
        fill("head", "back", 0, 0, 8, 7, hr); fill("head", "back", 0, 7, 8, 1, hr_s)
        fill("head", "front", 0, 0, 8, 2, hr)
        if V["style"] == "part": fill("head", "front", 0, 2, 3, 1, hr); fill("head", "front", 5, 0, 1, 1, hr_h); fill("head", "top", 5, 0, 1, 8, hr_h)
        if V["style"] == "bun": fill("head", "front", 0, 2, 1, 1, hr); fill("head", "front", 7, 2, 1, 1, hr); fill("head", "front", 3, 1, 2, 1, hr_h)
    # face: brows, eyes (white + iris), nose shade, mouth
    brow = mul(hr, 0.85) if V["style"] != "bald" else mul(hr, 0.7)
    fill("head", "front", 1, 3, 2, 1, brow); fill("head", "front", 5, 3, 2, 1, brow)
    dot("head", "front", 1, 4, (244, 244, 240)); dot("head", "front", 2, 4, V["eyes"])
    dot("head", "front", 5, 4, V["eyes"]); dot("head", "front", 6, 4, (244, 244, 240))
    fill("head", "front", 3, 5, 2, 1, sk_s)
    fill("head", "front", 3, 6, 2, 1, mul(sk, 0.7))
    fill("head", "front", 0, 7, 8, 1, mul(sk, 0.92))   # chin shadow line
    if V["beard"]:
        fill("head", "front", 1, 6, 6, 2, hr); fill("head", "front", 0, 5, 1, 3, hr); fill("head", "front", 7, 5, 1, 3, hr)
        fill("head", "front", 3, 6, 2, 1, mul(sk, 0.62))   # mouth showing through
        fill("head", "front", 2, 5, 4, 1, hr)               # moustache
        fill("head", "front", 3, 5, 2, 1, hr_s)
        fill("head", "right", 0, 5, 3, 3, hr); fill("head", "left", 5, 5, 3, 3, hr)
        fill("head", "bottom", 0, 0, 8, 4, hr_s)
    # glasses on the hat layer: frames round each eye, a bridge, arms back over the ears
    if V["glasses"]:
        g = V["glasses"]
        for x0 in (1, 5): fill("hat", "front", x0, 3, 2, 1, g); fill("hat", "front", x0, 5, 2, 1, g)
        for x in (0, 3, 4, 7): dot("hat", "front", x, 4, g)
        fill("hat", "right", 4, 4, 4, 1, g); fill("hat", "left", 0, 4, 4, 1, g)
        # faint lens glint
        dot("hat", "front", 1, 4, None)

    # ---------------- shirt, tie, trousers, shoes (base layer)
    whole("body", V["shirt"], 0.9)
    fill("body", "front", 2, 0, 4, 1, mul(V["shirt"], 1.08))     # collar
    if V["tie"]:
        fill("body", "front", 3, 1, 2, 1, mul(V["tie"], 0.8)); fill("body", "front", 3, 2, 2, 6, V["tie"]); dot("body", "front", 4, 2, mul(V["tie"], 1.2))
    fill("body", "front", 0, 10, 8, 1, (34, 30, 28)); dot("body", "front", 3, 10, (180, 160, 90))   # belt + buckle
    fill("body", "front", 0, 11, 8, 1, V["trousers"])
    for leg in ("leg_r", "leg_l"):
        whole(leg, V["trousers"], 0.88)
        for f in ("front", "back", "left", "right"):
            fill(leg, f, 0, 10, 4, 1, V["shoes"]); fill(leg, f, 0, 11, 4, 1, mul(V["shoes"], 0.7))
        fill(leg, "front", 0, 10, 4, 1, mul(V["shoes"], 1.25))   # toe cap catches the light
        fill(leg, "bottom", 0, 0, 4, 4, mul(V["shoes"], 0.6))
        fill(leg, "front", 1 if leg == "leg_r" else 2, 5, 1, 5, mul(V["trousers"], 0.85))   # crease
    for arm in ("arm_r", "arm_l"):
        whole(arm, V["shirt"], 0.9)
        for f in ("front", "back", "left", "right"): fill(arm, f, 0, 10, 4, 2, sk if f != "back" else sk_s)
        fill(arm, "bottom", 0, 0, 4, 4, sk_s)

    # ---------------- lab coat (overlay layer): body, sleeves to the wrist, tails over the thighs
    for f in ("top", "front", "back", "left", "right", "bottom"):
        fw, fh = skin_faces("jacket")[f][2:]
        fill("jacket", f, 0, 0, fw, fh, COAT_S if f in ("left", "right") else COAT)
    fill("jacket", "bottom", 0, 0, 8, 4, None); fill("jacket", "top", 2, 0, 4, 4, None)   # open neck and hem
    # open front with lapels: shirt and tie show in a V, coat closes from row 6
    for row, (a, b2) in enumerate([(2, 6), (2, 6), (3, 5), (3, 5), (3, 5), (3, 5)]): fill("jacket", "front", a, row, b2 - a, 1, None)
    fill("jacket", "front", 1, 0, 1, 1, COAT_D); fill("jacket", "front", 6, 0, 1, 1, COAT_D)          # collar tips
    for row in range(2, 6): dot("jacket", "front", 2, row, COAT_D); dot("jacket", "front", 5, row, COAT_D)  # lapel edges
    fill("jacket", "front", 3, 6, 1, 6, COAT_D)                                                     # button line
    dot("jacket", "front", 4, 7, (150, 152, 150)); dot("jacket", "front", 4, 9, (150, 152, 150))   # buttons
    fill("jacket", "front", 0, 7, 2, 1, COAT_D); dot("jacket", "front", 0, 8, COAT_D); dot("jacket", "front", 1, 8, COAT_D)  # pocket
    dot("jacket", "front", 1, 6, (40, 70, 170))                                                     # pen in the pocket
    fill("jacket", "front", 6, 3, 2, 1, (196, 50, 40)); fill("jacket", "front", 6, 4, 2, 1, (238, 238, 236))  # ID badge
    dot("jacket", "front", 6, 4, (120, 140, 160))
    fill("jacket", "back", 3, 4, 2, 8, COAT_S); fill("jacket", "back", 0, 10, 8, 1, COAT_S); fill("jacket", "back", 0, 0, 8, 1, COAT_S)
    fill("jacket", "front", 0, 11, 8, 1, COAT_S)
    for sl in ("sleeve_r", "sleeve_l"):
        for f in ("front", "back", "left", "right"):
            fill(sl, f, 0, 0, 4, 10, COAT_S if f in ("left", "right") else COAT); fill(sl, f, 0, 9, 4, 1, COAT_D)   # cuff
        fill(sl, "top", 0, 0, 4, 4, COAT)
        fill(sl, "front", 0, 4, 4, 1, COAT_S); fill(sl, "back", 1, 2, 1, 6, COAT_S)   # elbow fold
    for pl in ("pants_r", "pants_l"):
        for f in ("front", "back", "left", "right"):
            fill(pl, f, 0, 0, 4, 5, COAT_S if f in ("left", "right") else COAT); fill(pl, f, 0, 4, 4, 1, COAT_D)   # hem
    # the coat is open below the last button: the inside edges of the tails part
    fill("pants_r", "front", 3, 0, 1, 5, None); fill("pants_l", "front", 0, 0, 1, 5, None)
    fill("pants_r", "front", 2, 0, 1, 5, COAT_S); fill("pants_l", "front", 1, 0, 1, 5, COAT_S)

    # ---------------- prop colours
    pal = {"cup": (238, 236, 228), "lid": (44, 40, 38), "board": (124, 86, 52), "paper": (240, 240, 234), "bun": hr if V["style"] == "bun" else None, "clipm": (170, 170, 176)}
    for k, (x, y) in PATCH.items(): px[x, y] = (tuple(pal[k]) + (255,)) if pal[k] else (0, 0, 0, 0)
    img.save(os.path.join(RES, "textures", "menu", f"scientist_{key}.png"))
for k in SCI: paint_sci(k)

def walk(length=1.0, a=30):
    h = length / 2
    return {"loop": True, "animation_length": length, "bones": {
        "leg_r": {"rotation": kf((0, [a, 0, 0]), (h, [-a, 0, 0]), (length, [a, 0, 0]))},
        "leg_l": {"rotation": kf((0, [-a, 0, 0]), (h, [a, 0, 0]), (length, [-a, 0, 0]))},
        "arm_r": {"rotation": kf((0, [-a * 0.8, 0, 0]), (h, [a * 0.8, 0, 0]), (length, [-a * 0.8, 0, 0]))},
        "arm_l": {"rotation": kf((0, [-38, 0, -6]), (h, [-34, 0, -6]), (length, [-38, 0, -6]))},   # clipboard held up to read
        "head": {"rotation": kf((0, [8, 0, 0]), (length, [8, 0, 0]))},                            # glancing down at it
        "root": {"position": kf((0, [0, 0, 0]), (h / 2, [0, 0.4, 0]), (h, [0, 0, 0]), (h * 1.5, [0, 0.4, 0]), (length, [0, 0, 0]))},
        "cup": {"scale": [0, 0, 0]}}}
def idle(length=6.0):
    return {"loop": True, "animation_length": length, "bones": {
        "body": {"rotation": kf((0, [0, 0, 0]), (length / 2, [1, 0, 0]), (length, [0, 0, 0]))},
        "head": {"rotation": kf((0, [0, 0, 0]), (1.5, [0, 20, 0]), (3, [6, 20, 0]), (4.5, [0, -10, 0]), (length, [0, 0, 0]))},
        "arm_r": {"rotation": kf((0, [0, 0, 3]), (length / 2, [-3, 0, 4]), (length, [0, 0, 3]))},
        "arm_l": {"rotation": kf((0, [0, 0, -3]), (length / 2, [-3, 0, -4]), (length, [0, 0, -3]))},
        "clip": {"scale": [0, 0, 0]}, "cup": {"scale": [0, 0, 0]}}}
def drink(length=7.0):
    hold, up = [-40, -14, 0], [-112, -26, 0]
    return {"loop": True, "animation_length": length, "bones": {
        "arm_r": {"rotation": kf((0, hold), (2.0, hold), (2.6, up), (3.8, up), (4.4, hold), (length, hold))},
        "head": {"rotation": kf((0, [0, 8, 0]), (2.6, [-14, 0, 0]), (3.8, [-14, 0, 0]), (4.6, [0, 14, 0]), (length, [0, 8, 0]))},
        "body": {"rotation": kf((0, [0, 0, 0]), (length / 2, [1, 0, 0]), (length, [0, 0, 0]))},
        "arm_l": {"rotation": [2, 0, -3]}, "clip": {"scale": [0, 0, 0]}}}
def talk(length=5.0):
    return {"loop": True, "animation_length": length, "bones": {
        "arm_l": {"rotation": kf((0, [-24, 12, -8]), (0.8, [-46, 22, -10]), (1.4, [-28, 4, -8]), (2.4, [-52, 26, -12]), (3.2, [-24, 12, -8]), (length, [-24, 12, -8]))},
        "arm_r": {"rotation": [-40, -14, 0]},
        "head": {"rotation": kf((0, [0, -6, 0]), (1.2, [4, -10, 0]), (2.5, [0, -2, 0]), (3.8, [3, -12, 0]), (length, [0, -6, 0]))},
        "body": {"rotation": kf((0, [0, -4, 0]), (2.5, [1, -2, 0]), (length, [0, -4, 0]))},
        "clip": {"scale": [0, 0, 0]}}}
write_anims("animations/menu/scientist.animation.json", {
    "animation.scientist.walk": walk(), "animation.scientist.idle": idle(), "animation.scientist.drink": drink(), "animation.scientist.talk": talk()})
print("scientist ok: minecraft player model, 64x64 skins")

# ====================================================================== SCP-999: a large, soft, orange gelatinous mass with a cute face
Q = Model(512, 512, 999)
q = Q.B
q("base", "body", (-10, 0, -10), (10, 4, 10), "goo")
q("base_x", "body", (-11.5, 0, -7), (11.5, 3.4, 7), "goo")
q("base_z", "body", (-7, 0, -11.5), (7, 3.4, 11.5), "goo")
q("mid", "body", (-8.6, 4, -8.6), (8.6, 9, 8.6), "goo")
q("mid_x", "body", (-9.6, 4, -6), (9.6, 8, 6), "goo")
q("mid_z", "body", (-6, 4, -9.6), (6, 8, 9.6), "goo")
q("base_o", "body", (-9.4, 0, -9.4), (9.4, 3.8, 9.4), "goo", ry=45)
q("mid_o", "body", (-7.6, 4, -7.6), (7.6, 8.6, 7.6), "goo", ry=45)
q("top", "top", (-6.4, 9, -6.4), (6.4, 12.4, 6.4), "goo")
q("top_o", "top", (-5.6, 9, -5.6), (5.6, 12.2, 5.6), "goo", ry=45)
q("cap", "top", (-3.8, 12.4, -3.8), (3.8, 14, 3.8), "goo")
q("pod_l", "pod_l", (8, 0, -3), (13, 3, 2), "goo")
q("pod_r", "pod_r", (-13, 0, -1), (-8, 2.6, 4), "goo")
# the face: a thin plate on the front of the middle layer (front = -z), painted with big shiny eyes, blush and a smile
q("face", "body", (-5.6, 4.2, -10.2), (5.6, 8.6, -9.6), "face")
Q.pack(2)
QB = {"root": (None, (0, 0, 0)), "body": ("root", (0, 0, 0)), "top": ("body", (0, 9, 0)), "pod_l": ("body", (9, 0, 0)), "pod_r": ("body", (-9, 0, 0))}
Q.geo("geometry.scp_999", QB, "geo/menu/scp999.geo.json", (2, 2))
def paint_999():
    img = Image.new("RGBA", (Q.tw, Q.th), (0, 0, 0, 0)); px = img.load()
    GOO, GOO_HI, GOO_LO, DARK = (250, 150, 40), (255, 188, 84), (224, 120, 28), (58, 26, 12)
    for n in Q.order:
        mat = Q.P[n]["mat"]
        for k, (fx, fy, fw, fh) in Q.faces(n).items():
            for j in range(fh):
                for i in range(fw):
                    t = j / max(1, fh - 1)
                    c = GOO if mat == "goo" else GOO_HI
                    # three clean bands, lighter on top and darker towards the floor, plus a flat shade per direction
                    band = 1.10 if t < 0.34 else (1.0 if t < 0.72 else 0.88)
                    s = (1.12 if k == "up" else SHADE[k] * band)
                    px[fx + i, fy + j] = tuple(clamp(c[x] * s) for x in range(3)) + (255,)
    # shiny highlight dabs on the top, placed by hand
    for n in ("top", "cap"):
        fx, fy, fw, fh = Q.faces(n)["up"]
        for (x, y, w, h) in ((fw // 5, fh // 4, max(2, fw // 6), 2), (fw // 5, fh // 4 + 3, 2, max(2, fh // 8))):
            for j in range(h):
                for i in range(w):
                    if 0 <= x + i < fw and 0 <= y + j < fh: px[fx + x + i, fy + y + j] = (255, 232, 170, 255)
    # ---- the face (front of the plate), 22 x 8 texels
    fx, fy, fw, fh = Q.faces("face")["north"]
    def dot(x, y, c):
        if 0 <= x < fw and 0 <= y < fh: px[fx + x, fy + y] = tuple(c) + (255,)
    def rect(x, y, w, h, c):
        for j in range(h):
            for i in range(w): dot(x + i, y + j, c)
    cx = fw // 2
    for ex in (cx - 6, cx + 3):                       # eyes: tall dark ovals with two shine pixels
        rect(ex, 1, 3, 4, DARK); dot(ex, 1, GOO_HI); dot(ex + 2, 1, GOO_HI); dot(ex, 4, DARK)
        dot(ex + 2, 2, (255, 255, 255))
        dot(ex, 2, (255, 255, 255))
    for bx in (cx - 9, cx + 6):                       # rosy cheeks
        rect(bx, 5, 3, 2, (255, 112, 96))
    for x, y in ((cx - 2, 5), (cx - 1, 6), (cx, 6), (cx + 1, 6), (cx + 2, 5)):   # smile
        dot(x, y, DARK)
    img.save(os.path.join(RES, "textures", "menu", "scp999.png"))
paint_999()
def sq(t, s): return (t, [1 + s * 0.6, 1 - s, 1 + s * 0.6])
write_anims("animations/menu/scp999.animation.json", {
    "animation.scp999.idle": {"loop": True, "animation_length": 3, "bones": {
        "body": {"scale": kf(sq(0, 0), sq(1.5, 0.06), sq(3, 0))},
        "top": {"rotation": kf((0, [0, 0, 0]), (1, [3, 0, 2]), (2, [-2, 0, -3]), (3, [0, 0, 0]))},
        "pod_l": {"rotation": kf((0, [0, 0, 0]), (1.5, [0, 20, 0]), (3, [0, 0, 0]))}}},
    "animation.scp999.crawl": {"loop": True, "animation_length": 0.9, "bones": {
        "body": {"scale": kf(sq(0, 0.14), sq(0.3, -0.12), sq(0.6, 0.06), sq(0.9, 0.14))},
        "root": {"position": kf((0, [0, 0, 0]), (0.3, [0, 1.2, 0]), (0.6, [0, 0, 0]), (0.9, [0, 0, 0]))},
        "top": {"rotation": kf((0, [6, 0, 0]), (0.45, [-8, 0, 0]), (0.9, [6, 0, 0]))},
        "pod_l": {"rotation": kf((0, [0, -20, 0]), (0.45, [0, 20, 0]), (0.9, [0, -20, 0]))},
        "pod_r": {"rotation": kf((0, [0, 20, 0]), (0.45, [0, -20, 0]), (0.9, [0, 20, 0]))}}},
    "animation.scp999.happy": {"loop": True, "animation_length": 0.8, "bones": {
        "body": {"scale": kf(sq(0, 0.2), sq(0.2, -0.25), sq(0.4, 0.1), sq(0.6, -0.1), sq(0.8, 0.2))},
        "root": {"position": kf((0, [0, 0, 0]), (0.2, [0, 4, 0]), (0.4, [0, 0, 0]), (0.6, [0, 2, 0]), (0.8, [0, 0, 0]))}}},
})
print("scp-999 ok:", len(Q.P), "parts, with face")
