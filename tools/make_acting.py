"""Writes the acting data: assets/scp_recovery/acting/clips.json (the gestures) and direction.json (how each line is staged).
Run: python -I tools/make_acting.py     Angles are degrees, as in an animation file: negative x lifts an arm forward or leans back."""
import json, os, sys
HERE = os.path.dirname(os.path.abspath(__file__))
ASSETS = os.path.join(HERE, '..', 'src', 'main', 'resources', 'assets', 'scp_recovery')

def held(length, **bones):
    """An arm pose held from 0.1 s to the end of the clip."""
    return {b: [[0.1] + v, [length - 0.1] + v] for b, v in bones.items()}

CLIPS = {}
def clip(name, length, set=None, add=None, move=None, show=None, hold=False):
    c = {'length': length}
    for k, v in (('set', set), ('add', add), ('move', move), ('show', show)):
        if v: c[k] = v
    if hold: c['hold'] = True
    CLIPS[name] = c

def keys(*rows): return [list(r) for r in rows]

# the free left arm. Resting on the thigh it is upper (-24, 10, 0), forearm (-48, 10, 0)
clip('read', 4.0, set=held(4.0, upperarm_l=[-14, 20, 8], forearm_l=[-54, 26, 0], paper=[30, 0, 0]),
     add={'head': keys([0, 0, 0, 0], [0.4, 4, -6, 0], [1.6, 7, -10, 0], [2.4, -4, 4, 0], [3.2, 6, -8, 0], [4, 0, 0, 0]), 'chest': keys([0, 2, 0, 0])},
     show=['paper'])
clip('shrug', 2.2, set=held(2.2, upperarm_l=[-30, -12, 22], forearm_l=[-72, -30, 0]),
     add={'head': keys([0, 0, 0, 0], [0.5, -4, 0, 10], [1.7, -2, 0, 8], [2.2, 0, 0, 0])},
     move={'upperarm_l': keys([0, 0, 0, 0], [0.4, 0, 1.3, 0], [1.7, 0, 1.0, 0], [2.2, 0, 0, 0]), 'upperarm_r': keys([0, 0, 0, 0], [0.4, 0, 1.1, 0], [1.7, 0, 0.8, 0], [2.2, 0, 0, 0])})
clip('proud', 2.8, set=held(2.8, upperarm_l=[-28, 38, 6], forearm_l=[-112, 34, 0]),
     add={'chest': keys([0, 0, 0, 0], [0.5, -11, 0, 0], [2.8, -9, 0, 0]), 'head': keys([0, 0, 0, 0], [0.6, -12, 0, 4], [2.8, -8, 0, 3])})
clip('explain', 2.6, set={'upperarm_l': keys([0.1, -46, -6, 14], [2.5, -46, -6, 14]),
                         'forearm_l': keys([0.1, -62, -18, 0], [0.6, -44, -22, 0], [1.0, -70, -18, 0], [1.5, -46, -22, 0], [2.0, -66, -18, 0], [2.5, -54, -18, 0])},
     add={'chest': keys([0, 0, 0, 0], [0.4, 9, 0, 0], [2.6, 7, 0, 0]), 'head': keys([0, -6, 0, 0])})
clip('chop', 2.6, set={'upperarm_l': keys([0.1, -62, 8, 6], [2.5, -62, 8, 6]),
                      'forearm_l': keys([0.1, -62, 0, 0], [0.45, -66, 0, 0], [0.62, -22, 0, 0], [1.1, -34, 0, 0], [1.45, -66, 0, 0], [1.62, -20, 0, 0], [2.5, -30, 0, 0])},
     add={'chest': keys([0, 0, 0, 0], [0.4, 8, 0, 0], [2.6, 7, 0, 0]), 'head': keys([0, -3, 0, 0], [0.62, 5, 0, 0], [1.0, -3, 0, 0], [1.62, 5, 0, 0], [2.6, -2, 0, 0])})
