"""NeoForge版の演出の血をなめらかにする(Fabric版の四角い絵とモデルを上書きする)"""
import json
import math
import random
from PIL import Image, ImageDraw

OUT = 'neoforge/src/main/resources/assets/bodymagic'
TAU = math.pi * 2


def mix(a, b, k):
    k = max(0, min(1, k))
    return tuple(int(a[i] + (b[i] - a[i]) * k) for i in range(3)) + (255,)


def shade(x, y, deep, body, shine):
    """gen.pyと同じ流れる血の模様(16ごとにくり返す)"""
    t = TAU / 16
    wave = math.sin(t * y + 2 * math.sin(t * x)) * 0.6 + math.sin(t * (2 * x + y)) * 0.4
    color = mix(deep, body, wave * 0.5 + 0.5)
    gloss = math.sin(t * (y * 2 + 3 * math.sin(t * x))) + math.sin(t * x * 3)
    return mix(color, shine, (gloss - 1.35) * 1.8) if gloss > 1.35 else color


# 血の筋: z方向に長さ1の、両端が丸い管(元の立方体と同じ大きさ)
SIDES = 10
PROFILE = [(-0.58, 0.04), (-0.54, 0.30), (-0.44, 0.50), (-0.2, 0.55), (0.2, 0.55), (0.44, 0.50), (0.54, 0.30),
           (0.58, 0.04)]
lines = ['mtllib blood_tube.mtl', 'o tube', 'usemtl blood']
for i, (z, r) in enumerate(PROFILE):
    a, b = PROFILE[max(0, i - 1)], PROFILE[min(len(PROFILE) - 1, i + 1)]
    slope = (b[1] - a[1]) / (b[0] - a[0])
    for j in range(SIDES + 1):
        c, s = math.cos(TAU * j / SIDES), math.sin(TAU * j / SIDES)
        n = math.sqrt(1 + slope * slope)
        lines.append('v %.5f %.5f %.5f' % (0.5 + r * c, 0.5 + r * s, 0.5 + z))
        lines.append('vt %.5f %.5f' % (j / SIDES, i / (len(PROFILE) - 1)))
        lines.append('vn %.4f %.4f %.4f' % (c / n, s / n, -slope / n))
for i in range(len(PROFILE) - 1):
    for j in range(SIDES):
        a = i * (SIDES + 1) + j + 1
        corner = [a, a + 1, a + SIDES + 2, a + SIDES + 1]
        lines.append('f ' + ' '.join(f'{k}/{k}/{k}' for k in corner))
with open(OUT + '/models/item/blood_tube.obj', 'w') as f:
    f.write('\n'.join(lines) + '\n')
with open(OUT + '/models/item/blood_tube.mtl', 'w') as f:
    f.write('newmtl blood\nmap_Kd #blood\n')

RES = 8  # 元の16ドットを128ドットに
for name, colors in [('blood_fluid', ((30, 0, 4), (108, 0, 10), (220, 66, 66))),
                     ('blood_clot', ((14, 0, 3), (46, 0, 7), (86, 4, 14))),
                     ('blood_edge', ((132, 0, 14), (196, 6, 26), (255, 104, 96)))]:
    size = 16 * RES
    im = Image.new('RGBA', (size, size * 8))
    for frame in range(8):
        for x in range(size):
            for y in range(size):
                im.putpixel((x, frame * size + y), shade(x / RES, (y / RES - frame * 2) % 16, *colors))
    im.save(f'{OUT}/textures/item/{name}.png')
    tex = f'bodymagic:item/{name}'
    with open(f'{OUT}/models/item/{name}.json', 'w') as f:
        json.dump({'loader': 'neoforge:obj', 'model': 'bodymagic:models/item/blood_tube.obj', 'flip_v': True,
                   'textures': {'blood': tex, 'particle': tex}}, f)

# 血だまり: gen.pyと同じ形を256ドットで
rng = random.Random(7)
blobs = [(16, 16, 8.5)]
for _ in range(11):
    a = rng.random() * TAU
    blobs.append((16 + math.cos(a) * 8, 16 + math.sin(a) * 8, 1.5 + rng.random() * 2.5))
for _ in range(9):
    a = rng.random() * TAU
    far = 12 + rng.random() * 2.5
    blobs.append((16 + math.cos(a) * far, 16 + math.sin(a) * far, 0.7 + rng.random()))
    if rng.random() < 0.6:
        for i in range(16, int(far * 2)):
            blobs.append((16 + math.cos(a) * i / 2, 16 + math.sin(a) * i / 2, 0.55))
splat = Image.new('RGBA', (256, 256))
for px in range(256):
    for py in range(256):
        x, y = (px + 0.5) / 8, (py + 0.5) / 8
        depth = max(r - math.hypot(x - cx, y - cy) for cx, cy, r in blobs)
        if depth > 0:
            color = mix((132, 3, 12), (78, 0, 8), depth / 5)
            shine = 1 - math.hypot(x - 12, y - 11) / 2.6
            if shine > 0:
                color = mix(color[:3], (235, 110, 110), shine * 0.8)
            splat.putpixel((px, py), color)
splat.save(f'{OUT}/textures/item/blood_splat.png')

# 水滴の粒: 丸いしずく形
S = 64
drop = Image.new('RGBA', (S, S))
for px in range(S):
    for py in range(S):
        x, y = (px + 0.5) / S - 0.5, (py + 0.5) / S
        if y >= 0.64:
            inside = math.hypot(x, y - 0.64) <= 0.3
        else:
            inside = y > 0.04 and abs(x) <= 0.3 * ((y - 0.04) / 0.6) ** 1.5
        if inside:
            color = mix((168, 16, 36), (74, 4, 14), (math.hypot(x, y - 0.64) - 0.14) / 0.16)
            shine = 1 - math.hypot(x + 0.11, y - 0.6) / 0.09
            if shine > 0:
                color = mix(color[:3], (255, 150, 150), shine)
            drop.putpixel((px, py), color)
drop.save(f'{OUT}/textures/particle/blood_drop.png')
