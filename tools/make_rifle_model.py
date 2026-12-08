# Builds the 3D rifle item model (many small boxes) and its colour-palette texture. Run: python make_rifle_model.py
import json, os
from PIL import Image
HERE = os.path.dirname(os.path.abspath(__file__))
RES = os.path.join(HERE, "..", "src", "main", "resources", "assets", "scp_recovery")
# palette: each colour is one 4x4 block of the 16x16 texture (so cell index -> pixel centre)
PAL = {"gun": (62, 66, 70), "black": (24, 26, 28), "wood": (104, 70, 44), "steel": (140, 146, 152), "olive": (74, 80, 60), "red": (210, 40, 30), "glass": (70, 120, 150), "tan": (150, 132, 96), "sleeve": (54, 60, 58), "glove": (30, 30, 32)}
names = list(PAL)
im = Image.new("RGBA", (16, 16), (0, 0, 0, 255))
for i, n in enumerate(names):
    cx, cy = (i % 4) * 4, (i // 4) * 4
    for x in range(4):
        for y in range(4):
            # tiny shading so flat colours still read as material
            sh = (x + y) % 3 * 4 - 4
            im.putpixel((cx + x, cy + y), tuple(max(0, min(255, c + sh)) for c in PAL[n]) + (255,))
im.save(os.path.join(RES, "textures", "item", "rifle.png"))
def uv(n):
    i = names.index(n); cx, cy = (i % 4) * 4 + 1, (i // 4) * 4 + 1
    return [cx, cy, cx + 2, cy + 2]
els = []
def box(x0, y0, z0, x1, y1, z1, mat):
    f = {"uv": uv(mat), "texture": "#0"}
    els.append({"from": [x0, y0, z0], "to": [x1, y1, z1], "faces": {k: dict(f) for k in ("north", "south", "east", "west", "up", "down")}})
# barrel points to -z (north). Everything centred on x=8. About 23 units long (a real rifle is roughly 0.8 of a block).
box(7.5, 8.9, -9, 8.5, 9.9, -7.6, "black")       # flash hider
box(7.7, 9.1, -7.6, 8.3, 9.7, -4, "steel")       # barrel
box(7.65, 9.7, -6.2, 8.35, 10.7, -5.5, "black")  # front sight post
box(7.2, 8.5, -5.5, 8.8, 10.3, 0, "gun")         # handguard
box(7.55, 10.3, -5.5, 8.45, 10.65, 0, "black")   # top rail
box(7.0, 8.7, -4.6, 7.2, 9.3, -2.2, "black")     # side rail
box(7.65, 6.9, -3.6, 8.35, 8.5, -2.6, "black")   # foregrip
box(8.8, 8.9, -4.6, 9.5, 9.8, -2.4, "black")     # light / laser unit
box(8.9, 9.1, -4.8, 9.4, 9.6, -4.6, "glass")     # light lens
box(7.2, 9.3, 0, 8.8, 10.9, 5.6, "gun")          # upper receiver
box(7.55, 10.9, -0.2, 8.45, 11.3, 5.6, "black")  # carry rail
box(7.3, 8.0, 0.4, 8.7, 9.3, 5.2, "black")       # lower receiver
box(7.5, 5.9, 1.6, 8.5, 8.0, 3.6, "black")       # magazine
box(7.5, 4.9, 2.2, 8.5, 5.9, 4.0, "black")       # magazine base (curved step)
box(7.6, 5.8, 4.6, 8.4, 8.0, 5.9, "black")       # pistol grip
box(8.7, 9.5, 2.0, 8.95, 10.1, 3.6, "steel")     # ejection port cover
box(7.6, 11.3, 1.0, 8.4, 11.7, 3.6, "black")     # optic base
box(7.4, 11.7, 1.2, 8.6, 13.0, 3.4, "black")     # red-dot housing
box(7.55, 11.9, 1.05, 8.45, 12.85, 1.2, "glass") # lens front
box(7.9, 12.2, 1.0, 8.1, 12.5, 1.06, "red")      # red dot
box(7.7, 9.0, 5.6, 8.3, 9.8, 9, "gun")           # buffer tube
box(7.4, 7.9, 9, 8.6, 10.3, 13.4, "black")       # stock
box(7.3, 7.7, 13.4, 8.7, 10.5, 13.9, "gun")      # butt pad
# hands: black gloves on handguard and grip, sleeves running back towards the shoulder
box(7.0, 7.7, -3.6, 9.0, 8.9, -0.8, "glove")     # left glove under the handguard
box(7.2, 5.6, 4.3, 8.9, 7.6, 6.2, "glove")       # right glove on the grip
box(7.5, 4.4, 5.6, 9.0, 6.6, 11.4, "sleeve")     # right forearm (the only arm shown, like BlockFront)
model = {
    "textures": {"0": "scp_recovery:item/rifle", "particle": "scp_recovery:item/rifle"},
    "elements": els,
    "display": {
        "firstperson_righthand": {"rotation": [0, 180, 0], "translation": [-2.5, -2.5, -9], "scale": [0.9, 0.9, 0.9]},
        "firstperson_lefthand": {"rotation": [0, 180, 0], "translation": [2.5, -2.5, -9], "scale": [0.9, 0.9, 0.9]},
        "thirdperson_righthand": {"rotation": [0, 180, 0], "translation": [0, 3, -3], "scale": [0.6, 0.6, 0.6]},
        "thirdperson_lefthand": {"rotation": [0, 180, 0], "translation": [0, 3, -3], "scale": [0.6, 0.6, 0.6]},
        "gui": {"rotation": [20, 130, 0], "translation": [0, 0, 0], "scale": [0.55, 0.55, 0.55]},
        "ground": {"rotation": [0, 0, 0], "translation": [0, 3, 0], "scale": [0.5, 0.5, 0.5]},
        "fixed": {"rotation": [0, 90, 0], "translation": [0, 0, 0], "scale": [0.6, 0.6, 0.6]}
    }
}
json.dump(model, open(os.path.join(RES, "models", "item", "rifle.json"), "w"), indent=1)
print(len(els), "boxes")