clip('point', 2.4, set={'upperarm_l': keys([0.1, -76, 8, 2], [2.3, -76, 8, 2]), 'forearm_l': keys([0.1, -30, 0, 0], [0.4, -4, 0, 0], [1.2, -14, 0, 0], [1.5, -3, 0, 0], [2.3, -8, 0, 0])},
     add={'chest': keys([0, 0, 0, 0], [0.4, 11, 0, 0], [2.4, 9, 0, 0]), 'head': keys([0, -5, 0, 0])})
clip('lean_in', 3.0, add={'chest': keys([0, 0, 0, 0], [0.6, 15, 0, 0], [3, 13, 0, 0]), 'head': keys([0, 0, 0, 0], [0.6, -10, 0, 0], [3, -9, 0, 0])})
clip('sit_up', 2.4, add={'chest': keys([0, 0, 0, 0], [0.35, -7, 0, 0], [2.4, -6, 0, 0]), 'head': keys([0, 0, 0, 0], [0.35, -5, 0, 0], [2.4, -4, 0, 0])})
clip('slump', 3.0, add={'chest': keys([0, 0, 0, 0], [0.8, -9, 0, 0], [3, -9, 0, 0]), 'head': keys([0, 0, 0, 0], [0.8, 16, 0, 0], [3, 15, 0, 0])})
clip('look_down', 2.6, add={'head': keys([0, 0, 0, 0], [0.6, 17, 3, 0], [2.0, 16, 7, 0], [2.6, 12, 3, 0]), 'chest': keys([0, 0, 0, 0], [0.7, 5, 0, 0], [2.6, 4, 0, 0])})
clip('nod', 1.4, add={'head': keys([0, 0, 0, 0], [0.3, 13, 0, 0], [0.55, 0, 0, 0], [0.8, 10, 0, 0], [1.4, 0, 0, 0])})
clip('shake', 1.8, add={'head': keys([0, 0, 0, 0], [0.3, 2, 17, 0], [0.65, 2, -17, 0], [1.0, 2, 13, 0], [1.35, 1, -8, 0], [1.8, 0, 0, 0])})
laugh_head, laugh_chest = [[0, 0, 0, 0]], [[0, 0, 0, 0]]
for i in range(1, 15):
    t = i * 0.11; up = i % 2
    laugh_head.append([round(t, 2), -17 + 8 * up, 0, 4]); laugh_chest.append([round(t, 2), -9 + 6 * up, 0, 0])
laugh_head.append([1.9, 0, 0, 0]); laugh_chest.append([1.9, 0, 0, 0])
clip('laugh', 1.9, add={'head': laugh_head, 'chest': laugh_chest},
     move={'upperarm_l': [[0, 0, 0, 0]] + [[round(i * 0.11, 2), 0, 0.6 * (i % 2), 0] for i in range(1, 15)] + [[1.9, 0, 0, 0]]})
clip('show_glove', 3.2, set={'upperarm_l': keys([0.1, -50, -14, 22], [3.1, -50, -14, 22]),
                            'forearm_l': keys([0.1, -92, -22, 0], [1.0, -96, 4, 0], [1.7, -90, -38, 0], [2.4, -96, -6, 0], [3.1, -92, -20, 0])},
     add={'head': keys([0, 0, 0, 0], [0.5, 8, -16, -6], [2.2, 6, -12, -4], [3.2, 0, 0, 0])})
clip('fidget', 3.0, set={'upperarm_l': keys([0.1, -40, 34, 0], [2.9, -40, 34, 0]),
                        'forearm_l': keys([0.1, -50, 36, 0], [0.5, -62, 44, 0], [0.9, -48, 30, 0], [1.4, -64, 42, 0], [1.9, -50, 32, 0], [2.4, -60, 40, 0], [2.9, -52, 34, 0])},
     add={'head': keys([0, 0, 0, 0], [0.5, 12, 0, 0], [1.6, 3, 0, 0], [3, 8, 0, 0]), 'chest': keys([0, 6, 0, 0])})
clip('gloves_tuck', 3.0, set={'upperarm_l': keys([0.1, -44, 40, 0], [2.9, -44, 40, 0]),
                             'forearm_l': keys([0.1, -66, 48, 0], [0.6, -78, 56, 0], [1.0, -60, 44, 0], [1.6, -80, 56, 0], [2.2, -62, 46, 0], [2.9, -70, 50, 0])},
     add={'head': keys([0, 0, 0, 0], [0.5, 22, 0, 0], [2.5, 20, 0, 0], [3, 8, 0, 0])})
