"""Turns a "story" test-tour recording (JPEG frames + story.json) into MP4 parts with the mod's own sounds mixed back in.
Usage: python -I tools/encode_story.py <scp_tour folder> <output folder> <name prefix>
The sound is rebuilt from the game's log of the mod's sounds, so Minecraft's own sounds (footsteps etc.) are not in it."""
import glob, json, os, subprocess, sys, wave
import numpy as np

tour, out, prefix = sys.argv[1], sys.argv[2], sys.argv[3]
RATE = 44100
SOUNDS = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'src', 'main', 'resources', 'assets', 'scp_recovery', 'sounds')
story = json.load(open(os.path.join(tour, 'story.json'), encoding='utf-8'))
frames = sorted(glob.glob(os.path.join(tour, 'frames', 'f_*.jpg')))
times = [int(os.path.basename(f)[2:-4]) for f in frames]
assert frames, 'no frames'
os.makedirs(out, exist_ok=True)

cache = {}
def decode(name):
    if name not in cache:
        raw = subprocess.run(['ffmpeg', '-v', 'error', '-i', os.path.join(SOUNDS, name + '.ogg'), '-f', 'f32le', '-ac', '2', '-ar', str(RATE), '-'],
                             check=True, capture_output=True).stdout
        cache[name] = np.frombuffer(raw, dtype=np.float32).reshape(-1, 2)
    return cache[name]

total = int((story['length'] / 1000 + 1) * RATE)
mix = np.zeros((total, 2), dtype=np.float32)
for s in story['sounds']:
    a = decode(s['id'])
    pitch = max(0.1, float(s['pitch']))
    if abs(pitch - 1) > 1e-3:
        x = np.arange(0, len(a) - 1, pitch)
        a = np.stack([np.interp(x, np.arange(len(a)), a[:, c]) for c in (0, 1)], axis=1).astype(np.float32)
    start = int(s['start'] / 1000 * RATE)
    held = (s['end'] - s['start']) / 1000 if s['end'] >= 0 else 0
    if s['loop']:
        n = int(held * RATE)
        if n <= 0: continue
        a = np.tile(a, (n // len(a) + 1, 1))[:n]
    elif held + 0.7 < len(a) / RATE:          # stopped early by the game
        a = a[:int((held + 0.1) * RATE)]
    a = a[:max(0, total - start)]
    if not len(a): continue
    env_t = np.array([e[0] for e in s['env']]) / 1000 * RATE - start
    env_v = np.array([e[1] for e in s['env']])
    gain = np.interp(np.arange(len(a)), env_t, env_v).astype(np.float32)
    fade = min(len(a), int(0.08 * RATE))
    gain[-fade:] *= np.linspace(1, 0, fade, dtype=np.float32)
    mix[start:start + len(a)] += a * gain[:, None]
loud = np.abs(mix) > 0.8
mix[loud] = np.sign(mix[loud]) * (0.8 + 0.19 * np.tanh((np.abs(mix[loud]) - 0.8) / 0.19))
wav = os.path.join(tour, 'story.wav')
with wave.open(wav, 'wb') as w:
    w.setnchannels(2); w.setsampwidth(2); w.setframerate(RATE)
    w.writeframes((mix * 32767).astype(np.int16).tobytes())
print('sounds mixed:', len(story['sounds']), 'peak %.2f' % np.abs(mix).max())

first = {}
for t, name in story['scenes']:
    first.setdefault(name, t)
parts = [('1-flyover', 's0', 's1'), ('2-cabin-and-drop', 's1', 's3'), ('3-hike-and-camp', 's3', 's5'), ('4-climb-and-ridge', 's5', None)]
if len(sys.argv) > 4:                      # own part list, e.g. cabin:s1:s2,drop:s2:s3
    parts = [(p.split(':')[0], p.split(':')[1], p.split(':')[2] or None) for p in sys.argv[4].split(',')]
for label, a, b in parts:
    if a not in first:
        print('missing scene', a); continue
    t0 = times[0] if a == 's0' else first[a]
    t1 = first[b] if b and b in first else times[-1] + 33
    sel = [i for i, t in enumerate(times) if t0 <= t < t1]
    lst = os.path.join(tour, 'list_%s.txt' % label)
    with open(lst, 'w', encoding='utf-8') as f:
        for k, i in enumerate(sel):
            nxt = times[sel[k + 1]] if k + 1 < len(sel) else t1
            f.write("file '%s'\nduration %.3f\n" % (frames[i].replace(os.sep, '/'), max(1, nxt - times[i]) / 1000))
        f.write("file '%s'\n" % frames[sel[-1]].replace(os.sep, '/'))
    dur = (t1 - times[sel[0]]) / 1000
    target = os.path.join(out, '%s-%s.mp4' % (prefix, label))
    subprocess.run(['ffmpeg', '-v', 'error', '-y', '-f', 'concat', '-safe', '0', '-i', lst, '-ss', '%.3f' % (times[sel[0]] / 1000), '-i', wav,
                    '-t', '%.3f' % dur, '-vf', 'scale=1280:-2', '-r', '30', '-c:v', 'libx264', '-preset', 'medium', '-crf', '27',
                    '-maxrate', '1300k', '-bufsize', '2600k', '-pix_fmt', 'yuv420p', '-c:a', 'aac', '-b:a', '112k', '-movflags', '+faststart', target], check=True)
    gaps = max((times[sel[k + 1]] - times[sel[k]] for k in range(len(sel) - 1)), default=0)
    print('%s: %.0f s, %.1f frames a second, longest gap %d ms, %.1f MB' % (os.path.basename(target), dur, len(sel) / dur, gaps, os.path.getsize(target) / 1e6))
