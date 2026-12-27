"""NeoForge版の血の刃: なめらかな立体(OBJ)と高解像度の絵を作る"""
import json
import math
import os
from PIL import Image

OUT = 'neoforge/src/main/resources/assets/bodymagic'
os.makedirs(OUT + '/models/item', exist_ok=True)
os.makedirs(OUT + '/textures/item', exist_ok=True)

# 絵の横の区画(0〜1): 刃 / 黒い血の金具 / 柄 / 赤い玉
BLADE, DARK, GRIP, GEM = (0.0, 0.5), (0.5, 0.75), (0.75, 0.875), (0.875, 1.0)
verts, uvs, normals, faces = [], [], [], []
mats = []  # 面ごとの素材
material = ["blade"]


def sub(a, b):
    return [a[i] - b[i] for i in range(3)]


def cross(a, b):
    return [a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]]


def unit(a):
    n = math.sqrt(sum(c * c for c in a)) or 1
    return [c / n for c in a]


def face(points, tex, center, smooth):
    """points: 位置の列。centerから外を向くように並べる"""
    mid = [sum(p[i] for p in points) / len(points) for i in range(3)]
    n = [0, 0, 0]
    for i, p in enumerate(points):  # Newell法(つぶれた角があっても向きが出る)
        q = points[(i + 1) % len(points)]
        n[0] += (p[1] - q[1]) * (p[2] + q[2])
        n[1] += (p[2] - q[2]) * (p[0] + q[0])
        n[2] += (p[0] - q[0]) * (p[1] + q[1])
    n = unit(n)
    ns = smooth
    if sum(n[i] * (mid[i] - center[i]) for i in range(3)) < 0:
        points, tex, n = points[::-1], tex[::-1], [-c for c in n]
        ns = smooth[::-1] if smooth else None
    corner = []
    for k, (p, t) in enumerate(zip(points, tex)):
        verts.append([c / 16 for c in p])
        uvs.append(t)
        normals.append(ns[k] if ns else n)
        corner.append(len(verts))
    faces.append(corner)
    mats.append(material[0])


def loft(rings, centers, column, smooth=True, across=None):
    """輪をつないで立体にする。smoothなら丸く陰影をつける"""
    count = len(rings[0])
    u0, u1 = column[0] + 0.004, column[1] - 0.004
    for i in range(len(rings) - 1):
        mid = [(centers[i][k] + centers[i + 1][k]) / 2 for k in range(3)]
        v0, v1 = i / (len(rings) - 1), (i + 1) / (len(rings) - 1)
        for j in range(count):
            j2 = (j + 1) % count
            quad = [rings[i][j], rings[i][j2], rings[i + 1][j2], rings[i + 1][j]]
            if across:
                a, b = across[j], across[j2]
            else:
                a, b = abs(2 * j / count - 1), abs(2 * (j + 1) / count - 1)
            tex = [(u0 + (u1 - u0) * a, v0), (u0 + (u1 - u0) * b, v0),
                   (u0 + (u1 - u0) * b, v1), (u0 + (u1 - u0) * a, v1)]
            ns = None
            if smooth:
                ns = [unit(sub(p, centers[c])) for p, c in zip(quad, (i, i, i + 1, i + 1))]
            face(quad, tex, mid, ns)


def spline(points, steps):
    """Catmull-Romでなめらかにつなぐ"""
    out = []
    last = len(points) - 1
    for i in range(last):
        p0, p1, p2, p3 = points[max(0, i - 1)], points[i], points[i + 1], points[min(last, i + 2)]
        for s in range(steps + (i == last - 1)):
            t = s / steps
            out.append([0.5 * (2 * p1[k] + (p2[k] - p0[k]) * t + (2 * p0[k] - 5 * p1[k] + 4 * p2[k] - p3[k]) * t * t
                               + (3 * p1[k] - p0[k] - 3 * p2[k] + p3[k]) * t ** 3) for k in range(len(p1))])
    return out