clip('raise_hand', 2.6, set={'upperarm_l': keys([0.1, -68, -4, 20], [2.5, -68, -4, 20]), 'forearm_l': keys([0.1, -96, -14, 0], [0.7, -108, -14, 0], [1.2, -90, -14, 0], [2.5, -98, -14, 0])},
     add={'chest': keys([0, 0, 0, 0], [0.5, 8, 0, 0], [2.6, 6, 0, 0]), 'head': keys([0, -4, 0, 6])})
clip('fist_pump', 1.8, set={'upperarm_l': keys([0.1, -50, 0, 22], [1.7, -50, 0, 22]),
                           'forearm_l': keys([0.1, -100, 0, 0], [0.35, -128, 0, 0], [0.55, -84, 0, 0], [0.8, -124, 0, 0], [1.0, -88, 0, 0], [1.7, -100, 0, 0])},
     add={'head': keys([0, 0, 0, 0], [0.3, -9, 0, 0], [1.8, -3, 0, 0]), 'chest': keys([0, -4, 0, 0])})
clip('touch_pocket', 2.8, set=held(2.8, upperarm_l=[-20, 30, 8], forearm_l=[-110, 44, 0]),
     add={'head': keys([0, 0, 0, 0], [0.6, 6, -8, 0], [2.2, 5, -4, 0], [2.8, 2, 0, 0])})
clip('drink', 3.2, set={'upperarm_l': keys([0.1, -52, 20, 6], [0.8, -76, 28, 4], [2.2, -76, 28, 4], [3.1, -40, 16, 6]),
                       'forearm_l': keys([0.1, -80, 10, 0], [0.8, -128, 22, 0], [2.2, -132, 22, 0], [3.1, -66, 8, 0])},
     add={'head': keys([0, 0, 0, 0], [0.8, -8, 0, 0], [1.3, -22, 0, 0], [2.0, -20, 0, 0], [2.6, 0, 0, 0], [3.2, 0, 0, 0])}, show=['thermos'])
clip('stare', 3.0, add={'chest': keys([0, 0, 0, 0], [0.7, 8, 0, 0], [3, 8, 0, 0]), 'head': keys([0, 0, 0, 0], [0.7, 5, 0, 0], [3, 5, 0, 0])})
clip('mask_up', 2.4, set={'upperarm_l': keys([0.1, -54, 22, 10], [0.7, -70, 30, 8], [1.6, -66, 30, 8], [2.3, -40, 20, 6]),
                         'forearm_l': keys([0.1, -90, 10, 0], [0.7, -132, 30, 0], [1.6, -120, 26, 0], [2.3, -70, 12, 0])},
     add={'head': keys([0, 0, 0, 0], [0.7, 12, 0, 0], [1.7, 4, 0, 0], [2.4, -4, 0, 0])})
clip('tilt', 2.6, add={'head': keys([0, 0, 0, 0], [0.5, 2, 0, -12], [2.1, 1, 0, -10], [2.6, 0, 0, 0])})

# where the picture cuts part-way through a line: mostly to whoever it lands on (start of the line, [[seconds, shot]...])
CUTS = {
 'Okay. "Dear Maria': [[3.1, 'cu:DANA']],
 'He has been writing': [[2.0, 'cu:TOMMO']],
 'Hold up.': [[2.6, 'cu:CAPTAIN']],
 'Over all of us, Reed.': [[2.4, 'cu:TOMMO']],
 'Its face.': [[2.4, 'cu:DANA']],
 'Snow gets in,': [[2.1, 'cu:WALKER']],
 'He gave me his old': [[2.6, 'cu:WALKER']],
 'A warm lobster.': [[1.3, 'two:TOMMO:DANA']],
 'For the record, I cry': [[2.9, 'cu:DANA']],
 'Sarge, what\'s in': [[1.2, 'cu:WALKER']],
 'It\'s his daughter.': [[1.3, 'cu:WALKER']],
 'You try everything,': [[1.9, 'cu:TOMMO']],
 'Captain! Forty knots': [[1.9, 'cu:CAPTAIN']],
 'The valley. Four': [[1.5, 'cu:WALKER']],
 'Do it. Reed,': [[1.8, 'cu:TOMMO']],
 'Eyes up. Two': [[2.2, 'cu:FOUR']],
}

