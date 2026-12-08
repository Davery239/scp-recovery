"""A moving preview of the cabin scene with its voices, drawn without the game from the real camera, poses, direction and timings
(see film_preview.py: Minecraft's lighting and effects are not simulated). The talk clock, the director's cutting rules and the
actors' eased looking are re-enacted here.  Run from mod/:  python -I tools/film_video.py out.mp4 [work folder]"""
import json, math, os, random, subprocess, sys, wave
import numpy as np
from multiprocessing import Pool
from PIL import Image, ImageDraw, ImageFont

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import film_preview as fp
import acting_preview as ap

A = fp.A
FPS, W, H = 15, 854, 480
CHOICES = {'c1': 1, 'c2': 2, 'c3': 1}
NAMES = ['CAPTAIN', 'WALKER', 'TOMMO', 'DANA', 'FOUR']
REACTS = [0.15, 0.45, 0.25, 0.35, 0.3]

def talk():
    """Replays the talk clock: (when each line starts), (when each decision is on screen), and when the talk ends."""
    lines = fp.script['s1']; i = 0; t = 0.0; speaking = 0.0; left = -999.0; wall = 0.0; last = 0.0; blocked = None; out = []; choices = []
    timed = lambda: i < len(lines) and 'after' in lines[i]
    while True:
        wall += 0.05
        if blocked is not None:
            if wall >= blocked:
                blocked = None; left = 0.0; speaking = 0.0; t = max(t, lines[i]['at'] - 0.3) if i < len(lines) else t; last = t
            continue
        if speaking > 0: speaking -= 0.05
        left -= 0.05
        if not timed():
            if speaking > 1e-9 and (i >= len(lines) or lines[i]['at'] <= t + 0.05 + 1e-9): continue
            t += 0.05
        while blocked is None and i < len(lines):
            l = lines[i]
            if timed():
                if left > -l['after'] + 1e-9: break
            elif speaking > 1e-9 or l['at'] > t + 1e-9: break
            i += 1
            if l.get('when'):
                k, v = l['when'].split('=')
                if k in CHOICES and CHOICES[k] != int(v): continue
            t = max(t, l['at']); last = t
            if l['do'] == 'choice':
                blocked = wall + 3.0; choices.append((wall, wall + 3.0, [l['a'], l['b'], l['c']], CHOICES[l['id']]))
            elif l['do'] == 'sub':
                v = fp.voices.get(l['who'] + '|' + l['text']); out.append((wall, l['who'], l['text'], v, l['secs']))
                if v: speaking = v['secs'] + 0.25; left = v['secs']
        if blocked is None and speaking <= 1e-9 and i >= len(lines) and t >= last + 3: return out, choices, wall

