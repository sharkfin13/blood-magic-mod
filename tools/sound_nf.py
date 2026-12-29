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
    crackle = np.zeros(int(SR * 1.6))
    for _ in range(70):
        at = int((rng.uniform(0, 1) ** 1.7) * 1.3 * SR)
        c = noise(0.03, 0.006, lo=900)
        crackle[at:at + len(c)] += c * rng.uniform(0.2, 1) * (1 - at / len(crackle))
    s['rocket_explode'] = [finish(loud(room(np.tanh(mix(2.0,
                                                        (0, noise(0.04, 0.008, lo=2500), 1.8),
                                                        (0, np.tanh(noise(0.5, 0.09, 150, 4500) * 4), 1.0),
                                                        (0, sweep(1.8, 170, 22, 0.6, speed=0.1), 1.7),
                                                        (0.09, sweep(1.2, 90, 24, 0.4, speed=0.2), 1.1),
                                                        (0, noise(2.0, 0.4, 35, 1600), 1.0),
                                                        (0.12, noise(1.8, 0.8, 25, 220, attack=0.08), 0.9),
                                                        (0.05, crackle, 0.5)) * 1.3), 1.4, 0.5, hi=2400), 0.15), 3.6)]
    # 引き手・先台(固まった血が擦れて噛み合う)
    for name, a, b in (('pull_back', 1250, 820), ('pull_forward', 900, 1500)):
        s[name] = [finish(mix(0.24,
                              (0, noise(0.1, 0.05, 900, 4200, attack=0.02), 0.45),
                              (0.075, noise(0.05, 0.007, lo=1500), 1.0),
                              (0.075, ring(0.14, (a, a * 1.62, b * 2.3), 0.035), 0.8),
                              (0.0, wet(0.1, 3, 500, 1500, 0.025), 0.3)), 1.4)]
    s['rocket_load'] = [finish(mix(0.45,
                                   (0, noise(0.22, 0.12, 400, 2600, attack=0.08), 0.4),
                                   (0.2, sweep(0.2, 210, 90, 0.05), 1.0),
                                   (0.2, noise(0.05, 0.01, lo=1200), 0.7),
                                   (0.21, ring(0.22, (520, 850, 1390), 0.06), 0.6),
                                   (0.02, wet(0.2, 5), 0.35)), 1.5)]
    # ここから手を噛んで組み上げる音
    s['bite'] = [finish(mix(0.4,
                            (0, noise(0.07, 0.012, 1200, 6000), 1.0),
                            (0.035, noise(0.09, 0.02, 500, 2800), 0.9),
                            (0.035, sweep(0.12, 420, 130, 0.035), 0.7),
                            (0.06, wet(0.32, 12, 250, 1100), 0.6)), 1.8)]
    beat = lambda g: mix(0.2, (0, sweep(0.2, 95, 46, 0.06), g), (0, noise(0.08, 0.02, hi=220), g * 0.6))
    s['heartbeat'] = [finish(mix(0.5, (0, beat(1.0), 1.0), (0.17, beat(0.7), 1.0)), 1.6)]
    s['forge_flow'] = [finish(mix(1.3,
                                  (0, noise(1.3, 3.0, 150, 900, attack=0.5) * (0.6 + 0.4 * np.sin(2 * np.pi * 7 * t_(1.3))), 0.5),
                                  (0, wet(1.25, 55, 220, 1200, 0.05), 0.6)), 1.3)]
    rise = t_(0.7)
    s['forge_gather'] = [finish(mix(0.75,
                                    (0, sweep(0.7, 110, 620, 3.0, speed=0.5, attack=0.45), 0.5),
                                    (0, noise(0.7, 3.0, 600, 3000, attack=0.5) * (rise / 0.7), 0.4),
                                    (0, wet(0.65, 30, 400, 1800, 0.03), 0.5),
                                    (0, room(noise(0.05, 0.01, 800, 5000), 0.7, 3.0)[::-1], 0.5),
                                    (0.1, zing(0.6, 90, 900, 3.0, ratio=2.01, depth=2.0) * (t_(0.6) / 0.6) ** 2, 0.3)), 1.8)]
    s['forge_erupt'] = [finish(mix(0.7,
                                   (0, noise(0.18, 0.04, 300, 4000), 1.0),
                                   (0, sweep(0.4, 240, 60, 0.1), 1.0),
                                   (0.01, wet(0.6, 30, 250, 1700), 0.7),
                                   (0.05, noise(0.5, 0.2, 1800, 6000, attack=0.1), 0.25),
                                   (0, sweep(0.6, 130, 30, 0.18), 1.3),
                                   (0, zing(0.4, 3800, 300, 0.09), 0.45)), 2.8, 0.3)]
    s['forge_harden'] = [finish(mix(1.0,
                                    *[(i * 0.022, noise(0.025, 0.004, lo=2200), 0.5 + i * 0.07) for i in range(7)],
                                    (0.17, noise(0.08, 0.015, lo=900), 1.0),
                                    (0.17, sweep(0.35, 180, 55, 0.09), 1.0),
                                    (0.17, ring(0.8, (622, 933, 1481, 2217), 0.28), 0.55),
                                    (0.17, sweep(0.8, 110, 30, 0.25), 1.2),
                                    # 刃物を抜くような鳴り
                                    (0.19, ring(0.8, (3135, 4186, 5274), 0.22), 0.3)), 2.2, 0.4)]
    shards = mix(0.8, *[(rng.uniform(0, 0.16), ring(0.25, (rng.uniform(1600, 5200),), rng.uniform(0.02, 0.07)),
                         rng.uniform(0.15, 0.5)) for _ in range(26)])
    s['gun_break'] = [finish(mix(0.9,
                                 (0, noise(0.1, 0.02, lo=1500), 1.0),
                                 (0, shards, 0.8),
                                 (0.08, noise(0.35, 0.08, 200, 1800, attack=0.02), 0.7),
                                 (0.1, wet(0.7, 34, 220, 1300), 0.7)), 1.6)]
    s['headshot'] = [finish(mix(0.4,
                                (0, noise(0.03, 0.005, lo=3000), 0.8),
                                (0, ring(0.38, (1568, 2349, 3136), 0.11), 1.0)), 1.2)]
    return s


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
