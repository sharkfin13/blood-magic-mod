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

# 影の槍は血のとげと同じ形
spike = open(OUT + '/models/item/blood_spike.obj').read()
with open(OUT + '/models/item/shadow_spike.obj', 'w') as f:
    f.write(spike.replace('mtllib blood_tube.mtl', 'mtllib shadow_tube.mtl'))
with open(OUT + '/models/item/shadow_spike.json', 'w') as f:
    json.dump({'loader': 'neoforge:obj', 'model': 'bodymagic:models/item/shadow_spike.obj', 'flip_v': True,
               'textures': {'blood': 'bodymagic:item/shadow_dark', 'particle': 'bodymagic:item/shadow_dark'}}, f)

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

# 切り替えの石: 左が血の赤、右が影の紫のひし形
stone = Image.new('RGBA', (32, 32))
for x in range(32):
    for y in range(32):
        dx, dy = x + 0.5 - 16, y + 0.5 - 16
        d = abs(dx) / 11 + abs(dy) / 15
        if d <= 1:
            color = (168, 12, 32) if dx < 0 else (78, 44, 140)
            if d > 0.8:
                color = (16, 8, 14)
            elif dx + dy < -5 and d < 0.62:
                color = tuple(min(255, c + 70) for c in color)
            stone.putpixel((x, y), color + (255,))
stone.save(OUT + '/textures/item/magic_stone.png')
with open(OUT + '/models/item/magic_stone.json', 'w') as f:
    json.dump({'parent': 'minecraft:item/generated', 'textures': {'layer0': 'bodymagic:item/magic_stone'}}, f)
import clone_nf  # noqa: E402,F401 (影分身のモデルと動き)
