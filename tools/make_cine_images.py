# Generates the archive stills, film grain and vignette used by cutscenes. Run: python make_cine_images.py
import numpy as np, os, random, math
from PIL import Image, ImageDraw, ImageFilter, ImageFont
HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(HERE, "..", "src", "main", "resources", "assets", "scp_recovery", "textures", "gui", "cine")
os.makedirs(OUT, exist_ok=True)
W, H = 960, 540
rng = np.random.default_rng(5); rnd = random.Random(5)

def blobs(scale, seed):
    r = np.random.default_rng(seed); small = r.random((H // scale + 2, W // scale + 2))
    return np.array(Image.fromarray((small * 255).astype("uint8")).resize((W, H), Image.BICUBIC)) / 255.0
def base(lo, hi, seed, grain=14):
    f = 0.55 * blobs(120, seed) + 0.3 * blobs(30, seed + 1) + 0.15 * blobs(8, seed + 2)
    a = lo + (hi - lo) * f; a += rng.normal(0, grain, a.shape); return Image.fromarray(np.clip(a, 0, 255).astype("uint8")).convert("L")
def finish(im, name, tag):
    im = im.resize((W // 6, H // 6), Image.BOX).resize((W, H), Image.NEAREST)          # chunky pixels
    a = np.array(im).astype(float); a = np.round(a / 24.0) * 24.0                      # few grey levels
    yy, xx = np.mgrid[0:H, 0:W]; d = np.hypot((xx - W / 2) / (W / 2), (yy - H / 2) / (H / 2)); a *= 1 - 0.65 * np.clip(d - 0.35, 0, 1) ** 1.5
    a += rng.normal(0, 16, a.shape)                              # grain
    a = (a - 128) * 1.12 + 120                                   # contrast
    for _ in range(14):                                          # film scratches
        x = rnd.randrange(W); a[:, x:x + 1] += rnd.choice([-30, 40]) * (rng.random((H, 1)) > 0.5)
    for _ in range(40): a[rnd.randrange(H):][:1] += 0
    img = Image.fromarray(np.clip(a, 0, 255).astype("uint8")).convert("L")
    d = ImageDraw.Draw(img); d.rectangle([14, 14, W - 15, H - 15], outline=70, width=2)
    d.text((26, H - 40), tag, fill=210)
    img.convert("RGB").save(os.path.join(OUT, name))

# 1 concrete wall with a person-shaped hole
im = base(70, 150, 1); d = ImageDraw.Draw(im)
for _ in range(60):
    x0 = rnd.randrange(W); y0 = rnd.randrange(60, 420); ang = rnd.uniform(0, 6.28); L = rnd.randrange(40, 200)
    pts = [(x0, y0)]
    for _ in range(6): pts.append((pts[-1][0] + math.cos(ang) * L / 6 + rnd.uniform(-8, 8), pts[-1][1] + math.sin(ang) * L / 6 + rnd.uniform(-8, 8)))
    d.line(pts, fill=45, width=2)
d.rectangle([0, 430, W, H], fill=60)
cx = 480; u = 8; top = 130
for (x0, y0, x1, y1) in [(cx - 4 * u, top, cx + 4 * u, top + 8 * u),                       # head
                         (cx - 4 * u, top + 8 * u, cx + 4 * u, top + 20 * u),               # body
                         (cx - 8 * u + rnd.randint(-3, 3), top + 8 * u, cx - 4 * u, top + 20 * u),   # arm
                         (cx + 4 * u, top + 8 * u, cx + 8 * u + rnd.randint(-3, 3), top + 20 * u),   # arm
                         (cx - 4 * u, top + 20 * u, cx, top + 32 * u), (cx, top + 20 * u, cx + 4 * u, top + 32 * u)]:  # legs
    d.rectangle([x0, y0, x1, y1], fill=10)
for _ in range(70):
    x = rnd.randrange(300, 660); y = rnd.randrange(400, 520); s = rnd.randrange(4, 20)
    d.polygon([(x, y), (x + s, y - s // 3), (x + s * 1.2, y + s // 2), (x + s // 3, y + s)], fill=rnd.randrange(80, 170))
finish(im, "still_1.png", "ARCHIVE 0XX-A  /  SITE-XX  /  BREACH WALL")
# 2 torn tent in snow
im = base(150, 215, 7, 8); d = ImageDraw.Draw(im)
d.rectangle([0, 0, W, 230], fill=170); 
for i in range(0, 230, 3): d.line([(0, i), (W, i)], fill=int(150 + i * 0.25))
d.polygon([(0, 260), (W, 235), (W, H), (0, H)], fill=205)
d.polygon([(250, 430), (480, 150), (700, 420)], fill=55); d.polygon([(480, 150), (700, 420), (610, 440)], fill=40)
d.polygon([(330, 430), (400, 300), (440, 440), (390, 470)], fill=20); d.polygon([(520, 430), (600, 330), (680, 460), (610, 470)], fill=18)
for _ in range(25): x = rnd.randrange(200, 760); d.line([(x, 440), (x + rnd.randrange(-60, 60), 440 + rnd.randrange(10, 50))], fill=235, width=3)
d.line([(480, 150), (500, 100), (540, 80)], fill=30, width=4)
for _ in range(160): x = rnd.randrange(W); y = rnd.randrange(H); d.line([(x, y), (x + 14, y + 3)], fill=240, width=1)
finish(im, "still_2.png", "ARCHIVE 0XX-B  /  FIELD CAMP  /  ABANDONED")
# 3 boots, one deep print
im = base(110, 200, 11, 10); d = ImageDraw.Draw(im)
for bx in (250, 650): d.rounded_rectangle([bx - 70, 40, bx + 70, 200], radius=40, fill=25); d.rectangle([bx - 60, 190, bx + 60, 215], fill=60)
d.ellipse([360, 280, 620, 500], fill=38); d.ellipse([385, 300, 595, 480], fill=26)
for k in range(8): y = 320 + k * 20; d.line([(400 + k * 3, y), (580 - k * 3, y)], fill=55, width=3)
d.line([(480, 300), (480, 480)], fill=55, width=3)
for _ in range(120): x = rnd.randrange(W); y = rnd.randrange(240, H); d.ellipse([x, y, x + 5, y + 3], fill=rnd.randrange(150, 230))
finish(im, "still_3.png", "ARCHIVE 0XX-C  /  SNOW  /  ONE SET OF PRINTS")
# 4 corridor with scraped paint
im = base(60, 120, 13, 8); d = ImageDraw.Draw(im); vx, vy = 480, 250
d.polygon([(0, 0), (W, 0), (vx + 90, vy - 70), (vx - 90, vy - 70)], fill=95)
d.polygon([(0, H), (W, H), (vx + 90, vy + 70), (vx - 90, vy + 70)], fill=45)
d.polygon([(0, 0), (vx - 90, vy - 70), (vx - 90, vy + 70), (0, H)], fill=80); d.polygon([(W, 0), (vx + 90, vy - 70), (vx + 90, vy + 70), (W, H)], fill=70)
d.rectangle([vx - 90, vy - 70, vx + 90, vy + 70], fill=15)
for k in range(1, 6): 
    t = k / 6.0; x = vx + 90 + (W - vx - 90) * (1 - t) * 0.0; d.rectangle([vx - 80 * (1 - t) - 60 * t, 6 + 40 * (1 - t), vx + 80 * (1 - t) + 60 * t, 18 + 40 * (1 - t)], fill=190 - k * 14)
for _ in range(50):   # scrape marks along the right wall
    y0 = rnd.randrange(90, 450); sx = rnd.randrange(vx + 100, W - 20); L = rnd.randrange(60, 220)
    d.line([(sx, y0), (sx + L, y0 + L * (y0 - vy) / (sx - vx + 1) * 0.2)], fill=rnd.randrange(140, 220), width=rnd.randrange(1, 4))
finish(im, "still_4.png", "ARCHIVE 0XX-D  /  CORRIDOR  /  SCRAPED")
# 5 empty chair at the edge of a hole in the ice
im = base(190, 235, 17, 6); d = ImageDraw.Draw(im)
d.rectangle([0, 0, W, 210], fill=185)
for i in range(0, 210, 3): d.line([(0, i), (W, i)], fill=int(165 + i * 0.3))
d.rectangle([0, 210, W, H], fill=225)
for _ in range(14): x = rnd.randrange(W); y = rnd.randrange(240, H); d.line([(x, y), (x + rnd.randrange(-150, 150), y + rnd.randrange(-30, 30))], fill=160, width=2)
d.ellipse([260, 290, 760, 500], fill=18); d.ellipse([285, 305, 735, 470], fill=6)
d.rectangle([680, 190, 770, 205], fill=40); d.rectangle([688, 205, 694, 295], fill=40); d.rectangle([756, 205, 762, 295], fill=40)  # seat and legs
d.rectangle([680, 110, 686, 195], fill=40); d.rectangle([680, 110, 770, 120], fill=40)                                           # backrest
finish(im, "still_5.png", "ARCHIVE 0XX-E  /  LAKE ICE  /  CHAIR")

# film grain (tileable, drawn at low alpha) and vignette
g = rng.random((256, 256)); a = np.where(g > 0.5, 255, 0).astype("uint8")
rgba = np.stack([a, a, a, (rng.random((256, 256)) * 110).astype("uint8")], axis=2)
Image.fromarray(rgba, "RGBA").save(os.path.join(OUT, "grain.png"))
yy, xx = np.mgrid[0:256, 0:256]; d_ = np.hypot((xx - 127.5) / 127.5, (yy - 127.5) / 127.5)
al = np.clip((d_ - 0.45) / 0.8, 0, 1) ** 1.7 * 235
Image.fromarray(np.stack([np.zeros((256, 256), "uint8")] * 3 + [al.astype("uint8")], axis=2), "RGBA").save(os.path.join(OUT, "vignette.png"))
print("images ok")