def states():
    lines, choices, end = talk()
    total = end + 3.5
    rnd = [random.Random(7 + w) for w in range(5)]
    seats = fp.java('FilmDump', [])['seats']; heads = [np.array(s['head']) for s in seats]
    gaze = [[0.0, 0.0, 0.0] for _ in range(5)]; loud = [0.0] * 5; moods = [['neutral', 0.0] for _ in range(5)]; idle = [[None, 0.0] for _ in range(5)]
    running = []; mask_at = 1e9; line = None; li = 0; speaker = -1; previous = -1; to = -1; spoke = -99.0; voice = None; other = None; cut_i = 0
    shot = 'pov'; since = 0.0; pending = None; look_cam = None; bars = 0.0; frames = []
    dt = 1.0 / FPS
    for n in range(int(total * FPS)):
        T = n * dt
        while li < len(lines) and lines[li][0] <= T:
            start, who, text, v, secs = lines[li]; li += 1; cut_i = 0
            d = fp.direction[who + '|' + text]; line = (start, who, text, v, secs, d); pending = d
            if 'mask' in d: mask_at = start + d['mask']
            for a in d['do']:
                w = fp.NUM[a[0]]; s = start + a[2]
                for r in running:
                    if r[0] == w and r[2] < s and r[3] > s + 0.4: r[3] = s + 0.4; r[4] = max(0.5, r[3] - r[2])
                length = fp.json_clips[a[1]]['length']; dur = a[3] if len(a) > 3 and a[3] > 0 else length
                running.append([w, a[1], s, s + dur, dur])
            if v:
                num = fp.NUM.get(who, 5)
                if voice and start - spoke < voice['secs'] and speaker != num: other = (speaker, voice, spoke)
                if speaker >= 0 and speaker != num: previous = speaker
                speaker = num; voice = v; spoke = start
                to = 4 if num != 4 and ('Hale' in text or 'Sam' in text or 'new guy' in text.lower()) else (6 if num == 0 else previous)
        choosing = next((c for c in choices if c[0] <= T < c[1]), None)
        door = T >= end
        # the director
        if door:
            if shot != 'wide2': shot, since, look_cam, pending = 'wide2', T, None, None
        elif choosing:
            if shot != 'pov': shot, since = 'pov', T
        elif pending and T >= 6.0 and (shot == 'pov' or T - since >= 1.0):
            if pending['shot'] != shot:
                shot, since = pending['shot'], T; look_cam = None; p = shot.split(':')
                if p[0] in ('cu', 'mcu'):
                    told = pending['look'].get(p[1])
                    if told in fp.NUM: look_cam = {'lookWho': fp.NUM[told]}
                    elif told == 'COCKPIT': look_cam = {'cockpit': 1}
            pending = None
        elif not pending and line and shot != 'pov':
            cuts = line[5].get('cuts', [])
            if cut_i < len(cuts) and T - line[0] >= cuts[cut_i][0] and T - since >= 1.0:
                shot, since = cuts[cut_i][1], T; cut_i += 1; look_cam = None; p = shot.split(':')
                if p[0] in ('cu', 'mcu'):
                    told = line[5]['look'].get(p[1]); sub_n = fp.NUM.get(p[1]); n_look = fp.NUM.get(told) if told else (to if sub_n == speaker else speaker)
                    if n_look is not None and 0 <= n_look <= 4 and n_look != sub_n: look_cam = {'lookWho': n_look}
        bars += ((0 if shot == 'pov' else 1) - bars) * (1 - math.exp(-dt * 9))
        turb = 0.1 if T < 60 else (0.4 if T < 115 else 0.9)
        reqs = []
        for w in range(5):
            me = heads[w]; yaw = seats[w]['yaw']; target = None
            def polar(pitch, y):
                p, yy = math.radians(pitch), math.radians(y)
                return me + np.array([-math.sin(yy) * math.cos(p), -math.sin(p), math.cos(yy) * math.cos(p)])
            told = line[5]['look'].get(NAMES[w]) if line and T - line[0] <= 7 else None
            if told in fp.NUM: target = heads[fp.NUM[told]] if fp.NUM[told] != w else None
            elif told == 'DOWN': target = polar(20, yaw)
            elif told == 'HAND': target = polar(15, yaw - 14)
            elif told == 'COCKPIT': target = np.array([-0.5, 2.2, 3.5])
            live = voice is not None and T - spoke < voice['secs'] + 1.6
            if target is None and live:
                if speaker == w:
                    if to == 6: target = sum(heads[i] for i in range(5) if i != w) / 4
                    elif 0 <= to <= 4 and to != w: target = heads[to]
                elif T - spoke > REACTS[w] and speaker <= 4: target = heads[speaker]
            if target is None:
                if T > idle[w][1]:
                    idle[w][1] = T + 1.6 + rnd[w].random() * 2.8; roll = rnd[w].randrange(10)
                    if roll < 4: o = rnd[w].randrange(5); idle[w][0] = heads[o] if o != w else None
                    elif roll < 8: idle[w][0] = me + (polar(-8 + rnd[w].random() * 14, yaw - 45 + rnd[w].random() * 90) - me) * 3
                    else: idle[w][0] = polar(30, yaw - 15 + rnd[w].random() * 30)
                target = idle[w][0]
            g = gaze[w]; k = 1 - math.exp(-dt * 7)
            if target is not None:
                dv = target - me; bearing = math.degrees(math.atan2(-dv[0], dv[2]))
                gy = max(-95, min(95, (bearing - yaw + 540) % 360 - 180)); gp = max(-25, min(35, -math.degrees(math.atan2(dv[1], math.hypot(dv[0], dv[2])))))
                g[0] += (gy - g[0]) * k; g[1] += (gp - g[1]) * k
            g[2] += ((1 if target is not None else 0) - g[2]) * k
            want = 0.0
            if voice and speaker == w and 0 <= T - spoke < voice['secs']:
                j = int((T - spoke) * 20); want = voice['env'][j] if j < len(voice['env']) else 0
            elif other and other[0] == w and 0 <= T - other[2] < other[1]['secs']:
                j = int((T - other[2]) * 20); want = other[1]['env'][j] if j < len(other[1]['env']) else 0
            loud[w] += (want - loud[w]) * (1 - math.exp(-dt * 18))
            m = line[5]['mood'].get(NAMES[w], 'neutral') if line and T - line[0] <= 8 else 'neutral'
            if m != 'neutral' and m != moods[w][0]: moods[w] = [m, moods[w][1] * 0.4]
            moods[w][1] += ((0 if m == 'neutral' else 1) - moods[w][1]) * (1 - math.exp(-dt * 6))
            q = dict(who=w, time=T + 1000, gazeYaw=g[0], gazePitch=g[1], gazeWeight=g[2], loud=loud[w] if want or loud[w] > 0.02 else 0, mask=T >= mask_at, turb=turb,
                     clips=[[r[1], T - r[2], r[4]] for r in running if r[0] == w and r[2] <= T < r[3]])
            if moods[w][1] > 0.02: q['mood'] = moods[w][0]; q['moodWeight'] = moods[w][1]
            reqs.append(q)
        cam = {'spec': 'wide' if shot == 'pov' else shot, 't': T - since}
        if look_cam: cam.update(look_cam)
        shown = [(l[1], l[2]) for l in lines[:li] if T - l[0] < ((l[3]['secs'] + 0.3) if l[3] else l[4])][-2:]
        sub = shown or None
        frames.append(dict(n=n, T=T, shot=shot, bars=bars, turb=turb, reqs=reqs, cam=cam, sub=None if choosing else sub,
                           choice=(choosing[2], choosing[3], T - choosing[0]) if choosing else None, door=door))
    return frames, lines, total

