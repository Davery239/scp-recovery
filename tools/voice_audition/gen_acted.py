"""Takes for the acted lines: a handful of reference takes of each character's voice, then several takes of every line.
Run: C:/Users/dav20/Tools/voice-audition/qw/Scripts/python.exe -I mod/tools/voice_audition/gen_acted.py"""
import hashlib, json, os, sys
os.environ.update(HF_HUB_OFFLINE='1', HF_HUB_DISABLE_TELEMETRY='1', HF_HOME='C:/Users/dav20/Tools/voice-audition/models/.hf')
import torch, soundfile as sf
from qwen_tts import Qwen3TTSModel
HERE = os.path.dirname(os.path.abspath(__file__)); WORK = 'C:/Users/dav20/Tools/voice-audition/work'
data = json.load(open(os.path.join(HERE, 'acted.json'), encoding='utf-8'))
sys.stdout.reconfigure(encoding='utf-8')
ANCHORS, TAKES = 6, 8
model = Qwen3TTSModel.from_pretrained('C:/Users/dav20/Tools/voice-audition/models/qwen-voicedesign', device_map='cuda:0', dtype=torch.bfloat16, attn_implementation='sdpa')
def make(path, text, instruct, seed):
    if os.path.exists(path): return
    torch.manual_seed(seed); torch.cuda.manual_seed_all(seed)
    wavs, sr = model.generate_voice_design(text=text, language='English', instruct=instruct, max_new_tokens=360)
    os.makedirs(os.path.dirname(path), exist_ok=True); sf.write(path, wavs[0], sr)
    print(os.path.relpath(path, WORK), '%.1f s' % (len(wavs[0]) / sr), flush=True)
for who, desc in data['voices'].items():
    for n in range(ANCHORS):
        make('%s/anchor/%s-%d.wav' % (WORK, data.get('tags', {}).get(who) or hashlib.sha1(who.encode()).hexdigest()[:6], n), data['sample'], desc + ' Delivery: calm, natural speaking voice.', 100 + n)
for key, l in data['lines'].items():
    who = key.split('|')[0]
    folder = '%s/lines/%s' % (WORK, hashlib.sha1(json.dumps([key, l['say'], l['feel'], data['voices'][who]], ensure_ascii=False).encode()).hexdigest()[:12])
    for n in range(TAKES):
        make('%s/%d.wav' % (folder, n), l['say'], data['voices'][who] + ' Delivery: ' + l['feel'], 200 + n)
print('done')
