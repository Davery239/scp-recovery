"""Storyboard of the cabin scene without the game: the real camera (film/ShotMath), seats, poses (acting engine), direction and
voice timings, drawn over the cabin model. It is an approximation: Minecraft's lighting, effects and the gliding of heads are not
simulated. Run from mod/:  python -I tools/film_preview.py out.jpg [choice1 choice2 choice3]"""
import glob, json, math, os, subprocess, sys
import numpy as np
from PIL import Image, ImageDraw, ImageFont

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import acting_preview as ap

MOD, A, RES = ap.MOD, ap.A, ap.RES
script = json.load(open(os.path.join(A, 'missions', 'mission1.json'), encoding='utf-8'))
voices = json.load(open(os.path.join(A, 'missions', 'voices.json'), encoding='utf-8'))
direction = json.load(open(os.path.join(A, 'acting', 'direction.json'), encoding='utf-8'))
cabin = json.load(open(os.path.join(A, 'geo', 'entity', 'cabin.geo.json')))['minecraft:geometry'][0]
cabin_tex = np.array(Image.open(os.path.join(A, 'textures', 'entity', 'cabin.png')).convert('RGBA'))
NUM = {'CAPTAIN': 0, 'WALKER': 1, 'TOMMO': 2, 'DANA': 3, 'FOUR': 4}
W, H = int(os.environ.get('W', 640)), int(os.environ.get('H', 360))

def lines(choices):
    """The cabin lines in order with their start times, as the talk clock plays them."""
    out, clock, free = [], 0.0, 0.0
    for l in script['s1']:
        if l['do'] != 'sub': continue
        cond = l.get('when', '')
        if cond:
            k, v = cond.split('=')
            if k in ('c1', 'c2', 'c3') and choices[int(k[1]) - 1] != int(v): continue
        start = max(l['at'], free)
        v = voices.get(l['who'] + '|' + l['text'])
        free = start + (v['secs'] + 0.25 if v else 0)
        out.append((start, l['who'], l['text'], v))
    return out

def cabin_quads():
    out = []
    for b in cabin['bones']:
        if b['name'].startswith('ramp_') and b['name'] != 'ramp_0': continue
        for c in b.get('cubes', []):
            R = None
            if c.get('rotation'):
                r = c['rotation']; piv = c.get('pivot', [0, 0, 0]); piv = np.array([-piv[0], piv[1], piv[2]], float)
                R = ap.Rz(math.radians(r[2])) @ ap.Ry(math.radians(-r[1])) @ ap.Rx(math.radians(-r[0]))
            for n, pts, uvs in ap.faces(c):
                if R is not None: pts = [R @ (p - piv) + piv for p in pts]; n = R @ n
                # entity at the middle of the cabin floor, drawn turned half round
                wp = [np.array([5.5 - p[0] / 16, p[1] / 16, 3.5 - p[2] / 16]) for p in pts]
                out.append((np.array([-n[0], n[1], -n[2]]), wp, uvs))
    return out

def soldier_quads(pose, seat):
    out, cache = [], {}
    R = ap.Ry(math.radians(180 - seat['yaw'])); pos = np.array([seat['x'], seat['y'] + 0.01, seat['z']])
    for name, b in ap.bones.items():
        M, T, hidden = ap.transform(name, pose, cache)
        if hidden: continue
        for c in b.get('cubes', []):
            for n, pts, uvs in ap.faces(c):
                nn = R @ (M @ n)
                if np.linalg.norm(nn) < 1e-9: continue
                out.append((nn / np.linalg.norm(nn), [R @ ((M @ p + T) * 0.9375 / 16) + pos for p in pts], uvs))
    return out

