"""武器の絵を作る(16x16)"""
import os
from PIL import Image, ImageDraw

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


for name, colors, frames, time in [('blood_fluid', ((30, 0, 4), (108, 0, 10), (220, 66, 66)), 8, 2),
                                   ('blood_clot', ((14, 0, 3), (46, 0, 7), (86, 4, 14)), 8, 6),
                                   ('blood_edge', ((132, 0, 14), (196, 6, 26), (255, 104, 96)), 8, 2)]:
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

# 手に持つ武器の立体モデル。縦向きに作って、持ち方で傾ける(上の平らな絵のモデルは置き換える)
TEX = {'d': 'bodymagic:item/blood_clot', 'r': 'bodymagic:item/blood_fluid', 'e': 'bodymagic:item/blood_edge',
       'particle': 'bodymagic:item/blood_clot'}


def box(cx, y0, y1, w, depth, tex, cz=8):
    """中心がcx、下がy0、上がy1の直方体"""
    size = {'north': (w, y1 - y0), 'south': (w, y1 - y0), 'east': (depth, y1 - y0), 'west': (depth, y1 - y0),
            'up': (w, depth), 'down': (w, depth)}
    faces = {side: {'uv': [0, 0, round(min(16, a), 3), round(min(16, b), 3)], 'texture': '#' + tex}
             for side, (a, b) in size.items()}
    return {'from': [round(cx - w / 2, 3), round(y0, 3), round(cz - depth / 2, 3)],
            'to': [round(cx + w / 2, 3), round(y1, 3), round(cz + depth / 2, 3)], 'faces': faces}


def held(name, elements):
    write(f'{ASSETS}/models/item/{name}.json', {'textures': TEX, 'elements': elements, 'gui_light': 'front', 'display': {
        'thirdperson_righthand': {'rotation': [0, -90, 10], 'translation': [0, 4, 0.5], 'scale': [0.85] * 3},
        'thirdperson_lefthand': {'rotation': [0, 90, -10], 'translation': [0, 4, 0.5], 'scale': [0.85] * 3},
        'firstperson_righthand': {'rotation': [0, -90, 25], 'translation': [0, 2.4, 0], 'scale': [0.42] * 3},
        'firstperson_lefthand': {'rotation': [0, 90, -25], 'translation': [0, 2.4, 0], 'scale': [0.42] * 3},
        'gui': {'rotation': [0, 20, -45], 'translation': [-1, -1, 0], 'scale': [0.56] * 3},
        'ground': {'translation': [0, 2, 0], 'scale': [0.5] * 3},
        'fixed': {'rotation': [0, 180, -45], 'scale': [0.7] * 3}}})


# 血の刃: 柄、反り返った鍔、先が細くなる刃、明るい刃先、根元のとげ
sword = [box(8, -2.5, -0.5, 2.6, 2.6, 'r'), box(8, -0.5, 4, 1.4, 1.4, 'd'), box(8, 4, 6, 4, 2.2, 'd'),
         box(8, 4.5, 6.5, 1.6, 2.8, 'e')]
for side in (-1, 1):
    sword += [box(8 + side * 2.8, 4.6, 6.2, 1.8, 1.6, 'd'), box(8 + side * 4.1, 5.6, 7.6, 1.4, 1.2, 'd'),
              box(8 + side * 4.9, 7, 9.4, 0.8, 0.8, 'e')]
y = 6
for length, width in [(4, 3.4), (4, 3.0), (4, 3.2), (4, 2.6), (3, 2.0), (2, 1.3), (1.5, 0.7)]:
    sword.append(box(8, y, y + length, width, 0.9, 'd'))
    sword.append(box(8, y, y + length, min(0.6, width / 2), 1.1, 'r'))  # 中央の血の筋
    for side in (-1, 1):
        sword.append(box(8 + side * (width / 2 + 0.25), y, y + length * 0.92, 0.5, 0.5, 'e'))
    y += length
