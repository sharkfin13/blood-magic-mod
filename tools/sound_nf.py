"""銃の音を作る。撃つ音はCC0の録音から切り出し、ほかは計算で作る。CIで実行して assets に ogg と sounds.json を書く。"""
import json
import os
import sys

import numpy as np
import soundfile as sf
from scipy.signal import butter, fftconvolve, sosfilt

SR = 44100
OUT = 'neoforge/src/main/resources/assets/bodymagic'
rng = np.random.default_rng(7)


def t_(sec):
    return np.arange(int(SR * sec)) / SR


def filt(x, lo=None, hi=None, order=2):
    if lo and hi:
        sos = butter(order, [lo, hi], 'bandpass', fs=SR, output='sos')
    elif lo:
        sos = butter(order, lo, 'highpass', fs=SR, output='sos')
    else:
        sos = butter(order, hi, 'lowpass', fs=SR, output='sos')
    return sosfilt(sos, x)


def noise(sec, decay, lo=None, hi=None, attack=0.001):
    """減っていく雑音。decay は音が約1/3になるまでの秒"""
    t = t_(sec)
    env = np.minimum(1, t / attack) * np.exp(-t / decay)
    x = filt(rng.uniform(-1, 1, len(t)), lo, hi)
    return x / (np.abs(x).max() + 1e-9) * env


def sweep(sec, f0, f1, decay, speed=0.05, attack=0.002):
    """高さが f0 から f1 へ落ちる(上がる)正弦波。低いドンの部分"""
    t = t_(sec)
    f = f1 + (f0 - f1) * np.exp(-t / speed)
    return np.sin(2 * np.pi * np.cumsum(f) / SR) * np.minimum(1, t / attack) * np.exp(-t / decay)


def ring(sec, freqs, decay):
    """硬い物の鳴り(金属や固まった血)"""
    t = t_(sec)
    x = sum(np.sin(2 * np.pi * f * t + i) * np.exp(-t / (decay / (1 + i * 0.4))) for i, f in enumerate(freqs))
    return x / len(freqs)


def wet(sec, count, lo=300, hi=1400, size=0.035, start=0.0):
    """ぬちゃっとした血の音。短い泡のような音を散らす"""
    out = np.zeros(int(SR * sec))
    for _ in range(count):
        d = size * rng.uniform(0.5, 1.6)
        f = rng.uniform(lo, hi)
        blob = sweep(d, f, f * rng.uniform(1.4, 2.4), d * 0.45, speed=d * 0.7) + 0.5 * noise(d, d * 0.3, f * 0.8, f * 3)
        at = int(rng.uniform(start, max(start + 0.001, sec - d)) * SR)
        n = min(len(blob), len(out) - at)
        out[at:at + n] += blob[:n] * rng.uniform(0.35, 1) * (1 - at / len(out) * 0.7)
    return out


def mix(sec, *parts):
    """(開始秒, 音, 大きさ) を重ねる"""
    out = np.zeros(int(SR * sec))
    for at, x, gain in parts:
        i = int(at * SR)
        n = max(0, min(len(x), len(out) - i))
        out[i:i + n] += x[:n] * gain
    return out


def finish(x, drive=1.0, echo=0.0):
    if echo:
        # 遠くへ響く感じ(こだまを数回)
        dry = x.copy()
        for i, d in enumerate((0.061, 0.113, 0.197, 0.313)):
            n = int(d * SR)
            x[n:] += filt(dry, hi=2600 - i * 450)[:-n] * echo * 0.7 ** i
    x = x / (np.abs(x).max() + 1e-9)
    x = np.tanh(x * drive) / np.tanh(drive)
    fade = int(SR * 0.012)
    x[-fade:] *= np.linspace(1, 0, fade)
    return (x * 0.70).astype(np.float32)


def room(x, sec, wet_gain, hi=3800):
    """広い場所の余韻。減っていく雑音を畳み込む"""
    t = t_(sec)
    ir = filt(rng.uniform(-1, 1, len(t)), 90, hi) * np.exp(-t / (sec * 0.28))
    ir[:int(SR * 0.018)] = 0
    ir /= np.sqrt((ir ** 2).sum())
    tail = fftconvolve(x, ir)
    out = np.zeros(len(tail))
    out[:len(x)] = x
    return out + tail * wet_gain


