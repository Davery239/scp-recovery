"""SCP-096's sounds for the escape, from SCP: Secret Laboratory (Northwood Studios, CC BY-SA 3.0).
- rage_loop, charge_run, rage_to_docile: mono, so Minecraft places them on 096 in the world (heard before it is seen).
- rage_chase (distant chase music while you run) and target_drums (it has seen you): stereo music, not placed.
- thermos_clank: Tommo's thermos hitting the rocks as you dive into them.
The game's sounds are unpacked to SCP-Mod/sl-sounds/ first (see that folder's README).
Run from mod/:  python tools/cb_audio/apply_sl_096.py ../sl-sounds"""
import os, subprocess, sys

SL = sys.argv[1]
OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', '..', 'src', 'main', 'resources', 'assets', 'scp_recovery', 'sounds')
# (source folder, file, our name, mono, gain in dB)
JOBS = [
    ('scp-096', 'Rage_Loop.ogg', 'rage_loop', True, 0),
    ('scp-096', 'Charge_Run_fixed.ogg', 'charge_run', True, 0),
    ('scp-096', 'Rage_to_Docile.ogg', 'rage_to_docile', True, 0),
    ('scp-096', 'rage nontarget chase.ogg', 'rage_chase', False, -4),
    ('scp-096', 'enraging target drums.ogg', 'target_drums', False, -2),
    ('impacts and breaking', 'IMPACT_Metal_Hit_Metal_mono.ogg', 'thermos_clank', True, -3),
]

for folder, src, name, mono, gain in JOBS:
    args = ['ffmpeg', '-v', 'error', '-y', '-i', os.path.join(SL, folder, src)]
    # loudnorm keeps every file near the same level as the mod's own sounds; the gain sets how far below that it sits
    af = f'loudnorm=I=-16:TP=-1.5,volume={gain}dB'
    args += ['-af', af, '-ar', '48000', '-ac', '1' if mono else '2', '-c:a', 'libvorbis', '-q:a', '5', os.path.join(OUT, name + '.ogg')]
    subprocess.run(args, check=True)
    print('wrote', name + '.ogg', '(mono)' if mono else '(stereo)')