def init():
    global WORLD_CLOSED, WORLD_OPEN
    WORLD_CLOSED = fp.cabin_quads()
    open_bones = fp.cabin['bones']
    saved = fp.cabin['bones']
    fp.cabin['bones'] = [dict(b, name='ramp_0' if b['name'] == 'ramp_3' else ('hidden' if b['name'] == 'ramp_0' else b['name'])) for b in saved]
    fp.cabin['bones'] = [b for b in fp.cabin['bones'] if b['name'] != 'hidden']
    WORLD_OPEN = fp.cabin_quads(); fp.cabin['bones'] = saved

def font(size, weight='medium'):
    return ImageFont.truetype(os.path.join(A, 'font', 'oswald_%s.ttf' % weight), size)

COLORS = {'CAPTAIN': (232, 110, 90), 'WALKER': (230, 180, 70), 'TOMMO': (120, 205, 140), 'DANA': (110, 160, 235), 'FOUR': (235, 235, 235), 'PILOT': (110, 205, 200)}

def draw_frame(job):
    fr, cam, poses, seats, folder = job
    s4 = seats[4]; pov = fr['shot'] == 'pov'
    if pov:
        eye = np.array([s4['x'], 2.17, s4['z']]); y = math.radians(180 + 10 * math.sin(fr['T'] * 0.5)); look = eye + np.array([-math.sin(y), -0.05, math.cos(y)]); fov = 70
    else:
        eye = np.array(cam['pos']); look = np.array(cam['look']); fov = cam['fov']
        t = fr['T']; rough = 0.35 + 1.6 * fr['turb']
        dist = np.linalg.norm(look - eye)
        look = look + np.array([0, math.radians((math.sin(t * 2.3 + 1) * 0.18 + math.sin(t * 14.9) * 0.08) * rough) * dist, math.radians((math.sin(t * 1.7) * 0.22 + math.sin(t * 11.3) * 0.09) * rough) * dist])
    fwd = look - eye; fwd /= np.linalg.norm(fwd); right = np.cross(fwd, (0, 1, 0)); right /= np.linalg.norm(right); up = np.cross(right, fwd)
    f = 0.5 * H / math.tan(math.radians(fov) / 2)
    img = np.zeros((H, W, 3), np.uint8); img[:] = (205, 215, 228) if fr['door'] else (150, 165, 185); zb = np.full((H, W), 1e18)
    fp.draw(img, zb, WORLD_OPEN if fr['door'] else WORLD_CLOSED, fp.cabin_tex, eye, (right, up, fwd), f, 0.62)
    for w in range(5):
        if w == 4 and pov: continue
        speaking = fr['reqs'][w]['loud'] > 0.05
        fp.draw(img, zb, fp.soldier_quads(poses[w], seats[w]), ap.textures[w], eye, (right, up, fwd), f, 1.1 if speaking else 1.0)
    bar = int(max(0, (H - W / 2.39) / 2) * fr['bars'])
    if bar: img[:bar] = 0; img[H - bar:] = 0
    im = Image.fromarray(img); d = ImageDraw.Draw(im, 'RGBA')
    d.text((10, 8), 'PREVIEW DRAWN OUTSIDE THE GAME', font=font(14), fill=(255, 210, 90, 230))
    for slot, (who, text) in enumerate(reversed(fr['sub'] or [])):   # the newest in the bar, one still talking above it
        label = {'FOUR': 'YOU'}.get(who, who)
        full = (label + ':  ' if who else '') + text
        size = 21
        while d.textlength(full, font=font(size)) > W - 30: size -= 1
        x = (W - d.textlength(full, font=font(size))) / 2; y = H - 36 - slot * 34
        if fr['bars'] < 0.5 or slot: d.rectangle([x - 10, y - 4, W - x + 10, y + size + 10], fill=(5, 7, 10, 165))
        if who:
            d.text((x, y), label + ':  ', font=font(size), fill=COLORS.get(who, (235, 235, 235)))
            x += d.textlength(label + ':  ', font=font(size))
        d.text((x, y), text, font=font(size), fill=(240, 240, 236))
    if fr['choice']:
        opts, pick, age = fr['choice']; x, y = W // 2 - 150, 120
        d.rectangle([x - 20, y - 20, x + 320, y + 130], fill=(5, 7, 10, 200))
        d.text((x, y - 12), 'DECISION', font=font(15), fill=(230, 80, 60))
        for i, o in enumerate(opts):
            chosen = age > 2.0 and i + 1 == pick
            d.text((x, y + 18 + i * 32), '%d   %s' % (i + 1, o), font=font(20), fill=(255, 255, 255) if chosen or age <= 2.0 else (130, 130, 130))
    im.save(os.path.join(folder, 'f_%05d.jpg' % fr['n']), quality=88)

