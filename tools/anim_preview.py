# Poses a Bedrock/GeckoLib model with an animation and renders a contact sheet, so animations can be judged without running the game.
# Usage: python anim_preview.py geo.json texture.png anim.json "animation.name" out.png [frames=6] [side|front|three]
# Conventions (checked against in-game results): x rotation is negated (negative = limb swings forward, towards -z), y and z are standard.
import json, sys, math, os
import numpy as np
from PIL import Image

geo = json.load(open(sys.argv[1])); tex = np.array(Image.open(sys.argv[2]).convert("RGBA"))
anims = json.load(open(sys.argv[3]))["animations"]; name = sys.argv[4]; out = sys.argv[5]
NF = int(sys.argv[6]) if len(sys.argv) > 6 else 6
VIEW = sys.argv[7] if len(sys.argv) > 7 else "side"
A = anims[name]; LEN = A["animation_length"]; LOOP = A.get("loop", False)
G = geo["minecraft:geometry"][0]; TWd = G["description"]["texture_width"]; H_, W_ = tex.shape[:2]; sc_u = W_ / TWd
bones = {b["name"]: b for b in G["bones"]}

def key_value(ch, t):
    """ch: [x,y,z] or {time: [x,y,z] | {"post"/"pre": [...]}}"""
    if ch is None: return np.zeros(3)
    if isinstance(ch, list): return np.array(ch, float)
    ks = sorted((float(k), v) for k, v in ch.items())
    def val(v): return np.array(v["post"] if isinstance(v, dict) and "post" in v else (v["pre"] if isinstance(v, dict) else v), float)
    if t <= ks[0][0]: return val(ks[0][1])
    for (t0, v0), (t1, v1) in zip(ks, ks[1:]):
        if t0 <= t <= t1:
            f = (t - t0) / max(1e-9, t1 - t0); return val(v0) * (1 - f) + val(v1) * f
    return val(ks[-1][1])

def Rx(a): c, s = math.cos(a), math.sin(a); return np.array([[1, 0, 0], [0, c, -s], [0, s, c]])
def Ry(a): c, s = math.cos(a), math.sin(a); return np.array([[c, 0, s], [0, 1, 0], [-s, 0, c]])
def Rz(a): c, s = math.cos(a), math.sin(a); return np.array([[c, -s, 0], [s, c, 0], [0, 0, 1]])

def bone_world(bn, t, cache):
    if bn in cache: return cache[bn]
    b = bones[bn]; par = b.get("parent"); piv = np.array(b["pivot"], float)
    pm, pt = (np.eye(3), np.zeros(3)) if not par else bone_world(par, t, cache)
    anim = A["bones"].get(bn, {})
    rot = key_value(anim.get("rotation"), t); pos = key_value(anim.get("position"), t)
    R = Rz(math.radians(rot[2])) @ Ry(math.radians(rot[1])) @ Rx(math.radians(-rot[0]))
    # point p (model space): p' = parent(p) with this bone rotating about its pivot and moving by pos
    # world(p) = pm @ (R @ (p - piv) + piv + pos) + pt
    M = pm @ R; T = pm @ (piv + np.array([pos[0], pos[1], pos[2]]) - R @ piv) + pt
    cache[bn] = (M, T); return cache[bn]

def cube_rot(c):
    r = c.get("rotation")
    if not r: return None, None
    piv = np.array(c.get("pivot", [0, 0, 0]), float)
    return Rz(math.radians(r[2])) @ Ry(math.radians(-r[1])) @ Rx(math.radians(-r[0])), piv

def faces_of(c):
    x0, y0, z0 = c["origin"]; sx, sy, sz = c["size"]; x1, y1, z1 = x0 + sx, y0 + sy, z0 + sz; uv = c["uv"]
    f = {"north": [(x1, y1, z0), (x0, y1, z0), (x1, y0, z0), (x0, y0, z0)], "south": [(x0, y1, z1), (x1, y1, z1), (x0, y0, z1), (x1, y0, z1)],
         "east": [(x1, y1, z1), (x1, y1, z0), (x1, y0, z1), (x1, y0, z0)], "west": [(x0, y1, z0), (x0, y1, z1), (x0, y0, z0), (x0, y0, z1)],
         "up": [(x1, y1, z0), (x0, y1, z0), (x1, y1, z1), (x0, y1, z1)], "down": [(x1, y0, z1), (x0, y0, z1), (x1, y0, z0), (x0, y0, z0)]}
    nrm = {"north": (0, 0, -1), "south": (0, 0, 1), "east": (1, 0, 0), "west": (-1, 0, 0), "up": (0, 1, 0), "down": (0, -1, 0)}
    CR, cp = cube_rot(c)
    for k, corners in f.items():
        u, v = uv[k]["uv"]; w, h = uv[k]["uv_size"]
        if h < 0: v, h = v + h, -h; corners = [corners[2], corners[3], corners[0], corners[1]]
        n = np.array(nrm[k], float)
        if CR is not None:
            corners = [tuple(CR @ (np.array(p, float) - cp) + cp) for p in corners]; n = CR @ n
        yield tuple(n), corners, (u, v, w, h)

