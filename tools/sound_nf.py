"""銃の音を計算で作る(素材は使わない)。CIで実行して assets に ogg と sounds.json を書く。"""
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


def shot(sec, crack, body, low, tail, splash, drive=2.2, echo=0.18, sharp=1800):
    return finish(mix(sec,
                      (0, noise(0.06, crack, lo=sharp), 1.0),
                      (0, noise(sec, body, 150, 3500), 0.9),
                      (0, sweep(sec, low[0], low[1], low[2]), 1.1),
                      (0.02, noise(sec - 0.02, tail, 80, 900, attack=0.01), 0.35),
                      (0.015, wet(0.22, splash), 0.3)), drive, echo)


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


def zing(sec, f0, f1, decay, ratio=1.51, depth=4.0):
    """血が走り抜ける鋭い音。高い所から一気に落ちる"""
    t = t_(sec)
    f = f1 + (f0 - f1) * np.exp(-t / (sec * 0.18))
    phase = 2 * np.pi * np.cumsum(f) / SR
    return np.sin(phase + depth * np.exp(-t / decay) * np.sin(phase * ratio)) * np.exp(-t / decay)


def loud(x, amount):
    """小さい所を持ち上げて、音を太くする"""
    peak = np.abs(x).max() + 1e-9
    env = np.sqrt(filt(x ** 2, hi=30).clip(0) + 1e-9)
    return x / peak * np.minimum(6, (env.max() / env) ** amount)


def clack(f):
    """撃った後に部品が噛み合う音"""
    return mix(0.09, (0, noise(0.03, 0.004, lo=2000), 1.0), (0, ring(0.09, (f, f * 1.7, f * 2.9), 0.018), 0.8))


def blast(sec, low, body, splash, edge, tail, metal, drive=3.5, hall=0.35):
    """撃つ音。鋭い破裂、腹に響く低音、血の走る音、余韻を重ねる"""
    x = mix(sec,
            (0, noise(0.03, 0.004, lo=3500), 1.6),
            (0, np.tanh(noise(sec, body, 180, 5200) * 4), 0.8),
            (0.003, sweep(sec, low[0], low[1], low[2], speed=0.035), 1.5),
            (0.003, np.tanh(sweep(sec, low[0] * 2.2, low[1] * 1.6, low[2] * 0.5, speed=0.025) * 3), 0.5),
            (0, zing(min(sec, 0.45), edge[0], edge[1], edge[2]), edge[3]),
            (0.02, noise(sec - 0.02, tail, 50, 500, attack=0.015), 0.5),
            (0.012, wet(0.2, splash), 0.35),
            (metal[0], clack(metal[1]), metal[2]))
    x = np.tanh(x / (np.abs(x).max() + 1e-9) * drive)
    return room(x, sec, hall)


def sounds():
    s = {}
    s['gun_pistol'] = [finish(loud(blast(0.55, (210, 52, 0.11), 0.04, 5, (3200, 320, 0.06, 0.5), 0.12,
                                         (0.11, 1900, 0.3)), 0.2), 2.6) for _ in range(2)]
    s['gun_dual'] = [finish(loud(blast(0.4, (260, 66, 0.075), 0.03, 4, (4200, 520, 0.045, 0.55), 0.08,
                                       (0.085, 2500, 0.25), hall=0.25), 0.2), 2.6) for _ in range(2)]
    s['gun_rifle'] = [finish(loud(blast(1.0, (190, 38, 0.22), 0.07, 6, (2800, 180, 0.11, 0.6), 0.34,
                                        (0.16, 1500, 0.3), drive=4.5, hall=0.6), 0.15), 3.2)]
    s['gun_shotgun'] = [finish(loud(blast(1.0, (150, 32, 0.28), 0.14, 16, (1500, 90, 0.12, 0.5), 0.3,
                                          (0.19, 900, 0.35), drive=5.0, hall=0.45), 0.15), 3.2)]
    s['gun_sniper'] = [finish(loud(mix(2.2,
                                       (0, blast(1.5, (240, 28, 0.42), 0.09, 7, (6500, 110, 0.2, 0.9), 0.55,
                                                 (0.25, 1200, 0.25), drive=4.5, hall=0.9), 1.0),
                                       # 撃ち抜いた後に残る甲高い尾
                                       (0.02, ring(1.4, (1760, 2637, 3520), 0.4), 0.07)), 0.15), 3.4)]
    s['gun_mg'] = [finish(loud(blast(0.22, (220, 60, 0.05), 0.022, 2, (2400 + i * 300, 260, 0.025, 0.55), 0.045,
                                     (0.045, 2100 + i * 260, 0.45), drive=4.0, hall=0.18), 0.25), 2.0)
                   for i in range(3)]
    s['gun_rocket'] = [finish(mix(1.3,
                                  (0, sweep(0.4, 190, 45, 0.11), 1.2),
                                  (0, noise(0.2, 0.05, 200, 2500), 0.8),
                                  # 噴き出して遠ざかる音
                                  (0.02, noise(1.25, 0.4, 500, 3800, attack=0.12), 0.75),
                                  (0.02, noise(1.25, 0.5, 90, 420, attack=0.05), 0.8),
                                  (0.0, wet(0.35, 10), 0.3),
                                  (0.0, noise(0.03, 0.004, lo=3000), 1.2),
                                  (0.0, sweep(0.7, 120, 30, 0.2), 1.3),
                                  (0.01, zing(0.9, 900, 140, 0.3, ratio=0.51, depth=6), 0.35)), 3.0, 0.3)]
    other(s)
    # 小さい銃は見た目に合わせて、低音と余韻を削って控えめにする
    for name, low, sec, decay, gain in (('gun_pistol', 110, 0.55, 0.13, 0.82),
                                         ('gun_dual', 140, 0.4, 0.095, 0.72),
                                         ('gun_mg', 130, 0.24, 0.06, 0.7)):
        s[name] = [lighten(x, low, sec, decay, gain) for x in s[name]]
    return s


def lighten(x, low, sec, decay, gain):
    """低音を削り、出だしの後を早く消して、大きさを下げる"""
    y = filt(x, lo=low)[:int(SR * sec)]
    t = np.arange(len(y)) / SR
    # 下げすぎてスカスカにならないように、先に軽く潰して太さを残す
    y = np.tanh(y / (np.abs(y).max() + 1e-9) * 3.0)
    y *= np.exp(-np.maximum(0, t - 0.04) / decay)
    fade = int(SR * 0.012)
    y[-fade:] *= np.linspace(1, 0, fade)
    return (y / (np.abs(y).max() + 1e-9) * 0.7 * gain).astype(np.float32)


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
