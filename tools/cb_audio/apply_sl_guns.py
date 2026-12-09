"""The rifle's shot and reload from SCP: Secret Laboratory (Northwood Studios, CC BY-SA 3.0): the E11 rifle, the Foundation's own.
The reload is put together from the E11's magazine and bolt sounds so each click lands on the 2.5 s reload animation
(viewmodel.animation.json: magazine out at 0.55 s, new magazine in at 1.5 s, bolt forward at 1.84 s).
Mono (Minecraft places mono sounds in the world), peaks at the old made-up sounds' levels.
The game's sounds are unpacked to SCP-Mod/sl-sounds/ first (see that folder's README).
Run from mod/:  python tools/cb_audio/apply_sl_guns.py ../sl-sounds"""
import os, subprocess, sys
import numpy as np

SL = os.path.join(sys.argv[1], 'guns')
OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', '..', 'src', 'main', 'resources', 'assets', 'scp_recovery', 'sounds')
SR = 48000
RELOAD = [('E11SR Mag Out', 0.55), ('E11SR Mag In', 1.5), ('E11SR Bolt Return', 1.84)]


def load(name):
    raw = subprocess.run(['ffmpeg', '-v', 'error', '-i', os.path.join(SL, name + '.ogg'), '-ac', '1', '-ar', str(SR), '-f', 'f32le', '-'],
                         check=True, capture_output=True).stdout
    return np.frombuffer(raw, np.float32).astype(np.float64)


def peak(x, db): return x / (np.max(np.abs(x)) + 1e-9) * 10 ** (db / 20)


def write(x, name):
    subprocess.run(['ffmpeg', '-v', 'error', '-y', '-f', 'f64le', '-ar', str(SR), '-ac', '1', '-i', '-', '-c:a', 'libvorbis', '-q:a', '5',
                    os.path.join(OUT, name + '.ogg')], input=x.tobytes(), check=True)


shot = load('E11SR Firing')
fade = int(0.02 * SR); shot[-fade:] *= np.linspace(1, 0, fade)
write(peak(shot, -1.5), 'rifle_shot')

reload = np.zeros(int(2.5 * SR))
for name, at in RELOAD:
    x = load(name); x = x / (np.max(np.abs(x)) + 1e-9)
    i = max(0, int((at - np.argmax(np.abs(x)) / SR) * SR))   # the loudest click lands on the animation's moment
    n = min(len(x), len(reload) - i); reload[i:i + n] += x[:n]
write(peak(reload, -3.0), 'reload')
print('wrote rifle_shot.ogg and reload.ogg (E11, SCP: Secret Laboratory)')
