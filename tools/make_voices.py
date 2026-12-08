"""Makes the characters' voice lines with the Kokoro voice engine on this PC (nothing is sent anywhere).

Run with the engine's own Python:  C:/Users/dav20/Tools/kokoro/venv/Scripts/python.exe -I mod/tools/make_voices.py s1:80
Each argument is a scene, optionally with a last second to voice ("s1:80"). Writes one mono OGG per line into
assets/scp_recovery/sounds/voice, a voices.json manifest (length, loudness curve and listeners' reactions, keyed by
"SPEAKER|text") and the sound entries in sounds.json. Lines already made with the same words and voice are kept.
Needs ffmpeg. Voices: Kokoro-82M (Apache 2.0)."""
import hashlib, json, os, subprocess, sys
import numpy as np
from kokoro_onnx import Kokoro

MODELS = os.environ.get('KOKORO_MODELS', 'C:/Users/dav20/Tools/kokoro/models')
ASSETS = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'src', 'main', 'resources', 'assets', 'scp_recovery')
VOICE_DIR = os.path.join(ASSETS, 'sounds', 'voice')

# speaker -> (voice or [(voice, weight)], speed, sound treatment)
INTERCOM = 'highpass=f=130,lowpass=f=7000,acompressor=threshold=-20dB:ratio=3:attack=5:release=80'
RADIO = 'highpass=f=350,lowpass=f=2900,acompressor=threshold=-26dB:ratio=8:attack=2:release=60,acrusher=bits=11:mix=0.35:mode=log'
CAST = {
    'CAPTAIN': ('bm_george', 0.98, INTERCOM),
    'WALKER':   ([('am_fenrir', 0.55), ('bm_lewis', 0.45)], 0.90, INTERCOM),
    'TOMMO':   ('am_puck', 1.08, INTERCOM),
    'DANA':    ('af_sarah', 1.02, INTERCOM),
    'FOUR':    ('am_liam', 1.00, INTERCOM),
    'PILOT':   ('am_eric', 1.12, RADIO),
}
SAY = {'Hm.': 'Hmm.'}   # spellings that make the engine pronounce words correctly
# how listeners take a line: (words in it, who reacts, how)
REACT = [
    ('I just don\'t respect it', 'DANA', 'shake'),
    ('Greatness takes time', 'DANA', 'laugh'),
    ('Nobody turns that camera on', 'TOMMO', 'nod'),
    ('Its face', 'DANA', 'down'),
    ('A warm lobster', 'TOMMO', 'laugh'),
    ('I look like a lobster', 'TOMMO', 'laugh'),
    ('the new guy has jokes', 'DANA', 'laugh'),
]

def main():
    sys.stdout.reconfigure(encoding='utf-8')
    script = json.load(open(os.path.join(ASSETS, 'missions', 'mission1.json'), encoding='utf-8'))
    manifest_path = os.path.join(ASSETS, 'missions', 'voices.json')
    manifest = json.load(open(manifest_path, encoding='utf-8')) if os.path.exists(manifest_path) else {}
    os.makedirs(VOICE_DIR, exist_ok=True)
    engine = None
    wanted = []
    for arg in sys.argv[1:]:
        scene, _, last = arg.partition(':')
        for line in script[scene]:
            if line['do'] in ('sub', 'subR') and line.get('who') in CAST and (not last or line['at'] <= float(last)):
                wanted.append((line['who'], line['text']))
    made = 0
    for who, text in wanted:
        voice, speed, chain = CAST[who]
        key = who + '|' + text
        if manifest.get(key, {}).get('acted'):   # voiced by the acting engine (tools/voice_audition/apply_acted.py): leave it
            print('%5.2f s  %-8s %s  (acted)' % (manifest[key]['secs'], who, text)); continue
        name = 'voice/' + hashlib.sha1(json.dumps([key, voice, speed, chain, SAY], ensure_ascii=False).encode()).hexdigest()[:12]
        target = os.path.join(ASSETS, 'sounds', name + '.ogg')
        if manifest.get(key, {}).get('sound') != name or not os.path.exists(target):
            engine = engine or Kokoro(MODELS + '/kokoro-v1.0.onnx', MODELS + '/voices-v1.0.bin')
            spoken = text
            for a, b in SAY.items():
                spoken = spoken.replace(a, b)
            style = voice if isinstance(voice, str) else sum(engine.get_voice_style(v) * w for v, w in voice)
            samples, rate = engine.create(spoken, voice=style, speed=speed, lang='en-gb' if str(voice).startswith('bm') else 'en-us')
            raw = subprocess.run(['ffmpeg', '-v', 'error', '-f', 'f32le', '-ar', str(rate), '-ac', '1', '-i', '-', '-af', chain,
                                  '-f', 'f32le', '-ar', str(rate), '-ac', '1', '-'], input=samples.astype(np.float32).tobytes(),
                                 check=True, capture_output=True).stdout
            a = np.frombuffer(raw, dtype=np.float32).copy()
            win = rate // 20
            rms = np.array([np.sqrt(np.mean(a[i:i + win] ** 2)) for i in range(0, len(a), win)])
            voiced = rms[rms > rms.max() * 0.15]
            a *= 10 ** (-19 / 20) / max(1e-6, np.sqrt(np.mean(voiced ** 2)))      # every line equally loud
            a *= min(1.0, 10 ** (-1.5 / 20) / max(1e-6, np.abs(a).max()))         # and never clipping
            subprocess.run(['ffmpeg', '-v', 'error', '-y', '-f', 'f32le', '-ar', str(rate), '-ac', '1', '-i', '-',
                            '-c:a', 'libvorbis', '-q:a', '4', target], input=a.tobytes(), check=True)
            env = np.clip(rms / max(1e-6, np.percentile(rms, 95)), 0, 1)
            manifest[key] = {'sound': name, 'secs': round(len(a) / rate, 2), 'env': [round(float(v), 2) for v in env]}
            made += 1
        entry = manifest[key]
        entry.pop('react', None)
        for words, listener, how in REACT:
            if words in text:
                entry['react'] = {'who': listener, 'how': how}
        print('%5.2f s  %-8s %s' % (entry['secs'], who, text))
    json.dump(manifest, open(manifest_path, 'w', encoding='utf-8'), ensure_ascii=False, separators=(',', ':'))
    sounds_path = os.path.join(ASSETS, 'sounds.json')
    sounds = {k: v for k, v in json.load(open(sounds_path, encoding='utf-8')).items() if not k.startswith('voice/')}
    used = sorted({e['sound'] for e in manifest.values()})
    for name in used:
        sounds[name] = {'category': 'voice', 'sounds': ['scp_recovery:' + name]}
    json.dump(sounds, open(sounds_path, 'w', encoding='utf-8'), indent=1)
    for f in os.listdir(VOICE_DIR):                       # lines whose words changed
        if 'voice/' + f[:-4] not in used:
            os.remove(os.path.join(VOICE_DIR, f))
    print('%d lines voiced (%d new)' % (len(wanted), made))

main()
