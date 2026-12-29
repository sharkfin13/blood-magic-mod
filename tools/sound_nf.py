"""銃の音を計算で作る(素材は使わない)。CIで実行して assets に ogg と sounds.json を書く。"""
import json
import os
import sys

import numpy as np
import soundfile as sf
from scipy.signal import butter, sosfilt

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
    return (x * 0.78).astype(np.float32)


def shot(sec, crack, body, low, tail, splash, drive=2.2, echo=0.18, sharp=1800):
    return finish(mix(sec,
                      (0, noise(0.06, crack, lo=sharp), 1.0),
                      (0, noise(sec, body, 150, 3500), 0.9),
                      (0, sweep(sec, low[0], low[1], low[2]), 1.1),
                      (0.02, noise(sec - 0.02, tail, 80, 900, attack=0.01), 0.35),
                      (0.015, wet(0.22, splash), 0.3)), drive, echo)


def sounds():
    s = {}
    s['gun_pistol'] = [shot(0.45, 0.008, 0.035, (260, 70, 0.07), 0.12, 5) for _ in range(2)]
    s['gun_dual'] = [shot(0.35, 0.007, 0.028, (330, 95, 0.05), 0.08, 4, sharp=2400) for _ in range(2)]
    s['gun_rifle'] = [shot(0.9, 0.012, 0.06, (220, 48, 0.14), 0.3, 6, drive=2.8, echo=0.32)]
    s['gun_shotgun'] = [shot(0.8, 0.02, 0.11, (170, 40, 0.17), 0.25, 14, drive=3.2, echo=0.22, sharp=900)]
    s['gun_sniper'] = [finish(mix(1.7,
                                  (0, noise(0.08, 0.014, lo=2500), 1.3),
                                  (0, noise(0.5, 0.08, 120, 5000), 0.9),
                                  (0, sweep(0.9, 300, 36, 0.24, speed=0.07), 1.3),
                                  (0.05, noise(1.6, 0.55, 60, 700, attack=0.04), 0.5),
                                  (0.01, ring(0.7, (1870, 2793, 4120), 0.2), 0.18),
                                  (0.02, wet(0.3, 7), 0.25)), 2.8, 0.45)]
    s['gun_mg'] = [shot(0.24, 0.006, 0.022, (240, 80, 0.035), 0.05, 2, drive=2.6, echo=0.1) for _ in range(3)]
    s['gun_rocket'] = [finish(mix(1.3,
                                  (0, sweep(0.4, 190, 45, 0.11), 1.2),
                                  (0, noise(0.2, 0.05, 200, 2500), 0.8),
                                  # 噴き出して遠ざかる音
                                  (0.02, noise(1.25, 0.4, 500, 3800, attack=0.12), 0.75),
                                  (0.02, noise(1.25, 0.5, 90, 420, attack=0.05), 0.8),
                                  (0.0, wet(0.35, 10), 0.3)), 2.0, 0.15)]
    crackle = np.zeros(int(SR * 1.6))
    for _ in range(70):
        at = int((rng.uniform(0, 1) ** 1.7) * 1.3 * SR)
        c = noise(0.03, 0.006, lo=900)
        crackle[at:at + len(c)] += c * rng.uniform(0.2, 1) * (1 - at / len(crackle))
    s['rocket_explode'] = [finish(mix(2.0,
                                      (0, noise(0.12, 0.03, lo=700), 1.0),
                                      (0, sweep(1.4, 150, 28, 0.45, speed=0.12), 1.4),
                                      (0, noise(2.0, 0.35, 40, 1800), 1.0),
                                      (0.1, noise(1.9, 0.8, 30, 260, attack=0.08), 0.8),
                                      (0.04, crackle, 0.45)), 3.0, 0.3)]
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
                                    (0, wet(0.65, 30, 400, 1800, 0.03), 0.5)), 1.4)]
    s['forge_erupt'] = [finish(mix(0.7,
                                   (0, noise(0.18, 0.04, 300, 4000), 1.0),
                                   (0, sweep(0.4, 240, 60, 0.1), 1.0),
                                   (0.01, wet(0.6, 30, 250, 1700), 0.7),
                                   (0.05, noise(0.5, 0.2, 1800, 6000, attack=0.1), 0.25)), 2.0, 0.12)]
    s['forge_harden'] = [finish(mix(1.0,
                                    *[(i * 0.022, noise(0.025, 0.004, lo=2200), 0.5 + i * 0.07) for i in range(7)],
                                    (0.17, noise(0.08, 0.015, lo=900), 1.0),
                                    (0.17, sweep(0.35, 180, 55, 0.09), 1.0),
                                    (0.17, ring(0.8, (622, 933, 1481, 2217), 0.28), 0.55)), 1.6, 0.2)]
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
