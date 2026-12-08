# Renders an item model JSON (boxes + palette texture) from behind-right, like the first-person view. Usage: preview_item.py model.json texture.png out.png
import json, sys, subprocess, os, tempfile
m = json.load(open(sys.argv[1]))
cubes = []
for e in m["elements"]:
    f, t = e["from"], e["to"]; uvd = {}
    for k, fc in e["faces"].items():
        u0, v0, u1, v1 = fc["uv"]; uvd[k] = {"uv": [u0, v0], "uv_size": [u1 - u0, v1 - v0]}
    cubes.append({"origin": f, "size": [t[i] - f[i] for i in range(3)], "uv": uvd})
geo = {"minecraft:geometry": [{"description": {"texture_width": 16, "texture_height": 16}, "bones": [{"name": "r", "cubes": cubes}]}]}
tmp = os.path.join(tempfile.gettempdir(), "item_geo.json"); json.dump(geo, open(tmp, "w"))
env = dict(os.environ, VIEWS="1", DS="0.07", TG="8,9,6")
subprocess.run([sys.executable, os.path.join(os.path.dirname(__file__), "render_geo.py"), tmp, sys.argv[2], sys.argv[3]], env=env, check=True)
