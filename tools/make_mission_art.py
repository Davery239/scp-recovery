# Soldier skins (64x64), rifle icon. Needs Pillow. Run: python make_mission_art.py
from PIL import Image, ImageDraw
import os, random
HERE = os.path.dirname(os.path.abspath(__file__))
RES = os.path.join(HERE, "..", "src", "main", "resources", "assets", "scp_recovery", "textures")
os.makedirs(os.path.join(RES,"entity"), exist_ok=True); os.makedirs(os.path.join(RES,"item"), exist_ok=True)
rnd = random.Random(5)
def box(d, x, y, w, h, dp, col, nz=10):
    faces = [(x+dp,y,w,dp),(x+dp+w,y,w,dp),(x,y+dp,dp,h),(x+dp,y+dp,w,h),(x+dp+w,y+dp,dp,h),(x+2*dp+w,y+dp,w,h)]
    for fx,fy,fw,fh in faces:
        for i in range(fw):
            for j in range(fh):
                v = rnd.randint(-nz,nz); d.point((fx+i,fy+j), tuple(max(0,min(255,c+v)) for c in col))
def skin(name, cloth, vest, hat, face, mask, slim=False, accent=(160,150,120), scar=False, beanie=False, trim=None):
    im = Image.new("RGBA",(64,64),(0,0,0,0)); d = ImageDraw.Draw(im)
    aw = 3 if slim else 4
    # base layer
    box(d,0,0,8,8,8,face); box(d,16,16,8,12,4,cloth); box(d,40,16,aw,12,4,cloth); box(d,0,16,4,12,4,cloth)
    box(d,16,48,4,12,4,cloth); box(d,32,48,aw,12,4,cloth)
    # face details (front of head at 8,8)
    d.rectangle([8,8,15,10],fill=hat if hat else face)
    if mask: d.rectangle([8,12,15,15],fill=mask)
    d.rectangle([9,11,10,11],fill=(20,20,20)); d.rectangle([13,11,14,11],fill=(20,20,20))
    if scar: d.line([14,10,14,14],fill=(150,90,90))
    # outer layer: helmet / beanie, vest, gloves
    if hat is not None:
        box(d,32,0,8,8,8,hat if not beanie else (60,60,64),6)
        if not beanie: d.rectangle([40,8,47,9],fill=(35,35,35))
    box(d,16,32,8,12,4,vest,12)          # vest over torso
    d.rectangle([21,34,23,36],fill=accent); d.rectangle([27,38,30,41],fill=(30,30,30))  # pocket and radio
    box(d,40,32,aw,12,4,cloth,6); box(d,40,48,aw,12,4,cloth,6)  # sleeves
    d.rectangle([40,44+0,40+aw*2+7,47],fill=(30,30,30))          # gloves
    box(d,0,32,4,12,4,cloth,6); box(d,0,48,4,12,4,cloth,6)
    if trim: d.rectangle([20,22,23,23],fill=trim)
    d.rectangle([40+4,36,40+7,38],fill=(200,200,196)); d.rectangle([40+5,37,40+6,37],fill=(30,30,30))  # unit patch
    if hat is not None and not beanie: d.rectangle([40,10,47,11],fill=(10,10,12))  # visor shadow band
    im.save(os.path.join(RES,"entity","soldier_"+name+".png"))
# dark gear reads clearly against snow; each soldier has a coloured tag so you can tell them apart
skin("captain",(52,58,62),(26,28,30),(34,36,38),(190,150,120),(18,18,20),accent=(200,40,30),trim=(200,40,30))
skin("walker",(70,66,54),(40,38,32),(60,60,64),(200,160,130),None,accent=(235,230,210),scar=True,beanie=True,trim=(235,230,210))
skin("tommo",(58,64,54),(30,34,28),(40,46,38),(210,170,140),(60,66,60),accent=(230,190,40),trim=(230,190,40))
skin("dana",(60,64,72),(34,38,46),(44,48,58),(220,180,150),None,slim=True,accent=(80,200,120),trim=(80,200,120))
skin("player",(58,64,58),(30,34,30),(40,44,40),(190,150,120),(20,20,20),accent=(210,210,200))
# rifle icon 16x16
r = Image.new("RGBA",(16,16),(0,0,0,0)); d = ImageDraw.Draw(r)
d.rectangle([1,8,12,9],fill=(40,42,44)); d.rectangle([11,7,14,8],fill=(60,62,66)); d.rectangle([14,8,15,8],fill=(30,30,30))
d.rectangle([4,9,6,12],fill=(80,56,36)); d.rectangle([7,10,8,11],fill=(30,30,30)); d.rectangle([2,6,5,7],fill=(50,52,56)); d.rectangle([0,8,1,10],fill=(80,56,36))
r.save(os.path.join(RES,"item","rifle.png"))
print("ok")