sword += [box(5.6, 9, 10.2, 1.4, 0.6, 'd'), box(4.8, 9.8, 11.8, 0.6, 0.5, 'e'),
          box(10.4, 13, 14.2, 1.4, 0.6, 'd'), box(11.2, 13.8, 15.8, 0.6, 0.5, 'e')]
held('blood_blade', sword)

# 血の鞭: 柄と、とぐろを巻きながら先へ細くなる紐
whip = [box(8, -2.5, -0.5, 2.6, 2.6, 'r'), box(8, -0.5, 5, 1.7, 1.7, 'd'), box(8, 5, 6.2, 2.6, 2.6, 'e')]
points = [(8, 6), (8, 11), (10.5, 15), (13.5, 17), (13.5, 21), (9, 23), (3.5, 21), (2.5, 16.5), (5.5, 14),
          (8.5, 16), (8, 19)]
path = []
for i in range(len(points) - 1):
    p0, p1 = points[max(0, i - 1)], points[i]
    p2, p3 = points[i + 1], points[min(len(points) - 1, i + 2)]
    for step in range(9):
        t = step / 9
        path.append(tuple(0.5 * (2 * p1[k] + (p2[k] - p0[k]) * t + (2 * p0[k] - 5 * p1[k] + 4 * p2[k] - p3[k]) * t * t
                                 + (3 * p1[k] - p0[k] - 3 * p2[k] + p3[k]) * t ** 3) for k in (0, 1)))
for i, (x, y) in enumerate(path):
    w = 1.5 - 1.0 * i / len(path)
    whip.append(box(x, y - w / 2, y + w / 2, w, w, 'e' if i % 9 < 2 else 'r' if i % 9 < 5 else 'd'))
whip.append(box(path[-1][0], path[-1][1], path[-1][1] + 2, 0.5, 0.5, 'e'))
held('blood_whip', whip)

# 斬撃の軌跡: 平らな1枚に描いたなめらかな三日月。コマを切り替えて、振り抜いて散らす
SIZE = 256
FRAMES = [(0.0, 0.5, 0.0), (0.0, 0.88, 0.0), (0.1, 1.0, 0.0), (0.34, 1.0, 0.36), (0.58, 1.0, 0.62)]  # 尾, 先, 崩れ
STOPS = [(0.0, (255, 84, 78, 255)), (0.07, (196, 4, 24, 255)), (0.26, (116, 0, 14, 255)),
         (0.62, (48, 0, 8, 250)), (1.0, (14, 0, 4, 0))]   # 黒みのある濃い血


def shade(v):
    for (a, ca), (b, cb) in zip(STOPS, STOPS[1:]):
        if v <= b:
            k = (v - a) / (b - a)
            return [ca[i] + (cb[i] - ca[i]) * k for i in range(4)]
    return list(STOPS[-1][1])


def noise_field(seed, cells):
    """なめらかな乱れ(0〜1)"""
    rng = random.Random(seed)
    g = [[rng.random() for _ in range(cells + 2)] for _ in range(cells + 2)]

    def at(x, y):
        gx, gy = x * cells / SIZE, y * cells / SIZE
        ix, iy = int(gx), int(gy)
        fx, fy = gx - ix, gy - iy
        top = g[iy][ix] * (1 - fx) + g[iy][ix + 1] * fx
        bottom = g[iy + 1][ix] * (1 - fx) + g[iy + 1][ix + 1] * fx
        return top * (1 - fy) + bottom * fy

    return at


