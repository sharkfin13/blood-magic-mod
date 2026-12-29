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


# 血の筋: z方向に長さ1の、両端が丸い管(元の立方体と同じ大きさ)
SIDES = 10
PROFILE = [(-0.62, 0.16), (-0.58, 0.40), (-0.50, 0.53), (-0.2, 0.54), (0.2, 0.54), (0.50, 0.53), (0.58, 0.40),
           (0.62, 0.16)]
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

RES = 8
for name, colors in [('blood_fluid', ((30, 0, 4), (108, 0, 10), (220, 66, 66))),
                     ('blood_clot', ((14, 0, 3), (46, 0, 7), (86, 4, 14))),
                     ('blood_edge', ((132, 0, 14), (196, 6, 26), (255, 104, 96))),
                     ('blood_hot', ((150, 4, 0), (226, 38, 8), (255, 176, 84))),
                     ('blood_cold', ((96, 56, 140), (168, 140, 214), (232, 246, 255)))]:
    size = 16 * RES
    deep, body, shine = colors
    im = Image.new('RGBA', (size, size * 8))
    for frame in range(8):
        for x in range(size):
            # 模様は管のまわり方向だけにする(長さ方向に変えると、つなぎ目が数珠のように見える)
            u = x / size * TAU
            color = mix(deep, body, 0.55 + 0.45 * math.sin(u + frame * TAU / 8) * 0.6 + 0.2 * math.sin(3 * u))
            gloss = max(0, math.cos(u - 1.9)) ** 14
            im.paste(mix(color[:3], shine, gloss * 0.75), (x, frame * size, x + 1, (frame + 1) * size))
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

# 爆血の爆発: 8枚。閃光 → 血の舌が噴き出す → 中が抜けて輪になる → 細い筋になって消える。粒は描かない
def burst_frame(i):
    rng = random.Random(31)
    tongues = [(k / 13 * TAU + rng.uniform(-0.18, 0.18), rng.uniform(0.25, 0.62), rng.uniform(0.13, 0.27)) for k in range(13)]
    grow = [0.34, 0.66, 0.84, 0.92, 0.96, 0.98, 0.99, 1.0][i]
    hole = [0.0, 0.0, 0.0, 0.22, 0.42, 0.58, 0.70, 0.80][i]
    alpha = [1, 1, 1, 1, 0.95, 0.8, 0.55, 0.3][i]
    heat = [1.0, 0.9, 0.65, 0.4, 0.22, 0.1, 0.0, 0.0][i]
    size = 192
    im = Image.new('RGBA', (size, size))
    for px in range(size):
        for py in range(size):
            x, y = (px + 0.5) / size * 2 - 1, (py + 0.5) / size * 2 - 1
            a, d = math.atan2(y, x), math.hypot(x, y)
            a += 0.45 * d * d
            reach = 0.42
            for angle, length, width in tongues:
                da = abs(math.atan2(math.sin(a - angle), math.cos(a - angle)))
                if da < width:
                    reach = max(reach, 0.42 + length * (1 - da / width) ** 2.2)
            outer = reach * grow
            inner = hole * grow * (0.62 + 0.09 * math.sin(3 * a + 1) + 0.05 * math.sin(7 * a))
            # 後半は舌の間が切れて、筋だけが残る
            if i >= 6 and reach < (0.52 if i == 6 else 0.66):
                continue
            if d >= outer or d < inner:
                continue
            k = (d - inner) / max(0.001, outer - inner)
            color = mix((196, 10, 22), (84, 0, 10), k)
            hot = max(0.0, heat - d / max(0.001, grow) * 1.15)
            if hot > 0:
                color = mix(color[:3], (255, 120, 40), min(1.0, hot * 2.2))
                color = mix(color[:3], (255, 226, 150), max(0.0, hot * 2.2 - 1))
            if k > 0.86:
                color = mix(color[:3], (52, 0, 6), 0.7)
            im.putpixel((px, py), color[:3] + (int(255 * alpha),))
    return im

for i in range(8):
    burst_frame(i).save(f'{OUT}/textures/particle/blood_burst_{i}.png')

# 地面を走る衝撃の輪
ring = Image.new('RGBA', (192, 192))
for px in range(192):
    for py in range(192):
        x, y = (px + 0.5) / 96 - 1, (py + 0.5) / 96 - 1
        a, d = math.atan2(y, x), math.hypot(x, y)
        outer = 0.95 + 0.04 * math.sin(9 * a) * math.sin(4 * a + 1)
        inner = outer - 0.14 - 0.04 * math.sin(5 * a + 2)
        if inner < d < outer:
            ring.putpixel((px, py), mix((236, 60, 50), (120, 0, 12), (outer - d) / (outer - inner))[:3] + (255,))
