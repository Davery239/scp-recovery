"""Puts sounds from SCP: Containment Breach (Undertow Games and contributors, CC BY-SA 3.0) into the mod:
  scream.ogg   <- SFX/SCP/096/Scream.ogg   (the incident)
  cry_loop.ogg <- SFX/Music/096.ogg        only with --crying (crying over CB's background drone; a 35 s loop)
The mod's crying now comes from the clean original recording instead: apply_qubodup_crying.py. --crying --split tries the
background filter (split_crying.py), which did not work well (2026-12-08).
Both are made mono so they come from 096's position in the world, and set to the loudness of the sounds they replace.
Run from mod/:  python tools/cb_audio/apply_cb.py <path to scpcb-master/scpcb-master> [--crying [--split]]
(the crying split needs the voice-audition qw venv python, which has librosa)"""
import json, os, subprocess, sys, tempfile

CB = sys.argv[1]
CRYING, SPLIT = '--crying' in sys.argv, '--split' in sys.argv
HERE = os.path.dirname(os.path.abspath(__file__))
SOUNDS = os.path.join(HERE, '..', '..', 'src', 'main', 'resources', 'assets', 'scp_recovery', 'sounds')
QW = 'C:/Users/dav20/Tools/voice-audition/qw/Scripts/python.exe'


def ogg(src, name, lufs, extra=''):
    chain = (extra + ',' if extra else '') + 'loudnorm=I=%d:TP=-1.5:LRA=11' % lufs
    subprocess.run(['ffmpeg', '-v', 'error', '-y', '-i', src, '-ac', '1', '-ar', '44100', '-af', chain, '-c:a', 'libvorbis', '-q:a', '5',
                    os.path.join(SOUNDS, name + '.ogg')], check=True)
    print('wrote', name + '.ogg')


ogg(os.path.join(CB, 'SFX', 'SCP', '096', 'Scream.ogg'), 'scream', -12)
if CRYING:
    cry = os.path.join(CB, 'SFX', 'Music', '096.ogg')
    if SPLIT:
        tmp = tempfile.mkdtemp()
        subprocess.run([QW, '-I', os.path.join(HERE, 'split_crying.py'), cry, os.path.join(tmp, 'fg.wav'), os.path.join(tmp, 'bg.wav')], check=True)
        cry = os.path.join(tmp, 'fg.wav')
    ogg(cry, 'cry_loop', -17, 'highpass=f=140' if SPLIT else '')

path = os.path.join(SOUNDS, '..', 'sounds.json')
sounds = json.load(open(path, encoding='utf-8'))
sounds['cry_loop'] = {'category': 'hostile', 'sounds': [{'name': 'scp_recovery:cry_loop', 'stream': True}]}
json.dump(sounds, open(path, 'w', encoding='utf-8'), indent=1)
print('crying:', ('CB, background filtered' if SPLIT else 'CB as is') if CRYING else 'left alone')