def draw(img, zb, quads, tex, eye, basis, f, light):
    right, up, fwd = basis; near = 0.12
    Hh, Ww = zb.shape
    for n, wp, uvs in quads:
        centre = sum(wp) / 4
        if np.dot(n, eye - centre) <= 0: continue
        pts = [np.array([(p - eye) @ right, (p - eye) @ up, (p - eye) @ fwd, u[0], u[1]]) for p, u in zip(wp, uvs)]
        poly = []                                    # clip against the near plane
        for i in range(4):
            a, b = pts[i], pts[(i + 1) % 4]
            if a[2] >= near: poly.append(a)
            if (a[2] >= near) != (b[2] >= near): poly.append(a + (b - a) * (near - a[2]) / (b[2] - a[2]))
        if len(poly) < 3: continue
        pr = [(Ww / 2 + f * p[0] / p[2], Hh / 2 - f * p[1] / p[2], p[2], p[3], p[4]) for p in poly]
        shade = light * (0.66 + 0.34 * max(0.0, float(np.dot(n, np.array([0.2, 0.93, 0.3])))))
        for k in range(1, len(pr) - 1):
            a, b, c = pr[0], pr[k], pr[k + 1]
            x0, x1 = int(max(0, math.floor(min(a[0], b[0], c[0])))), int(min(Ww - 1, math.ceil(max(a[0], b[0], c[0]))))
            y0, y1 = int(max(0, math.floor(min(a[1], b[1], c[1])))), int(min(Hh - 1, math.ceil(max(a[1], b[1], c[1]))))
            if x1 <= x0 or y1 <= y0: continue
            d = (b[1] - c[1]) * (a[0] - c[0]) + (c[0] - b[0]) * (a[1] - c[1])
            if abs(d) < 1e-9: continue
            gx, gy = np.meshgrid(np.arange(x0, x1 + 1) + 0.5, np.arange(y0, y1 + 1) + 0.5)
            l1 = ((b[1] - c[1]) * (gx - c[0]) + (c[0] - b[0]) * (gy - c[1])) / d; l2 = ((c[1] - a[1]) * (gx - c[0]) + (a[0] - c[0]) * (gy - c[1])) / d; l3 = 1 - l1 - l2
            m = (l1 >= -1e-6) & (l2 >= -1e-6) & (l3 >= -1e-6)
            if not m.any(): continue
            iw = l1 / a[2] + l2 / b[2] + l3 / c[2]; z = 1 / np.where(iw == 0, 1e-9, iw)
            uu = (l1 * a[3] / a[2] + l2 * b[3] / b[2] + l3 * c[3] / c[2]) * z; vv = (l1 * a[4] / a[2] + l2 * b[4] / b[2] + l3 * c[4] / c[2]) * z
            ui = np.clip(np.floor(uu).astype(int), 0, tex.shape[1] - 1); vi = np.clip(np.floor(vv).astype(int), 0, tex.shape[0] - 1)
            col = tex[vi, ui]; ok = m & (z < zb[y0:y1 + 1, x0:x1 + 1] - 1e-6) & (col[..., 3] > 0)
            sub = zb[y0:y1 + 1, x0:x1 + 1]; sub[ok] = z[ok]
            img[y0:y1 + 1, x0:x1 + 1][ok] = np.clip(col[..., :3][ok] * shade, 0, 255).astype(np.uint8)

def java(cls, reqs):
    gson = glob.glob(os.path.expanduser('~/.gradle/caches/**/gson-2.10.1.jar'), recursive=True)[0]
    out = os.path.join(MOD, 'tools', 'tests', 'out', 'film'); os.makedirs(out, exist_ok=True)
    src = glob.glob(os.path.join(MOD, 'src', 'main', 'java', 'com', 'daver', 'scp', 'acting', '*.java')) + glob.glob(os.path.join(MOD, 'src', 'main', 'java', 'com', 'daver', 'scp', 'film', '*.java'))
    if True:   # always recompile, so the pictures match the code
        subprocess.run(['javac', '-encoding', 'utf-8', '-d', out, '-cp', gson, *src, os.path.join(MOD, 'tools', 'tests', cls + '.java')], check=True)
    r = subprocess.run(['java', '-Dstdout.encoding=utf-8', '-cp', os.pathsep.join([out, RES, gson]), cls], input=json.dumps(reqs).encode(), capture_output=True, check=True)
    return json.loads(r.stdout)