ring.save(f'{OUT}/textures/item/blood_ring.png')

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


# 突き出る刃(平たくて先がとがった形)と、飛ぶ斬撃(三日月)
def _mesh(name, texture, quads, both=False):
    lines = ['mtllib blood_tube.mtl', 'o ' + name, 'usemtl blood']
    n = 0
    for quad in quads:
        for points in ([quad, quad[::-1]] if both else [quad]):
            a, b, c = points[0][0], points[1][0], points[2][0]
            u = [b[i] - a[i] for i in range(3)]
            v = [c[i] - a[i] for i in range(3)]
            normal = (u[1] * v[2] - u[2] * v[1], u[2] * v[0] - u[0] * v[2], u[0] * v[1] - u[1] * v[0])
            size = math.sqrt(sum(x * x for x in normal)) or 1
            for p, t in points:
                lines.append('v %.5f %.5f %.5f' % (0.5 + p[0], 0.5 + p[1], 0.5 + p[2]))
                lines.append('vt %.5f %.5f' % t)
                lines.append('vn %.4f %.4f %.4f' % tuple(x / size for x in normal))
            lines.append('f ' + ' '.join(f'{k}/{k}/{k}' for k in range(n + 1, n + 5)))
            n += 4
    with open(f'{OUT}/models/item/{name}.obj', 'w') as f:
        f.write('\n'.join(lines) + '\n')
    tex = 'bodymagic:item/' + texture
    with open(f'{OUT}/models/item/{name}.json', 'w') as f:
        json.dump({'loader': 'neoforge:obj', 'model': f'bodymagic:models/item/{name}.obj', 'flip_v': True,
                   'textures': {'blood': tex, 'particle': tex}}, f)


# 刃: z方向に長さ1。断面はひし形
_rings = [(-0.5, 0.34), (-0.3, 0.52), (-0.05, 0.40), (0.2, 0.28), (0.5, 0.0)]
_quads = []
for (z0, r0), (z1, r1) in zip(_rings, _rings[1:]):
    ring = lambda z, r: [(r, 0, z), (0, r * 0.3, z), (-r, 0, z), (0, -r * 0.3, z)]
    low, high = ring(z0, r0), ring(z1, r1)
    for j in range(4):
        k = (j + 1) % 4
        u0, u1 = j / 4, (j + 1) / 4
        _quads.append([(low[j], (u0, z0 + 0.5)), (low[k], (u1, z0 + 0.5)),
                       (high[k], (u1, z1 + 0.5)), (high[j], (u0, z1 + 0.5))])
_mesh('blood_spike', 'blood_fluid', _quads)
# 冷えて固まった結晶は、同じとがった形を冷たい色で
_mesh('blood_ice', 'blood_cold', _quads)


# 三日月: xが長さ(縦に立てて使う)、zが進む向き、yが厚み。丸い側(明るい刃)が前を向き、両端は後ろに流れる。
# 左右対称にする(横にふくらませると、後ろから見た時に横を向いて見える)
def _arc(u):
    arch = 1 - u * u
    x = u * 0.75
    outer = (x, 0, arch * 0.6 - 0.3)
    inner = (x, 0, arch * 0.2 - 0.3)
    left = (x, arch * 0.055, arch * 0.38 - 0.3)
    right = (x, -arch * 0.055, arch * 0.38 - 0.3)
    return [(outer, 1), (left, 0.5), (inner, 0), (right, 0.5)]


_quads = []
for i in range(24):
    u0, u1 = i / 12 - 1, (i + 1) / 12 - 1
    low, high = _arc(u0), _arc(u1)
    for j in range(4):
        (p0, v0), (p1, v1) = low[j], low[(j + 1) % 4]
        (q0, _), (q1, _) = high[j], high[(j + 1) % 4]
        _quads.append([(p0, (i / 24, v0)), (q0, ((i + 1) / 24, v0)), (q1, ((i + 1) / 24, v1)), (p1, (i / 24, v1))])
_mesh('blood_slash', 'blood_slash', _quads, both=True)

_slash = Image.new('RGBA', (32, 32))
for y in range(32):
    k = y / 31
    color = mix((255, 120, 110), (200, 8, 28), k * 4) if k < 0.25 else mix((200, 8, 28), (58, 0, 9), (k - 0.25) / 0.6)
    for x in range(32):
        _slash.putpixel((x, y), color)
_slash.save(OUT + '/textures/item/blood_slash.png')

import shadow_nf  # noqa: E402,F401 (影魔法の絵とモデルも一緒に作る)
