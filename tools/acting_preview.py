"""Draws soldiers exactly as the game will pose them (the Java acting engine does the posing; faces, transforms and texture mapping
follow GeckoLib), so faces and gestures can be judged without running Minecraft.
Run from mod/:  python tools/acting_preview.py out.png requests.json
Each request: {"who":2,"view":"face"|"body"|"side","label":"...", plus pose inputs: mood, loud, mask, gazeYaw, clips:[[name,t,secs]], time}"""
import json, math, os, subprocess, sys, glob
import numpy as np
from PIL import Image, ImageDraw

MOD = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
RES = os.path.join(MOD, 'src', 'main', 'resources')
A = os.path.join(RES, 'assets', 'scp_recovery')
NAMES = ['captain', 'walker', 'tommo', 'dana', 'player']

def java_poses(reqs):
    gson = glob.glob(os.path.expanduser('~/.gradle/caches/**/gson-2.10.1.jar'), recursive=True)[0]
    out = os.path.join(MOD, 'tools', 'tests', 'out', 'dump'); os.makedirs(out, exist_ok=True)
    src = glob.glob(os.path.join(MOD, 'src', 'main', 'java', 'com', 'daver', 'scp', 'acting', '*.java'))
    subprocess.run(['javac', '-encoding', 'utf-8', '-d', out, '-cp', gson, *src, os.path.join(MOD, 'tools', 'tests', 'ActingDump.java')], check=True)
    r = subprocess.run(['java', '-Dstdout.encoding=utf-8', '-cp', os.pathsep.join([out, RES, gson]), 'ActingDump'], input=json.dumps(reqs).encode(), capture_output=True, check=True)
    return json.loads(r.stdout)

geo = json.load(open(os.path.join(A, 'geo', 'entity', 'soldier.geo.json')))['minecraft:geometry'][0]
bones = {b['name']: b for b in geo['bones']}
textures = [np.array(Image.open(os.path.join(A, 'textures', 'entity', 'soldier3d_%s.png' % n)).convert('RGBA')) for n in NAMES]

def Rx(a): c, s = math.cos(a), math.sin(a); return np.array([[1, 0, 0], [0, c, -s], [0, s, c]])
def Ry(a): c, s = math.cos(a), math.sin(a); return np.array([[c, 0, s], [0, 1, 0], [-s, 0, c]])
def Rz(a): c, s = math.cos(a), math.sin(a); return np.array([[c, -s, 0], [s, c, 0], [0, 0, 1]])

def transform(name, pose, cache):
    """(M, T, hidden) so that a point p (baked model space, x mirrored) ends up at M p + T."""
    if name in cache: return cache[name]
    b = bones[name]; par = b.get('parent')
    pm, pt, ph = (np.eye(3), np.zeros(3), False) if not par else transform(par, pose, cache)
    st = pose.get(name, {}); rot = st.get('rot', [0, 0, 0]); pos = st.get('pos', [0, 0, 0]); sc = st.get('scale', [1, 1, 1])
    piv = np.array([-b['pivot'][0], b['pivot'][1], b['pivot'][2]], float)
    # bone angles in game: (-x, -y, z) of the file numbers; applied Z then Y then X, scale about the pivot, x movement mirrored
    R = Rz(math.radians(rot[2])) @ Ry(math.radians(-rot[1])) @ Rx(math.radians(-rot[0])) @ np.diag(sc)
    shift = np.array([-pos[0], pos[1], pos[2]], float)
    M = pm @ R; T = pm @ (piv + shift - R @ piv) + pt
    cache[name] = (M, T, ph or st.get('hidden', False)); return cache[name]

def faces(c):
    ox, oy, oz = c['origin']; sx, sy, sz = c['size']
    x0, x1, y0, y1, z0, z1 = -(ox + sx), -ox, oy, oy + sy, oz, oz + sz
    # GeckoLib's vertex order per face; the texture's (right, top), (left, top), (left, bottom), (right, bottom) go on them in turn
    quads = {'west': [(x0, y1, z1), (x0, y1, z0), (x0, y0, z0), (x0, y0, z1)], 'east': [(x1, y1, z0), (x1, y1, z1), (x1, y0, z1), (x1, y0, z0)],
             'north': [(x0, y1, z0), (x1, y1, z0), (x1, y0, z0), (x0, y0, z0)], 'south': [(x1, y1, z1), (x0, y1, z1), (x0, y0, z1), (x1, y0, z1)],
             'up': [(x0, y1, z1), (x1, y1, z1), (x1, y1, z0), (x0, y1, z0)], 'down': [(x0, y0, z0), (x1, y0, z0), (x1, y0, z1), (x0, y0, z1)]}
    nrm = {'north': (0, 0, -1), 'south': (0, 0, 1), 'east': (1, 0, 0), 'west': (-1, 0, 0), 'up': (0, 1, 0), 'down': (0, -1, 0)}
    for k, v in quads.items():
        u, tv = c['uv'][k]['uv']; w, h = c['uv'][k]['uv_size']
        if w == 0 or h == 0: continue
        uvs = [(u + w, tv), (u, tv), (u, tv + h), (u + w, tv + h)]
        yield np.array(nrm[k], float), [np.array(p, float) for p in v], uvs

