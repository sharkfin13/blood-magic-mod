"""影分身のモデル・テクスチャ・アクロバットの動き(GeckoLib用)"""
import json
import os
from PIL import Image

OUT = 'neoforge/src/main/resources/assets/bodymagic'
for d in ('geo/entity', 'animations/entity', 'textures/entity'):
    os.makedirs(f'{OUT}/{d}', exist_ok=True)

# 絵: 体は黒、首巻きは暗い紫、目だけ光る
skin = Image.new('RGBA', (64, 64), (7, 5, 11, 255))
for x in range(32, 64):
    for y in range(32, 48):
        skin.putpixel((x, y), (74, 40, 126, 255))
glow = Image.new('RGBA', (64, 64))
for x in (9, 10, 13, 14):
    skin.putpixel((x, 12), (190, 140, 255, 255))
    glow.putpixel((x, 12), (190, 140, 255, 255))
skin.save(f'{OUT}/textures/entity/shadow_clone.png')
glow.save(f'{OUT}/textures/entity/shadow_clone_glowmask.png')


def bone(name, parent, pivot, *cubes):
    b = {'name': name, 'pivot': pivot}
    if parent:
        b['parent'] = parent
    if cubes:
        b['cubes'] = [{'origin': o, 'size': s, 'uv': uv} for o, s, uv in cubes]
    return b


B = [0, 32]
S = [32, 32]
bones = [
    bone('root', None, [0, 0, 0]),
    bone('body', 'root', [0, 13, 0]),
    bone('torso', 'body', [0, 12, 0], ([-4, 12, -2], [8, 12, 4], B)),
    bone('head', 'torso', [0, 24, 0], ([-4, 24, -4], [8, 8, 8], [0, 0])),
    bone('scarf', 'torso', [0, 23, 2], ([-4.5, 22.5, -2.5], [9, 2, 5], S), ([-2.5, 22.5, 2], [3, 1, 6], S)),
    bone('scarf2', 'scarf', [-1, 23, 8], ([-2, 22.5, 8], [2, 1, 6], S)),
]
for side, x in (('R', -1), ('L', 1)):
    ax = -7.5 if x < 0 else 4
    bones += [
        bone('arm' + side, 'torso', [5 * x, 22, 0], ([ax, 17.5, -1.75], [3.5, 6.5, 3.5], B)),
        bone('fore' + side, 'arm' + side, [5.75 * x, 18, 0], ([ax + 0.1, 12, -1.65], [3.3, 6, 3.3], B)),
        bone('leg' + side, 'body', [2 * x, 12.5, 0], ([2 * x - 2, 6, -2], [4, 6.5, 4], B)),
        bone('shin' + side, 'leg' + side, [2 * x, 6, 0], ([2 * x - 1.9, 0, -1.9], [3.8, 6.2, 3.8], B)),
    ]
with open(f'{OUT}/geo/entity/shadow_clone.geo.json', 'w') as f:
    json.dump({'format_version': '1.12.0', 'minecraft:geometry': [{
        'description': {'identifier': 'geometry.shadow_clone', 'texture_width': 64, 'texture_height': 64,
                        'visible_bounds_width': 4, 'visible_bounds_height': 4, 'visible_bounds_offset': [0, 1.5, 0]},
        'bones': bones}]}, f)


def anim(length, keys, loop=False):
    """keys: [(秒, {骨: 回転(x,y,z), 'y': 体の上下})]。x+は前に倒れる/後ろへ振る"""
    names = sorted({n for _, pose in keys for n in pose})
    out = {}
    for n in names:
        if n == 'y':
            out.setdefault('body', {})['position'] = {f'{t:.3f}': [0, pose.get('y', 0), 0] for t, pose in keys}
        else:
            out.setdefault(n, {})['rotation'] = {f'{t:.3f}': list(pose.get(n, (0, 0, 0))) for t, pose in keys}
    return {'loop': True if loop else 'hold_on_last_frame', 'animation_length': length, 'bones': out}


def p(y=0, **kw):
    kw['y'] = y
    return kw


# 低く構える(忍びの立ち方)
stance = p(-3, torso=(22, -14, 0), head=(-18, 14, 0), armR=(30, 0, 38), foreR=(-70, 0, 0),
           armL=(-55, 0, -20), foreL=(-60, 0, 0), legR=(-48, 0, 14), shinR=(62, 0, 0),
           legL=(20, 0, -14), shinL=(40, 0, 0), scarf=(-8, 0, 0), scarf2=(6, 0, 0))
breathe = dict(stance, y=-3.6, torso=(25, -14, 0), scarf=(4, 8, 0), scarf2=(-10, 10, 0))
crouch = p(-7, torso=(42, 0, 0), head=(-30, 0, 0), armR=(45, 0, 30), foreR=(-30, 0, 0),
           armL=(45, 0, -30), foreL=(-30, 0, 0), legR=(-70, 0, 8), shinR=(105, 0, 0),
           legL=(-70, 0, -8), shinL=(105, 0, 0), scarf=(10, 0, 0))
tuck = p(0, torso=(30, 0, 0), head=(12, 0, 0), armR=(-70, 0, 14), foreR=(-75, 0, 0),
         armL=(-70, 0, -14), foreL=(-75, 0, 0), legR=(-105, 0, 6), shinR=(125, 0, 0),
         legL=(-105, 0, -6), shinL=(125, 0, 0), scarf=(30, 0, 0), scarf2=(25, 0, 0))