def render(t, cam_dir, W=int(os.environ.get("W", 420)), H=int(os.environ.get("H", 520)), fov=30, dist=95, target=(0, 22, 0), bg=(40, 44, 52)):
    cache = {}; tris = []
    fwd = -np.array(cam_dir, float); fwd /= np.linalg.norm(fwd); up = (0, 1, 0)
    right = np.cross(fwd, up); right /= np.linalg.norm(right); upv = np.cross(right, fwd)
    eye = np.array(target, float) - fwd * dist; f = 0.5 * H / math.tan(math.radians(fov) / 2)
    if os.environ.get("EYE"):
        eye = np.array([float(v) for v in os.environ["EYE"].split(",")]); look = np.array([float(v) for v in os.environ["LOOK"].split(",")])
        fwd = look - eye; fwd /= np.linalg.norm(fwd); right = np.cross(fwd, up); right /= np.linalg.norm(right); upv = np.cross(right, fwd)
        f = 0.5 * H / math.tan(math.radians(float(os.environ.get("FOV", 70))) / 2)
    def proj(p):
        v = p - eye; x, y, z = v @ right, v @ upv, v @ fwd
        return np.array([W / 2 + f * x / z, H / 2 - f * y / z, z])
    hide = set(filter(None, os.environ.get("HIDE", "").split(",")))
    for bn, b in bones.items():
        if bn in hide: continue
        M, T = bone_world(bn, t, cache)
        for c in b.get("cubes", []):
            for nrm, corners, (u, v, w, h) in faces_of(c):
                wc = [M @ np.array(p, float) + T for p in corners]; n = M @ np.array(nrm, float)
                ctr = sum(wc) / 4
                if np.dot(n, eye - ctr) <= 0: continue
                P = [proj(p) for p in wc]
                if min(p[2] for p in P) < 1: continue
                uv4 = [(u, v), (u + w, v), (u, v + h), (u + w, v + h)]
                shade = 0.65 + 0.35 * max(0.0, np.dot(n / (np.linalg.norm(n) + 1e-9), np.array([0.4, 0.8, -0.5]) / 1.02))
                tris.append((P[0], P[1], P[2], uv4[0], uv4[1], uv4[2], shade)); tris.append((P[1], P[3], P[2], uv4[1], uv4[3], uv4[2], shade))
    img = np.zeros((H, W, 3), np.uint8); img[:] = bg; zb = np.full((H, W), 1e18)
    for a, b2, c_, ta, tb, tc, sh in tris:
        xs = [a[0], b2[0], c_[0]]; ys = [a[1], b2[1], c_[1]]
        x0, x1 = int(max(0, min(xs))), int(min(W - 1, max(xs) + 1)); y0, y1 = int(max(0, min(ys))), int(min(H - 1, max(ys) + 1))
        if x1 <= x0 or y1 <= y0: continue
        gx, gy = np.meshgrid(np.arange(x0, x1 + 1) + 0.5, np.arange(y0, y1 + 1) + 0.5)
        d = (b2[1] - c_[1]) * (a[0] - c_[0]) + (c_[0] - b2[0]) * (a[1] - c_[1])
        if abs(d) < 1e-9: continue
        l1 = ((b2[1] - c_[1]) * (gx - c_[0]) + (c_[0] - b2[0]) * (gy - c_[1])) / d
        l2 = ((c_[1] - a[1]) * (gx - c_[0]) + (a[0] - c_[0]) * (gy - c_[1])) / d
        l3 = 1 - l1 - l2; m = (l1 >= -1e-6) & (l2 >= -1e-6) & (l3 >= -1e-6)
        if not m.any(): continue
        iw = l1 / a[2] + l2 / b2[2] + l3 / c_[2]; z = 1 / np.where(iw == 0, 1e-9, iw)
        uu = (l1 * ta[0] / a[2] + l2 * tb[0] / b2[2] + l3 * tc[0] / c_[2]) * z; vv = (l1 * ta[1] / a[2] + l2 * tb[1] / b2[2] + l3 * tc[1] / c_[2]) * z
        ui = np.clip((uu * sc_u).astype(int), 0, W_ - 1); vi = np.clip((vv * sc_u).astype(int), 0, H_ - 1)
        col = tex[vi, ui]; ok = m & (z < zb[y0:y1 + 1, x0:x1 + 1]) & (col[..., 3] > 0)
        sub = zb[y0:y1 + 1, x0:x1 + 1]; sub[ok] = z[ok]
        img[y0:y1 + 1, x0:x1 + 1][ok] = (col[..., :3][ok] * sh).astype(np.uint8)
    return Image.fromarray(img)

cams = {"side": (-1, 0.25, 0.0), "front": (0.0, 0.25, -1), "three": (-0.8, 0.35, -0.8)}
cam = cams[VIEW]
tgt = (0, float(sys.argv[8]) if len(sys.argv) > 8 else 22, 0); dist = float(sys.argv[9]) if len(sys.argv) > 9 else 95
tiles = []
for i in range(NF):
    t = LEN * i / NF if LOOP else LEN * i / max(1, NF - 1)
    tiles.append(render(t, cam, target=tgt, dist=dist))
cols = min(NF, 6); rows = (NF + cols - 1) // cols
sheet = Image.new("RGB", (tiles[0].width * cols, tiles[0].height * rows))
for i, t_ in enumerate(tiles): sheet.paste(t_, ((i % cols) * t_.width, (i // cols) * t_.height))
sheet.save(out); print("saved", out, f"({name}, {LEN}s)")
