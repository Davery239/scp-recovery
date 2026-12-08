# Synthesises all cutscene sounds and the opening score. Needs numpy and ffmpeg. Run: python make_cine_audio.py
import numpy as np, os, subprocess, tempfile, wave, json
HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(HERE, "..", "src", "main", "resources", "assets", "scp_recovery", "sounds")
os.makedirs(OUT, exist_ok=True)
SR = 44100
rng = np.random.default_rng(96)

def noise(n): return rng.standard_normal(n)
def shape_noise(n, f_lo, f_hi, slope=0.0):
    """Noise limited to a frequency band, with an optional spectral tilt (slope in dB/oct-like power)."""
    spec = np.fft.rfft(noise(n)); f = np.fft.rfftfreq(n, 1 / SR)
    g = ((f >= f_lo) & (f <= f_hi)).astype(float)
    g *= np.where(f > 1, (f / 1000.0 + 0.05) ** slope, 0)
    # soften band edges
    k = max(1, int(len(g) * 0.002)); g = np.convolve(g, np.ones(k) / k, mode="same")
    x = np.fft.irfft(spec * g, n); return x / (np.max(np.abs(x)) + 1e-9)
def lowpass(x, fc):
    spec = np.fft.rfft(x); f = np.fft.rfftfreq(len(x), 1 / SR); spec *= 1 / (1 + (f / fc) ** 4); return np.fft.irfft(spec, len(x))
def highpass(x, fc):
    spec = np.fft.rfft(x); f = np.fft.rfftfreq(len(x), 1 / SR); spec *= 1 - 1 / (1 + (f / fc) ** 4); return np.fft.irfft(spec, len(x))
def t_(sec): return np.arange(int(sec * SR)) / SR
def env_ad(n, a, d): 
    t = np.arange(n) / SR; return np.minimum(t / max(a, 1e-4), 1) * np.exp(-t / d)
def reverb(x, sec=2.6, wet=0.35, stereo=False):
    n = int(sec * SR); t = np.arange(n) / SR
    def ir(): 
        r = noise(n) * np.exp(-t / (sec / 4.5)); r = lowpass(r, 4500); r[0] = 0; return r
    def conv(a, r):
        L = len(a) + len(r); F = 1 << (L - 1).bit_length(); return np.fft.irfft(np.fft.rfft(a, F) * np.fft.rfft(r, F), F)[:len(a)]
    if stereo:
        l = conv(x, ir()); r_ = conv(x, ir()); m = max(np.max(np.abs(l)), 1e-9)
        return np.stack([x + wet * 3 * l / m * np.max(np.abs(x)), x + wet * 3 * r_ / m * np.max(np.abs(x))], axis=1)
    w = conv(x, ir()); return x + wet * 3 * w / max(np.max(np.abs(w)), 1e-9) * np.max(np.abs(x))
def loopify(x, xf):
    """Make x loop seamlessly by cross-fading its tail into its head."""
    n = len(x) - xf; out = x[:n].copy(); fade = np.linspace(0, 1, xf)
    out[:xf] = out[:xf] * fade + x[n:] * (1 - fade); return out
def norm(x, peak=0.85): return x / (np.max(np.abs(x)) + 1e-9) * peak
def write(name, x, stereo=False, q=4):
    x = np.clip(x, -1, 1); data = (x * 32767).astype("<i2")
    tmp = os.path.join(tempfile.gettempdir(), name + ".wav")
    with wave.open(tmp, "wb") as w:
        w.setnchannels(2 if stereo else 1); w.setsampwidth(2); w.setframerate(SR); w.writeframes(data.tobytes())
    subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-i", tmp, "-c:a", "libvorbis", "-q:a", str(q), os.path.join(OUT, name + ".ogg")], check=True)
    os.remove(tmp); print("wrote", name, round(len(x) / SR, 1), "s")

# ---------- wind (loop) ----------
n = SR * 26
w = shape_noise(n, 60, 2200, slope=-1.2)
gust = 0.55 + 0.45 * (np.sin(2 * np.pi * t_(26) / 6.5 + 1) * 0.5 + np.sin(2 * np.pi * t_(26) / 11.3) * 0.5)
gust2 = lowpass(noise(n), 0.6); gust2 = gust2 / np.max(np.abs(gust2))
w = lowpass(w, 1800) * (0.5 * gust + 0.5 * (0.6 + 0.4 * gust2)) + 0.15 * highpass(shape_noise(n, 1500, 6000), 1500) * gust
write("wind_loop", norm(loopify(w, SR * 3), 0.8))

