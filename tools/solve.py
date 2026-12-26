"""剣の刃が赤い軌跡(Slash.java)の弧に沿うように、腕の角度を計算する。出力をgen.pyに貼る"""
import numpy as np
from scipy.optimize import least_squares

def R(axis, deg):
    a = np.radians(deg); c, s = np.cos(a), np.sin(a)
    return {'x': np.array([[1,0,0],[0,c,-s],[0,s,c]]), 'y': np.array([[c,0,s],[0,1,0],[-s,0,c]]),
            'z': np.array([[c,-s,0],[s,c,0],[0,0,1]])}[axis]

def fk(p, body_yaw, lean):
    """プレイヤーのモデル座標(px, -x=右, -y=上, -z=前)で、手の位置・刃の向き・刃の幅の向き"""
    pitch, yaw, roll, bend, item = p
    arm = R('z', roll) @ R('y', yaw) @ R('x', pitch)
    elbow = R('x', bend)
    mid = np.array([-1, 4, 0.])
    hand = np.array([-1, 9, -1.])
    hand = np.array([-5, 2, 0.]) + arm @ (mid + elbow @ (hand - mid))
    item_m = arm @ elbow @ R('x', -90) @ R('y', 180) @ R('x', item) @ R('y', -90) @ R('z', 10)
    blade, width = item_m @ [0, 1, 0], item_m @ [1, 0, 0]
    pivot = np.array([0, 6, 0.])
    hand = pivot + R('x', lean) @ (hand - pivot)
    turn = R('y', body_yaw) @ R('x', lean)
    return R('y', body_yaw) @ hand, turn @ blade, turn @ width

def model(right, up, forward):
    return np.array([-right, -up, -forward], float)

F, RIGHT, UP = model(0,0,1), model(1,0,0), model(0,1,0)
C, S = np.cos(.55), np.sin(.55)
STEPS = {  # 軌跡の「絵の右」の向き、中心、体のひねりと前傾(弧の始め→終わり)
    'combo1': (C*RIGHT + S*UP, np.array([0, 4, 0.]), (42, -42), (4, 22)),
    'combo2': (-C*RIGHT + S*UP, np.array([0, 4, 0.]), (-42, 42), (4, 22)),
    'combo3': (UP, np.array([-4, 4, 0.]), (12, -12), (-22, 40)),
}
THETA = [100, 40, -30, -95]   # 正面が0、絵の右がプラス
LO = [-200, -110, -60, -100, -105]
HI = [20, 110, 60, 0, -45]
for name, (side, center, yaws, leans) in STEPS.items():
    prev = None
    normal = np.cross(side, F); normal /= np.linalg.norm(normal)
    out = []
    for i, th in enumerate(THETA):
        k = (100 - th) / 195
        yaw = yaws[0] + (yaws[1] - yaws[0]) * k
        lean = leans[0] + (leans[1] - leans[0]) * k
        t = np.radians(th)
        d = np.cos(t) * F + np.sin(t) * side
        target = center + d * 11
        def res(p):
            hand, blade, width = fk(p, yaw, lean * 0.6)
            r = list((blade - d) * 3) + list((hand - target) * .09) + [np.dot(width, normal) * .7]
            r += [p[2] * .004, (p[4] + 80) * .006, (p[3] + 25) * .004]
            if prev is not None:
                r += list((np.array(p) - prev) * .004)
            return r
        rng = np.random.default_rng(i)
        starts = [prev] if prev is not None else []
        starts += [rng.uniform(LO, HI) for _ in range(60)]
        best = min((least_squares(res, np.clip(s, LO, HI), bounds=(LO, HI)) for s in starts), key=lambda r: r.cost)
        prev = best.x
        hand, blade, _ = fk(best.x, yaw, lean * 0.6)
        err = np.degrees(np.arccos(np.clip(blade @ d, -1, 1)))
        print(name, th, 'arm', [int(round(v)) for v in best.x], 'body', (round(yaw), round(lean)), 'ずれ', round(err), '手', np.round(hand - target, 1))
