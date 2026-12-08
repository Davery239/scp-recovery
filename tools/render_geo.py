# Preview renderer: draws a Bedrock geo model with its texture from several angles (no rotated cubes supported).
# Usage: python render_geo.py geo.json texture.png out.png [bone_filter_skip ...]
import json, sys, math
import numpy as np
from PIL import Image
geo = json.load(open(sys.argv[1])); tex = np.array(Image.open(sys.argv[2]).convert("RGBA")); out = sys.argv[3]
TWd = geo["minecraft:geometry"][0]["description"]["texture_width"]
H_, W_ = tex.shape[:2]; sc_u = W_ / TWd
cubes = []
for b in geo["minecraft:geometry"][0]["bones"]:
    for c in b.get("cubes", []): cubes.append(c)

def quads(c):
    x0, y0, z0 = c["origin"]; sx, sy, sz = c["size"]; x1, y1, z1 = x0 + sx, y0 + sy, z0 + sz
    uv = c["uv"]
    # corners in texture order: top-left, top-right, bottom-left, bottom-right (seen from outside, u right, v down)
    f = {
     "north": [(x1, y1, z0), (x0, y1, z0), (x1, y0, z0), (x0, y0, z0)],
     "south": [(x0, y1, z1), (x1, y1, z1), (x0, y0, z1), (x1, y0, z1)],
     "east":  [(x1, y1, z1), (x1, y1, z0), (x1, y0, z1), (x1, y0, z0)],
     "west":  [(x0, y1, z0), (x0, y1, z1), (x0, y0, z0), (x0, y0, z1)],
     "up":    [(x1, y1, z0), (x0, y1, z0), (x1, y1, z1), (x0, y1, z1)],
     "down":  [(x1, y0, z1), (x0, y0, z1), (x1, y0, z0), (x0, y0, z0)],
    }
    for k, corners in f.items():
        u, v = uv[k]["uv"]; w, h = uv[k]["uv_size"]
        if h < 0: v, h = v + h, -h; corners = [corners[2], corners[3], corners[0], corners[1]]
        yield k, corners, (u, v, w, h)

def render(cam_dir, up, dist, W=900, H=620, fov=34, target=(0, 50, 50), bg=(34, 38, 46)):
    fwd = -np.array(cam_dir, float); fwd /= np.linalg.norm(fwd)
    right = np.cross(fwd, up); right /= np.linalg.norm(right); upv = np.cross(right, fwd)
    eye = np.array(target, float) - fwd * dist
    f = 0.5 * H / math.tan(math.radians(fov) / 2)
    img = np.zeros((H, W, 3), np.uint8); img[:] = bg
    zb = np.full((H, W), 1e18)
    def proj(p):
        v = np.array(p, float) - eye; x, y, z = v @ right, v @ upv, v @ fwd
        return np.array([W / 2 + f * x / z, H / 2 - f * y / z, z])
    tris = []
    for c in cubes:
        for k, cn, (u, v, w, h) in quads(c):
            P = [proj(p) for p in cn]
            if min(p[2] for p in P) < 1: continue
            # back-face cull using the outward normal
            nrm = {"north": (0, 0, -1), "south": (0, 0, 1), "east": (1, 0, 0), "west": (-1, 0, 0), "up": (0, 1, 0), "down": (0, -1, 0)}[k]
            centre = sum(np.array(p, float) for p in cn) / 4
            if np.dot(np.array(nrm), eye - centre) <= 0: continue
            uv4 = [(u, v), (u + w, v), (u, v + h), (u + w, v + h)]
            tris.append((P[0], P[1], P[2], uv4[0], uv4[1], uv4[2])); tris.append((P[1], P[3], P[2], uv4[1], uv4[3], uv4[2]))
    for a, b, c_, ta, tb, tc in tris:
        xs = [a[0], b[0], c_[0]]; ys = [a[1], b[1], c_[1]]
        x0, x1 = int(max(0, min(xs))), int(min(W - 1, max(xs) + 1)); y0, y1 = int(max(0, min(ys))), int(min(H - 1, max(ys) + 1))
        if x1 <= x0 or y1 <= y0: continue
        gx, gy = np.meshgrid(np.arange(x0, x1 + 1) + 0.5, np.arange(y0, y1 + 1) + 0.5)
        d = (b[1] - c_[1]) * (a[0] - c_[0]) + (c_[0] - b[0]) * (a[1] - c_[1])
        if abs(d) < 1e-9: continue
        l1 = ((b[1] - c_[1]) * (gx - c_[0]) + (c_[0] - b[0]) * (gy - c_[1])) / d
        l2 = ((c_[1] - a[1]) * (gx - c_[0]) + (a[0] - c_[0]) * (gy - c_[1])) / d
        l3 = 1 - l1 - l2
        m = (l1 >= -1e-6) & (l2 >= -1e-6) & (l3 >= -1e-6)
        if not m.any(): continue
        iw = l1 / a[2] + l2 / b[2] + l3 / c_[2]
        z = 1 / np.where(iw == 0, 1e-9, iw)
        uu = (l1 * ta[0] / a[2] + l2 * tb[0] / b[2] + l3 * tc[0] / c_[2]) * z
        vv = (l1 * ta[1] / a[2] + l2 * tb[1] / b[2] + l3 * tc[1] / c_[2]) * z
        ui = np.clip((uu * sc_u).astype(int), 0, W_ - 1); vi = np.clip((vv * sc_u).astype(int), 0, H_ - 1)
        col = tex[vi, ui]
        ok = m & (z < zb[y0:y1 + 1, x0:x1 + 1]) & (col[..., 3] > 0)
        sub = zb[y0:y1 + 1, x0:x1 + 1]; sub[ok] = z[ok]
        img[y0:y1 + 1, x0:x1 + 1][ok] = col[..., :3][ok]
    return Image.fromarray(img)

import os
views = [((0, 0.25, -1), 300), ((-1, 0.5, -0.8), 320), ((0.6, -0.9, -0.8), 320), ((0.5, 0.35, 1), 330)] if os.environ.get("VIEWS") == "2" else [((1, 0.55, -1), 330), ((1, 0.1, 0), 340), ((-1, 0.5, 1), 330), ((0.2, 1.8, -0.2), 330)]
DS = float(os.environ.get('DS', '1')); TG = tuple(float(t) for t in os.environ.get('TG', '0,50,50').split(','))
tiles = [render(v, (0, 1, 0), d * DS, target=TG) for v, d in views]
sheet = Image.new("RGB", (tiles[0].width * 2, tiles[0].height * 2))
for i, t in enumerate(tiles): sheet.paste(t, ((i % 2) * t.width, (i // 2) * t.height))
sheet.save(out); print("saved", out)
