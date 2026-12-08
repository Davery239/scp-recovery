"""What can be measured about the takes without hearing them: length, natural level, how voiced it is (a whisper is mostly not),
pitch and how much it moves, and the longest silence."""
import json, os, subprocess, sys
import numpy as np
sys.stdout.reconfigure(encoding='utf-8')
HERE = os.path.dirname(os.path.abspath(__file__)); OUT = os.path.join(HERE, '..', '..', '..', 'recordings', 'voice-audition')
data = json.load(open(os.path.join(HERE, 'lines.json'), encoding='utf-8'))
print('%-14s %-5s %5s %7s %7s %7s %8s %7s' % ('line', 'take', 'secs', 'level', 'voiced', 'pitch', 'movement', 'gap'))
for l in data['lines']:
    for k in ('now', 'cb1', 'cb2', 'qw1', 'qw2'):
        a = np.frombuffer(subprocess.run(['ffmpeg', '-v', 'error', '-i', os.path.join(OUT, '%s-%s.wav' % (l['id'], k)), '-f', 'f32le', '-ac', '1', '-ar', '16000', '-'], capture_output=True, check=True).stdout, np.float32)
        peak = np.abs(a).max(); loud = np.where(np.abs(a) > peak * 0.04)[0]; a = a[loud[0]:loud[-1] + 1]
        win, f0, act, voiced, sil, longest = 640, [], 0, 0, 0, 0
        gate = np.sqrt(np.mean(a ** 2)) * 0.25
        for i in range(0, len(a) - win, 320):
            s = a[i:i + win] - a[i:i + win].mean()
            if np.sqrt(np.mean(s ** 2)) < gate: sil += 1; longest = max(longest, sil); continue
            sil = 0; act += 1
            ac = np.correlate(s, s, 'full')[win - 1:]; lo, hi = 16000 // 400, 16000 // 70; j = lo + int(np.argmax(ac[lo:hi]))
            if ac[j] > 0.4 * ac[0]: voiced += 1; f0.append(16000 / j)
        move = 12 * np.log2(np.percentile(f0, 90) / np.percentile(f0, 10)) if len(f0) > 4 else 0
        print('%-14s %-5s %5.1f %6.0fdB %6.0f%% %5.0fHz %6.1fst %6.2fs' % (l['id'], k, len(a) / 16000, 20 * np.log10(np.sqrt(np.mean(a ** 2))), 100 * voiced / max(1, act), np.median(f0) if f0 else 0, move, longest * 0.02))
