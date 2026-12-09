# Turntable preview of a Bedrock/GeckoLib geo model with its texture: tilted cubes, tilted bones, box and per-face UVs.
# Draws the model from several angles on one sheet, with pixel-exact (nearest) texture sampling, so it looks as in game.
# Usage: python render_model.py geo.json texture.png out.png [--views 4] [--size 520] [--hide bone,bone] [--elev 18]
import json, sys, math, argparse
import numpy as np
from PIL import Image, ImageDraw

ap = argparse.ArgumentParser()
ap.add_argument("geo"); ap.add_argument("tex"); ap.add_argument("out")
ap.add_argument("--views", type=int, default=4); ap.add_argument("--size", type=int, default=520)
ap.add_argument("--hide", default=""); ap.add_argument("--elev", type=float, default=18)
ap.add_argument("--yaw0", type=float, default=35); ap.add_argument("--label", default=""); ap.add_argument("--zoom", type=float, default=1.0)
a = ap.parse_args()

g = json.load(open(a.geo))["minecraft:geometry"][0]
TW, TH = g["description"]["texture_width"], g["description"]["texture_height"]
tex = np.array(Image.open(a.tex).convert("RGBA")).astype(np.float32) / 255
H_, W_ = tex.shape[:2]; su, sv = W_ / TW, H_ / TH
hide = set(x for x in a.hide.split(",") if x)

def rot(r):
    # Bedrock euler angles in degrees; GeckoLib applies Z, then Y, then X, with X and Y flipped
    rx, ry, rz = [math.radians(v) for v in r]; rx, ry = -rx, -ry
    cx, sx, cy, sy, cz, sz = math.cos(rx), math.sin(rx), math.cos(ry), math.sin(ry), math.cos(rz), math.sin(rz)
    X = np.array([[1, 0, 0], [0, cx, -sx], [0, sx, cx]]); Y = np.array([[cy, 0, sy], [0, 1, 0], [-sy, 0, cy]])
    Z = np.array([[cz, -sz, 0], [sz, cz, 0], [0, 0, 1]])
    return Z @ Y @ X

def affine(R, pivot):
    p = np.array(pivot, float); M = np.eye(4); M[:3, :3] = R; M[:3, 3] = p - R @ p; return M

bones = {b["name"]: b for b in g["bones"]}
def bone_mat(name):
    b = bones[name]; M = affine(rot(b.get("rotation", [0, 0, 0])), b.get("pivot", [0, 0, 0]))
    return bone_mat(b["parent"]) @ M if b.get("parent") in bones else M
def hidden(name):
    while name:
        if name in hide: return True
        name = bones[name].get("parent")
    return False

tris = []   # (3 world points, 3 uv points, normal-less; face id for shading)
for b in g["bones"]:
    if hidden(b["name"]): continue
    BM = bone_mat(b["name"])
    for c in b.get("cubes", []):
        inf = c.get("inflate", 0)
        x0, y0, z0 = [o - inf for o in c["origin"]]; sx, sy, sz = c["size"]
        x1, y1, z1 = x0 + sx + 2 * inf, y0 + sy + 2 * inf, z0 + sz + 2 * inf
        CM = BM @ affine(rot(c.get("rotation", [0, 0, 0])), c.get("pivot", [0, 0, 0]))
        uv = c["uv"]
        if isinstance(uv, list):   # box UV
            u, v = uv; w, h, d = sx, sy, sz
            uv = {"east": {"uv": [u, v + d], "uv_size": [d, h]}, "north": {"uv": [u + d, v + d], "uv_size": [w, h]},
                  "west": {"uv": [u + d + w, v + d], "uv_size": [d, h]}, "south": {"uv": [u + 2 * d + w, v + d], "uv_size": [w, h]},
                  "up": {"uv": [u + d, v], "uv_size": [w, d]}, "down": {"uv": [u + d + w, v + d], "uv_size": [w, -d]}}
        F = {"north": [(x1, y1, z0), (x0, y1, z0), (x1, y0, z0), (x0, y0, z0)],
             "south": [(x0, y1, z1), (x1, y1, z1), (x0, y0, z1), (x1, y0, z1)],
             "east":  [(x1, y1, z1), (x1, y1, z0), (x1, y0, z1), (x1, y0, z0)],
             "west":  [(x0, y1, z0), (x0, y1, z1), (x0, y0, z0), (x0, y0, z1)],
             "up":    [(x1, y1, z0), (x0, y1, z0), (x1, y1, z1), (x0, y1, z1)],
             "down":  [(x1, y0, z1), (x0, y0, z1), (x1, y0, z0), (x0, y0, z0)]}
        for k, cs in F.items():
            if k not in uv: continue
            u, v = uv[k]["uv"]; w, h = uv[k]["uv_size"]
            P = [(CM @ np.array([*p, 1.0]))[:3] for p in cs]
            T = [(u, v), (u + w, v), (u, v + h), (u + w, v + h)]
            T = [(tu * su, tv * sv) for tu, tv in T]
            tris.append((P[0], P[1], P[2], T[0], T[1], T[2])); tris.append((P[1], P[3], P[2], T[1], T[3], T[2]))

