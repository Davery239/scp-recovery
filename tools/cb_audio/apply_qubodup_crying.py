"""096's crying by the hut (overwatch): "Man Crying and Whimmering" by qubodup, Freesound 200428, CC BY 4.0
(https://freesound.org/people/qubodup/sounds/200428/), the crying that SCP: Containment Breach built its 096 sound on, without CB's background.

The overwatch is in the open (snow, no walls), so there is no echo: CB's echo comes from 096's room, which this scene
does not have. Only the dulled highs of a sound heard across distance are added; the game itself makes it quieter and
places it on 096's side. The first 44 s are used (the strong part; it ends inside a pause), so the loop has no seam.
Mono, so in game it comes from 096's position; at the old crying's loudness.
Run from mod/:  python tools/cb_audio/apply_qubodup_crying.py <the downloaded 200428 file (preview mp3 or flac)> [--dry]"""
import os, subprocess, sys
import numpy as np

SRC, DRY = sys.argv[1], '--dry' in sys.argv
OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', '..', 'src', 'main', 'resources', 'assets', 'scp_recovery', 'sounds', 'cry_loop.ogg')
SR, LOOP = 44100, 44.0
AIR = 5000.0   # Hz: highs above this fade, as over distance outdoors


def lowpass(x, fc):
    sp = np.fft.rfft(x); f = np.fft.rfftfreq(len(x), 1 / SR)
    return np.fft.irfft(sp / np.sqrt(1 + (f / fc) ** 4), len(x))


raw = subprocess.run(['ffmpeg', '-v', 'error', '-i', SRC, '-ac', '1', '-ar', str(SR), '-af', 'atrim=0:%.1f,highpass=f=80' % LOOP, '-f', 'f32le', '-'],
                     check=True, capture_output=True).stdout
x = np.frombuffer(raw, np.float32).astype(np.float64)
x = x[:int(LOOP * SR)]
x[:int(0.05 * SR)] *= np.linspace(0, 1, int(0.05 * SR))   # no click at the very start
if not DRY:
    x = lowpass(x, AIR)
subprocess.run(['ffmpeg', '-v', 'error', '-y', '-f', 'f64le', '-ar', str(SR), '-ac', '1', '-i', '-', '-af', 'loudnorm=I=-17:TP=-1.5:LRA=11',
                '-c:a', 'libvorbis', '-q:a', '5', OUT], input=x.astype(np.float64).tobytes(), check=True)
print('wrote cry_loop.ogg (%.0f s loop, %s)' % (LOOP, 'dry' if DRY else 'with distance, no echo'))
