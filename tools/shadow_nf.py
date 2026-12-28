"""影魔法の見た目(黒い筋・うっすら光る紫の縁・足元の影)"""
import json
import math
import random
from PIL import Image

OUT = 'neoforge/src/main/resources/assets/bodymagic'

for name, color in [('shadow_dark', (7, 5, 11)), ('shadow_rim', (92, 52, 150))]:
    Image.new('RGBA', (16, 16), color + (255,)).save(f'{OUT}/textures/item/{name}.png')

# 管の形は血の筋と同じものを使う。縁だけは暗い所でも見えるように光らせる
tube = open(OUT + '/models/item/blood_tube.obj').read()
for name, mtl, glow in [('shadow_dark', 'shadow_tube', False), ('shadow_rim', 'shadow_glow', True)]:
    with open(f'{OUT}/models/item/{name}.obj', 'w') as f:
        f.write(tube.replace('mtllib blood_tube.mtl', f'mtllib {mtl}.mtl'))
    with open(f'{OUT}/models/item/{mtl}.mtl', 'w') as f:
        f.write('newmtl blood\n' + ('Ka 1 1 1\n' if glow else '') + 'map_Kd #blood\n')
    tex = f'bodymagic:item/{name}'
    with open(f'{OUT}/models/item/{name}.json', 'w') as f:
        json.dump({'loader': 'neoforge:obj', 'model': f'bodymagic:models/item/{name}.obj', 'flip_v': True,
                   'textures': {'blood': tex, 'particle': tex}}, f)

# 地面の影: ふちが揺らいだ丸
rng = random.Random(11)
waves = [(k, rng.random() * math.tau, rng.random() * 0.06) for k in range(3, 10)]
blob = Image.new('RGBA', (128, 128))
for x in range(128):
    for y in range(128):
        dx, dy = (x + 0.5) / 64 - 1, (y + 0.5) / 64 - 1
        a = math.atan2(dy, dx)
        edge = 0.76 + sum(s * math.sin(k * a + p) for k, p, s in waves)
        if math.hypot(dx, dy) < edge:
            blob.putpixel((x, y), (7, 5, 11, 255))
blob.save(OUT + '/textures/item/shadow_blob.png')
model = open(OUT + '/models/item/blood_splat.json').read()
with open(OUT + '/models/item/shadow_blob.json', 'w') as f:
    f.write(model.replace('blood_splat', 'shadow_blob'))