def tube(points, column, sides=12, depth=1.0, steps=8):
    """(x, y, 太さ)の列に沿った丸い管"""
    path = spline(points, steps)
    rings, centers = [], []
    for i, (x, y, r) in enumerate(path):
        a, b = path[max(0, i - 1)], path[min(len(path) - 1, i + 1)]
        d = unit([b[0] - a[0], b[1] - a[1], 0])
        side = [d[1], -d[0], 0]
        r = max(0.02, r)
        c = [x, y, 8]
        rings.append([[c[0] + side[0] * r * math.cos(t), c[1] + side[1] * r * math.cos(t),
                       8 + depth * r * math.sin(t)]
                      for t in (2 * math.pi * j / sides for j in range(sides))])
        centers.append(c)
    loft(rings, centers, column)


def ball(cx, cy, rx, ry, rz, column, sides=16, stacks=12):
    rings, centers = [], []
    for i in range(stacks + 1):
        p = math.pi * i / stacks - math.pi / 2
        c = max(0.01, math.cos(p))
        y = cy + ry * math.sin(p)
        rings.append([[cx + rx * c * math.cos(t), y, 8 + rz * c * math.sin(t)]
                      for t in (2 * math.pi * j / sides for j in range(sides))])
        centers.append([cx, y, 8])
    loft(rings, centers, column)


def blade(rows, thick_left=0.5, edge_right=False, bend=0.0):
    """rows: (高さ, 幅, 厚み)の列。edge_rightは片刃(左が峰、右が刃)。bendは反り"""
    profile = spline(rows, 7)
    if edge_right:
        shape = [(-0.5, 0.3), (-0.4, 0.5), (0.05, 0.4), (0.5, 0), (0.05, -0.4), (-0.4, -0.5), (-0.5, -0.3)]
        across = [0.3, 0.2, 0.55, 1.0, 0.55, 0.2, 0.3]
    else:
        shape = [(-0.5, 0), (-0.2, 0.5), (0, 0.36), (0.2, 0.5), (0.5, 0), (0.2, -0.5), (0, -0.36), (-0.2, -0.5)]
        across = [abs(x) * 2 for x, z in shape]
    low = profile[0][0]
    cx = [8 - bend * (y - low) ** 2 for y, w, d in profile]
    rings = [[[c + x * max(0.02, w), y, 8 + z * max(0.02, d)] for x, z in shape] for c, (y, w, d) in zip(cx, profile)]
    loft(rings, [[c, y, 8] for c, (y, w, d) in zip(cx, profile)], BLADE, smooth=False, across=across)


