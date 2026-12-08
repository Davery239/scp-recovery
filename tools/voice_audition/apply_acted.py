"""Puts the chosen takes into the mod: trimmed, lightly cleaned, set to the loudness the direction asks for (not all the same),
written as OGG with the loudness curve that moves the mouths. Drops voices of lines that no longer exist.
Run: python -I mod/tools/voice_audition/apply_acted.py"""
import hashlib, json, os, subprocess, sys
import numpy as np
HERE = os.path.dirname(os.path.abspath(__file__)); WORK = 'C:/Users/dav20/Tools/voice-audition/work'
ASSETS = os.path.join(HERE, '..', '..', 'src', 'main', 'resources', 'assets', 'scp_recovery')
sys.stdout.reconfigure(encoding='utf-8')
data = json.load(open(os.path.join(HERE, 'acted.json'), encoding='utf-8'))
choice = json.load(open(WORK + '/choice.json', encoding='utf-8'))
script = json.load(open(os.path.join(ASSETS, 'missions', 'mission1.json'), encoding='utf-8'))
spoken = {l['who'] + '|' + l['text'] for k, ls in script.items() if not k.startswith('_') for l in ls if l['do'] in ('sub', 'subR')}
radio = {l['who'] + '|' + l['text'] for k, ls in script.items() if not k.startswith('_') for l in ls if l['do'] == 'subR'}
# over the squad radio: narrow band, squashed, a touch of grit (gentler than make_voices.RADIO, so the acting still comes through)
RADIO = 'highpass=f=320,lowpass=f=3300,acompressor=threshold=-24dB:ratio=6:attack=2:release=60,acrusher=bits=12:mix=0.25:mode=log'
mpath = os.path.join(ASSETS, 'missions', 'voices.json'); manifest = json.load(open(mpath, encoding='utf-8'))
for key in [k for k in manifest if k not in spoken]: del manifest[key]
RATE = 24000
for key, l in data['lines'].items():
    assert key in spoken, key
    src = choice[key]['path']
    chain = ('silenceremove=start_periods=1:start_threshold=-48dB:start_silence=0.03,areverse,'
             'silenceremove=start_periods=1:start_threshold=-48dB:start_silence=0.08,areverse,highpass=f=90,lowpass=f=9000')
    lo, hi = data['pitch'][key.split('|')[0]]
    had = choice[key].get('pitch', 0)
    if l.get('pitch_to') and not (lo <= had <= hi):   # lower it into the character's range; formants kept, so it still sounds like a voice
        chain = 'rubberband=pitch=%.4f:formant=preserved:pitchq=quality,' % (l['pitch_to'] / had) + chain
        print('   lowered %s from %d Hz to about %d Hz' % (key.split('|')[0], had, l['pitch_to']))
    if key in radio: chain += ',' + RADIO
    raw = subprocess.run(['ffmpeg', '-v', 'error', '-i', src, '-af', chain, '-f', 'f32le', '-ac', '1', '-ar', str(RATE), '-'], check=True, capture_output=True).stdout
    a = np.frombuffer(raw, np.float32).copy()
    win = RATE // 20; rms = np.array([np.sqrt(np.mean(a[i:i + win] ** 2)) for i in range(0, len(a), win)])
    a *= 10 ** (l['level'] / 20) / max(1e-6, np.sqrt(np.mean(rms[rms > rms.max() * 0.15] ** 2)))
    peak = np.abs(a).max()
    if peak > 0.9:   # soft ceiling on the rare peak rather than turning the whole line down
        hot = np.abs(a) > 0.7; a[hot] = np.sign(a[hot]) * (0.7 + 0.2 * np.tanh((np.abs(a[hot]) - 0.7) / 0.2))
    name = 'voice/' + hashlib.sha1((key + os.path.basename(os.path.dirname(src)) + os.path.basename(src) + str(l['level']) + str(l.get('pitch_to')) + ('radio' if key in radio else '')).encode()).hexdigest()[:12]
    subprocess.run(['ffmpeg', '-v', 'error', '-y', '-f', 'f32le', '-ar', str(RATE), '-ac', '1', '-i', '-', '-c:a', 'libvorbis', '-q:a', '5',
                    os.path.join(ASSETS, 'sounds', name + '.ogg')], input=a.astype(np.float32).tobytes(), check=True)
    rms = np.array([np.sqrt(np.mean(a[i:i + win] ** 2)) for i in range(0, len(a), win)])
    env = np.clip(rms / max(1e-6, np.percentile(rms, 95)), 0, 1)
    manifest[key] = {'sound': name, 'secs': round(len(a) / RATE, 2), 'env': [round(float(v), 2) for v in env], 'acted': True}
    print('%5.2f s  %4d dB %s %s' % (len(a) / RATE, l['level'], 'R' if key in radio else ' ', key[:66]))
json.dump(manifest, open(mpath, 'w', encoding='utf-8'), ensure_ascii=False, separators=(',', ':'))
spath = os.path.join(ASSETS, 'sounds.json')
sounds = {k: v for k, v in json.load(open(spath, encoding='utf-8')).items() if not k.startswith('voice/')}
used = sorted({e['sound'] for e in manifest.values()})
for name in used: sounds[name] = {'category': 'voice', 'sounds': ['scp_recovery:' + name]}
json.dump(sounds, open(spath, 'w', encoding='utf-8'), indent=1)
for f in os.listdir(os.path.join(ASSETS, 'sounds', 'voice')):
    if 'voice/' + f[:-4] not in used: os.remove(os.path.join(ASSETS, 'sounds', 'voice', f))
print(len(data['lines']), 'acted lines;', len(manifest), 'voiced lines in all')
