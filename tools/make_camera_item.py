"""Makes the hikers' camera prop (Mission 1, S6-S8): a small compact digital camera, dark body, lens on the front, screen on the back.

Two item models share the body; hikers_camera has a dark screen, hikers_camera_on a lit pale-blue one (drawn at full brightness in game).
Run from mod/:  python tools/make_camera_item.py
"""
import json
import os
import random

from PIL import Image

ROOT = os.path.join(os.path.dirname(__file__), "..", "src", "main", "resources", "assets", "scp_recovery")
TEX = os.path.join(ROOT, "textures", "item")
MOD = os.path.join(ROOT, "models", "item")


def body():
    """Charcoal plastic, scuffed, with a lighter grip band and a silver shutter button."""
    rnd = random.Random(7)
    im = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in range(16):
            v = 38 + rnd.randint(-4, 4)
            if y in (6, 7):
                v += 10   # grip band
            im.putpixel((x, y), (v, v, v + 3, 255))
    for x, y in ((2, 1), (3, 1)):
        im.putpixel((x, y), (150, 152, 156, 255))   # shutter button
    for x, y in ((11, 12), (5, 3), (13, 4)):
        im.putpixel((x, y), (70, 70, 72, 255))   # scuffs
    return im


def lens():
    """Black lens barrel with a grey ring and a glint of glass."""
    im = Image.new("RGBA", (16, 16), (16, 16, 18, 255))
    for y in range(16):
        for x in range(16):
            d = ((x - 7.5) ** 2 + (y - 7.5) ** 2) ** 0.5
            if 6 <= d < 7.6:
                im.putpixel((x, y), (92, 94, 98, 255))
            elif d < 4:
                im.putpixel((x, y), (26, 30, 40, 255))
    for x, y in ((5, 5), (6, 5), (5, 6)):
        im.putpixel((x, y), (120, 140, 170, 255))
    return im


def screen(on):
    """The back screen: dark glass when off; when on, the pale blue of a menu with a lighter frame in the middle."""
    im = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in range(16):
            if not on:
                v = 14 + (2 if (x + y) % 5 == 0 else 0)
                im.putpixel((x, y), (v, v + 2, v + 6, 255))
            else:
                edge = x in (0, 15) or y in (0, 15)
                mid = 3 <= x <= 12 and 4 <= y <= 11
                r, g, b = (150, 200, 255) if mid else (90, 150, 230)
                if edge:
                    r, g, b = 60, 110, 200
                if y % 2 == 0:
                    r, g, b = int(r * 0.93), int(g * 0.93), int(b * 0.93)   # faint scan lines
                im.putpixel((x, y), (r, g, b, 255))
    return im


def face(tex, uv):
    return {"uv": uv, "texture": tex}


def model(screen_tex):
    full = [0, 0, 16, 16]
    box = {n: face("#body", full) for n in ("north", "south", "east", "west", "up", "down")}
    return {
        "textures": {"body": "scp_recovery:item/hikers_camera_body", "lens": "scp_recovery:item/hikers_camera_lens",
                     "screen": f"scp_recovery:item/{screen_tex}", "particle": "scp_recovery:item/hikers_camera_body"},
        "elements": [
            {"from": [3, 4, 6], "to": [13, 10.5, 10], "faces": box},                                   # body, 10 x 6.5 x 4
            {"from": [5.5, 4.75, 10], "to": [10.5, 9.75, 11.5],                                         # lens barrel, front (south)
             "faces": {"south": face("#lens", full), "east": face("#body", [0, 0, 4, 16]), "west": face("#body", [0, 0, 4, 16]),
                       "up": face("#body", [0, 0, 16, 4]), "down": face("#body", [0, 0, 16, 4])}},
            {"from": [4, 5, 5.9], "to": [12, 10, 6], "faces": {"north": face("#screen", full)}},        # screen, back (north)
            {"from": [3.5, 10.5, 7], "to": [5, 11, 8], "faces": {n: face("#body", [2, 1, 4, 2]) for n in ("north", "south", "east", "west", "up")}},  # button
        ],
        "display": {"gui": {"rotation": [20, 200, 0], "scale": [0.9, 0.9, 0.9]}, "ground": {"scale": [0.5, 0.5, 0.5]}},
    }


def main():
    os.makedirs(TEX, exist_ok=True)
    body().save(os.path.join(TEX, "hikers_camera_body.png"))
    lens().save(os.path.join(TEX, "hikers_camera_lens.png"))
    screen(False).save(os.path.join(TEX, "hikers_camera_screen.png"))
    screen(True).save(os.path.join(TEX, "hikers_camera_screen_on.png"))
    for name, scr in (("hikers_camera", "hikers_camera_screen"), ("hikers_camera_on", "hikers_camera_screen_on")):
        with open(os.path.join(MOD, name + ".json"), "w", encoding="utf-8") as f:
            json.dump(model(scr), f, indent=1)
    print("wrote the hikers' camera: 4 textures, 2 models")


if __name__ == "__main__":
    main()