layout = p(0, torso=(-14, 0, 0), head=(-10, 0, 0), armR=(-160, 0, 24), armL=(-160, 0, -24),
           legR=(12, 0, 4), shinR=(20, 0, 0), legL=(30, 0, -4), shinL=(55, 0, 0), scarf=(25, 0, 0))
star = p(0, armR=(0, 0, 165), armL=(0, 0, -165), legR=(0, 0, 42), legL=(0, 0, -42),
         head=(0, 0, 0), scarf=(20, 0, 0))


def turn(pose, x=0, y=0, z=0):
    return dict(pose, body=(x, y, z))


def run_pose(s, y):
    a, b = ((-62, 25), (48, 85)) if s > 0 else ((48, 85), (-62, 25))
    return p(y, torso=(44, 8 * s, 0), head=(-36, -8 * s, 0), armR=(72, 0, 16), foreR=(-8, 0, 0),
             armL=(72, 0, -16), foreL=(-8, 0, 0), legR=(a[0], 0, 0), shinR=(a[1], 0, 0),
             legL=(b[0], 0, 0), shinL=(b[1], 0, 0), scarf=(14 + 8 * s, 6 * s, 0), scarf2=(-6 * s, 12 * s, 0))


animations = {
    'rise': anim(0.6, [(0.0, dict(crouch, y=-22)), (0.25, crouch), (0.42, dict(layout, y=3)), (0.6, stance)]),
    'ready': anim(1.2, [(0.0, stance), (0.6, breathe), (1.2, stance)], True),
    'run': anim(0.4, [(0.0, run_pose(1, -3)), (0.1, run_pose(1, -1.6)), (0.2, run_pose(-1, -3)),
                      (0.3, run_pose(-1, -1.6)), (0.4, run_pose(1, -3))], True),
    # 前方宙返り
    'leap': anim(0.7, [(0.0, turn(crouch)), (0.12, turn(layout, 40)), (0.25, turn(tuck, 130)),
                       (0.37, turn(tuck, 250)), (0.5, turn(layout, 335)), (0.6, turn(crouch, 360)),
                       (0.7, turn(stance, 360))]),
    # 後方宙返り(伸身)
    'backflip': anim(0.7, [(0.0, turn(crouch)), (0.13, turn(layout, -40)), (0.27, turn(layout, -150)),
                           (0.39, turn(tuck, -250)), (0.5, turn(tuck, -330)), (0.6, turn(crouch, -360)),
                           (0.7, turn(stance, -360))]),
    # 側転
    'cartwheel': anim(0.7, [(0.0, turn(stance)), (0.1, turn(star, 0, 0, 40)), (0.22, turn(star, 0, 0, 130)),
                            (0.34, turn(star, 0, 0, 230)), (0.46, turn(star, 0, 0, 320)),
                            (0.58, turn(crouch, 0, 0, 360)), (0.7, turn(stance, 0, 0, 360))]),
    # ひねりを入れた宙返りで敵を飛び越える
    'over': anim(0.8, [(0.0, turn(crouch)), (0.14, turn(layout, 50, 40)), (0.28, turn(tuck, 140, 140)),
                       (0.42, turn(star, 200, 230)), (0.55, turn(tuck, 290, 320)),
                       (0.66, turn(crouch, 360, 360)), (0.8, turn(stance, 360, 360))]),
    # 右、左、突き上げの3連打
    'strike': anim(0.75, [
        (0.0, stance),
        (0.15, p(-3, torso=(18, 34, 0), head=(-12, -26, 0), armR=(-95, 0, 8), foreR=(-4, 0, 0),
                 armL=(30, 0, -28), foreL=(-95, 0, 0), legR=(20, 0, 10), shinR=(30, 0, 0),
                 legL=(-52, 0, -10), shinL=(62, 0, 0), scarf=(16, -16, 0), scarf2=(0, -18, 0))),
        (0.35, p(-3, torso=(18, -34, 0), head=(-12, 26, 0), armR=(30, 0, 28), foreR=(-95, 0, 0),
                 armL=(-95, 0, -8), foreL=(-4, 0, 0), legR=(-52, 0, 10), shinR=(62, 0, 0),
                 legL=(20, 0, -10), shinL=(30, 0, 0), scarf=(16, 16, 0), scarf2=(0, 18, 0))),
        (0.47, dict(crouch, armR=(30, 0, 20), foreR=(-100, 0, 0))),
        (0.6, p(3, torso=(-16, 28, 0), head=(-14, -20, 0), armR=(-168, 0, 10), foreR=(-10, 0, 0),
                armL=(20, 0, -40), foreL=(-70, 0, 0), legR=(16, 0, 8), shinR=(24, 0, 0),
                legL=(-60, 0, -8), shinL=(90, 0, 0), scarf=(30, 0, 0), scarf2=(20, 0, 0))),
        (0.75, stance)]),
    # 回し蹴り(旋風脚)
    'kick': anim(0.6, [(0.0, turn(stance))] + [
        (t, turn(p(1, torso=(-24, 0, 0), head=(8, 0, 0), armR=(0, 0, 100), armL=(-30, 0, -80),
                   legR=(-100, 0, 22), shinR=(5, 0, 0), legL=(-20, 0, -6), shinL=(95, 0, 0),
                   scarf=(20, 20, 0), scarf2=(0, 25, 0)), 0, y))
        for t, y in ((0.1, 40), (0.2, 160), (0.3, 280), (0.4, 380))] + [
        (0.5, turn(crouch, 0, 360)), (0.6, turn(stance, 0, 360))]),
}
with open(f'{OUT}/animations/entity/shadow_clone.animation.json', 'w') as f:
    json.dump({'format_version': '1.8.0', 'animations': animations}, f)
