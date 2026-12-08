"""One listening video: every line in today's voice, then each new take, with large labels for a phone.
Run: python -I mod/tools/voice_audition/make_video.py"""
import json, os, subprocess, sys, textwrap
import numpy as np
from PIL import Image, ImageDraw, ImageFont
HERE = os.path.dirname(os.path.abspath(__file__)); OUT = os.path.join(HERE, '..', '..', '..', 'recordings', 'voice-audition')
FONTS = os.path.join(HERE, '..', '..', 'src', 'main', 'resources', 'assets', 'scp_recovery', 'font')
data = json.load(open(os.path.join(HERE, 'lines.json'), encoding='utf-8'))
RATE = 44100
# how loud each line should be: unlike today's voices, they are not all the same
LEVEL = {'1-shout': -13, '2-whisper': -28, '3-joke': -18, '4-fear': -21, '5-dry': -21, '6-farewell': -20}
TAKES = [('now', 'OLD', 'today\'s voice'), ('cb1', 'A1', 'Chatterbox, take 1'), ('cb2', 'A2', 'Chatterbox, take 2'), ('qw1', 'B1', 'Qwen, take 1'), ('qw2', 'B2', 'Qwen, take 2')]
NAMES = {'1-shout': 'THE SHOUT', '2-whisper': 'THE WHISPER', '3-joke': 'THE JOKE', '4-fear': 'THE FEAR', '5-dry': 'THE DRY REPLY', '6-farewell': 'THE LAST REQUEST'}

def font(size, w='medium'): return ImageFont.truetype(os.path.join(FONTS, 'oswald_%s.ttf' % w), size)

def load(path, level):
    raw = subprocess.run(['ffmpeg', '-v', 'error', '-i', path, '-af', 'silenceremove=start_periods=1:start_threshold=-50dB:start_silence=0.08', '-f', 'f32le', '-ac', '1', '-ar', str(RATE), '-'], check=True, capture_output=True).stdout
    a = np.frombuffer(raw, np.float32).copy()
    if level is None: return a
    win = RATE // 20; rms = np.array([np.sqrt(np.mean(a[i:i + win] ** 2)) for i in range(0, len(a), win)])
    a *= 10 ** (level / 20) / max(1e-6, np.sqrt(np.mean(rms[rms > rms.max() * 0.15] ** 2)))
    return a * min(1.0, 0.89 / max(1e-6, np.abs(a).max()))

def card(line, label, desc, audio, path):
    im = Image.new('RGB', (720, 900), (14, 16, 20)); d = ImageDraw.Draw(im)
    d.text((40, 40), '%s of 6   %s' % (line['id'][0], NAMES[line['id']]), font=font(36), fill=(150, 156, 165))
    d.text((40, 110), line['who'].title(), font=font(40), fill=(226, 178, 90))
    y = 175
    for t in textwrap.wrap(line['text'], 30): d.text((40, y), t, font=font(46), fill=(236, 233, 225)); y += 66
    colour = (160, 160, 160) if label == 'OLD' else (111, 216, 186) if label.startswith('A') else (150, 170, 255)
    d.text((40, 420), label, font=font(170, 'semibold'), fill=colour)
    d.text((44, 640), desc, font=font(38), fill=colour)
    n = 120; seg = np.array_split(audio, n); peak = max(1e-6, max(np.abs(s).max() for s in seg if len(s)))
    for i, s in enumerate(seg):
        h = int(70 * (np.abs(s).max() / peak if len(s) else 0)) + 2; x = 40 + i * 5.4
        d.rectangle([x, 790 - h, x + 3, 790 + h], fill=colour)
    im.save(path)

def main():
    work = os.path.join(OUT, '_video'); os.makedirs(work, exist_ok=True); parts = []; missing = []
    for line in data['lines']:
        for key, label, desc in TAKES:
            src = os.path.join(OUT, '%s-%s.wav' % (line['id'], key))
            if not os.path.exists(src): missing.append(os.path.basename(src)); continue
            a = load(src, None if key == 'now' else LEVEL[line['id']])
            a = np.concatenate([np.zeros(int(.55 * RATE), np.float32), a, np.zeros(int(.6 * RATE), np.float32)])
            png = os.path.join(work, '%s-%s.png' % (line['id'], key)); card(line, label, desc, a, png)
            wav = png[:-4] + '.f32'; a.tofile(wav); mp4 = png[:-4] + '.mp4'
            subprocess.run(['ffmpeg', '-v', 'error', '-y', '-loop', '1', '-framerate', '25', '-i', png, '-f', 'f32le', '-ac', '1', '-ar', str(RATE), '-i', wav,
                            '-t', '%.3f' % (len(a) / RATE), '-c:v', 'libx264', '-tune', 'stillimage', '-pix_fmt', 'yuv420p', '-c:a', 'aac', '-b:a', '160k', mp4], check=True)
            parts.append(mp4)
    lst = os.path.join(work, 'list.txt')
    open(lst, 'w', encoding='utf-8').write(''.join("file '%s'\n" % os.path.abspath(p).replace('\\', '/') for p in parts))
    out = os.path.join(OUT, '..', '2026-12-02-voice-audition.mp4')
    subprocess.run(['ffmpeg', '-v', 'error', '-y', '-f', 'concat', '-safe', '0', '-i', lst, '-c', 'copy', '-movflags', '+faststart', out], check=True)
    print('saved', os.path.abspath(out), len(parts), 'clips; missing:', missing or 'none')

main()
