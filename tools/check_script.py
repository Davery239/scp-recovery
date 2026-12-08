"""Checks a Mission 1 script against the story rules in mission-1-v2-design.md.

Usage: python check_script.py <script.md>     exit 0 = pass, 1 = failures listed

Script format:
  ## S<n> <name> (<length>)          scene heading, S0 to S12 each exactly once
  [<seconds>] SPEAKER: text          a spoken line (seconds from the scene start)
  [<seconds>] [sound caption]        a caption with no speaker
  {choice A | B | C}                 a choice the player makes (Four's answers follow as FOUR lines)
  *stage direction*                  ignored by the checker
  <plant:name> / <payoff:name>       tags inside a line, stripped before measuring it
"""
import re
import sys

SPEAKERS = {"CAPTAIN", "WALKER", "TOMMO", "DANA", "FOUR", "OFFICER", "PILOT", "DR. ██████", "VOICE 2", "ZULU 9-B"}
SCENES = [f"S{i}" for i in range(13)]
CALM_GAP = ["S0", "S1", "S2", "S3", "S4", "S5", "S6"]      # someone speaks at least every 8 s
CALM_TOPIC = ["S1", "S2", "S3", "S4", "S5", "S6"]          # at most 25% of lines about the creature
TOPIC = re.compile(r"096|the thing|its face|the face|creature|monster|look at it", re.I)
PLANTS = ["bet", "camera_priority", "photo", "thermos", "rule", "captain", "recording"]
# Walking pace of the squad in deep snow with full kit, blocks per second, and the route lengths from MountainHeight.PATH_GULLY
# (drop zone to the camp 311 blocks, camp to the ridge 213 blocks). S3 is the walk to the camp; S5 opens with the walk to the ridge.
SQUAD_PACE = 2.6
S3_MAX = 311 / SQUAD_PACE + 10          # the walk plus a short approach to the camp
S5_MIN = 213 / SQUAD_PACE + 60          # the walk plus the ridge scene
SECRET = re.compile(r"actual|captain|second beacon", re.I)   # the Captain's survival stays secret until Mission 2
SECRET_SCENES = ["S10", "S11", "S12"]
LINE = re.compile(r"^\[(\d+(?:\.\d+)?)\]\s+(.*)$")
HEAD = re.compile(r"^##\s+(S\d+)\b")
TAG = re.compile(r"<(plant|payoff):([a-z_]+)>")


def check(text):
    fails = []
    scenes, cur = {}, None
    heads = []
    plants, payoffs = set(), set()
    total = 0
    for n, raw in enumerate(text.splitlines(), 1):
        line = raw.strip()
        h = HEAD.match(line)
        if h:
            cur = h.group(1)
            heads.append(cur)
            scenes.setdefault(cur, [])
            continue
        m = LINE.match(line)
        if not m or cur is None:
            continue
        t, body = float(m.group(1)), m.group(2)
        for kind, name in TAG.findall(body):
            (plants if kind == "plant" else payoffs).add(name)
        body = re.sub(r"^\{after -?\d+(?:\.\d+)?\}\s*", "", TAG.sub("", body).strip())   # timing mark, not words
        if body.startswith("["):
            speaker, words = "", body
        elif ":" in body:
            speaker, words = body.split(":", 1)
            speaker, words = speaker.strip(), words.strip()
            if speaker not in SPEAKERS:
                fails.append(f"unknown_speaker line {n}: {speaker}")
        else:
            fails.append(f"bad_line line {n}: {body[:40]}")
            continue
        if len(words) > 90:
            fails.append(f"line_too_long line {n} ({len(words)} chars): {words[:50]}...")
        scenes[cur].append((t, speaker, words, n))
        total += 1

    if total < 180:
        fails.append(f"total_lines: {total} < 180")
    for s in SCENES:
        c = heads.count(s)
        if c != 1:
            fails.append(f"scene_heading {s}: found {c} times")
    for s in CALM_GAP:
        ts = sorted(t for t, *_ in scenes.get(s, []))
        for a, b in zip(ts, ts[1:]):
            if b - a > 8.0:
                fails.append(f"gap {s}: {a:g}s to {b:g}s is {b - a:.1f}s (> 8)")
    calm = [w for s in CALM_TOPIC for _, sp, w, _ in scenes.get(s, []) if sp]
    about = [w for w in calm if TOPIC.search(w)]
    if calm and len(about) / len(calm) > 0.25:
        fails.append(f"topic: {len(about)} of {len(calm)} calm lines are about the creature ({100 * len(about) / len(calm):.0f}% > 25%)")
    s3 = [t for t, *_ in scenes.get("S3", [])]
    if s3 and max(s3) > S3_MAX:
        fails.append(f"walk_fits S3: lines run to {max(s3):g}s, the walk to the camp takes about {S3_MAX:.0f}s")
    s5 = [t for t, *_ in scenes.get("S5", [])]
    if s5 and max(s5) < S5_MIN:
        fails.append(f"walk_fits S5: lines end at {max(s5):g}s, the walk to the ridge plus the ridge scene needs about {S5_MIN:.0f}s")
    for sc in SECRET_SCENES:
        for _, sp, w, n in scenes.get(sc, []):
            if SECRET.search(w):
                fails.append(f"captain_secret {sc} line {n}: {w[:50]}")
    for p in PLANTS:
        if p not in plants:
            fails.append(f"plant_missing: {p}")
        if p not in payoffs:
            fails.append(f"payoff_missing: {p}")
    return fails, total, scenes


def main():
    if len(sys.argv) != 2:
        print(__doc__)
        return 2
    with open(sys.argv[1], encoding="utf-8") as f:
        fails, total, scenes = check(f.read())
    print(f"{total} lines in {len(scenes)} scenes")
    for s in SCENES:
        if s in scenes:
            print(f"  {s}: {len(scenes[s])} lines")
    if fails:
        print(f"{len(fails)} failures:")
        for x in fails:
            print("  FAIL " + x)
        return 1
    print("all script checks passed")
    return 0


if __name__ == "__main__":
    sys.exit(main())