def prism(points, half, column):
    """x-y平面の凸な形を、厚みhalf*2で立体にする"""
    u0, u1 = column[0] + 0.01, column[1] - 0.01
    center = [sum(p[0] for p in points) / len(points), sum(p[1] for p in points) / len(points), 8]
    for z in (8 - half, 8 + half):
        face([[x, y, z] for x, y in points], [(u0 + (u1 - u0) * (i % 2), 0.2 + 0.1 * (i // 2)) for i in range(len(points))],
             center, None)
    for i, (x, y) in enumerate(points):
        x2, y2 = points[(i + 1) % len(points)]
        face([[x, y, 8 - half], [x2, y2, 8 - half], [x2, y2, 8 + half], [x, y, 8 + half]],
             [(u0, 0.2), (u1, 0.2), (u1, 0.4), (u0, 0.4)], center, None)


def grip(low, high, r=0.72):
    tube([(8, low, r + 0.1), (8, low + (high - low) * 0.35, r - 0.05), (8, high, r + 0.15)], GRIP, steps=10)


def sword():
    blade([(5.6, 2.6, 1.3), (7.5, 3.6, 1.25), (11, 2.9, 1.1), (15, 3.3, 1.05),
           (19, 2.8, 0.95), (23, 2.1, 0.8), (26, 1.25, 0.55), (29, 0.02, 0.05)])
    for s in (-1, 1):
        tube([(8, 5.0, 1.1), (8 + s * 2.4, 5.0, 0.95), (8 + s * 4.1, 6.4, 0.65), (8 + s * 5.0, 9.6, 0.0)], DARK)
    ball(8, 5.3, 1.15, 1.35, 1.45, GEM)
    grip(-0.8, 4.6)
    ball(8, -1.5, 1.25, 1.3, 1.25, GEM)
    tube([(7.0, 9.0, 0.6), (5.6, 9.7, 0.38), (4.7, 11.9, 0.0)], DARK, sides=8)
    tube([(9.0, 13.0, 0.6), (10.4, 13.8, 0.36), (11.3, 15.9, 0.0)], DARK, sides=8)


def dagger():
    blade([(4.8, 2.0, 1.1), (6.5, 2.7, 1.0), (10, 2.3, 0.85), (13, 1.3, 0.55), (15.5, 0.02, 0.05)])
    for s in (-1, 1):
        tube([(8, 4.4, 0.8), (8 + s * 1.8, 4.3, 0.55), (8 + s * 2.6, 5.6, 0.0)], DARK)
    ball(8, 4.6, 0.8, 0.9, 1.05, GEM)
    grip(0.2, 4.0, 0.62)
    ball(8, -0.3, 0.85, 0.9, 0.85, GEM)


def katana():
    blade([(5.8, 1.9, 0.85), (9, 1.9, 0.8), (15, 1.85, 0.75), (22, 1.75, 0.7), (28, 1.6, 0.6), (30.5, 1.1, 0.4),
           (32, 0.02, 0.05)], edge_right=True, bend=0.0046)
    ball(8, 5.2, 2.3, 0.45, 2.0, DARK, sides=20, stacks=8)  # 鍔
    ball(8, 6.0, 1.1, 0.5, 0.7, GEM)
    grip(-3.0, 4.8, 0.68)
    ball(8, -3.2, 0.85, 0.6, 0.85, DARK)


def great():
    blade([(6.5, 4.4, 1.7), (9, 6.4, 1.6), (15, 5.6, 1.45), (22, 6.0, 1.35), (29, 5.2, 1.15), (33, 3.2, 0.8),
           (37, 0.02, 0.05)])
    for s in (-1, 1):
        tube([(8, 5.8, 1.6), (8 + s * 3.6, 5.4, 1.35), (8 + s * 6.0, 7.0, 0.9), (8 + s * 7.0, 11.0, 0.0)], DARK)
        tube([(8 + s * 2.4, 13.0, 0.9), (8 + s * 4.4, 14.4, 0.5), (8 + s * 5.0, 17.4, 0.0)], DARK, sides=8)
    ball(8, 6.3, 1.7, 1.9, 2.0, GEM)
    grip(-4.5, 5.2, 0.9)
    ball(8, -5.4, 1.6, 1.6, 1.6, GEM)


def saw():
    blade([(5.6, 2.6, 0.9), (8, 3.2, 0.8), (18, 3.5, 0.75), (25, 3.8, 0.7), (27.5, 3.2, 0.6), (28.6, 1.6, 0.4)],
          edge_right=True)
    y = 7.6
    while y < 26:
        x = 9.45 + (y - 8) * 0.017
        prism([(x, y), (x + 1.7, y + 1.9), (x, y + 1.75)], 0.22, BLADE)  # 引っ掛ける向きのギザ刃
        y += 1.9
    tube([(8, 5.2, 1.0), (10.6, 5.0, 0.7), (11.2, 2.0, 0.55), (10.4, -1.0, 0.5), (8.4, -1.6, 0.6)], DARK)  # 護拳
    ball(8, 5.3, 1.3, 1.0, 1.2, GEM)
    grip(-1.4, 4.8)


def chainsaw():
    # 刃の板: 先が丸い
    def outline(off):
        pts = [(8 - off, 8.0 + 19.0 * i / 16) for i in range(17)]
        pts += [(8 - off * math.cos(math.pi * i / 16), 27 + off * math.sin(math.pi * i / 16)) for i in range(1, 16)]
        pts += [(8 + off, 27.0 - 19.0 * i / 16) for i in range(17)]
        return pts
    bar = outline(2.1)
    for i in range(len(bar) - 1):
        (x, y), (x2, y2) = bar[i], bar[i + 1]
        prism([(8, min(y, 27)), (x, y), (x2, y2), (8, min(y2, 27))], 0.35, DARK)
    # 回る鎖と刃(動く絵)
    material[0] = 'chain'
    links = outline(2.55)
    inner = outline(2.0)
    for i in range(0, len(links) - 1):
        a, b, c, d = inner[i], links[i], links[i + 1], inner[i + 1]
        center = [(a[0] + c[0]) / 2, (a[1] + c[1]) / 2, 8]
        for z in (7.45, 8.55):
            face([[p[0], p[1], z] for p in (a, b, c, d)], [(0, 0), (1, 0), (1, 1), (0, 1)], center, None)
        face([[b[0], b[1], 7.45], [c[0], c[1], 7.45], [c[0], c[1], 8.55], [b[0], b[1], 8.55]],
             [(0, 0), (0, 1), (1, 1), (1, 0)], center, None)
        if i % 3 == 0:
            tx, ty = c[0] - b[0], c[1] - b[1]
            n = math.hypot(tx, ty) or 1
            tx, ty = tx / n, ty / n
            ox, oy = -ty, tx  # 外向き
            m = ((b[0] + c[0]) / 2, (b[1] + c[1]) / 2)
            if (m[0] - 8) * ox + (m[1] - min(m[1], 27)) * oy < 0:
                ox, oy = -ox, -oy
            prism([(m[0] - tx * 0.6, m[1] - ty * 0.6), (m[0] + ox * 1.25 + tx * 0.5, m[1] + oy * 1.25 + ty * 0.5),
                   (m[0] + tx * 0.6, m[1] + ty * 0.6)], 0.4, (0.1, 0.9))
    material[0] = 'blade'
    # 本体、握り、上の取っ手
    rings, centers = [], []
    for y, w, d in [(0.5, 0.2, 0.2), (0.8, 4.6, 3.6), (2.0, 6.2, 4.6), (6.6, 6.0, 4.4), (8.0, 4.8, 3.4), (8.6, 0.2, 0.2)]:
        ring = []
        for j in range(24):
            t = 2 * math.pi * j / 24
            c, sn = math.cos(t), math.sin(t)
            ring.append([8 + w / 2 * math.copysign(abs(c) ** 0.5, c), y, 8 + d / 2 * math.copysign(abs(sn) ** 0.5, sn)])
        rings.append(ring)
        centers.append([8, y, 8])
    loft(rings, centers, DARK)
    ball(8, 4.2, 1.5, 1.5, 2.6, GEM)
    tube([(6.2, 7.4, 0.55), (3.4, 9.0, 0.55), (3.0, 12.0, 0.55), (6.2, 12.6, 0.55)], GRIP)
    tube([(10.0, 1.8, 0.6), (11.4, -1.6, 0.6), (9.6, -4.4, 0.65), (6.8, -3.6, 0.6), (6.6, 0.9, 0.6)], DARK)
    grip(-4.2, 1.0, 0.75)


def write(name, shape, trail):
    for part in (verts, uvs, normals, faces, mats):
        part.clear()
    shape()
    with open(f'{OUT}/models/item/{name}.obj', 'w') as f:
        f.write(f'mtllib {name}.mtl\no blade\n')
        for v in verts:
            f.write('v %.5f %.5f %.5f\n' % tuple(v))
        for t in uvs:
            f.write('vt %.5f %.5f\n' % (t[0], 1 - t[1]))
        for n in normals:
            f.write('vn %.4f %.4f %.4f\n' % tuple(n))
        current = None
        for c, m in zip(faces, mats):
            if m != current:
                f.write(f'usemtl {m}\n')
                current = m
            f.write('f ' + ' '.join(f'{i}/{i}/{i}' for i in c) + '\n')
    used = sorted(set(mats))
    with open(f'{OUT}/models/item/{name}.mtl', 'w') as f:
        for m in used:
            f.write(f'newmtl {m}\nmap_Kd #{m}\n')
    textures = {'blade': TEX, 'particle': TEX}
    if 'chain' in used:
        textures['chain'] = 'bodymagic:item/blood_chain'
    with open(f'{OUT}/models/item/{name}.json', 'w') as f:
        json.dump({'loader': 'neoforge:obj', 'model': f'bodymagic:models/item/{name}.obj', 'flip_v': True,
                   'textures': textures, 'gui_light': 'front', 'display': DISPLAY}, f)
    # エピックファイトの軌跡の長さ
    os.makedirs(OUT + '/item_skins', exist_ok=True)
    with open(f'{OUT}/item_skins/{name}.json', 'w') as f:
        json.dump({'trail': {'color': [176, 10, 30], 'begin_pos': [0, 0.1, -0.2], 'end_pos': [0, -0.05, -trail],
                             'lifetime': 5, 'interpolations': 6,
                             'texture_path': 'epicfight:textures/particle/swing_trail.png',
                             'particle_type': 'epicfight:swing_trail'}}, f)


# 絵: 区画ごとのなめらかなグラデーション
def grad(stops, t):
    for (a, ca), (b, cb) in zip(stops, stops[1:]):
        if t <= b:
            k = max(0, (t - a) / (b - a))
            return [ca[i] + (cb[i] - ca[i]) * k for i in range(3)]
    return list(stops[-1][1])


SIZE = 256
im = Image.new('RGBA', (SIZE, SIZE))
for px in range(SIZE):
    u = (px + 0.5) / SIZE
    for py in range(SIZE):
        v = (py + 0.5) / SIZE  # 絵の上が根元、下が先
        flow = math.sin(v * 17 + math.sin(u * 40) * 1.3) * 0.5 + math.sin(v * 7 - u * 25) * 0.5
        if u < BLADE[1]:
            a = u / BLADE[1]  # 0=中央の筋, 1=刃先
            c = grad([(0, (190, 14, 30)), (0.1, (112, 2, 16)), (0.24, (40, 0, 8)), (0.55, (70, 0, 12)),
                      (0.78, (140, 4, 20)), (0.93, (222, 30, 42)), (1, (255, 132, 124))], a)
            c = [x * (1 + 0.14 * flow) for x in c]
        elif u < DARK[1]:
            a = (u - DARK[0]) / 0.25
            c = grad([(0, (112, 6, 20)), (0.5, (52, 0, 10)), (1, (20, 0, 5))], a)
            c = [x * (1 + 0.12 * flow) for x in c]
        elif u < GRIP[1]:
            wrap = 0.5 + 0.5 * math.sin((v * 9 + (u - GRIP[0]) * 16) * math.pi * 2)
            c = grad([(0, (16, 0, 4)), (1, (74, 4, 16))], wrap ** 2)
        else:
            a = (u - GEM[0]) / 0.125
            c = grad([(0, (255, 120, 116)), (0.3, (196, 8, 28)), (1, (68, 0, 10))], abs(a * 0.7 + v * 0.5 - 0.35))
        im.putpixel((px, py), tuple(max(0, min(255, int(x))) for x in c) + (255,))
im.save(OUT + '/textures/item/blood_blade_smooth.png')

# チェーンソーの鎖: 4コマでずれて、回って見える
os.makedirs(OUT + '/textures/item', exist_ok=True)
chain = Image.new('RGBA', (64, 256))
for frame in range(4):
    for x in range(64):
        for y in range(64):
            k = ((y + frame * 8) % 32) / 32
            c = grad([(0, (24, 0, 6)), (0.45, (60, 0, 12)), (0.6, (214, 24, 40)), (0.8, (255, 130, 124)), (1, (60, 0, 12))], k)
            chain.putpixel((x, frame * 64 + y), tuple(int(v) for v in c) + (255,))
chain.save(OUT + '/textures/item/blood_chain.png')
with open(OUT + '/textures/item/blood_chain.png.mcmeta', 'w') as f:
    json.dump({'animation': {'frametime': 1}}, f)

TEX = 'bodymagic:item/blood_blade_smooth'
DISPLAY = {
    'thirdperson_righthand': {'rotation': [0, -90, 10], 'translation': [0, 4, 0.5], 'scale': [0.85] * 3},
    'thirdperson_lefthand': {'rotation': [0, 90, -10], 'translation': [0, 4, 0.5], 'scale': [0.85] * 3},
    'firstperson_righthand': {'rotation': [0, -90, 25], 'translation': [0, 2.4, 0], 'scale': [0.42] * 3},
    'firstperson_lefthand': {'rotation': [0, 90, -25], 'translation': [0, 2.4, 0], 'scale': [0.42] * 3},
    'gui': {'rotation': [0, 20, -45], 'translation': [-1, -1, 0], 'scale': [0.46] * 3},
    'ground': {'translation': [0, 2, 0], 'scale': [0.5] * 3},
    'fixed': {'rotation': [0, 180, -45], 'scale': [0.7] * 3}}
for name, shape, trail in [('blood_blade', sword, 1.35), ('blood_dagger', dagger, 0.75), ('blood_katana', katana, 1.55),
                           ('blood_great', great, 1.85), ('blood_saw', saw, 1.35), ('blood_chainsaw', chainsaw, 1.45)]:
    write(name, shape, trail)
    print(name, len(faces), 'faces')

# エピックファイトの武器の型
CAPS = 'neoforge/src/main/resources/data/bodymagic/capabilities/weapons'
os.makedirs(CAPS, exist_ok=True)
for name, kind, attributes in [
        ('blood_dagger', 'dagger', {'one_hand': {'armor_negation': 10.0, 'max_strikes': 1, 'impact': 0.7},
                                    'two_hand': {'armor_negation': 10.0, 'max_strikes': 1, 'impact': 0.7}}),
        ('blood_katana', 'uchigatana', {'common': {'impact': 0.6, 'max_strikes': 1}}),
        ('blood_great', 'greatsword', {'common': {'impact': 3.6, 'max_strikes': 4}}),
        ('blood_saw', 'longsword', {'common': {'impact': 2.0, 'max_strikes': 2}}),
        ('blood_chainsaw', 'greatsword', {'common': {'impact': 2.4, 'max_strikes': 4}})]:
    with open(f'{CAPS}/{name}.json', 'w') as f:
        json.dump({'attributes': attributes, 'type': 'epicfight:' + kind}, f)

# 血の瓶の絵(16x16)
from PIL import Image as _Image
_rows = [
    "................",
    "......kkkk......",
    "......kcck......",
    ".....kkkkkk.....",
    "......kggk......",
    "......kggk......",
    ".....kg..gk.....",
    "....kg....gk....",
    "...kghrrrrrrk...",
    "...khrrrrrrrk...",
    "...khrrrrrrdk...",
    "...krrrrrrrdk...",
    "...krrrrrrddk...",
    "....krrrdddk....",
    ".....kkkkkk.....",
    "................",
]
_colors = {'.': (0, 0, 0, 0), 'k': (34, 20, 30, 255), 'c': (140, 96, 60, 255), 'g': (190, 220, 235, 220),
           'r': (160, 0, 22, 255), 'h': (228, 50, 70, 255), 'd': (96, 0, 16, 255)}
_bottle = _Image.new('RGBA', (16, 16))
_bottle.putdata([_colors[c] for row in _rows for c in row])
_bottle.save(OUT + '/textures/item/blood_bottle.png')
with open(OUT + '/models/item/blood_bottle.json', 'w') as f:
    json.dump({'parent': 'minecraft:item/generated', 'textures': {'layer0': 'bodymagic:item/blood_bottle'}}, f)