# 撃つ音は本物の録音(CC0: The Free Firearm Sound Library)。CIが sfx-lib ブランチを LIB に取ってくる
LIB = os.environ.get('SFX_DIR', 'sfxlib') + '/Prepared SFX Library'
# 名前: (使う録音と何発目か, 長さ秒, 大きさ)。大きさは銃の見た目に合わせる
SHOTS = {
    'gun_pistol': ([('Walther PPQ/X_31P', 0), ('Walther PPQ/X_31P', 1)], 0.9, 0.66),
    'gun_dual': ([('Ruger Mark III/R_30P', 0), ('Ruger Mark III/R_30P', 1)], 0.65, 0.56),
    'gun_rifle': ([('AR-15/D_32P', 0)], 1.8, 0.76),
    'gun_shotgun': ([('Nova/O_21P', 0)], 1.8, 0.80),
    'gun_sniper': ([('Mosin Nagant/M_26P', 2)], 2.8, 0.80),
    'gun_mg': ([('AK-47/C_31P', 0), ('AK-47/C_31P', 1), ('AK-47/C_28P', 1)], 0.35, 0.60),
}


def onsets(x):
    """録音の中で弾が出た位置(秒)"""
    hop = int(SR * 0.005)
    env = np.array([np.abs(x[i:i + hop]).max() for i in range(0, len(x) - hop, hop)])
    found, last = [], -1e9
    for i, v in enumerate(env):
        t = i * hop / SR
        if v > env.max() * 0.3 and t - last > 0.08 and (i < 10 or env[max(0, i - 10):i].max() < v * 0.5):
            found.append(t)
            last = t
    return found


def record(name, index, sec, level):
    x, sr = sf.read(f'{LIB}/{name}.ogg')
    assert sr == SR, name
    at = int(onsets(x)[index] * SR)
    near = np.abs(x[max(0, at - 441):at + 1323])
    start = max(0, at - 441) + int(np.argmax(near > near.max() * 0.45))
    y = filt(x[max(0, start - int(SR * 0.002)):][:int(SR * sec)], lo=35)
    # 録音は一瞬の山が高すぎて小さく聞こえるので、山を丸めて胴と響きを持ち上げる
    y = np.tanh(y / (np.abs(y).max() + 1e-9) * 4.0)
    fade = int(len(y) * 0.45)
    y[-fade:] *= np.linspace(1, 0, fade) ** 2
    return (y / (np.abs(y).max() + 1e-9) * level).astype(np.float32)


def sounds():
    s = {}
    for name, (takes, sec, level) in SHOTS.items():
        s[name] = [record(file, index, sec, level) for file, index in takes]
    # ロケット: 発射の「ボン」と、噴射が遠ざかる音
    fade = np.exp(-np.maximum(0, t_(1.5) - 0.35) / 0.35)
    jet = noise(1.5, 9.0, 250, 3200, attack=0.07) * fade * (1 + 0.25 * filt(rng.uniform(-1, 1, int(SR * 1.5)), hi=40) * 8)
    s['gun_rocket'] = [finish(room(mix(1.5,
                                       (0, noise(0.12, 0.022, 60, 1800), 1.3),
                                       (0, thud(0.3, 0.06, 200), 1.0),
                                       (0.015, jet, 0.7)), 0.6, 0.2, hi=2200), 1.8) * 0.75]
    other(s)
    return s


def squish(sec, count, lo=150, hi=1100, size=0.07):
    """湿ったものがつぶれる音。音程のない雑音の粒を重ねる(ポコポコ鳴らさない)"""
    out = np.zeros(int(SR * sec))
    for _ in range(count):
        d = size * rng.uniform(0.6, 1.5)
        f = rng.uniform(lo, hi)
        grain = noise(d, d * 0.35, f * 0.6, f * 1.8, attack=d * 0.25)
        at = int(rng.uniform(0, max(0.001, sec - d)) * SR)
        n = min(len(grain), len(out) - at)
        out[at:at + n] += grain[:n] * rng.uniform(0.4, 1)
    return out


def hit(f, decay=0.012):
    """固い物がぶつかる短い音。鳴り(キーン)は残さない"""
    return mix(0.12, (0, noise(0.02, 0.003, lo=2200), 0.6), (0, noise(0.12, decay, f * 0.7, f * 1.5), 1.0))


def thud(sec, decay, hi=260):
    """低くこもった衝撃"""
    return noise(sec, decay, 30, hi, attack=0.004)


