"""Two Qwen3-TTS takes of each audition line: the voice is described in words and the acting is given as an instruction. Offline.
Run: C:/Users/dav20/Tools/voice-audition/qw/Scripts/python.exe -I mod/tools/voice_audition/gen_qwen.py"""
import json, os, sys, time
os.environ.update(HF_HUB_OFFLINE='1', HF_HUB_DISABLE_TELEMETRY='1', HF_HOME='C:/Users/dav20/Tools/voice-audition/models/.hf')
import torch, soundfile as sf
from qwen_tts import Qwen3TTSModel
HERE = os.path.dirname(os.path.abspath(__file__)); OUT = os.path.join(HERE, '..', '..', '..', 'recordings', 'voice-audition')
data = json.load(open(os.path.join(HERE, 'lines.json'), encoding='utf-8'))
sys.stdout.reconfigure(encoding='utf-8')
model = Qwen3TTSModel.from_pretrained('C:/Users/dav20/Tools/voice-audition/models/qwen-voicedesign', device_map='cuda:0', dtype=torch.bfloat16, attn_implementation='sdpa')
for l in data['lines']:
    instruct = data['voices'][l['who']] + ' Delivery: ' + l['feel']
    if all(os.path.exists(os.path.join(OUT, '%s-qw%d.wav' % (l['id'], n))) for n in (1, 2)): continue   # already made
    kept, seed = 0, 21
    while kept < 2 and seed < 29:
        torch.manual_seed(seed); torch.cuda.manual_seed_all(seed); t = time.time()
        wavs, sr = model.generate_voice_design(text=l['say'], language='English', instruct=instruct, max_new_tokens=300)
        a = wavs[0]; secs = len(a) / sr; seed += 1
        words = len(l['say'].split())
        if not (0.25 * words <= secs <= 1.2 * words + 2.5) or abs(a).max() < 0.02:
            print('%s rejected: %.1f s for %d words' % (l['id'], secs, words), flush=True); continue
        kept += 1
        sf.write(os.path.join(OUT, '%s-qw%d.wav' % (l['id'], kept)), a, sr)
        print('%s take %d: %.1f s (made in %.0f s)' % (l['id'], kept, secs, time.time() - t), flush=True)
print('peak graphics memory %.1f GB' % (torch.cuda.max_memory_allocated() / 1e9))