def plan(choices, offsets):
    """For every line (at each of the given moments into it): camera request and the five pose requests."""
    seq = lines(choices); running = []; masks = 1e9; frames = []; addressee_prev = -1; speaker = -1; previous = -1
    for start, who, text, v in seq:
        d = direction[who + '|' + text]
        for a in d['do']:
            w = NUM[a[0]]; s = start + a[2]
            for r in running:
                if r[0] == w and r[2] < s and r[3] > s + 0.4: r[3] = s + 0.4; r[4] = max(0.5, r[3] - r[2])
            secs = a[3] if len(a) > 3 and a[3] > 0 else 0
            length = json_clips[a[1]]['length']
            running.append([w, a[1], s, s + (secs or length), secs or length])
        if 'mask' in d: masks = start + d['mask']
        if who in NUM:
            if speaker >= 0 and speaker != NUM[who]: previous = speaker
            speaker = NUM[who]
        to = 4 if who != 'FOUR' and ('Hale' in text or 'Sam' in text or 'new guy' in text.lower()) else (6 if who == 'CAPTAIN' else previous)
        secs = v['secs'] if v else 2.5
        for off in offsets:
            t = start + min(off if off >= 0 else secs + off, secs + 1)
            frames.append(dict(who=who, text=text, d=d, t=t, into=t - start, speaker=NUM.get(who, -1) if v else -1, to=to, v=v,
                               running=[r[:] for r in running if r[2] <= t < r[3]], masked=t >= masks))
    return frames

json_clips = json.load(open(os.path.join(A, 'acting', 'clips.json')))

def pose_requests(fr, seats):
    heads = [np.array(s['head']) for s in seats]; reqs = []; d = fr['d']
    for w in range(5):
        name = ['CAPTAIN', 'WALKER', 'TOMMO', 'DANA', 'FOUR'][w]; me = heads[w]; yaw = seats[w]['yaw']; target = None
        told = d['look'].get(name)
        def polar(pitch, y):
            p, yy = math.radians(pitch), math.radians(y)
            return me + np.array([-math.sin(yy) * math.cos(p), -math.sin(p), math.cos(yy) * math.cos(p)])
        if told in NUM: target = heads[NUM[told]] if NUM[told] != w else None
        elif told == 'DOWN': target = polar(20, yaw)
        elif told == 'HAND': target = polar(15, yaw - 14)
        elif told == 'COCKPIT': target = np.array([-0.5, 2.2, 3.5])
        if target is None and fr['speaker'] >= 0:
            if fr['speaker'] == w:
                to = fr['to']
                if to == 6: target = sum(heads[i] for i in range(5) if i != w) / 4
                elif 0 <= to <= 4 and to != w: target = heads[to]
            else: target = heads[fr['speaker']]
        gy = gp = gw = 0
        if target is not None:
            dv = target - me; bearing = math.degrees(math.atan2(-dv[0], dv[2]))
            gy = max(-95, min(95, (bearing - yaw + 540) % 360 - 180)); gp = max(-25, min(35, -math.degrees(math.atan2(dv[1], math.hypot(dv[0], dv[2]))))); gw = 1
        loud = 0
        if fr['speaker'] == w and fr['v']:
            i = int(fr['into'] * 20); env = fr['v']['env']; loud = env[i] if 0 <= i < len(env) else 0
        reqs.append(dict(who=w, time=fr['t'] + 1000, gazeYaw=gy, gazePitch=gp, gazeWeight=gw, loud=loud, mask=bool(fr['masked']),
                         mood=d['mood'].get(name, 'neutral'), clips=[[r[1], fr['t'] - r[2], r[4]] for r in fr['running'] if r[0] == w]))
        if reqs[-1]['mood'] == 'neutral': del reqs[-1]['mood']
    return reqs

