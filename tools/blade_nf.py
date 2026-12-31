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
GLOW = (0.0, 1.0)  # 光る部分は専用の絵を使う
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


def tube3(points, column, sides=8, steps=6, smooth=True, cap=False):
    """(x, y, z, 太さ)の列に沿った管。柄や刃に巻きつく血に使う"""
    path = spline(points, steps)
    rings, centers = [], []
    for i, (x, y, z, r) in enumerate(path):
        a, b = path[max(0, i - 1)], path[min(len(path) - 1, i + 1)]
        d = unit([b[k] - a[k] for k in range(3)])
        u = unit(cross(d, [0, 0, 1] if abs(d[2]) < 0.9 else [1, 0, 0]))
        w = cross(d, u)
        r = max(0.02, r)
        rings.append([[(x, y, z)[k] + r * (u[k] * math.cos(t) + w[k] * math.sin(t)) for k in range(3)]
                      for t in (2 * math.pi * j / sides for j in range(sides))])
        centers.append([x, y, z])
    loft(rings, centers, column, smooth)
    if cap:  # 両端をふさいで、中が透けて見えないようにする
        u0, u1 = column[0] + 0.01, column[1] - 0.01
        for ring_, inside in ((rings[0], centers[1]), (rings[-1], centers[-2])):
            face(ring_, [(u0 + (u1 - u0) * (i % 2), 0.2 + 0.1 * (i // 2 % 2)) for i in range(len(ring_))], inside, None)


def at(rows, y):
    """高さyでの(幅の半分, 厚みの半分)"""
    for (y0, w0, d0), (y1, w1, d1) in zip(rows, rows[1:]):
        if y <= y1:
            k = max(0, (y - y0) / (y1 - y0))
            return (w0 + (w1 - w0) * k) / 2, (d0 + (d1 - d0) * k) / 2
    return rows[-1][1] / 2, rows[-1][2] / 2


def thorns(rows, spots, center=lambda y: 8):
    """刃のふちから不揃いに突き出すトゲ。spots: (左右, 高さ, 長さ)"""
    for side, y, size in spots:
        x = center(y) + side * at(rows, y)[0] * 0.8
        prism([(x, y - size * 0.45), (x + side * size, y + size * 0.95), (x + side * size * 0.3, y + size * 0.3),
               (x, y + size * 0.55)], 0.2, DARK)


def veins(rows, low, high, center=lambda y: 8, shift=0.0):
    """刃の両面を稲妻のように走る、光る血管"""
    material[0] = 'glow'
    for z in (-1, 1):
        main = []
        n = 9
        for i in range(n + 1):
            y = low + (high - low) * i / n
            half, thick = at(rows, y)
            x = center(y) + half * (shift + (0.3 if i % 2 else -0.22) * z * (1 - i / n))
            main.append((x, y, 8 + z * (thick * 0.82 + 0.12), 0.24 * (1 - i / n) + 0.04))
        tube3(main, GLOW, sides=6, steps=2, smooth=False)
        for i in (2, 4, 6):
            x, y, zz, r = main[i]
            side = 1 if (i // 2 + (z > 0)) % 2 else -1
            half = at(rows, y + 1.6)[0]
            tube3([(x, y, zz, r * 0.8), (x + side * half * 0.4, y + 0.6, zz, r * 0.5),
                   (center(y) + side * half * 0.8, y + 1.9, 8 + z * 0.2, 0.02)], GLOW, sides=5, steps=2, smooth=False)
    material[0] = 'blade'


def coil(low, high, radius, turns, start, thick):
    """握りから刃の根元へ荒く巻きつく血"""
    n = int(turns * 8)
    points = []
    for i in range(n + 1):
        k = i / n
        a = start + k * turns * 2 * math.pi
        r = radius * (1 + 0.22 * math.sin(i * 2.7))
        points.append((8 + r * math.cos(a), low + (high - low) * k + 0.3 * math.sin(i * 1.9),
                       8 + r * math.sin(a), thick * math.sin(math.pi * (0.08 + 0.84 * k))))
    tube3(points, DARK, sides=7, steps=4)


def drips(spots):
    """鍔から垂れかけて固まった血。spots: (x, 高さ, 長さ)"""
    for x, y, size in spots:
        tube3([(x, y, 8, 0.36), (x, y - size * 0.6, 8, 0.14), (x, y - size, 8, 0.02)], DARK, sides=7)
        material[0] = 'glow'
        ball(x, y - size * 0.72, 0.27, 0.4, 0.27, GLOW, sides=8, stacks=6)
        material[0] = 'blade'


def grip(low, high, r=0.72):
    tube([(8, low, r + 0.1), (8, low + (high - low) * 0.35, r - 0.05), (8, high, r + 0.15)], GRIP, steps=10)


def sword():
    rows = [(5.6, 2.6, 1.3), (7.5, 3.9, 1.25), (11, 2.7, 1.1), (15, 3.7, 1.05),
            (19, 2.6, 0.95), (23, 2.7, 0.8), (26, 1.35, 0.55), (30, 0.02, 0.05)]
    blade(rows)
    veins(rows, 6.0, 27.5)
    thorns(rows, [(1, 9.0, 2.4), (-1, 12.2, 1.7), (1, 16.4, 1.9), (-1, 17.6, 2.7), (1, 22.4, 2.1), (-1, 23.6, 1.3)])
    for s, reach, rise in [(-1, 5.4, 11.2), (1, 4.6, 8.8)]:
        tube([(8, 5.0, 1.15), (8 + s * 2.4, 4.6, 0.95), (8 + s * 4.3, 6.2, 0.65), (8 + s * reach, rise, 0.0)], DARK)
        tube([(8 + s * 2.2, 4.6, 0.6), (8 + s * 4.2, 3.6, 0.35), (8 + s * 5.4, 4.6, 0.0)], DARK, sides=8)
    material[0] = 'glow'
    ball(8, 5.3, 0.8, 1.0, 1.55, GLOW)
    material[0] = 'blade'
    ball(8, 5.3, 1.25, 1.45, 1.3, DARK)
    grip(-0.8, 4.6)
    coil(-0.6, 9.5, 1.15, 2.6, 0.4, 0.45)
    drips([(5.2, 4.7, 2.8), (10.4, 4.7, 1.9)])
    ball(8, -1.5, 1.2, 1.3, 1.2, GEM)
    tube([(8, -2.2, 0.7), (7.6, -3.6, 0.4), (8.5, -5.0, 0.0)], DARK, sides=8)


def dagger():
    rows = [(4.8, 2.0, 1.1), (6.5, 3.0, 1.0), (10, 2.0, 0.85), (13, 1.7, 0.55), (16.5, 0.02, 0.05)]
    blade(rows)
    veins(rows, 5.0, 14.5)
    thorns(rows, [(1, 7.6, 1.6), (-1, 9.8, 1.9), (1, 12.0, 1.2)])
    for s in (-1, 1):
        tube([(8, 4.4, 0.8), (8 + s * 1.8, 4.1, 0.55), (8 + s * (2.9 + 0.3 * s), 5.8 + s * 0.5, 0.0)], DARK)
    material[0] = 'glow'
    ball(8, 4.6, 0.55, 0.65, 1.2, GLOW)
    material[0] = 'blade'
    ball(8, 4.6, 0.85, 0.95, 1.0, DARK)
    grip(0.2, 4.0, 0.62)
    coil(0.3, 7.0, 0.95, 2.0, 2.0, 0.34)
    drips([(6.4, 4.1, 1.8)])
    ball(8, -0.3, 0.8, 0.85, 0.8, GEM)


def katana():
    rows = [(5.8, 1.9, 0.85), (9, 2.2, 0.8), (15, 1.85, 0.75), (22, 2.0, 0.7), (28, 1.6, 0.6), (30.5, 1.2, 0.4),
            (32.5, 0.02, 0.05)]
    bend = 0.0046

    def curve(y):
        return 8 - bend * (y - 5.8) ** 2

    blade(rows, edge_right=True, bend=bend)
    veins(rows, 6.4, 29, center=curve, shift=0.15)
    thorns(rows, [(-1, 9.4, 1.9), (-1, 13.0, 1.1), (-1, 20.5, 1.5)], center=curve)
    ball(8, 5.2, 2.3, 0.45, 2.0, DARK, sides=20, stacks=8)  # 鍔
    for k in range(7):
        a = k * 2 * math.pi / 7 + 0.3
        tube3([(8 + 1.8 * math.cos(a), 5.2, 8 + 1.6 * math.sin(a), 0.4),
               (8 + 3.1 * math.cos(a), 5.3, 8 + 2.7 * math.sin(a), 0.2),
               (8 + 3.6 * math.cos(a + 0.35), 6.4, 8 + 3.1 * math.sin(a + 0.35), 0.02)], DARK, sides=6)
    material[0] = 'glow'
    ball(8, 6.0, 0.85, 0.55, 0.9, GLOW)
    material[0] = 'blade'
    grip(-3.0, 4.8, 0.68)
    coil(-2.8, 10.0, 1.05, 3.2, 1.0, 0.36)
    drips([(6.4, 4.9, 2.2), (9.4, 4.9, 1.4)])
    ball(8, -3.2, 0.85, 0.6, 0.85, DARK)


def great():
    rows = [(6.5, 4.4, 1.7), (9, 7.0, 1.6), (15, 5.0, 1.45), (22, 6.8, 1.35), (29, 4.8, 1.15), (33, 3.6, 0.8),
            (38, 0.02, 0.05)]
    blade(rows)
    veins(rows, 7.0, 35)
    thorns(rows, [(1, 11.0, 3.6), (-1, 14.0, 2.4), (-1, 20.0, 4.2), (1, 24.5, 3.0), (-1, 28.5, 2.2), (1, 31.5, 2.4)])
    for s in (-1, 1):
        tube([(8, 5.8, 1.6), (8 + s * 3.6, 5.2, 1.35), (8 + s * 6.0, 6.8, 0.9), (8 + s * (7.2 + s * 0.6), 11.6 + s, 0.0)], DARK)
        tube([(8 + s * 3.4, 5.4, 0.9), (8 + s * 6.0, 3.6, 0.5), (8 + s * 8.0, 4.6, 0.0)], DARK, sides=8)
    material[0] = 'glow'
    ball(8, 6.3, 1.15, 1.35, 2.15, GLOW)
    material[0] = 'blade'
    ball(8, 6.3, 1.8, 2.0, 1.85, DARK)
    grip(-4.5, 5.2, 0.9)
    coil(-4.2, 13.0, 1.5, 3.4, 0.4, 0.62)
    drips([(4.0, 5.0, 3.6), (11.8, 5.0, 2.6), (6.0, 4.6, 1.8)])
    ball(8, -5.4, 1.6, 1.6, 1.6, GEM)


def saw():
    rows = [(5.6, 2.6, 0.9), (8, 3.2, 0.8), (18, 3.5, 0.75), (25, 3.8, 0.7), (27.5, 3.2, 0.6), (28.6, 1.6, 0.4)]
    blade(rows, edge_right=True)
    veins(rows, 6.0, 26.5, shift=-0.1)
    y = 7.6
    while y < 26:
        x = 9.45 + (y - 8) * 0.017
        prism([(x, y), (x + 1.7, y + 1.9), (x, y + 1.75)], 0.22, BLADE)  # 引っ掛ける向きのギザ刃
        y += 1.9
    tube([(8, 5.2, 1.0), (10.6, 5.0, 0.7), (11.2, 2.0, 0.55), (10.4, -1.0, 0.5), (8.4, -1.6, 0.6)], DARK)  # 護拳
    ball(8, 5.3, 1.3, 1.0, 1.2, GEM)
    grip(-1.4, 4.8)
    coil(-1.2, 9.0, 1.1, 2.4, 0.8, 0.4)
    drips([(6.3, 4.8, 2.2)])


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
    material[0] = 'glow'
    ball(8, 4.2, 1.5, 1.5, 2.6, GLOW)
    for z in (-0.5, 0.5):
        tube3([(8, 8.2, 8 + z, 0.3), (8.6, 12, 8 + z, 0.22), (7.4, 17, 8 + z, 0.2), (8.5, 22, 8 + z, 0.16),
               (8, 26.5, 8 + z, 0.05)], GLOW, sides=6, steps=2, smooth=False)
    material[0] = 'blade'
    coil(-1.0, 9.5, 3.6, 2.0, 0.3, 0.5)
    drips([(5.4, 1.0, 2.4), (10.8, 1.2, 1.6)])
    tube([(6.2, 7.4, 0.55), (3.4, 9.0, 0.55), (3.0, 12.0, 0.55), (6.2, 12.6, 0.55)], GRIP)
    tube([(10.0, 1.8, 0.6), (11.4, -1.6, 0.6), (9.6, -4.4, 0.65), (6.8, -3.6, 0.6), (6.6, 0.9, 0.6)], DARK)
    grip(-4.2, 1.0, 0.75)


# ---- 銃: 銃身は+y、上は+x、握りは-x側。握る所はどれも同じ場所(x=4, y=0.5) ----
TRIM = (0.385, 0.47)  # 刃の絵の明るい赤の所を、縁取りに使う


def gun_grip():
    """握り、引き金、用心金"""
    prism([(6.2, -0.2), (6.2, 2.8), (1.6, 0.9), (1.0, -2.0), (1.6, -2.5)], 0.9, DARK)
    prism([(5.7, 0.2), (5.7, 2.0), (2.0, 0.5), (1.6, -1.5)], 1.05, GRIP)  # 握りの板
    prism([(1.6, -2.7), (1.0, -2.2), (1.6, 1.2), (2.1, 1.0)], 1.1, TRIM)  # 底板
    tube([(6.0, 2.8, 0.28), (4.3, 3.3, 0.28), (3.9, 4.8, 0.28), (5.9, 5.9, 0.28)], DARK, sides=8)
    tube([(5.9, 3.9, 0.3), (5.0, 4.2, 0.22), (4.5, 3.9, 0.08)], GEM, sides=8, steps=4)


def seam(points, z, width=0.17):
    """両面を走る光る血の筋。points: (x, y)"""
    material[0] = 'glow'
    for side in (-z, z):
        tube3([(x, y, 8 + side, width) for x, y in points], GLOW, sides=6, steps=2, smooth=False)
    material[0] = 'blade'


def ring(x, y, r, z=8, column=DARK):
    """銃身に巻く輪"""
    tube3([(x, y - 0.35, z, r), (x, y + 0.35, z, r)], column, sides=14, steps=1, smooth=False, cap=True)


def pipe(x, y0, y1, r, z=8, column=DARK):
    tube3([(x, y0, z, r), (x, (y0 + y1) / 2, z, r), (x, y1, z, r)], column, sides=14, steps=1, cap=True)


def muzzle(x, y, r, z=8):
    """銃口。中は赤く光る"""
    ring(x, y - 0.35, r * 1.25, z, TRIM)
    material[0] = 'glow'
    pipe(x, y - 0.1, y + 0.06, r * 0.55, z, GLOW)
    material[0] = 'blade'


def teeth(x, y0, y1, step, depth, half):
    """下向きの牙のような段"""
    y = y0
    while y < y1:
        prism([(x, y), (x, y + step * 0.8), (x - depth, y + step * 0.75)], half, TRIM)
        y += step


# 撃った時に動く所の下がり具合(0=元の位置、1=下がりきり)
KICK = [0]


def move(start, distance):
    """start より後に作った頂点を、銃身と逆へ下げる"""
    for v in verts[start:]:
        v[1] -= distance * KICK[0] / 16


def pistol():
    # 遊底: 角を落とした厚い上の胴(撃つと後ろへ下がる)
    start = len(verts)
    prism([(7.5, -1.8), (9.9, -1.8), (10.4, -0.8), (10.4, 12.6), (9.8, 14.0), (7.5, 14.0)], 1.25, DARK)
    prism([(7.45, -1.2), (7.75, -1.2), (7.75, 13.8), (7.45, 13.8)], 1.33, TRIM)
    prism([(10.4, -0.4), (10.75, 0.0), (10.75, 12.0), (10.4, 12.4)], 0.55, TRIM)  # 上の稜線
    for i in range(5):  # 後ろの滑り止め
        y = -1.2 + i * 0.75
        prism([(7.8, y), (10.1, y + 0.5), (10.1, y + 0.8), (7.8, y + 0.3)], 1.38, TRIM)
    prism([(10.7, -0.9), (11.6, -0.9), (11.4, 0.1), (10.7, 0.4)], 0.6, DARK)  # 照門
    prism([(10.4, 12.0), (11.6, 12.1), (10.4, 13.3)], 0.25, TRIM)  # 照星
    seam([(9.3, 1.8), (8.5, 4.4), (9.2, 6.8), (8.4, 9.4), (9.1, 12.4)], 1.3)
    for side in (-1.3, 1.3):  # 脈打つ芯
        material[0] = 'glow'
        ball(8.5, 3.2, 0.62, 0.9, abs(side), GLOW, sides=10, stacks=8)
        material[0] = 'blade'
    move(start, 2.6)
    # 下の胴と銃身
    prism([(5.9, -0.2), (7.5, -1.2), (7.5, 12.2), (6.6, 12.2), (5.9, 10.8)], 1.05, DARK)
    teeth(5.95, 6.4, 10.8, 1.1, 0.6, 0.55)
    pipe(8.9, 13.6, 15.6, 0.85)
    muzzle(8.9, 15.8, 0.85)
    prism([(9.7, -1.8), (10.9, -3.2), (8.9, -2.4), (8.4, -1.8)], 0.4, TRIM)  # 撃鉄
    pipe(8.9, 9.0, 13.8, 0.6)  # 遊底が下がると見える内側の銃身
    gun_grip()


def rifle():
    # 横に出た引き手(撃つと後ろへ引かれる)
    start = len(verts)
    prism([(8.4, 1.6), (9.4, 1.6), (9.4, 2.8), (8.4, 2.8)], 2.3, TRIM)
    move(start, 3.0)
    # 機関部
    prism([(6.0, -2.6), (9.6, -2.6), (10.2, -1.6), (10.2, 10.6), (9.6, 11.6), (6.0, 11.6)], 1.3, DARK)
    prism([(6.0, -2.4), (6.35, -2.4), (6.35, 11.4), (6.0, 11.4)], 1.38, TRIM)
    prism([(10.0, -1.4), (10.35, -1.4), (10.35, 10.4), (10.0, 10.4)], 0.9, TRIM)
    prism([(9.55, 11.8), (10.1, 11.8), (9.8, 21.4), (9.35, 21.4)], 1.22, TRIM)
    # 床尾(肩当て)
    prism([(9.4, -2.6), (9.4, -6.0), (7.9, -6.0), (7.4, -2.6)], 0.75, DARK)
    prism([(9.6, -5.6), (9.6, -13.2), (8.0, -13.2), (7.8, -5.6)], 0.9, DARK)
    prism([(8.0, -8.2), (8.0, -13.2), (4.0, -13.2), (4.4, -11.8)], 0.85, GRIP)
    prism([(9.9, -13.0), (9.9, -14.2), (3.6, -14.2), (3.6, -13.0)], 1.0, TRIM)
    seam([(8.9, -4.0), (8.6, -8.0), (8.9, -12.4)], 0.95, 0.14)
    # 弾倉(前へ反る)
    prism([(6.2, 6.0), (6.2, 9.4), (3.2, 10.2), (3.4, 6.8)], 0.85, DARK)
    prism([(3.4, 6.8), (3.2, 10.2), (0.4, 11.8), (0.0, 8.6)], 0.85, DARK)
    prism([(0.0, 8.5), (0.5, 11.9), (-0.5, 12.3), (-1.0, 8.9)], 1.0, TRIM)
    seam([(5.6, 7.8), (3.2, 8.6), (0.8, 10.2)], 0.9, 0.14)
    # 被筒(前を支える所)と銃身
    prism([(6.8, 11.6), (10.0, 11.6), (9.7, 21.6), (7.2, 21.6)], 1.15, DARK)
    for i in range(4):
        y = 12.8 + i * 2.2
        material[0] = 'glow'
        prism([(7.9, y), (9.0, y + 0.2), (9.0, y + 1.4), (7.9, y + 1.2)], 1.22, GLOW)
        material[0] = 'blade'
    teeth(6.9, 13.0, 20.6, 1.5, 0.8, 0.6)
    pipe(8.8, 21.6, 28.6, 0.6)
    ring(8.8, 23.0, 0.9, column=TRIM)
    pipe(8.8, 28.4, 31.0, 0.95)
    ring(8.8, 29.0, 1.15)
    ring(8.8, 30.2, 1.15)
    muzzle(8.8, 31.3, 0.9)
    # 照準器
    pipe(12.2, -0.6, 8.8, 0.95)
    pipe(12.2, -2.0, -0.4, 1.3)
    pipe(12.2, 8.6, 10.6, 1.35)
    ring(12.2, 3.6, 1.2, column=TRIM)
    material[0] = 'glow'
    pipe(12.2, 10.6, 10.75, 0.95, column=GLOW)
    pipe(12.2, -2.12, -2.0, 0.8, column=GLOW)  # 覗く側のレンズ
    material[0] = 'blade'
    for y in (0.8, 6.8):
        prism([(10.2, y), (11.6, y + 0.2), (11.6, y + 1.2), (10.2, y + 1.4)], 0.5, DARK)
    seam([(9.0, -1.4), (8.0, 1.8), (9.1, 4.4), (8.0, 7.4), (9.0, 10.6)], 1.34)
    gun_grip()


def shotgun():
    # 機関部
    prism([(6.0, -2.4), (10.2, -2.4), (10.8, -1.2), (10.8, 8.6), (10.0, 9.8), (6.0, 9.8)], 2.0, DARK)
    prism([(6.0, -2.2), (6.4, -2.2), (6.4, 9.6), (6.0, 9.6)], 2.08, TRIM)
    prism([(10.5, -1.0), (10.95, -1.0), (10.95, 8.4), (10.5, 8.4)], 1.5, TRIM)
    # 短い肩当て
    prism([(9.6, -2.4), (8.6, -7.0), (6.2, -7.4), (6.0, -2.4)], 0.95, DARK)
    prism([(8.6, -6.6), (8.2, -10.6), (3.4, -11.0), (4.6, -7.4), (6.4, -6.8)], 0.95, GRIP)
    prism([(8.8, -10.4), (8.6, -11.6), (3.0, -12.2), (3.2, -10.8)], 1.1, TRIM)
    # 2本並んだ太い銃身
    for z in (6.85, 9.15):
        pipe(9.3, 9.4, 23.6, 1.12, z)
        ring(9.3, 12.0, 1.3, z, TRIM)
        muzzle(9.3, 24.0, 1.2, z)
    prism([(10.2, 9.8), (10.9, 9.8), (10.7, 22.6), (10.2, 22.6)], 0.4, TRIM)  # 上の棒
    prism([(10.8, 21.6), (11.8, 21.9), (10.8, 22.8)], 0.22, TRIM)
    ring(9.3, 20.4, 0.8)
    # 先台(撃つと手前へ引かれる)
    start = len(verts)
    prism([(6.2, 11.4), (7.9, 11.4), (7.9, 18.4), (6.2, 18.4), (5.6, 17.4), (5.6, 12.4)], 1.7, GRIP)
    for i in range(5):
        y = 12.4 + i * 1.2
        prism([(5.4, y), (7.6, y), (7.6, y + 0.45), (5.4, y + 0.45)], 1.82, DARK)
    move(start, 3.5)
    pipe(7.4, 9.6, 21.6, 0.65)
    # 弾を入れる窓と筋
    for y in (1.2, 3.8, 6.4):
        material[0] = 'glow'
        prism([(7.0, y), (9.0, y + 0.4), (9.0, y + 1.7), (7.0, y + 1.3)], 2.08, GLOW)
        material[0] = 'blade'
    seam([(9.8, -1.2), (10.0, 2.0), (9.6, 5.0), (10.0, 8.4)], 2.05)
    teeth(6.05, 5.8, 9.6, 1.2, 0.8, 1.2)
    gun_grip()


def sniper():
    # ボルトの取っ手(撃った後に引く)
    start = len(verts)
    prism([(8.4, 1.6), (9.4, 1.6), (9.4, 2.8), (8.4, 2.8)], 2.4, TRIM)
    move(start, 3.0)
    # 細長い機関部
    prism([(6.2, -2.6), (9.6, -2.6), (10.0, -1.6), (10.0, 10.2), (9.4, 11.0), (6.2, 11.0)], 1.15, DARK)
    prism([(6.2, -2.4), (6.55, -2.4), (6.55, 10.8), (6.2, 10.8)], 1.22, TRIM)
    # 床尾(肩当てと頬当て)
    prism([(9.4, -2.6), (9.4, -13.4), (4.6, -13.4), (6.6, -7.4), (7.2, -2.6)], 0.85, DARK)
    prism([(10.4, -6.0), (10.4, -10.6), (9.4, -10.6), (9.4, -6.0)], 0.7, GRIP)
    prism([(9.9, -13.2), (9.9, -14.4), (4.0, -14.4), (4.0, -13.2)], 1.05, TRIM)
    seam([(8.6, -4.0), (8.2, -8.0), (8.6, -12.4)], 0.9, 0.14)
    # 弾倉
    prism([(6.2, 4.6), (6.2, 8.0), (3.4, 8.4), (3.6, 4.9)], 0.8, DARK)
    # 前の支えと長い銃身
    prism([(6.8, 11.0), (9.6, 11.0), (9.2, 18.0), (7.4, 18.0)], 1.05, DARK)
    teeth(6.9, 12.0, 17.0, 1.3, 0.8, 0.55)
    pipe(8.6, 17.0, 34.0, 0.55)
    ring(8.6, 21.0, 0.85, column=TRIM)
    ring(8.6, 27.0, 0.8, column=TRIM)
    pipe(8.6, 33.6, 38.0, 1.0)
    for y in (34.6, 36.0, 37.4):
        ring(8.6, y, 1.25)
    muzzle(8.6, 38.6, 0.9)
    # 大きいスコープ
    pipe(12.1, -1.0, 10.0, 1.05)
    pipe(12.1, -3.4, -0.8, 1.6)
    pipe(12.1, 9.8, 14.0, 1.85)
    ring(12.1, 4.0, 1.4, column=TRIM)
    ring(12.1, 14.0, 2.0, column=TRIM)
    material[0] = 'glow'
    pipe(12.1, 14.3, 14.45, 1.45, column=GLOW)
    pipe(12.1, -3.52, -3.4, 1.0, column=GLOW)
    material[0] = 'blade'
    for y in (0.8, 6.8):
        prism([(10.0, y), (11.2, y + 0.2), (11.2, y + 1.2), (10.0, y + 1.4)], 0.5, DARK)
    # 二脚
    for z in (5.4, 10.6):
        tube3([(7.2, 16.5, 8, 0.42), (1.8, 20.0, z, 0.3)], DARK, sides=8, steps=1, cap=True)
    seam([(9.0, -1.4), (8.0, 1.8), (9.1, 4.4), (8.0, 7.4), (9.0, 10.4)], 1.19)
    gun_grip()


def mg():
    # 太い箱型の機関部
    prism([(5.8, -3.4), (10.6, -3.4), (11.0, -1.6), (11.0, 10.0), (10.2, 11.4), (5.8, 11.4)], 1.9, DARK)
    prism([(5.8, -3.2), (6.2, -3.2), (6.2, 11.2), (5.8, 11.2)], 2.0, TRIM)
    prism([(9.8, -7.6), (10.4, -3.4), (6.4, -3.4), (5.4, -7.6)], 1.1, GRIP)
    # 丸い弾倉
    tube3([(3.4, 6.0, 5.6, 3.0), (3.4, 6.0, 10.4, 3.0)], DARK, sides=18, steps=1, smooth=False, cap=True)
    tube3([(3.4, 6.0, 5.2, 1.3), (3.4, 6.0, 10.8, 1.3)], TRIM, sides=18, steps=1, smooth=False, cap=True)
    # 持ち手
    tube([(11.0, 0.0, 0.4), (13.0, 1.2, 0.4), (13.0, 6.8, 0.4), (11.0, 8.0, 0.4)], DARK, sides=8)
    # 6本の銃身(撃っている間は回る)
    for i in range(6):
        a = math.radians(i * 60 + KICK[0] * 40)
        x, z = 8.4 + 1.65 * math.cos(a), 8 + 1.65 * math.sin(a)
        pipe(x, 11.0, 27.0, 0.5, z, TRIM if i % 2 else DARK)
        muzzle(x, 27.4, 0.45, z)
    pipe(8.4, 11.0, 25.0, 0.6)
    for y in (13.0, 19.0, 25.0):
        ring(8.4, y, 2.35, column=DARK)
    for y in (0.0, 3.0, 6.0):
        material[0] = 'glow'
        prism([(7.4, y), (9.4, y + 0.4), (9.4, y + 1.6), (7.4, y + 1.2)], 1.98, GLOW)
        material[0] = 'blade'
    seam([(10.0, -2.0), (10.3, 2.0), (9.9, 5.0), (10.3, 9.6)], 1.95)
    gun_grip()


def rocket():
    # 太い筒と、後ろの噴き出し口
    pipe(10.0, -14.0, 18.0, 2.1)
    pipe(10.0, -17.0, -13.8, 2.7)
    ring(10.0, -17.2, 2.9, column=TRIM)
    for y in (-9.0, -1.0, 9.0, 17.6):
        ring(10.0, y, 2.4, column=TRIM)
    # 筒を支える台と、前の握り
    prism([(6.0, -2.0), (8.2, -3.0), (8.2, 13.0), (6.0, 11.6)], 0.85, DARK)
    prism([(6.4, 9.0), (6.4, 11.2), (2.6, 11.8), (2.6, 9.8)], 0.75, GRIP)
    # 照準器
    prism([(12.0, 2.0), (13.8, 2.4), (13.8, 4.4), (12.0, 5.4)], 0.35, TRIM)
    seam([(10.0, -8.0), (11.2, -4.0), (9.2, 0.0), (11.0, 4.0), (9.2, 8.0), (10.6, 12.0), (9.6, 16.0)], 2.15)
    # 弾頭(撃つとなくなり、次の弾が前から差し込まれる)
    if KICK[0] < 1:
        out = 3.0 if KICK[0] > 0 else 0.0
        tube3([(10.0, y + out, 8, r) for y, r in ((18.0, 1.5), (20.0, 2.8), (22.4, 2.4), (26.0, 0.15))],
              TRIM, sides=16, steps=3, cap=True)
        material[0] = 'glow'
        ring(10.0, 20.4 + out, 2.95, column=GLOW)
        material[0] = 'blade'
    gun_grip()


def sliced(cut):
    """cut より先を切り落とす。切り口がふさがるように、面は消さずに切り口へ寄せる。
    丸ごと先にある立体(照星や銃口など)は消す"""
    parent = list(range(len(faces)))

    def root(i):
        while parent[i] != i:
            parent[i] = parent[parent[i]]
            i = parent[i]
        return i

    seen = {}
    for i, face_ in enumerate(faces):  # 角を共有している面は同じ立体
        for v in face_:
            key = tuple(round(c, 4) for c in verts[v - 1])
            if key in seen:
                parent[root(i)] = root(seen[key])
            else:
                seen[key] = i
    nearest = {}
    for i, face_ in enumerate(faces):
        r = root(i)
        nearest[r] = min(nearest.get(r, 1e9), min(verts[v - 1][1] * 16 for v in face_))
    keep = [i for i in range(len(faces)) if nearest[root(i)] < cut - 0.3]
    faces[:], mats[:] = [faces[i] for i in keep], [mats[i] for i in keep]
    for v in verts:
        v[1] = min(v[1], cut / 16)


def write(name, shape, trail, cut=None, overrides=None):
    for part in (verts, uvs, normals, faces, mats):
        part.clear()
    shape()
    if name.startswith(('blood_katana', 'hair_blade')):  # 刀は左右を返す: 手に持った時に刃が下、切っ先が上に反る
        for v in verts:
            v[0] = 1 - v[0]
        for n in normals:
            n[0] = -n[0]
        for c in faces:
            c.reverse()
    if cut is not None:  # 銃を組み上げる途中の形: 銃身の方向(y)の cut の所で切り落とす
        sliced(cut)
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
            # マイクラは角が5つ以上の面を欠けて描くので、四角と三角に分ける
            for k in range(1, len(c) - 1, 2):
                part = [c[0]] + c[k:k + 3]
                f.write('f ' + ' '.join(f'{i}/{i}/{i}' for i in part) + '\n')
    used = sorted(set(mats))
    with open(f'{OUT}/models/item/{name}.mtl', 'w') as f:
        for m in used:
            f.write(f'newmtl {m}\nmap_Kd #{m}\n' + ('Ka 1 1 1\n' if m == 'glow' else ''))
    textures = {'blade': TEX, 'particle': TEX}
    if 'chain' in used:
        textures['chain'] = 'bodymagic:item/blood_chain'
    if 'glow' in used:
        textures['glow'] = 'bodymagic:item/blood_glow'
    model = {'loader': 'neoforge:obj', 'model': f'bodymagic:models/item/{name}.obj', 'flip_v': True,
             'textures': textures, 'gui_light': 'front', 'display': DISPLAY}
    if name.startswith(('blood_katana', 'hair_blade')):  # 刀は拳の真ん中で握る(手首の高さにならないように下げる)
        model['display'] = dict(DISPLAY, **{hand: dict(DISPLAY[hand], translation=[0, 4, -1.3])
                                            for hand in ('thirdperson_righthand', 'thirdperson_lefthand')})
    if overrides:
        model['overrides'] = overrides
    with open(f'{OUT}/models/item/{name}.json', 'w') as f:
        json.dump(model, f)
    # エピックファイトの軌跡の長さ
    os.makedirs(OUT + '/item_skins', exist_ok=True)
    with open(f'{OUT}/item_skins/{name}.json', 'w') as f:
        json.dump({'trail': {'color': [215, 8, 30], 'begin_pos': [0, 0.1, -0.2], 'end_pos': [0, -0.05, -trail],
                             'lifetime': 15, 'interpolations': 14,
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
            c = grad([(0, (150, 8, 24)), (0.12, (62, 0, 12)), (0.3, (22, 0, 6)), (0.6, (44, 0, 9)),
                      (0.8, (116, 2, 18)), (0.93, (214, 22, 36)), (1, (255, 110, 100))], a)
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
glow = Image.new('RGBA', (32, 32))
for px in range(32):
    for py in range(32):
        k = 0.5 + 0.5 * math.sin(py * 0.6 + math.sin(px * 0.7))
        glow.putpixel((px, py), (255, int(24 + 70 * k), int(34 + 40 * k), 255))
glow.save(OUT + '/textures/item/blood_glow.png')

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
# 硬め髪型の刀: 何本もの髪の束をねじり合わせて固めた反りのある刀
def hair_blade():
    rows = [(5.4, 2.3, 1.0), (10, 2.5, 0.95), (17, 2.2, 0.85), (23, 2.2, 0.75), (28, 1.7, 0.6), (31, 1.1, 0.4),
            (33, 0.02, 0.05)]
    bend = 0.0046

    def curve(y):
        return 8 - bend * (y - 5.4) ** 2

    blade(rows, edge_right=True, bend=bend)
    # 表と裏に髪の束を走らせて、編んで固めた刀に見せる
    for z in (-1, 1):
        for i in range(4):
            points = []
            for j in range(13):
                y = 5.6 + 25.0 * j / 12
                half, thick = at(rows, y)
                x = curve(y) + half * 0.75 * math.sin(j * 1.1 + i * math.pi / 2)
                points.append((x, y, 8 + z * (thick * 0.9 + 0.1), 0.3 * (1 - j / 14)))
            tube3(points, BLADE if i % 2 else GRIP, sides=5, steps=3)
    ball(8, 5.0, 1.7, 0.7, 1.3, DARK)
    grip(-2.6, 4.6, 0.66)
    coil(-2.4, 5.6, 0.92, 3.6, 0.5, 0.3)
    for s in (-0.9, 0.2, 1.0):
        tube3([(8 + s * 0.3, -2.4, 8, 0.3), (8 + s, -4.2, 8, 0.2), (8 + s * 1.8, -6.0, 8, 0.02)], BLADE, sides=5)


kept = TEX
TEX = 'bodymagic:item/hair_blade_smooth'
write('hair_blade', hair_blade, 1.4)
TEX = kept
with open(f'{OUT}/item_skins/hair_blade.json') as f:
    skin = json.load(f)
skin['trail']['color'] = [214, 170, 110]
with open(f'{OUT}/item_skins/hair_blade.json', 'w') as f:
    json.dump(skin, f)
hair = Image.new('RGBA', (128, 128))
for px in range(128):
    u = (px + 0.5) / 128
    for py in range(128):
        streak = 0.5 + 0.5 * math.sin(u * 210 + math.sin(py * 0.05 + u * 9) * 3)
        base = (86, 50, 24) if u < 0.5 else (58, 32, 16) if u < 0.875 else (150, 104, 56)
        hair.putpixel((px, py), tuple(int(c * (0.75 + 0.75 * streak ** 3)) if c * 1.5 < 255 else 255 for c in base) + (255,))
hair.save(OUT + '/textures/item/hair_blade_smooth.png')

# 銃は腕の先へ銃身が向くように置く。長い銃は一人称で手前が切れないように前へ出す
def turn(axis, degrees):
    c, s = math.cos(math.radians(degrees)), math.sin(math.radians(degrees))
    return {'x': [[1, 0, 0], [0, c, -s], [0, s, c]], 'y': [[c, 0, s], [0, 1, 0], [-s, 0, c]]}[axis]


def matmul(a, b):
    return [[sum(a[i][k] * b[k][j] for k in range(3)) for j in range(3)] for i in range(3)]


def euler(m):
    """回転の行列を、マイクラの表示の回転(x, y, z の順)に直す"""
    y = math.asin(max(-1, min(1, m[0][2])))
    x = math.atan2(-m[1][2], m[2][2])
    z = math.atan2(-m[0][1], m[0][0])
    return [round(math.degrees(v), 2) for v in (x, y, z)]


def gun_display(scale, first, third, pitch=0, yaw=0):
    right = [-90, -90, 0]
    left = [-90, 90, 0]  # 左手は自動で左右反転されるので、上下が逆にならない向きにする
    base = matmul(turn('x', -90), turn('y', -90))
    # 三人称は腕を下げたり内へ向けたりするので、銃身がまっすぐ前を向くように戻す
    third_right = euler(matmul(turn('y', -yaw), matmul(turn('x', pitch), base)))
    mirrored = euler(matmul(turn('y', yaw), matmul(turn('x', pitch), base)))
    third_left = [mirrored[0], -mirrored[1], -mirrored[2]]
    return {
        'thirdperson_righthand': {'rotation': third_right, 'translation': third, 'scale': [scale] * 3},
        'thirdperson_lefthand': {'rotation': third_left, 'translation': third, 'scale': [scale] * 3},
        'firstperson_righthand': {'rotation': right, 'translation': first, 'scale': [0.55] * 3},
        'firstperson_lefthand': {'rotation': left, 'translation': first, 'scale': [0.55] * 3},
        'gui': {'rotation': [0, 20, -45], 'translation': [0, -1, 0], 'scale': [0.42 if scale < 0.6 else 0.6] * 3},
        'ground': {'translation': [0, 2, 0], 'scale': [0.5] * 3},
        'fixed': {'rotation': [0, 180, -45], 'scale': [0.7] * 3}}


# 名前, 形, 大きさ, 一人称の位置, 三人称の位置, 三人称で戻す上向き・外向きの角度, 組み上がる途中の区切り
# (拳銃は小さくて手に埋もれるので、前と上へ出す。角度は mixin/HumanoidModelMixin の腕の向きと合わせる)
for name, shape, scale, first, third, pitch, yaw, cuts in [
        ('blood_gun', pistol, 0.62, [-1.5, 2.5, -1], [0, 0.3, -2.0], 0, 0, (4.0, 11.0)),
        ('blood_dual', pistol, 0.6, [-1.5, 2.5, -1], [2.35, 0.3, -1.4], 0, 31.5, None),
        ('blood_rifle', rifle, 0.58, [-2.0, 2.6, -3.5], [0, 3.0, -1.3], 28, 0, (6.0, 17.0)),
        ('blood_shotgun', shotgun, 0.62, [-2.0, 2.6, -3.0], [0, 3.0, -1.3], 28, 0, (5.0, 14.0)),
        ('blood_sniper', sniper, 0.55, [-2.0, 2.6, -3.5], [0, 2.8, -1.15], 28, 0, (6.0, 20.0)),
        ('blood_mg', mg, 0.6, [-2.0, 1.8, -3.0], [0, 3.15, -1.4], 28, 0, (6.0, 18.0)),
        ('blood_rocket', rocket, 0.65, [-0.5, 0.6, -2.0], [0, 0.42, -2.23], 0, 0, (4.0, 12.0))]:
    DISPLAY = gun_display(scale, first, third, pitch, yaw)
    # 撃った直後の、動く所が下がった形
    overrides = []
    for i, kick in enumerate((0.5, 1.0), 1):
        KICK[0] = kick
        write(f'{name}_k{i}', shape, 0.3)
        overrides.append({'predicate': {'bodymagic:slide': kick}, 'model': f'bodymagic:item/{name}_k{i}'})
    KICK[0] = 0
    write(name, shape, 0.3, overrides=overrides)
    if cuts:
        write(name + '_a', shape, 0.3, cuts[0])
        write(name + '_b', shape, 0.3, cuts[1])

# エピックファイトの武器の型
CAPS = 'neoforge/src/main/resources/data/bodymagic/capabilities/weapons'
os.makedirs(CAPS, exist_ok=True)
for name, kind, attributes in [
        ('blood_dagger', 'dagger', {'one_hand': {'armor_negation': 10.0, 'max_strikes': 1, 'impact': 0.7},
                                    'two_hand': {'armor_negation': 10.0, 'max_strikes': 1, 'impact': 0.7}}),
        ('blood_katana', 'uchigatana', {'common': {'impact': 0.6, 'max_strikes': 1}}),
        ('blood_great', 'greatsword', {'common': {'impact': 3.6, 'max_strikes': 4}}),
        ('blood_saw', 'longsword', {'common': {'impact': 2.0, 'max_strikes': 2}}),
        ('blood_chainsaw', 'greatsword', {'common': {'impact': 2.4, 'max_strikes': 4}}),
        ('hair_blade', 'tachi', {'common': {'impact': 0.8, 'max_strikes': 1}})]:
    with open(f'{CAPS}/{name}.json', 'w') as f:
        json.dump({'attributes': attributes, 'type': 'epicfight:' + kind}, f)

# Weapons of Miracles が入っている時だけ、その攻撃の動きに差し替える追加データ(名前で呼ぶだけで中身は持たない)
WOM = 'neoforge/src/main/resources/wom_pack'
os.makedirs(WOM + '/data/bodymagic/capabilities/weapons', exist_ok=True)
with open(WOM + '/pack.mcmeta', 'w') as f:
    json.dump({'pack': {'description': 'bodymagic x Weapons of Miracles', 'pack_format': 48}}, f)
for name, kind, attributes in [
        ('blood_katana', 'satsujin', {'common': {'impact': 0.6, 'max_strikes': 1}}),
        ('blood_great', 'ruine', {'common': {'impact': 3.6, 'max_strikes': 4}}),
        ('hair_blade', 'evil_tachi', {'common': {'impact': 0.8, 'max_strikes': 1}})]:
    with open(f'{WOM}/data/bodymagic/capabilities/weapons/{name}.json', 'w') as f:
        json.dump({'attributes': attributes, 'type': 'wom:' + kind}, f)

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