pts = np.array([p for t in tris for p in t[:3]])
lo, hi = pts.min(0), pts.max(0); centre = (lo + hi) / 2; radius = np.linalg.norm(hi - lo) / 2
LIGHT = np.array([0.35, 0.85, 0.4]); LIGHT /= np.linalg.norm(LIGHT)

def view(yaw, elev, S):
    img = np.zeros((S, S, 3), np.float32); img[:] = (0.13, 0.145, 0.17)
    # soft floor gradient so silhouettes read
    img[:, :] += np.linspace(0, 0.05, S)[:, None, None]
    zb = np.full((S, S), np.inf, np.float32)
    cy, sy_, ce, se = math.cos(math.radians(yaw)), math.sin(math.radians(yaw)), math.cos(math.radians(elev)), math.sin(math.radians(elev))
    fwd = np.array([-sy_ * ce, -se, -cy * ce]); right = np.array([cy, 0, -sy_]); up = np.cross(right, fwd)
    eye = centre - fwd * radius * 3.2 / a.zoom
    f = S / 2 / math.tan(math.radians(19))
    for P0, P1, P2, T0, T1, T2 in tris:
        n = np.cross(P1 - P0, P2 - P0); nl = np.linalg.norm(n)
        if nl < 1e-9: continue
        n /= nl
        if np.dot(n, P0 - eye) > 0: continue   # back face
        shade = 0.5 + 0.5 * max(0.0, float(np.dot(n, LIGHT))) + 0.12 * max(0.0, float(np.dot(n, -fwd)))
        scr = []
        for P in (P0, P1, P2):
            d = P - eye; z = np.dot(d, fwd)
            if z < 1: break
            scr.append((S / 2 + f * np.dot(d, right) / z, S / 2 - f * np.dot(d, up) / z, z))
        if len(scr) < 3: continue
        (ax, ay, az), (bx, by, bz), (cx_, cy_, cz) = scr
        x0, x1 = int(max(0, math.floor(min(ax, bx, cx_)))), int(min(S - 1, math.ceil(max(ax, bx, cx_))))
        y0, y1 = int(max(0, math.floor(min(ay, by, cy_)))), int(min(S - 1, math.ceil(max(ay, by, cy_))))
        if x1 < x0 or y1 < y0: continue
        area = (bx - ax) * (cy_ - ay) - (cx_ - ax) * (by - ay)
        if abs(area) < 1e-9: continue
        X, Y = np.meshgrid(np.arange(x0, x1 + 1) + 0.5, np.arange(y0, y1 + 1) + 0.5)
        w0 = ((bx - X) * (cy_ - Y) - (cx_ - X) * (by - Y)) / area
        w1 = ((cx_ - X) * (ay - Y) - (ax - X) * (cy_ - Y)) / area
        w2 = 1 - w0 - w1
        m = (w0 >= -1e-4) & (w1 >= -1e-4) & (w2 >= -1e-4)
        if not m.any(): continue
        iz = w0 / az + w1 / bz + w2 / cz; z = 1 / iz
        uu = (w0 * T0[0] / az + w1 * T1[0] / bz + w2 * T2[0] / cz) * z
        vv = (w0 * T0[1] / az + w1 * T1[1] / bz + w2 * T2[1] / cz) * z
        tu = np.clip(np.floor(uu).astype(int), 0, W_ - 1); tv = np.clip(np.floor(vv).astype(int), 0, H_ - 1)
        col = tex[tv, tu]
        m &= col[..., 3] > 0.1
        sub = zb[y0:y1 + 1, x0:x1 + 1]; m &= z < sub
        if not m.any(): continue
        sub[m] = z[m]
        img[y0:y1 + 1, x0:x1 + 1][m] = col[..., :3][m] * shade
    return Image.fromarray((np.clip(img, 0, 1) * 255).astype(np.uint8))

S = a.size; n = a.views
sheet = Image.new("RGB", (S * n, S + 26), (20, 22, 26)); dr = ImageDraw.Draw(sheet)
for i in range(n):
    yaw = a.yaw0 + i * 360 / n
    sheet.paste(view(yaw, a.elev, S), (i * S, 26))
dims = (hi - lo) / 16
dr.text((8, 7), f"{a.label or a.geo.split('/')[-1]}   {len(tris)//2} faces   {dims[0]:.2f} x {dims[1]:.2f} x {dims[2]:.2f} blocks", fill=(220, 220, 220))
sheet.save(a.out)
print(a.out, "faces", len(tris) // 2, "size(blocks)", np.round(dims, 2))
