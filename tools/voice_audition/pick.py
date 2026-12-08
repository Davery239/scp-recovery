"""Chooses, for every character, the most typical of the reference takes, and for every line the take that sounds most like that
character without being broken (too short or long for its words, nearly silent). Voices are compared with Chatterbox's voice
matcher. Nobody can hear here, so this keeps voices consistent; it cannot judge the acting or the words.
Run: C:/Users/dav20/Tools/voice-audition/cb/Scripts/python.exe -I mod/tools/voice_audition/pick.py"""
import hashlib, json, os, sys
import numpy as np, torch, soundfile as sf, librosa
from safetensors.torch import load_file
from chatterbox.models.voice_encoder import VoiceEncoder
HERE = os.path.dirname(os.path.abspath(__file__)); WORK = 'C:/Users/dav20/Tools/voice-audition/work'
data = json.load(open(os.path.join(HERE, 'acted.json'), encoding='utf-8'))
sys.stdout.reconfigure(encoding='utf-8')
ve = VoiceEncoder(); ve.load_state_dict(load_file('C:/Users/dav20/Tools/voice-audition/models/chatterbox/ve.safetensors')); ve.to('cuda').eval()
def embed(path):
    a, sr = sf.read(path, dtype='float32'); a = librosa.resample(a, orig_sr=sr, target_sr=16000)
    e = np.asarray(ve.embeds_from_wavs([a], sample_rate=16000, as_spk=False))[0]
    return e / np.linalg.norm(e), a
anchors, choice, tone = {}, {}, {}
before = json.load(open(WORK + '/choice.json', encoding='utf-8')) if os.path.exists(WORK + '/choice.json') else {}
def pitch(a):
    """Median speaking pitch in Hz (a is 16 kHz)."""
    f0 = librosa.pyin(a, fmin=60, fmax=450, sr=16000, frame_length=1024)[0]
    return float(np.nanmedian(f0)) if np.isfinite(f0).any() else 0.0
def semitones(a, b): return 12 * np.log2(max(a, 1) / max(b, 1))
for who in data['voices']:
    tag = data.get('tags', {}).get(who) or hashlib.sha1(who.encode()).hexdigest()[:6]
    paths = ['%s/anchor/%s-%d.wav' % (WORK, tag, n) for n in range(6)]
    got = [embed(p) for p in paths]; E = np.array([g[0] for g in got]); hz = [pitch(g[1]) for g in got]; score = (E @ E.T).mean(1)
    lo, hi = data['pitch'][who]
    inside = [n for n in range(6) if lo <= hz[n] <= hi]
    best = max(inside or range(6), key=lambda n: score[n] if inside else -abs(semitones(hz[n], (lo * hi) ** 0.5)))
    anchors[who] = E[best]; tone[who] = hz[best]
    print('%-8s reference take %d at %.0f Hz (typicality %.2f; takes %s Hz)' % (who, best, hz[best], score[best], ' '.join('%.0f' % h for h in hz)))
    choice['anchor:' + who] = paths[best]
for key, l in data['lines'].items():
    who = key.split('|')[0]
    folder = '%s/lines/%s' % (WORK, hashlib.sha1(json.dumps([key, l['say'], l['feel'], data['voices'][who]], ensure_ascii=False).encode()).hexdigest()[:12])
    words = len(l['say'].replace('...', ' ').split()); rows = []
    for n in range(8):
        p = '%s/%d.wav' % (folder, n)
        e, a = embed(p)
        loud = np.where(np.abs(a) > np.abs(a).max() * 0.04)[0]; secs = (loud[-1] - loud[0]) / 16000 if len(loud) > 1 else 0
        win = 320; r = np.array([np.sqrt(np.mean(a[i:i + win] ** 2)) for i in range(loud[0], max(loud[0] + 1, loud[-1] - win), win)])
        gap, run = 0, 0
        for x in r: run = run + 1 if x < r.max() * 0.04 else 0; gap = max(gap, run)
        rows.append((n, p, float(e @ anchors[who]), secs, gap * 0.02, pitch(a)))
    usual = float(np.median([r[3] for r in rows]))
    ok = [r for r in rows if 0.18 * words <= r[3] <= 0.8 * words + 2.0 and abs(r[3] - usual) <= 0.45 * usual + 0.4 and r[4] <= 1.5] or rows
    lo, hi = data['pitch'][who]
    tuned = [r for r in ok if lo <= r[5] <= hi]
    if not tuned: print('NO TAKE IN RANGE for', key[:50], ' '.join('%.0f' % r[5] for r in rows))
    kept = [r for r in tuned if before.get(key, {}).get('path') == r[1]]   # a line already chosen and in range stays as it is
    n, p, sim, secs, gap, hz = (kept or [max(tuned or ok, key=lambda r: r[2] - 0.08 * max(0, r[4] - 0.7) - 0.025 * abs(semitones(r[5], tone[who])))])[0]
    choice[key] = {'path': p, 'similarity': round(sim, 3), 'secs': round(secs, 2), 'longest_gap': round(gap, 2), 'pitch': round(hz), 'fit': len(tuned)}
    print('%.2f  %4.0f Hz  %4.1f s  take %d (%d in range%s)  %s' % (sim, hz, secs, n, len(tuned), ', unchanged' if kept else '', key[:52]))
json.dump(choice, open(WORK + '/choice.json', 'w', encoding='utf-8'), ensure_ascii=False, indent=1)
