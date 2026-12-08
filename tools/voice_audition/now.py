"""The six audition lines in today's voice (the same engine and sound treatment the mod uses), and a short clean sample of each
character's current voice, kept so that a new engine can copy who they are. Runs on this PC only.
Run: C:/Users/dav20/Tools/kokoro/venv/Scripts/python.exe -I mod/tools/voice_audition/now.py"""
import json, os, subprocess, sys
import numpy as np

HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(HERE, '..', '..', '..', 'recordings', 'voice-audition')
src = open(os.path.join(HERE, '..', 'make_voices.py'), encoding='utf-8').read()
tool = {'__file__': os.path.join(HERE, '..', 'make_voices.py'), '__name__': 'tool'}
exec(compile(src.rstrip().rsplit('main()', 1)[0], 'make_voices.py', 'exec'), tool)

SAMPLE = ("We keep the line open and we keep it short. Nobody wanders off. Eyes on the person in front of you. "
          "If you are cold, say so. If you are not sure, say that too.")

def save(a, rate, path, chain=None):
    cmd = ['ffmpeg', '-v', 'error', '-y', '-f', 'f32le', '-ar', str(rate), '-ac', '1', '-i', '-']
    if chain: cmd += ['-af', chain]
    subprocess.run(cmd + [path], input=a.astype(np.float32).tobytes(), check=True)

def main():
    sys.stdout.reconfigure(encoding='utf-8')
    os.makedirs(OUT, exist_ok=True)
    data = json.load(open(os.path.join(HERE, 'lines.json'), encoding='utf-8'))
    engine = tool['Kokoro'](tool['MODELS'] + '/kokoro-v1.0.onnx', tool['MODELS'] + '/voices-v1.0.bin')
    def speak(who, text):
        voice, speed, chain = tool['CAST'][who]
        for a, b in tool['SAY'].items(): text = text.replace(a, b)
        style = voice if isinstance(voice, str) else sum(engine.get_voice_style(v) * w for v, w in voice)
        samples, rate = engine.create(text, voice=style, speed=speed, lang='en-gb' if str(voice).startswith('bm') else 'en-us')
        return samples.astype(np.float32), rate, chain
    for l in data['lines']:
        a, rate, chain = speak(l['who'], l['text'])
        tmp = os.path.join(OUT, '_raw.wav'); save(a, rate, tmp, chain)
        b = np.frombuffer(subprocess.run(['ffmpeg', '-v', 'error', '-i', tmp, '-f', 'f32le', '-ac', '1', '-ar', str(rate), '-'], check=True, capture_output=True).stdout, np.float32).copy()
        win = rate // 20; rms = np.array([np.sqrt(np.mean(b[i:i + win] ** 2)) for i in range(0, len(b), win)])
        b *= 10 ** (-19 / 20) / max(1e-6, np.sqrt(np.mean(rms[rms > rms.max() * 0.15] ** 2)))
        b *= min(1.0, 10 ** (-1.5 / 20) / max(1e-6, np.abs(b).max()))
        save(b, rate, os.path.join(OUT, l['id'] + '-now.wav')); os.remove(tmp)
        print('%s  %.1f s  %s' % (l['id'], len(b) / rate, l['who']))
    for who in data['voices']:
        a, rate, _ = speak(who, SAMPLE)
        save(a, rate, os.path.join(OUT, 'sample-' + {'CAPTAIN': 'captain', 'WALKER': 'walker', 'TOMMO': 'tommo', 'DANA': 'dana'}[who] + '.wav'))
        print('sample %-8s %.1f s' % (who, len(a) / rate))

main()