# ---------- rotor (loop): blade slap + turbine whine + rumble ----------
dur = 4.0; n = int(SR * dur); t = t_(dur); rate = 13.5
x = np.zeros(n)
for i in range(int(rate * dur)):
    p = int(i / rate * SR); L = int(0.05 * SR)
    burst = lowpass(noise(L), 700) * np.exp(-np.arange(L) / (0.011 * SR)); 
    thump = np.sin(2 * np.pi * 52 * np.arange(L) / SR) * np.exp(-np.arange(L) / (0.02 * SR))
    x[p:p + L] += 1.0 * burst + 0.9 * thump
amod = 1 + 0.15 * np.sin(2 * np.pi * t / dur * 3)
whine = 0.07 * (np.sin(2 * np.pi * 1180 * t) + 0.5 * np.sin(2 * np.pi * 2360 * t)) * (1 + 0.3 * np.sin(2 * np.pi * t / dur * 2))
rumble = 0.25 * lowpass(noise(n), 120)
x = (x * amod + whine + rumble)
write("rotor_loop", norm(x, 0.85))

# ---------- low drone (loop) ----------
dur = 16; t = t_(dur)
def tone(f, amp, det=0.0):
    f = round(f * dur) / dur   # integer number of cycles so the loop is seamless
    return amp * (np.sin(2 * np.pi * f * t) + 0.5 * np.sin(2 * np.pi * (f * 2 + det) * t + 1.3) + 0.25 * np.sin(2 * np.pi * f * 3 * t + 2.1))
d = tone(36.7, 1.0) + tone(73.4, 0.5, 0.0625) + tone(110.0, 0.3, 0.125) + tone(174.6, 0.15, 0.1875)
d *= 0.8 + 0.2 * np.sin(2 * np.pi * t / dur * 2)
d += 0.08 * lowpass(noise(len(t)), 300)
write("drone_loop", norm(d, 0.8))