def slash(frame, whip):
    tail, head, broken = FRAMES[frame]
    holes = noise_field(5, 22)
    full = 0.16 if whip else 0.6
    outer = 0.86
    im = Image.new('RGBA', (SIZE, SIZE))
    px = im.load()
    for y in range(SIZE):
        for x in range(SIZE):
            X, Y = (x + 0.5) / SIZE * 2 - 1, 1 - (y + 0.5) / SIZE * 2
            r = math.hypot(X, Y)
            s = (100 - math.degrees(math.atan2(X, Y))) / 200  # 弧の上の位置。右が0、左が1
            u = (s - tail) / (head - tail)
            if not 0 < u < 1:
                continue
            body = math.sin(math.pi * u ** 1.35) ** 0.8
            width = full * body
            rim = outer + (0.075 * math.sin(s * 15 + frame * 1.9) * math.sin(math.pi * s) if whip else 0)
            d = rim - r
            fade = min(1.0, 0.55 + u * 0.9)
            if 0 <= d <= width and width > 0.004:
                v = d / width
                color = shade(v)
                # 勢いの筋: 弧に沿った濃淡と、内側のほうの切れ目
                line = math.sin(r * 118 + s * 3) + math.sin(r * 71 + 1.7)
                if v > 0.16:
                    color[0] *= 1 + 0.16 * line
                    if v > 0.45 and line < -0.7:
                        color[3] *= 0.4
                color[3] *= fade
            elif -0.07 < d < 0 and body > 0.05:
                color = [120, 0, 14, 150 * (1 + d / 0.07) * body * fade]  # 外側のにじみ
            else:
                continue
            if broken:
                n = holes(x, y) - (1 - u) * 0.18
                if n < broken * 0.9:
                    continue
                if n < broken * 0.9 + 0.06:
                    color = [190, 8, 28, color[3]]
            px[x, y] = tuple(max(0, min(255, int(c))) for c in color)
    # 勢いで外へ飛ぶ血
    draw = ImageDraw.Draw(im)
    rng = random.Random(31)
    for i in range(30 if whip else 64):
        s = rng.random()
        out = outer + 0.015 + rng.random() * 0.05 + frame * 0.012
        size = rng.uniform(1.2, 5.0) * (1 - frame * 0.12)
        if not tail * 0.6 < s < head:
            continue
        a = math.radians(100 - 200 * s)
        x, y = (math.sin(a) * out + 1) * SIZE / 2, (1 - math.cos(a) * out) * SIZE / 2
        tx, ty = math.cos(a), math.sin(a)  # 弧に沿う向き
        draw.line([(x + tx * size * 2.6, y + ty * size * 2.6), (x, y)], fill=(74, 0, 10, 240), width=max(1, int(size)))
        draw.ellipse([x - size, y - size, x + size, y + size], fill=(140, 0, 16, 255))
    return im


flat_up = {'uv': [0, 0, 16, 16], 'texture': '#s'}
flat_down = {'uv': [0, 16, 16, 0], 'texture': '#s'}
for kind in ('slash', 'lash'):
    for frame in range(len(FRAMES)):
        name = f'blood_{kind}{frame}'
        slash(frame, kind == 'lash').save(f'{ASSETS}/textures/item/{name}.png')
        write(f'{ASSETS}/models/item/{name}.json', {
            'textures': {'s': f'bodymagic:item/{name}', 'particle': f'bodymagic:item/{name}'},
            'elements': [{'from': [-16, 8, -16], 'to': [32, 8, 32], 'faces': {'up': flat_up, 'down': flat_down}}]})
        write(f'{ASSETS}/items/{name}.json',
              {'model': {'type': 'minecraft:model', 'model': f'bodymagic:item/{name}'}})

# 3段コンボの全身の動き(Player Animation Library で読む)。角度は度、bodyの位置はブロック
# 腕は(前後pitch, 開きyaw, ひねりroll, ひじbend)、脚は(前後pitch, ひざbend)、体は(ひねりyaw, 前傾bend, y, z)


# 曲げ(bend)だけは、ライブラリが度ではなくラジアンとして読む
rad = lambda d: round(d * 3.14159265 / 180, 4)


def key(tick, ease, ra, la, body, rl, ll, head=0):
    arm = lambda a: {'pitch': a[0], 'yaw': a[1], 'roll': a[2], 'bend': rad(a[3])}
    yaw, lean, y, z = body
    lean *= 0.6
    return {'tick': tick, 'easing': ease, 'rightArm': arm(ra), 'leftArm': arm(la),
            'body': {'yaw': yaw, 'bend': rad(lean), 'y': y, 'z': z},
            'head': {'yaw': head, 'pitch': -lean},   # 顔は前を向いたまま
            # 体をひねっても足は前を向いたまま踏ん張る(体のyawは腕や足と左右の向きが逆にかかる)
            'rightLeg': {'pitch': rl[0] * 0.8, 'yaw': yaw * 0.8, 'bend': rad(rl[1] * 0.8)},
            'leftLeg': {'pitch': ll[0] * 0.8, 'yaw': yaw * 0.8, 'bend': rad(ll[1] * 0.8)}}