def render(pose, tex, eye, look, fov, W, H):
    eye = np.array(eye, float); look = np.array(look, float)
    fwd = look - eye; fwd /= np.linalg.norm(fwd); right = np.cross(fwd, (0, 1, 0)); right /= np.linalg.norm(right); up = np.cross(right, fwd)
    f = 0.5 * H / math.tan(math.radians(fov) / 2)
    img = np.zeros((H, W, 3), np.uint8); img[:] = (52, 56, 62); zb = np.full((H, W), 1e18); cache = {}
    for name, b in bones.items():
        M, T, hidden = transform(name, pose, cache)
        if hidden: continue
        for c in b.get('cubes', []):
            for n, pts, uvs in faces(c):
                wp = [M @ p + T for p in pts]
                normal = np.cross(wp[1] - wp[0], wp[2] - wp[0])
                if np.linalg.norm(normal) < 1e-9: continue
                out = M @ n
                if np.linalg.norm(out) < 1e-9: continue
                if np.dot(out, eye - sum(wp) / 4) <= 0: continue
                pr = []
                for p in wp:
                    v = p - eye; x, y, z = v @ right, v @ up, v @ fwd
                    pr.append((W / 2 + f * x / z, H / 2 - f * y / z, z))
                if min(p[2] for p in pr) < 0.5: continue
                nn = out / np.linalg.norm(out)
                shade = 0.62 + 0.38 * max(0.0, float(np.dot(nn, np.array([0.25, 0.8, -0.55]) / 1.0)))
                for tri in ((0, 1, 2), (0, 2, 3)):
                    (ax, ay, az), (bx, by, bz), (cx, cy, cz) = (pr[i] for i in tri)
                    x0, x1 = int(max(0, min(ax, bx, cx))), int(min(W - 1, max(ax, bx, cx) + 1)); y0, y1 = int(max(0, min(ay, by, cy))), int(min(H - 1, max(ay, by, cy) + 1))
                    if x1 <= x0 or y1 <= y0: continue
                    gx, gy = np.meshgrid(np.arange(x0, x1 + 1) + 0.5, np.arange(y0, y1 + 1) + 0.5)
                    d = (by - cy) * (ax - cx) + (cx - bx) * (ay - cy)
                    if abs(d) < 1e-9: continue
                    l1 = ((by - cy) * (gx - cx) + (cx - bx) * (gy - cy)) / d; l2 = ((cy - ay) * (gx - cx) + (ax - cx) * (gy - cy)) / d; l3 = 1 - l1 - l2
                    m = (l1 >= -1e-6) & (l2 >= -1e-6) & (l3 >= -1e-6)
                    if not m.any(): continue
                    iw = l1 / az + l2 / bz + l3 / cz; z = 1 / np.where(iw == 0, 1e-9, iw)
                    ta, tb, tc = (uvs[i] for i in tri)
                    uu = (l1 * ta[0] / az + l2 * tb[0] / bz + l3 * tc[0] / cz) * z; vv = (l1 * ta[1] / az + l2 * tb[1] / bz + l3 * tc[1] / cz) * z
                    ui = np.clip(np.floor(uu).astype(int), 0, tex.shape[1] - 1); vi = np.clip(np.floor(vv).astype(int), 0, tex.shape[0] - 1)
                    col = tex[vi, ui]; ok = m & (z < zb[y0:y1 + 1, x0:x1 + 1] - 1e-6) & (col[..., 3] > 0)
                    sub = zb[y0:y1 + 1, x0:x1 + 1]; sub[ok] = z[ok]
                    img[y0:y1 + 1, x0:x1 + 1][ok] = (col[..., :3][ok] * shade).astype(np.uint8)
    return Image.fromarray(img)

VIEWS = {  # eye, look-at (model pixels, the soldier faces -z, sitting: head centre near y 22.5), field of view
    'face': ((-14, 21.5, -34), (0, 22.8, -2), 24), 'front': ((0, 22.5, -38), (0, 22.5, 0), 24),
    'body': ((-34, 27, -60), (0, 16, -4), 30), 'side': ((-70, 22, -8), (0, 16, -4), 30), 'wide': ((0, 24, -64), (0, 16, -4), 30)}

def main():
    out, reqfile = sys.argv[1], sys.argv[2]
    reqs = json.load(open(reqfile, encoding='utf-8'))
    poses = java_poses(reqs)
    W = int(os.environ.get('W', 360)); H = int(os.environ.get('H', 360)); cols = int(os.environ.get('COLS', 4))
    rows = (len(reqs) + cols - 1) // cols
    sheet = Image.new('RGB', (W * cols, H * rows), (0, 0, 0))
    for i, (q, p) in enumerate(zip(reqs, poses)):
        eye, look, fov = VIEWS[q.get('view', 'face')]
        im = render(p, textures[q['who']], eye, look, fov, W, H)
        ImageDraw.Draw(im).text((5, 4), q.get('label', ''), fill=(255, 255, 0))
        sheet.paste(im, ((i % cols) * W, (i // cols) * H))
    sheet.save(out); print('saved', out, len(reqs))

if __name__ == "__main__":
    main()