# ------------------------------------------------------------ how each cabin line is staged
# (start of the line, shot, gestures [who, clip, seconds into the line, how long], faces {who: mood}, eyes {who: target})
S1 = [
 ('[rotor noise.', 'pov', [], {}, {}),
 ('Okay. "Dear Maria', 'cu:TOMMO', [['TOMMO', 'read', 0, 5.6], ['DANA', 'tilt', 3.0]], {'TOMMO': 'smile', 'DANA': 'surprised'}, {'TOMMO': 'HAND', 'DANA': 'TOMMO'}),
 ('You don\'t know your', 'cu:DANA', [['DANA', 'lean_in', 0, 2.8], ['TOMMO', 'read', 0, 2.0]], {'DANA': 'surprised'}, {'TOMMO': 'HAND'}),
 ('I know his name.', 'cu:TOMMO', [['TOMMO', 'shrug', 0.2, 2.4], ['DANA', 'shake', 2.0]], {'TOMMO': 'grin', 'DANA': 'smile'}, {}),
 ('He has been writing', 'cu:WALKER', [['WALKER', 'tilt', 0.4, 3.0], ['TOMMO', 'sit_up', 1.8]], {'WALKER': 'stern', 'TOMMO': 'grin'}, {'WALKER': 'TOMMO', 'TOMMO': 'WALKER'}),
 ('Four months, Sarge', 'mcu:TOMMO', [['TOMMO', 'proud', 0, 3.4], ['DANA', 'laugh', 2.2]], {'TOMMO': 'grin', 'DANA': 'smile'}, {'TOMMO': 'WALKER'}),
 ('Listen up.', 'wide', [['CAPTAIN', 'sit_up', 0, 4.0], ['TOMMO', 'sit_up', 0.5, 3.0], ['DANA', 'sit_up', 0.7, 3.0], ['TOMMO', 'look_down', 3.0, 1.6]], {'CAPTAIN': 'stern'}, {}),
 ('Priority one:', 'cu:CAPTAIN', [['CAPTAIN', 'chop', 0, 3.6], ['CAPTAIN', 'stare', 3.4, 2.4]], {'CAPTAIN': 'stern'}, {'CAPTAIN': 'FOUR'}),
 ('Hold up.', 'mcu:TOMMO', [['TOMMO', 'explain', 0, 4.2], ['CAPTAIN', 'sit_up', 2.0, 3.0]], {'TOMMO': 'surprised', 'CAPTAIN': 'stern'}, {'TOMMO': 'CAPTAIN', 'CAPTAIN': 'TOMMO'}),
 ('Over all of us, Reed.', 'cu:CAPTAIN', [['CAPTAIN', 'point', 0, 4.2], ['TOMMO', 'sit_up', 0.4, 3.0]], {'CAPTAIN': 'angry', 'TOMMO': 'surprised'}, {'CAPTAIN': 'TOMMO', 'TOMMO': 'CAPTAIN'}),
 ('...Did they', 'cu:DANA', [['DANA', 'fidget', 0, 4.0]], {'DANA': 'worried', 'TOMMO': 'worried'}, {'DANA': 'CAPTAIN', 'TOMMO': 'DANA', 'CAPTAIN': 'DOWN'}),
 ('Its face.', 'cu:CAPTAIN', [['CAPTAIN', 'stare', 0, 4.6], ['DANA', 'look_down', 2.2, 3.8]], {'CAPTAIN': 'sad', 'DANA': 'worried'}, {'CAPTAIN': 'DANA'}),
 ('[nobody talks.', 'wide', [['CAPTAIN', 'look_down', 0, 4.0], ['DANA', 'fidget', 0.6, 3.4], ['TOMMO', 'slump', 1.0, 3.0]], {'DANA': 'worried', 'TOMMO': 'worried'}, {'CAPTAIN': 'DOWN', 'TOMMO': 'DOWN', 'DANA': 'DOWN', 'WALKER': 'DANA'}),
 ('Whitlock. Nobody is asking', 'cu:WALKER', [['WALKER', 'lean_in', 0, 4.6], ['DANA', 'sit_up', 0.8, 2.4]], {'WALKER': 'neutral', 'DANA': 'worried'}, {'WALKER': 'DANA', 'DANA': 'WALKER'}),
 ('Okay. ...Just the bag.', 'cu:DANA', [['DANA', 'nod', 0.4]], {'DANA': 'worried'}, {'DANA': 'WALKER', 'WALKER': 'DANA'}),
 ('[the helicopter drops.', 'wide2', [['CAPTAIN', 'sit_up', 0, 2.0], ['WALKER', 'sit_up', 0.1, 2.0], ['TOMMO', 'sit_up', 0, 2.0], ['DANA', 'sit_up', 0, 2.2]], {'TOMMO': 'surprised', 'DANA': 'surprised'}, {'CAPTAIN': 'COCKPIT', 'TOMMO': 'COCKPIT', 'DANA': 'COCKPIT'}),
 ('Whoa! Okay.', 'cu:TOMMO', [['TOMMO', 'shrug', 1.2, 2.4], ['DANA', 'laugh', 3.2]], {'TOMMO': 'surprised', 'DANA': 'smile'}, {'TOMMO': 'DANA', 'DANA': 'TOMMO'}),
 ('Come on, look at us.', 'mcu:TOMMO', [['TOMMO', 'raise_hand', 2.0, 3.0]], {'TOMMO': 'grin', 'DANA': 'smile'}, {'TOMMO': 'DANA', 'WALKER': 'TOMMO'}),
 ("Don't.", 'cu:WALKER', [['WALKER', 'stare', 0, 1.8]], {'WALKER': 'stern', 'TOMMO': 'surprised'}, {'WALKER': 'TOMMO', 'TOMMO': 'WALKER'}),
 ("Didn't ask you", 'mcu:TOMMO', [['TOMMO', 'shrug', 0, 1.6], ['TOMMO', 'raise_hand', 1.5, 2.4], ['WALKER', 'shake', 0.8]], {'TOMMO': 'grin', 'WALKER': 'stern'}, {'TOMMO': 'WALKER', 'WALKER': 'TOMMO'}),
 ('You\'re on, Reed.', 'cu:FOUR', [['FOUR', 'nod', 0.3]], {'FOUR': 'smile'}, {'FOUR': 'TOMMO'}),
 ('Keep your ten.', 'cu:FOUR', [['FOUR', 'shake', 0.1], ['DANA', 'laugh', 2.8]], {'FOUR': 'smile'}, {'FOUR': 'TOMMO'}),
 ('[you say nothing.]', 'cu:FOUR', [['FOUR', 'look_down', 0, 2.4]], {}, {}),
 ('Heh. Sarge', 'cu:TOMMO', [['TOMMO', 'laugh', 0, 1.6], ['WALKER', 'shake', 1.2]], {'TOMMO': 'grin', 'WALKER': 'stern'}, {'TOMMO': 'WALKER', 'WALKER': 'DOWN'}),
 ('Oh, the new guy', 'cu:TOMMO', [['TOMMO', 'proud', 0, 3.6]], {'TOMMO': 'surprised'}, {'TOMMO': 'FOUR'}),
 ('...Strong silent type.', 'two:TOMMO:WALKER', [['TOMMO', 'shrug', 0.4, 2.6], ['WALKER', 'tilt', 2.4]], {'TOMMO': 'smile'}, {'TOMMO': 'FOUR', 'WALKER': 'TOMMO'}),
 ('Hale. Your gloves.', 'cu:WALKER', [['WALKER', 'point', 0.2, 3.4], ['FOUR', 'gloves_tuck', 1.4, 3.0]], {'WALKER': 'stern'}, {'WALKER': 'FOUR', 'FOUR': 'WALKER'}),
 ('Snow gets in,', 'cu:FOUR', [['WALKER', 'stare', 0, 4.6], ['FOUR', 'gloves_tuck', 0, 3.0]], {'WALKER': 'stern'}, {'WALKER': 'FOUR', 'FOUR': 'WALKER'}),
 ('He gave me his old', 'cu:DANA', [['DANA', 'show_glove', 0.1, 4.6], ['TOMMO', 'laugh', 3.4], ['WALKER', 'tilt', 2.5, 2.4]], {'DANA': 'smile', 'TOMMO': 'grin', 'WALKER': 'stern'}, {'DANA': 'FOUR', 'WALKER': 'DANA'}),
 ('A warm lobster.', 'cu:WALKER', [['WALKER', 'nod', 0.6], ['TOMMO', 'laugh', 1.2], ['DANA', 'laugh', 1.4]], {'WALKER': 'smile', 'DANA': 'grin', 'TOMMO': 'grin'}, {'WALKER': 'DANA', 'TOMMO': 'FOUR', 'DANA': 'FOUR'}),
 ('Sam... did they', 'cu:DANA', [['DANA', 'lean_in', 0, 3.8]], {'DANA': 'worried'}, {'DANA': 'FOUR'}),
 ('Enough to be scared.', 'cu:FOUR', [['FOUR', 'look_down', 0.4, 2.2]], {'FOUR': 'worried'}, {'FOUR': 'DANA'}),
 ('It cries. Like Reed', 'cu:FOUR', [['FOUR', 'tilt', 0.2], ['TOMMO', 'sit_up', 1.6]], {'FOUR': 'smile'}, {'FOUR': 'DANA'}),
 ('[you shake your head.]', 'cu:FOUR', [['FOUR', 'shake', 0.2]], {}, {'FOUR': 'DANA'}),
 ('Okay. Good. I mean', 'cu:DANA', [['DANA', 'nod', 0.1], ['DANA', 'fidget', 1.4, 2.2]], {'DANA': 'worried'}, {'DANA': 'FOUR'}),
 ('Okay. Okay, that', 'cu:DANA', [['DANA', 'nod', 0.2]], {'DANA': 'smile'}, {'DANA': 'FOUR'}),
 ('...Right. Me neither.', 'cu:DANA', [['DANA', 'look_down', 0, 2.6]], {'DANA': 'sad'}, {}),
 ('For the record, I cry', 'mcu:TOMMO', [['TOMMO', 'proud', 0, 5.4], ['DANA', 'laugh', 2.8]], {'TOMMO': 'grin', 'DANA': 'grin'}, {'TOMMO': 'DANA'}),
 ('Hale. Why did you', 'cu:WALKER', [['WALKER', 'lean_in', 0, 3.6]], {'WALKER': 'neutral'}, {'WALKER': 'FOUR', 'DANA': 'WALKER', 'TOMMO': 'WALKER'}),
 ('Somebody has to.', 'cu:FOUR', [['FOUR', 'sit_up', 0, 2.2]], {}, {'FOUR': 'WALKER'}),
 ('Honestly? The pay.', 'cu:FOUR', [['FOUR', 'tilt', 0.2], ['TOMMO', 'laugh', 1.6]], {'FOUR': 'smile'}, {'FOUR': 'WALKER'}),
 ('Hm. That is what', 'cu:WALKER', [['WALKER', 'look_down', 0, 3.6]], {'WALKER': 'sad'}, {}),
 ('Good. Honest men', 'cu:WALKER', [['WALKER', 'nod', 0.2]], {'WALKER': 'smile'}, {'WALKER': 'FOUR'}),
 ('Also a good answer.', 'cu:WALKER', [['WALKER', 'nod', 0.4]], {}, {'WALKER': 'FOUR'}),
 ('Sarge, what\'s in', 'cu:DANA', [['DANA', 'tilt', 0, 3.0], ['WALKER', 'touch_pocket', 1.1, 4.4]], {'DANA': 'neutral'}, {'DANA': 'WALKER'}),
 ('My pocket.', 'cu:WALKER', [['WALKER', 'touch_pocket', 0, 2.6]], {'WALKER': 'stern'}, {'WALKER': 'DOWN'}),
 ('It\'s his daughter.', 'cu:TOMMO', [['TOMMO', 'lean_in', 0, 4.4], ['WALKER', 'look_down', 1.2, 3.6]], {'TOMMO': 'sad', 'WALKER': 'sad'}, {'TOMMO': 'DANA'}),
 ('You try everything,', 'cu:WALKER', [['WALKER', 'stare', 0, 4.4], ['TOMMO', 'look_down', 2.4, 2.8]], {'WALKER': 'angry', 'TOMMO': 'worried'}, {'WALKER': 'TOMMO'}),
 ('Captain! Forty knots', 'wide', [['CAPTAIN', 'sit_up', 0.3, 5.0], ['DANA', 'fidget', 1.0, 4.0]], {'CAPTAIN': 'stern', 'DANA': 'worried', 'TOMMO': 'surprised'}, {'CAPTAIN': 'COCKPIT', 'WALKER': 'COCKPIT', 'TOMMO': 'COCKPIT', 'DANA': 'COCKPIT', 'FOUR': 'COCKPIT'}),
 ('Options.', 'cu:CAPTAIN', [['CAPTAIN', 'lean_in', 0, 2.4]], {'CAPTAIN': 'stern'}, {'CAPTAIN': 'COCKPIT'}),
 ('The valley. Four', 'wide2', [['WALKER', 'slump', 1.8, 3.0]], {'TOMMO': 'worried', 'DANA': 'worried'}, {'CAPTAIN': 'COCKPIT', 'TOMMO': 'CAPTAIN', 'DANA': 'CAPTAIN', 'WALKER': 'CAPTAIN'}),
 ('Do it. Reed,', 'cu:CAPTAIN', [['CAPTAIN', 'point', 1.0, 2.8], ['TOMMO', 'drink', 1.7, 3.4]], {'CAPTAIN': 'stern'}, {'CAPTAIN': 'TOMMO'}),
 ('Four kilometres. In', 'mcu:TOMMO', [['TOMMO', 'shrug', 0.3, 2.6], ['DANA', 'shake', 1.6]], {'TOMMO': 'angry', 'DANA': 'worried'}, {'TOMMO': 'DANA', 'DANA': 'TOMMO'}),
 ('Eyes up. Two', 'cu:WALKER', [['WALKER', 'sit_up', 0, 3.0], ['WALKER', 'mask_up', 1.6], ['CAPTAIN', 'mask_up', 2.0], ['DANA', 'mask_up', 2.3], ['TOMMO', 'mask_up', 2.6], ['FOUR', 'mask_up', 2.2]], {'WALKER': 'stern', 'DANA': 'worried'}, {'WALKER': 'FOUR', 'TOMMO': 'WALKER', 'DANA': 'WALKER'}),
]