def render_frames(frames):
    cam_reqs = []
    for fr in frames:
        spec = fr['d']['shot']; q = {'spec': 'wide' if spec == 'pov' else spec, 't': 1.0}
        p = spec.split(':')
        if p[0] in ('cu', 'mcu'):
            told = fr['d']['look'].get(p[1])
            if told in NUM: q['lookWho'] = NUM[told]
            elif told == 'COCKPIT': q['cockpit'] = 1
        cam_reqs.append(q)
    film = java('FilmDump', cam_reqs); seats = film['seats']
    reqs = [r for fr in frames for r in pose_requests(fr, seats)]
    poses = java('ActingDump', reqs)
    world = cabin_quads()
    for i, fr in enumerate(frames):
        c = film['cams'][i]; eye = np.array(c['pos'], float); pov = fr['d']['shot'] == 'pov'
        if pov:   # the player's own eyes
            s = seats[4]; eye = np.array([s['x'], 2.17, s['z']]); y = math.radians(180); look = eye + np.array([-math.sin(y), -0.05, math.cos(y)]); fov = 70
        else: look = np.array(c['look'], float); fov = c['fov']
        fwd = look - eye; fwd /= np.linalg.norm(fwd); right = np.cross(fwd, (0, 1, 0)); right /= np.linalg.norm(right); up = np.cross(right, fwd)
        f = 0.5 * H / math.tan(math.radians(fov) / 2)
        img = np.zeros((H, W, 3), np.uint8); img[:] = (150, 165, 185); zb = np.full((H, W), 1e18)
        draw(img, zb, world, cabin_tex, eye, (right, up, fwd), f, 0.62)
        for w in range(5):
            if w == 4 and pov: continue
            draw(img, zb, soldier_quads(poses[i * 5 + w], seats[w]), ap.textures[w], eye, (right, up, fwd), f, 1.04)
        if not pov:
            bar = int(max(0, (H - W / 2.39) / 2)); img[:bar] = 0; img[H - bar:] = 0
        yield fr, Image.fromarray(img)

def font(size):
    for p in (os.path.join(A, 'font', 'oswald.ttf'), 'C:/Windows/Fonts/arial.ttf'):
        if os.path.exists(p): return ImageFont.truetype(p, size)
    return ImageFont.load_default()

def main():
    out = sys.argv[1]; choices = [int(x) for x in sys.argv[2:5]] if len(sys.argv) > 4 else [1, 2, 1]
    off = float(os.environ.get('OFF', '1.3'))
    frames = plan(choices, [off])
    lo, hi = int(os.environ.get('FROM', 0)), int(os.environ.get('TO', 999))
    tiles = []
    fnt = font(17)
    for k, (fr, im) in enumerate(render_frames(frames[lo:hi])):
        d = ImageDraw.Draw(im)
        label = '%d  %d:%02d  %s' % (k + lo + 1, fr['t'] // 60, fr['t'] % 60, fr['d']['shot'])
        d.text((6, 4), label, fill=(255, 220, 0), font=font(15))
        text = (fr['who'] + ': ' if fr['who'] else '') + fr['text']
        d.text((W / 2, H - 22), text if len(text) < 80 else text[:78] + '…', fill=(255, 255, 255), font=fnt, anchor='mm')
        tiles.append(im)
    cols = int(os.environ.get('COLS', 3)); rows = (len(tiles) + cols - 1) // cols
    sheet = Image.new('RGB', (W * cols + 4 * (cols - 1), H * rows + 4 * (rows - 1)), (60, 60, 60))
    for i, t in enumerate(tiles): sheet.paste(t, ((i % cols) * (W + 4), (i // cols) * (H + 4)))
    sheet.save(out, quality=90); print('saved', out, len(tiles), 'of', len(frames), 'lines')

if __name__ == '__main__':
    main()
