"""Checks missions/mission1.json (the game data built from the script). Usage: python check_data.py <mission1.json>"""
import json, re, sys

SPEAKERS = {"", "CAPTAIN", "WALKER", "TOMMO", "DANA", "FOUR", "OFFICER", "PILOT", "DR. ██████", "VOICE 2"}


def check(d):
    fails = []
    for s in ["s0", "s1", "s2", "s3", "s4", "s5", "s6", "s7", "s8", "s9", "s10"]:
        if s not in d:
            fails.append(f"scene_missing {s}")
    choices, subs = {}, 0
    for scene in ["s0", "s1", "s2", "s3", "s4", "s5", "s6", "s7", "s8", "s9", "s10"]:
        lines = d.get(scene, [])
        times = [l["at"] for l in lines]
        if times != sorted(times):
            fails.append(f"order {scene}: lines are not in time order")
        for l in lines:
            k = l["do"]
            if k == "choice":
                if l["id"] in choices:
                    fails.append(f"choice_duplicate {l['id']}")
                choices[l["id"]] = scene
                if not all(l.get(x) for x in "abc") or l.get("answerAt", -1) < l["at"]:
                    fails.append(f"choice_bad {l['id']}")
            if k in ("sub", "subR"):
                subs += scene not in ("s0", "s6", "s7", "s8", "s9", "s10")
                if l["who"] not in SPEAKERS:
                    fails.append(f"speaker {scene}: {l['who']}")
                if len(l["text"]) > 90 or not l["text"] or "<" in l["text"] or "(A)" in l["text"]:
                    fails.append(f"text {scene} @{l['at']}: {l['text'][:40]}")
            w = l.get("when")
            if w:
                m = re.fullmatch(r"(c\d+)=([123])", w)
                if not m or m.group(1) not in choices:
                    fails.append(f"when {scene} @{l['at']}: {w} has no earlier choice")
    if subs < 120:
        fails.append(f"too_few_lines: {subs}")
    acts = lambda s: [(l["do"], l.get("id", "")) for l in d.get(s, [])]
    for need, scene in [(("use", "thermos"), "s3"), (("use", "strap"), "s3"), (("gate", "ridge"), "s5"), (("rifle", ""), "s5"), (("targets", ""), "s5"), (("gate", "rocks"), "s9"), (("use", "camera"), "s9")]:
        if need not in acts(scene):
            fails.append(f"marker_missing {scene}: {need}")
    if len(choices) != 5 or choices.get("c5") != "s6":
        fails.append(f"choices: expected 4 before S6 and the overwatch answer c5, found {len(choices)}")
    if "s7a" in d:
        fails.append("old_scene s7a is still in the data")
    for scene, least in (("s6", 15), ("s7", 4), ("s8", 12), ("s9", 25), ("s10", 5)):
        if sum(l["do"] in ("sub", "subR") for l in d.get(scene, [])) < least:
            fails.append(f"too_few_lines {scene}")
    return fails, subs, len(choices)


def main():
    with open(sys.argv[1], encoding="utf-8") as f:
        fails, subs, n = check(json.load(f))
    print(f"{subs} spoken/caption lines in S1..S5, {n} choices")
    for x in fails[:25]:
        print("  FAIL " + x)
    if fails:
        print(f"{len(fails)} failures")
        return 1
    print("all data checks passed")
    return 0


if __name__ == "__main__":
    sys.exit(main())
