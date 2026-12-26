"""武器の絵を作る(16x16)"""
import os
from PIL import Image

OUT = 'src/main/resources/assets/bodymagic/textures/item'
os.makedirs(OUT, exist_ok=True)
DARK, RED, LIGHT = (74, 4, 14, 255), (168, 16, 36, 255), (240, 80, 96, 255)


def save(name, pixels):
    size = 8 if OUT.endswith('particle') else 16
    im = Image.new('RGBA', (size, size))
    for (x, y), c in pixels.items():
        if 0 <= x < size and 0 <= y < size:
            im.putpixel((x, y), c)
    im.save(f'{OUT}/{name}.png')


blade = {}
for i in range(10):
    x, y = 5 + i, 10 - i
    blade[x, y] = RED
    blade[x - 1, y] = LIGHT
    blade[x, y + 1] = DARK
for x, y in [(3, 9), (4, 10), (5, 11), (6, 12), (3, 12), (2, 13), (1, 14)]:
    blade[x, y] = DARK
save('blood_blade', blade)

whip = {(1 + i, 14 - i): DARK for i in range(4)}
for i, p in enumerate([(5, 10), (6, 9), (6, 8), (6, 7), (7, 6), (8, 5), (9, 5), (10, 6), (11, 7), (12, 7), (13, 6), (14, 5), (14, 4), (13, 3), (12, 2)]):
    whip[p] = LIGHT if i % 3 == 0 else RED
save('blood_whip', whip)

# 血の水滴の粒(しずく形)
OUT = 'src/main/resources/assets/bodymagic/textures/particle'
os.makedirs(OUT, exist_ok=True)
SHAPE = ['...d....', '...d....', '..drd...', '..drd...', '.drrrd..', '.dlrrd..', '.drrrd..', '..ddd...']
save('blood_drop', {(x, y): {'d': DARK, 'r': RED, 'l': LIGHT}[c]
                    for y, row in enumerate(SHAPE) for x, c in enumerate(row) if c != '.'})

# 演出用の血の絵。流れる液体(8コマ)、固まりかけの血、地面の血しぶき
import json
import math
import random

ASSETS = 'src/main/resources/assets/bodymagic'


def write(path, data):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, 'w') as f:
        json.dump(data, f)


def mix(a, b, k):
    k = max(0, min(1, k))
    return tuple(int(a[i] + (b[i] - a[i]) * k) for i in range(3)) + (255,)


def shade(x, y, deep, body, shine):
    tau = math.pi * 2 / 16
    wave = math.sin(tau * y + 2 * math.sin(tau * x)) * 0.6 + math.sin(tau * (2 * x + y)) * 0.4
    color = mix(deep, body, wave * 0.5 + 0.5)
    gloss = math.sin(tau * (y * 2 + 3 * math.sin(tau * x))) + math.sin(tau * x * 3)
    return mix(color, shine, (gloss - 1.35) * 1.8) if gloss > 1.35 else color


for name, colors, frames, time in [('blood_fluid', ((66, 0, 6), (150, 4, 14), (255, 132, 132)), 8, 2),
                                   ('blood_clot', ((48, 0, 6), (88, 1, 10), (120, 8, 18)), 8, 6),
                                   ('blood_edge', ((205, 8, 28), (255, 36, 52), (255, 170, 160)), 8, 2)]:
    im = Image.new('RGBA', (16, 16 * frames))
    for frame in range(frames):
        for x in range(16):
            for y in range(16):
                im.putpixel((x, frame * 16 + y), shade(x, (y - frame * 2) % 16, *colors))
    im.save(f'{ASSETS}/textures/item/{name}.png')
    write(f'{ASSETS}/textures/item/{name}.png.mcmeta', {'animation': {'frametime': time, 'interpolate': True}})
    write(f'{ASSETS}/models/item/{name}.json', {'parent': 'minecraft:block/cube_all', 'textures': {'all': f'bodymagic:item/{name}'}})

rng = random.Random(7)
blobs = [(16, 16, 8.5)]
for _ in range(11):  # ふちのでこぼこ
    a = rng.random() * math.pi * 2
    blobs.append((16 + math.cos(a) * 8, 16 + math.sin(a) * 8, 1.5 + rng.random() * 2.5))
for _ in range(9):  # 飛び散った点と、そこへ伸びる筋
    a = rng.random() * math.pi * 2
    far = 12 + rng.random() * 2.5
    blobs.append((16 + math.cos(a) * far, 16 + math.sin(a) * far, 0.7 + rng.random()))
    if rng.random() < 0.6:
        for i in range(8, int(far)):
            blobs.append((16 + math.cos(a) * i, 16 + math.sin(a) * i, 0.7))
splat = Image.new('RGBA', (32, 32))
for x in range(32):
    for y in range(32):
        depth = max(r - math.hypot(x + 0.5 - cx, y + 0.5 - cy) for cx, cy, r in blobs)
        if depth > 0:
            color = mix((132, 3, 12), (78, 0, 8), depth / 5)
            if math.hypot(x - 12, y - 11) < 2.2:
                color = mix(color[:3], (235, 110, 110), 0.55)
            splat.putpixel((x, y), color)
splat.save(f'{ASSETS}/textures/item/blood_splat.png')
face = {'uv': [0, 0, 16, 16], 'texture': '#s'}
write(f'{ASSETS}/models/item/blood_splat.json', {
    'textures': {'s': 'bodymagic:item/blood_splat', 'particle': 'bodymagic:item/blood_splat'},
    'elements': [{'from': [0, 8, 0], 'to': [16, 8, 16], 'faces': {'up': face, 'down': face}}]})

for name in ['blood_fluid', 'blood_clot', 'blood_splat', 'blood_edge']:
    write(f'{ASSETS}/items/{name}.json', {'model': {'type': 'minecraft:model', 'model': f'bodymagic:item/{name}'}})