def main():
    sys.stdout.reconfigure(encoding='utf-8')
    script = json.load(open(os.path.join(ASSETS, 'missions', 'mission1.json'), encoding='utf-8'))
    lines = [(l['who'], l['text']) for l in script['s1'] if l['do'] == 'sub']
    out = {}
    for start, shot, acts, moods, look in S1:
        found = sorted({(w, t) for w, t in lines if t.startswith(start)})
        assert len(found) == 1, (start, found)
        out[found[0][0] + '|' + found[0][1]] = {'shot': shot, 'do': acts, 'mood': moods, 'look': look}
        if start in CUTS: out[found[0][0] + '|' + found[0][1]]['cuts'] = CUTS.pop(start)
        if start == '[the helicopter drops.': out[found[0][0] + '|' + found[0][1]]['bump'] = True   # the cabin is thrown
        if start.startswith('Eyes up.'): out[found[0][0] + '|' + found[0][1]]['mask'] = 2.9   # masks go up as the ramp is about to open
    missing = [t for w, t in lines if w + '|' + t not in out]
    assert not missing, missing
    assert not CUTS, CUTS
    folder = os.path.join(ASSETS, 'acting'); os.makedirs(folder, exist_ok=True)
    for name, data in (('clips', CLIPS), ('direction', out)):
        with open(os.path.join(folder, name + '.json'), 'w', encoding='utf-8') as f:
            json.dump(data, f, ensure_ascii=False, separators=(',', ':'))
    print('%d clips, %d lines staged' % (len(CLIPS), len(out)))

main()
