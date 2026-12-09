"""Builds the playable lines of S0..S10 from mission-1-v2-script.md into missions/mission1.json.

Usage: python build_script.py            (from the mod folder; reads ../mission-1-v2-script.md)
The markdown is the single source of truth: edit the script, run this, rebuild.
Markers: {choice A | B | C} after the question; {use thermos|strap|camera}; {rifle}; {targets}; {gate ridge|rocks}.
{near place} HALE (thought): text  -> Hale's thought shown once when the player first comes near that place ("_places").
"""
import json, re, sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
SCRIPT = ROOT.parent / "mission-1-v2-script.md"
OUT = ROOT / "src/main/resources/assets/scp_recovery/missions/mission1.json"
SCENES = ["S0", "S1", "S2", "S3", "S4", "S5", "S6", "S7", "S8", "S9", "S10"]
LINE = re.compile(r"^\[(\d+(?:\.\d+)?)\]\s+(.*)$")
TAG = re.compile(r"<(?:plant|payoff):[a-z_]+>")
USE_WHO = {"thermos": "TOMMO", "strap": "DANA", "camera": ""}


def secs(text):
    return round(max(2.4, min(6.0, 1.4 + len(text) / 16.0)), 1)


def parse(md):
    scenes, cur, choice_n, pending = {}, None, 0, []
    places = {}   # pending: markers waiting for the next line's time
    last_t = 0.0
    last_choice = None
    for raw in md.splitlines():
        line = raw.strip()
        h = re.match(r"^##\s+(S\d+)\b", line)
        if h:
            cur = h.group(1) if h.group(1) in SCENES else None
            if cur:
                scenes[cur] = []
                last_t, last_choice = 0.0, None
            continue
        if cur is None:
            continue
        nm = re.match(r"^\{near ([a-z_]+)\}\s+HALE \(thought\):\s*(.*)$", line)
        if nm:
            places[nm.group(1)] = TAG.sub("", nm.group(2)).strip()
            continue
        if line.startswith("{"):
            body = line.strip("{}")
            if body.startswith("choice "):
                a, b, c = [x.strip() for x in body[7:].split("|")]
                choice_n += 1
                last_choice = f"c{choice_n}"
                timed = bool(scenes[cur]) and "after" in scenes[cur][-1]
                e = {"at": round(last_t + (0.2 if timed else 1.5), 1), "do": "choice", "id": last_choice, "a": a, "b": b, "c": c, "answerAt": None}
                scenes[cur].append(e)
                pending.append(e)
            elif body.startswith("use "):
                what = body[4:].strip()
                scenes[cur].append({"at": round(last_t + 1.0, 1), "do": "use", "id": what, "who": USE_WHO[what]})
            elif body.startswith("gate "):
                scenes[cur].append({"at": round(last_t + 0.5, 1), "do": "gate", "id": body[5:].strip()})
            elif body in ("rifle", "targets"):
                scenes[cur].append({"at": round(last_t + 0.5, 1), "do": body})
            continue
        m = LINE.match(line)
        if not m:
            continue
        t, body = float(m.group(1)), TAG.sub("", m.group(2)).strip()
        for e in pending:
            e["answerAt"] = t
        pending = []
        radio = False
        gap = None   # {after 0.4}: timed from the end of the voice before it; negative cuts in
        gm = re.match(r"^\{after (-?\d+(?:\.\d+)?)\}\s*(.*)$", body)
        if gm:
            gap, body = float(gm.group(1)), gm.group(2)
        if body.startswith("["):
            if cur == "S0" and body.startswith("[ZULU 9-A /"):
                continue   # the title card is drawn by the opening itself
            who, text = "", body
        else:
            who, text = [x.strip() for x in body.split(":", 1)]
            if text.startswith("[radio]"):
                radio, text = True, text[7:].strip()
        when = None
        am = re.match(r"^\(([ABC])\)\s*(.*)$", text)
        if am and last_choice:
            when = f"{last_choice}={'ABC'.index(am.group(1)) + 1}"
            text = am.group(2)
        cm = re.match(r"^\[\(([ABC])\)\s*(.*)\]$", text)
        if cm and last_choice:
            when = f"{last_choice}={'ABC'.index(cm.group(1)) + 1}"
            text = f"[{cm.group(2)}]"
        entry = {"at": t, "do": "subR" if radio else "sub", "who": who, "text": text, "secs": secs(text)}
        if when:
            entry["when"] = when
        if gap is not None:
            entry["after"] = gap
        scenes[cur].append(entry)
        last_t = t
    for lines in scenes.values():
        lines.sort(key=lambda e: e["at"])
    scenes["_places"] = places
    return scenes


def main():
    md = SCRIPT.read_text(encoding="utf-8")
    scenes = parse(md)
    out = {"_about": "GENERATED for S0..S10 by tools/build_script.py from mission-1-v2-script.md (do not edit by hand). "
                     "Line actions: sub, subR, choice, use, gate, rifle, targets, snd, card, hint, ui, fade."}
    for s in SCENES:
        out[s.lower()] = scenes[s]
    out["_places"] = scenes["_places"]
    OUT.write_text(json.dumps(out, ensure_ascii=False, indent=1) + "\n", encoding="utf-8")
    sys.stdout.buffer.write(("wrote %s: %s\n" % (OUT.name, ", ".join(f"{k}={len(v)}" for k, v in out.items() if isinstance(v, list)))).encode())


if __name__ == "__main__":
    main()