def other(s):
    """撃つ音以外"""
    # 爆発: 破裂、こもった地響き、ばらばら落ちる土
    debris = mix(2.2, *[(rng.uniform(0.15, 1.5), noise(0.05, 0.01, 500, 3000), rng.uniform(0.05, 0.3))
                        for _ in range(60)])
    s['rocket_explode'] = [finish(room(mix(2.2,
                                           (0, noise(0.1, 0.02, lo=900), 0.8),
                                           (0, noise(0.9, 0.16, 60, 2200), 1.0),
                                           (0, thud(2.0, 0.5, 220), 1.3),
                                           (0.08, noise(2.0, 0.7, 30, 700, attack=0.06), 0.8),
                                           (0, debris, 0.8)), 1.2, 0.35, hi=1800), 2.6)]
    # 引き手・先台: 擦れて、ガチャッと噛み合う
    for name, a, b in (('pull_back', 1100, 700), ('pull_forward', 800, 1300)):
        s[name] = [finish(mix(0.24,
                              (0, noise(0.09, 0.06, 700, 2600, attack=0.03), 0.3),
                              (0.075, hit(a), 1.0),
                              (0.1, hit(b), 0.7),
                              (0.075, thud(0.1, 0.018, 450), 0.5)), 1.5)]
    s['rocket_load'] = [finish(mix(0.45,
                                   (0, noise(0.22, 0.15, 300, 1600, attack=0.09), 0.3),
                                   (0.2, thud(0.2, 0.035, 500), 1.0),
                                   (0.2, hit(900, 0.02), 0.8),
                                   (0.27, hit(600), 0.5)), 1.6)]
    s['bite'] = [finish(mix(0.4,
                            (0, hit(1800, 0.01), 0.7),
                            (0.02, noise(0.05, 0.012, 900, 3500), 0.8),
                            (0.02, thud(0.12, 0.025, 600), 0.8),
                            (0.05, squish(0.3, 9), 0.8)), 1.8)]
    beat = mix(0.16, (0, thud(0.16, 0.035, 130), 1.0))
    s['heartbeat'] = [finish(mix(0.5, (0, beat, 1.0), (0.17, beat, 0.65)), 1.3) * 0.8]
    swell = t_(1.3)
    s['forge_flow'] = [finish(mix(1.3,
                                  (0, noise(1.3, 4.0, 100, 600, attack=0.4) * (1 - swell / 1.4), 0.35),
                                  (0, squish(1.3, 28, 150, 900, 0.11), 0.8)), 1.3) * 0.75]
    rise = (t_(0.75) / 0.75) ** 2
    s['forge_gather'] = [finish(mix(0.75,
                                    (0, noise(0.75, 9.0, 120, 1400, attack=0.6) * rise, 0.9),
                                    (0, squish(0.75, 22, 250, 1400, 0.06) * (0.3 + rise), 0.7)), 1.4) * 0.8]
    s['forge_erupt'] = [finish(mix(0.6,
                                   (0, thud(0.3, 0.07, 320), 1.0),
                                   (0, noise(0.35, 0.08, 250, 2600, attack=0.015), 0.8),
                                   (0.02, squish(0.5, 16, 200, 1300), 0.8)), 2.0)]
    s['forge_harden'] = [finish(mix(0.6,
                                    # ミシッと固まってから、ガキッ
                                    *[(i * 0.028, hit(1200 + i * 130, 0.006), 0.2 + i * 0.06) for i in range(6)],
                                    (0.17, hit(1000, 0.025), 1.0),
                                    (0.17, hit(2400, 0.015), 0.6),
                                    (0.17, thud(0.3, 0.05, 300), 1.0)), 2.0)]
    s['gun_break'] = [finish(mix(0.8,
                                 *[(rng.uniform(0, 0.14), hit(rng.uniform(700, 2600), 0.01), rng.uniform(0.3, 0.9))
                                   for _ in range(12)],
                                 (0.08, noise(0.4, 0.1, 150, 1200, attack=0.03), 0.7),
                                 (0.1, squish(0.6, 18, 150, 900), 0.8)), 1.6)]
    s['headshot'] = [finish(mix(0.2, (0, hit(1500, 0.01), 1.0), (0, thud(0.16, 0.03, 700), 0.8),
                                (0.01, squish(0.1, 3, 500, 1500, 0.04), 0.5)), 2.0)]


def main(out=OUT):
    os.makedirs(f'{out}/sounds', exist_ok=True)
    index = {}
    for name, variants in sounds().items():
        files = []
        for i, data in enumerate(variants):
            file = f'{name}_{i}'
            sf.write(f'{out}/sounds/{file}.ogg', data, SR, format='OGG', subtype='VORBIS')
            files.append(f'bodymagic:{file}')
        index[name] = {'sounds': files}
    with open(f'{out}/sounds.json', 'w') as f:
        json.dump(index, f)
    print('sounds:', len(index))


if __name__ == '__main__':
    main(*sys.argv[1:])
