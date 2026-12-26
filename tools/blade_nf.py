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


# 刃: (高さ, 幅, 厚み)。先へ向けて細くなり、切っ先は点
profile = spline([(5.6, 2.6, 1.3), (7.5, 3.6, 1.25), (11, 2.9, 1.1), (15, 3.3, 1.05),
                  (19, 2.8, 0.95), (23, 2.1, 0.8), (26, 1.25, 0.55), (29, 0.02, 0.05)], 7)
shape = [(-0.5, 0), (-0.2, 0.5), (0, 0.36), (0.2, 0.5), (0.5, 0), (0.2, -0.5), (0, -0.36), (-0.2, -0.5)]
rings = [[[8 + x * max(0.02, w), y, 8 + z * max(0.02, d)] for x, z in shape] for y, w, d in profile]
loft(rings, [[8, y, 8] for y, w, d in profile], BLADE, smooth=False, across=[abs(x) * 2 for x, z in shape])

# 鍔(左右へ反り返る)と中央の玉、柄、柄頭
for s in (-1, 1):
    tube([(8, 5.0, 1.1), (8 + s * 2.4, 5.0, 0.95), (8 + s * 4.1, 6.4, 0.65), (8 + s * 5.0, 9.6, 0.0)], DARK)
ball(8, 5.3, 1.15, 1.35, 1.45, GEM)
tube([(8, -0.8, 0.85), (8, 0.8, 0.68), (8, 2.6, 0.72), (8, 4.6, 0.9)], GRIP, steps=10)
ball(8, -1.5, 1.25, 1.3, 1.25, GEM)
# 根元と中ほどのとげ(曲がって先がとがる)
tube([(7.0, 9.0, 0.6), (5.6, 9.7, 0.38), (4.7, 11.9, 0.0)], DARK, sides=8)
tube([(9.0, 13.0, 0.6), (10.4, 13.8, 0.36), (11.3, 15.9, 0.0)], DARK, sides=8)

with open(OUT + '/models/item/blood_blade.obj', 'w') as f:
    f.write('mtllib blood_blade.mtl\no blade\nusemtl blade\n')
    for v in verts:
        f.write('v %.5f %.5f %.5f\n' % tuple(v))
    for t in uvs:
        f.write('vt %.5f %.5f\n' % (t[0], 1 - t[1]))
    for n in normals:
        f.write('vn %.4f %.4f %.4f\n' % tuple(n))
    for c in faces:
        f.write('f ' + ' '.join(f'{i}/{i}/{i}' for i in c) + '\n')
with open(OUT + '/models/item/blood_blade.mtl', 'w') as f:
    f.write('newmtl blade\nmap_Kd #blade\n')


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

tex = 'bodymagic:item/blood_blade_smooth'
with open(OUT + '/models/item/blood_blade.json', 'w') as f:
    json.dump({'loader': 'neoforge:obj', 'model': 'bodymagic:models/item/blood_blade.obj', 'flip_v': True,
               'textures': {'blade': tex, 'particle': tex}, 'gui_light': 'front', 'display': {
                   'thirdperson_righthand': {'rotation': [0, -90, 10], 'translation': [0, 4, 0.5], 'scale': [0.85] * 3},
                   'thirdperson_lefthand': {'rotation': [0, 90, -10], 'translation': [0, 4, 0.5], 'scale': [0.85] * 3},
                   'firstperson_righthand': {'rotation': [0, -90, 25], 'translation': [0, 2.4, 0], 'scale': [0.42] * 3},
                   'firstperson_lefthand': {'rotation': [0, 90, -25], 'translation': [0, 2.4, 0], 'scale': [0.42] * 3},
                   'gui': {'rotation': [0, 20, -45], 'translation': [-1, -1, 0], 'scale': [0.56] * 3},
                   'ground': {'translation': [0, 2, 0], 'scale': [0.5] * 3},
                   'fixed': {'rotation': [0, 180, -45], 'scale': [0.7] * 3}}}, f)
print(len(faces), 'faces')