def audio(lines, total, path):
    rate = 44100; mix = np.zeros(int(total * rate), np.float32)
    def load(name):
        raw = subprocess.run(['ffmpeg', '-v', 'error', '-i', os.path.join(A, 'sounds', name + '.ogg'), '-f', 'f32le', '-ac', '1', '-ar', str(rate), '-'], check=True, capture_output=True).stdout
        return np.frombuffer(raw, np.float32)
    rotor = load('rotor_loop'); mix += np.tile(rotor, len(mix) // len(rotor) + 1)[:len(mix)] * 0.35 * 0.5
    for start, who, text, v, secs in lines:
        if not v: continue
        a = load(v['sound']); i = int(start * rate); a = a[:len(mix) - i]; mix[i:i + len(a)] += a
    mix = np.tanh(mix * 0.95)
    with wave.open(path, 'wb') as w:
        w.setnchannels(1); w.setsampwidth(2); w.setframerate(rate); w.writeframes((mix * 32767).astype(np.int16).tobytes())

def main():
    out = sys.argv[1]; work = sys.argv[2] if len(sys.argv) > 2 else os.path.join(fp.MOD, 'tools', 'tests', 'out', 'video')
    folder = os.path.join(work, 'frames_%d' % int(__import__('time').time())); os.makedirs(folder)
    frames, lines, total = states()
    begin = next(l[0] for l in lines if l[2].startswith(os.environ['FROM_LINE'])) - 0.6 if os.environ.get('FROM_LINE') else 0.0
    end_at = next(l[0] + (l[3]['secs'] if l[3] else l[4]) for l in lines if l[2].startswith(os.environ['TO_LINE'])) + 1.2 if os.environ.get('TO_LINE') else total
    frames = [f for f in frames if begin <= f['T'] <= end_at]
    for k, f in enumerate(frames): f['n'] = k
    lines = [(l[0] - begin,) + tuple(l[1:]) for l in lines if begin <= l[0] <= end_at]; total = end_at - begin
    film = fp.java('FilmDump', [f['cam'] for f in frames])
    poses = fp.java('ActingDump', [r for f in frames for r in f['reqs']])
    print(len(frames), 'frames,', round(total, 1), 's')
    jobs = [(f, film['cams'][i], poses[i * 5:i * 5 + 5], film['seats'], folder) for i, f in enumerate(frames)]
    with Pool(int(os.environ.get('WORKERS', max(2, (os.cpu_count() or 4) - 3))), initializer=init) as pool:
        pool.map(draw_frame, jobs, chunksize=8)
    wav = os.path.join(folder, 'sound.wav'); audio(lines, total, wav)
    subprocess.run(['ffmpeg', '-v', 'error', '-y', '-framerate', str(FPS), '-i', os.path.join(folder, 'f_%05d.jpg'), '-i', wav, '-c:v', 'libx264', '-preset', 'medium',
                    '-crf', '24', '-pix_fmt', 'yuv420p', '-c:a', 'aac', '-b:a', '128k', '-shortest', '-movflags', '+faststart', out], check=True)
    print('saved', out)

if __name__ == '__main__':
    main()