# ---------- tape hiss (loop) & radio static ----------
n = SR * 6; h = highpass(shape_noise(n, 2500, 14000, slope=0.2), 2500) * (0.8 + 0.2 * np.sin(2 * np.pi * t_(6) * 0.5))
write("tape_hiss", norm(loopify(h, SR // 2), 0.5))
n = int(SR * 0.7); s = shape_noise(n, 400, 6000) * (rng.random(n // 40 + 1).repeat(40)[:n] > 0.15)
s *= np.minimum(np.arange(n) / (0.02 * SR), 1) * np.exp(-np.arange(n) / (0.35 * SR)); 
s += 0.25 * np.sin(2 * np.pi * 1000 * t_(0.7)) * (np.arange(n) < 0.07 * SR)
write("radio_static", norm(s, 0.7))
n = int(SR * 0.25); b = (shape_noise(n, 300, 5000) + 0.5 * np.sin(2 * np.pi * 1500 * t_(0.25))) * (np.arange(n) < n * 0.9) * np.exp(-np.arange(n) / (0.15 * SR))
write("radio_click", norm(b, 0.6))

# ---------- impacts ----------
dur = 5.0; n = int(SR * dur); t = t_(dur)
fsweep = 28 + 60 * np.exp(-t / 0.35); ph = 2 * np.pi * np.cumsum(fsweep) / SR
b = np.sin(ph) * np.exp(-t / 1.1) + 0.5 * lowpass(noise(n), 400) * np.exp(-t / 0.25) + 0.3 * np.sin(2 * np.pi * 21 * t) * np.exp(-t / 2.0)
b[:int(0.003 * SR)] *= np.linspace(0, 1, int(0.003 * SR))
write("boom", norm(reverb(b, 3.0, 0.3), 0.95))
dur = 8.0; n = int(SR * dur); t = t_(dur)
nz = shape_noise(n, 80, 9000); sweep = 150 * (2 ** (t / dur * 4.5)); ph = 2 * np.pi * np.cumsum(sweep) / SR
r = (0.6 * np.sin(ph) + 0.4 * lowpass(nz, 8000)) * (t / dur) ** 2.2; r[-int(0.05 * SR):] *= np.linspace(1, 0, int(0.05 * SR))
write("riser", norm(r, 0.85))
dur = 2.0; n = int(SR * dur); t = t_(dur)
sw = highpass(shape_noise(n, 300, 9000), 400) * np.sin(np.pi * (t / dur)) ** 2
write("whoosh", norm(sw, 0.7))
dur = 1.4; n = int(SR * dur); t = t_(dur)
f = 0.5 * np.sin(2 * np.pi * 1800 * t) * np.exp(-t / 0.5) + 0.3 * shape_noise(n, 2000, 12000) * np.exp(-t / 0.25)   # camera-flash style ring
write("flare", norm(f, 0.6))

# ---------- opening score (stereo, 84 s) ----------
D = 80.0; n = int(SR * D); t = t_(D); N2 = n + 12 * SR
def pad(freqs, start, length, amp=1.0, attack=3.0, release=4.0):
    out = np.zeros(N2); i0 = int(start * SR); L = int(length * SR); tt = np.arange(L) / SR
    env = np.minimum(tt / attack, 1) * np.minimum((length - tt) / release, 1); env = np.clip(env, 0, 1)
    for f in freqs:
        for det in (-0.35, 0.0, 0.4):
            ff = f * (1 + det * 0.004); ph = 2 * np.pi * ff * tt
            out[i0:i0 + L] += (np.sin(ph) + 0.4 * np.sin(2 * ph + 0.5) + 0.2 * np.sin(3 * ph + 1.0)) * env * amp / 3
    return out
NOTE = {"D2": 73.4, "A2": 110.0, "D3": 146.8, "F3": 174.6, "A3": 220.0, "C3": 130.8, "E3": 164.8, "Bb2": 116.5, "F2": 87.3, "G2": 98.0, "Bb3": 233.1, "D4": 293.7, "G3": 196.0}
score = np.zeros(N2)
chords = [(0, 20, ["D2", "A2", "F3", "A3"]), (18, 22, ["Bb2", "F3", "D4"]), (38, 20, ["G2", "D3", "Bb3", "D4"]), (56, 28, ["D2", "A2", "D3", "F3", "A3"])]
for s0, ln, ns in chords: score += pad([NOTE[k] for k in ns], s0, ln, 0.55)
score += 0.35 * lowpass(noise(N2), 90) * (0.4 + 0.6 * np.sin(np.pi * np.arange(N2) / SR / D).clip(0, 1) ** 2)
# bell motif (hope, slightly cold), and a slow pulse that quickens before the title
def bell(f, start, amp=0.5):
    out = np.zeros(N2); i0 = int(start * SR); L = int(6 * SR); tt = np.arange(L) / SR
    sig = sum(a * np.sin(2 * np.pi * f * m * tt) * np.exp(-tt / (3.2 / m ** 0.8)) for m, a in ((1, 1), (2.76, 0.35), (5.4, 0.15), (0.5, 0.4)))
    out[i0:i0 + L] = sig * amp; return out
motif = [("D4", 9.0), ("A3", 12.5), ("F3", 16.0), ("E3", 19.5), ("D4", 41.0), ("F3", 44.5), ("G3", 48.0), ("A3", 52.0)]
for k, tm in motif: score += bell(NOTE[k] * 2, tm, 0.42)
for k, tm in motif[:4]: score += bell(NOTE[k] * 4, tm + 0.35, 0.12)
def pulse(freq, start, end, rate):
    out = np.zeros(N2); tm = start
    while tm < end:
        i0 = int(tm * SR); L = int(0.45 * SR); tt = np.arange(L) / SR
        out[i0:i0 + L] += np.sin(2 * np.pi * freq * tt) * np.exp(-tt / 0.1) * 0.9
        tm += rate(tm)
    return out
score += pulse(55, 24.0, 58.0, lambda tm: 2.0 if tm < 44 else max(0.5, 2.0 - (tm - 44) * 0.12))
# strings swell into the title (60-65 s) then a long exhale
sw = np.zeros(N2); i0 = int(54 * SR); L = int(11 * SR); tt = np.arange(L) / SR
sw_env = (tt / 6.0).clip(0, 1) ** 2 * np.clip((11 - tt) / 2.5, 0, 1)
for f in (293.7, 440.0, 587.3, 698.5):
    sw[i0:i0 + L] += np.sin(2 * np.pi * f * tt + 0.3 * np.sin(2 * np.pi * 5.5 * tt)) * sw_env * 0.11
score += sw
score = lowpass(score[:n], 9000)
stereo = reverb(score, 3.2, 0.5, stereo=True)
stereo *= np.clip(np.minimum(t / 3.0, 1) * np.minimum((D - t) / 6.0, 1), 0, 1)[:, None]
write("opening_score", norm(stereo, 0.8), stereo=True, q=5)

json.dump({n: {"sounds": [f"scp_recovery:{n}"], "category": "master" if n != "opening_score" else "music"} for n in
           ["wind_loop", "rotor_loop", "drone_loop", "tape_hiss", "radio_static", "radio_click", "boom", "riser", "whoosh", "flare", "opening_score"]},
          open(os.path.join(OUT, "..", "sounds.json"), "w"), indent=1)
print("done")
