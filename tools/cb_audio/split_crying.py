"""Pulls the crying out of SCP: Containment Breach's 096 idle sound (SFX/Music/096.ogg: crying over a background drone).
The drone repeats and the sobs do not, so a repeating-pattern filter (REPET-SIM, librosa nn_filter) estimates the background
and a soft mask keeps the rest. Containment Breach is CC BY-SA 3.0 (Undertow Games and contributors).
Run: <qw venv python> -I tools/cb_audio/split_crying.py <096.ogg> <out_crying.wav> <out_background.wav>"""
import sys
import numpy as np, librosa, soundfile as sf

src, out_fg, out_bg = sys.argv[1:4]
y, sr = librosa.load(src, sr=44100, mono=True)
S, phase = librosa.magphase(librosa.stft(y, n_fft=4096, hop_length=1024))
# background: each frame replaced by the median of the frames that look most like it (at least 2 s apart)
bg = librosa.decompose.nn_filter(S, aggregate=np.median, metric='cosine', width=int(librosa.time_to_frames(2, sr=sr, hop_length=1024)))
bg = np.minimum(S, bg)
margin_fg, power = 4, 2
mask_fg = librosa.util.softmask(S - bg, margin_fg * bg, power=power)
mask_bg = librosa.util.softmask(bg, margin_fg * (S - bg), power=power)
fg = librosa.istft(mask_fg * S * phase, hop_length=1024, length=len(y))
bk = librosa.istft(mask_bg * S * phase, hop_length=1024, length=len(y))
sf.write(out_fg, fg, sr); sf.write(out_bg, bk, sr)
print('crying %.1f dB, background %.1f dB (rms)' % (20 * np.log10(np.sqrt(np.mean(fg ** 2)) + 1e-9), 20 * np.log10(np.sqrt(np.mean(bk ** 2)) + 1e-9)))