REST = ((0, 0, 0, 0), (0, 0, 0, 0), (0, 0, 0, 0), (0, 0), (0, 0))
# 右腕と体は tools/solve.py の計算値。刃が軌跡(Slash.java)の弧に沿う角度(ずれ3度以内)
# 1コマ: (右腕(pitch, yaw, roll, ひじ), 剣の傾き, 体のひねり, 前傾)。弧の始めから終わりの順
SWINGS = {
    'combo1': [((-100, -17, -60, -52), -76, 42, 4), ((-72, -14, -59, -32), -65, 16, 10),
               ((-43, -2, -60, -14), -60, -14, 16), ((-18, -1, -60, -3), -64, -42, 22)],
    'combo2': [((-157, 12, 60, -1), -83, -42, 4), ((-129, 12, 60, 0), -90, -16, 10),
               ((-89, -1, 60, 0), -92, 14, 16), ((-46, -5, 60, 0), -89, 42, 22)],
    'combo3': [((-146, -14, -2, -26), -75, 12, -22), ((-108, -7, -2, -13), -73, 5, -3),
               ((-56, 4, -3, -5), -69, -4, 19), ((-7, 12, -6, 0), -67, -12, 40)],
}
# 左腕・脚・重心は(振りかぶり, 振り抜き)の2つの形の間をなめらかにつなぐ: (左腕, (y, z), 右脚, 左脚)
OTHERS = {
    'combo1': (((-60, 15, -10, -70), (-0.14, -0.1), (20, 30), (-25, 25)),
               ((25, -55, -15, -35), (-0.24, 0.36), (40, 14), (-50, 60))),
    'combo2': (((-45, -20, 0, -60), (-0.18, 0.2), (30, 25), (-35, 40)),
               ((20, -30, -25, -25), (-0.18, 0.4), (-42, 52), (36, 12))),
    'combo3': (((-175, 30, 0, -75), (0.22, -0.1), (-20, 45), (15, 50)),
               ((-28, 35, 0, -15), (-0.42, 0.45), (45, 40), (-70, 90))),
}
# 軌跡は振ってから少し遅れて画面に出るので、体も振りかぶってから 3.5〜6 tick で振り切る
TIMES = [(3.5, 'linear'), (4.3, 'linear'), (5.1, 'linear'), (6, 'linear')]
mixed = lambda a, b, k: tuple(x + (y - x) * k for x, y in zip(a, b))


def pose(tick, ease, step, k, others):
    ra, item, yaw, lean = step
    a, b = others
    la, (y, z), rl, ll = [mixed(p, q, k) for p, q in zip(a, b)]
    # key()は前傾を0.6倍するので、計算値がそのまま出るようにそのまま渡す。顔は前を向ける
    frame = key(tick, ease, ra, la, (-yaw, lean, y, z), rl, ll, -yaw * 0.9)
    frame['rightItem'] = {'pitch': item}
    return frame


for name, steps in SWINGS.items():
    swing = [pose(tick, ease, step, i / 3, OTHERS[name]) for i, ((tick, ease), step) in enumerate(zip(TIMES, steps))]
    hold = dict(swing[-1], tick=10, easing='inoutsine')   # 振り抜いた形で一瞬止めて重さを出す
    start = dict(key(0, 'inoutsine', *REST), rightItem={'pitch': 0})
    end = dict(key(15, 'inoutsine', *REST), rightItem={'pitch': 0})
    moves = [start] + swing + [hold, end]
    write(f'{ASSETS}/player_animations/{name}.json', {'name': name, 'version': 2, 'emote': {
        'beginTick': 0, 'endTick': 15, 'stopTick': 16, 'degrees': True, 'moves': moves}})
