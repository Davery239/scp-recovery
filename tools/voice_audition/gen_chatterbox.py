"""Two Chatterbox takes of each audition line, copying each character from the short sample of today's voice. Offline.
Run: C:/Users/dav20/Tools/voice-audition/cb/Scripts/python.exe -I mod/tools/voice_audition/gen_chatterbox.py"""
import json, os, sys, time
os.environ.update(HF_HUB_OFFLINE='1', HF_HUB_DISABLE_TELEMETRY='1', HF_HOME='C:/Users/dav20/Tools/voice-audition/models/.hf')
import torch, soundfile as sf
from chatterbox.tts import ChatterboxTTS
HERE = os.path.dirname(os.path.abspath(__file__)); OUT = os.path.join(HERE, '..', '..', '..', 'recordings', 'voice-audition')
data = json.load(open(os.path.join(HERE, 'lines.json'), encoding='utf-8'))
SAMPLE = {'CAPTAIN': 'captain', 'WALKER': 'walker', 'TOMMO': 'tommo', 'DANA': 'dana'}
sys.stdout.reconfigure(encoding='utf-8')
model = ChatterboxTTS.from_local('C:/Users/dav20/Tools/voice-audition/models/chatterbox', device='cuda')
for l in data['lines']:
    ref = os.path.join(OUT, 'sample-%s.wav' % SAMPLE[l['who']])
    kept, seed = 0, 11
    while kept < 2 and seed < 19:
        torch.manual_seed(seed); torch.cuda.manual_seed_all(seed); t = time.time()
        wav = model.generate(l['say'], audio_prompt_path=ref, exaggeration=l['exaggeration'], cfg_weight=l['cfg'])
        a = wav.squeeze(0).cpu().numpy(); secs = len(a) / model.sr; seed += 1
        words = len(l['say'].split())
        if not (0.25 * words <= secs <= 1.2 * words + 2.5) or abs(a).max() < 0.02:
            print('%s rejected: %.1f s for %d words' % (l['id'], secs, words), flush=True); continue
        kept += 1
        sf.write(os.path.join(OUT, '%s-cb%d.wav' % (l['id'], kept)), a, model.sr)
        print('%s take %d: %.1f s (made in %.0f s)' % (l['id'], kept, secs, time.time() - t), flush=True)
print('peak graphics memory %.1f GB' % (torch.cuda.max_memory_allocated() / 1e9))
