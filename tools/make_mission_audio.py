# New Mission 1 sounds: rifle, reload, sob, scream, gargle, scrape, kill. Run with the scratchpad venv python (needs numpy + ffmpeg).
import numpy as np, os, json, subprocess, wave, tempfile
HERE = os.path.dirname(os.path.abspath(__file__))
RES = os.path.join(HERE, "..", "src", "main", "resources", "assets", "scp_recovery")
OUT = os.path.join(RES, "sounds"); os.makedirs(OUT, exist_ok=True)
SR = 44100; rng = np.random.default_rng(7)
def N(n): return rng.standard_normal(n)
def T(s): return np.arange(int(s*SR))/SR
def lp(x, fc):
    sp = np.fft.rfft(x); f = np.fft.rfftfreq(len(x), 1/SR); return np.fft.irfft(sp/(1+(f/fc)**4), len(x))
def hp(x, fc):
    sp = np.fft.rfft(x); f = np.fft.rfftfreq(len(x), 1/SR); return np.fft.irfft(sp*(1-1/(1+(f/fc)**4)), len(x))
def norm(x, p=0.85): return x/(np.max(np.abs(x))+1e-9)*p
def write(name, x):
    x = np.clip(x, -1, 1); tmp = tempfile.mktemp(suffix=".wav")
    with wave.open(tmp, "wb") as w:
        w.setnchannels(1); w.setsampwidth(2); w.setframerate(SR); w.writeframes((x*32767).astype("<i2").tobytes())
    subprocess.run(["ffmpeg","-y","-loglevel","error","-i",tmp,"-c:a","libvorbis","-q:a","4",os.path.join(OUT,name+".ogg")], check=True); os.remove(tmp)
def reverb(x, sec=1.6, wet=0.3):
    n = int(sec*SR); t = np.arange(n)/SR; r = lp(N(n)*np.exp(-t/(sec/4)), 4000); r[0]=0
    L = len(x)+n; F = 1<<(L-1).bit_length(); w = np.fft.irfft(np.fft.rfft(x,F)*np.fft.rfft(r,F),F)[:len(x)]
    return x + wet*3*w/(np.max(np.abs(w))+1e-9)*np.max(np.abs(x))
def vocal(f0, dur, formants=((700,1),(1200,.6),(2600,.3)), vib=0.0, f1=None):
    t = T(dur); f = np.linspace(f0, f1 if f1 else f0, len(t)) * (1+vib*np.sin(2*np.pi*5.5*t))
    ph = 2*np.pi*np.cumsum(f)/SR; x = sum(np.sin(ph*k)/k for k in range(1,18))
    x = x + 0.25*lp(N(len(t)),3000)
    sp = np.fft.rfft(x); fr = np.fft.rfftfreq(len(x),1/SR)
    g = sum(a*np.exp(-((fr-c)/180)**2) for c,a in formants)
    return np.fft.irfft(sp*(g+0.05), len(x))
# rifle shot
t = T(1.6); shot = (hp(N(len(t)),200)*np.exp(-t/0.05)*1.0 + lp(N(len(t)),300)*np.exp(-t/0.18)*1.4 + np.sin(2*np.pi*60*t)*np.exp(-t/0.12)); write("rifle_shot", norm(reverb(shot,1.4,0.35)))
# reload: two metallic clicks
t = T(0.9); x = np.zeros(len(t))
for s in (0.1, 0.55):
    i = int(s*SR); k = T(0.12); x[i:i+len(k)] += hp(N(len(k)),1500)*np.exp(-k/0.015) + np.sin(2*np.pi*1900*k)*np.exp(-k/0.02)*0.3
write("reload", norm(x))
# sob: breathy, wavering, 4 s
t = T(4.5); x = np.zeros(len(t))
for s in (0.0, 1.5, 3.0):
    d = 1.3; v = vocal(300, d, vib=0.03, f1=240) * np.sin(np.pi*np.linspace(0,1,int(d*SR)))**1.5
    br = hp(lp(N(len(v)),2500),400)*0.6*np.sin(np.pi*np.linspace(0,1,len(v)))
    i = int(s*SR); x[i:i+len(v)] += (v/np.max(np.abs(v)) + br)
write("sob", norm(reverb(x,2.0,0.4), 0.7))
# low sob (quiet, closer)
write("sob_low", norm(lp(reverb(x,2.4,0.5),1800), 0.5))
# gargle 1.4 s
t = T(1.4); g = vocal(110, 1.4, ((400,1),(900,.5)), f1=90) * (0.6+0.4*np.sin(2*np.pi*28*t)); g += 0.4*lp(N(len(t)),900)*(0.5+0.5*np.sin(2*np.pi*23*t)); write("gargle", norm(reverb(g,1.2,0.25)))
# scream: rising, distorted, 8 s
t = T(8.0); f = 330 + 520*np.linspace(0,1,len(t))**1.5; ph = 2*np.pi*np.cumsum(f*(1+0.02*np.sin(2*np.pi*7*t)))/SR
s = sum(np.sin(ph*k)/k**0.8 for k in range(1,12)); s = np.tanh(3*s) + 0.5*hp(N(len(t)),2000)*np.linspace(0.1,1,len(t))
sp = np.fft.rfft(s); fr = np.fft.rfftfreq(len(s),1/SR); s = np.fft.irfft(sp*(np.exp(-((fr-1400)/900)**2)+np.exp(-((fr-3200)/1200)**2)*0.7+0.1), len(s))
s *= np.minimum(1, t/1.0)**2 * np.where(t>7.2, np.clip((8-t)/0.8,0,1), 1); write("scream", norm(reverb(s,2.0,0.3)))
# scrape: stone on stone
t = T(1.8); sc = lp(hp(N(len(t)),500),2500)*(np.sin(np.pi*t/1.8)**2)*(0.6+0.4*np.sin(2*np.pi*14*t)); write("scrape", norm(sc,0.6))
# short kill: thump + wet crack + cut
t = T(0.7); k = lp(N(len(t)),500)*np.exp(-t/0.08)*1.2 + np.sin(2*np.pi*55*t)*np.exp(-t/0.2) + hp(N(len(t)),1500)*np.exp(-t/0.02)*0.5; write("kill_short", norm(k))
snd = {}
p = os.path.join(RES, "sounds.json"); snd = json.load(open(p))
for n in ["rifle_shot","reload","sob","sob_low","gargle","scream","scrape","kill_short"]:
    snd[n] = {"sounds": ["scp_recovery:"+n], "category": "master"}
json.dump(snd, open(p,"w"), indent=1)
print("ok")
