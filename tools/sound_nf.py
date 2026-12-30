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
    others_from_samples(s)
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


# 銃以外の音は CC0 の素材(rubberduck / independent.nu)を重ねて作る。CIが sfx-misc ブランチを MISC に取ってくる
MISC = os.environ.get('SFX_MISC', 'sfxmisc')


def smp(name, pitch=1.0, lo=None, hi=None, back=False, sec=None):
    """素材を1つ読む。頭の無音を切り、pitch で高さ(と速さ)を変える"""
    if name.startswith('sq'):
        path = f'{MISC}/squish/impsplat/impactsplat{name[2:]}.mp3.ogg'
    else:
        path = f'{MISC}/{name}.ogg'
    x, sr = sf.read(path)
    assert sr == SR, name
    loudest = np.abs(x).max()
    x = x[max(0, int(np.argmax(np.abs(x) > loudest * 0.1)) - 90):] / loudest
    if pitch != 1.0:
        x = np.interp(np.arange(0, len(x) - 1, pitch), np.arange(len(x)), x)
    if lo or hi:
        x = filt(x, lo, hi)
    if sec:
        x = x[:int(SR * sec)].copy()
    n = min(len(x) // 3, int(SR * 0.06))
    x[-n:] *= np.linspace(1, 0, n)
    return x[::-1] if back else x


def make(*parts, level=0.7, hall=0.0, drive=1.3):
    """(開始秒, 音, 大きさ) を重ねて1つの音にする"""
    sec = max(at + len(x) / SR for at, x, _ in parts) + 0.02
    out = mix(sec, *parts)
    if hall:
        out = room(out, min(1.4, sec), hall, hi=2600)
    return (finish(out, drive) / 0.70 * level).astype(np.float32)


def swish(sec, f0, f1):
    """腕や刃が空を切る音"""
    n = int(SR * sec)
    out = np.zeros(n)
    step = n // 8
    for i in range(8):
        f = f0 + (f1 - f0) * i / 7
        part = filt(rng.uniform(-1, 1, step * 2), f * 0.6, f * 1.5) * np.hanning(step * 2)
        at = i * step
        out[at:at + step * 2] += part[:n - at] * np.sin(np.pi * (i + 0.7) / 8.5)
    return out / (np.abs(out).max() + 1e-9)


def others_from_samples(s):
    def add(name, *variants):
        s[name] = list(variants)

    # 血の刃を作る
    add('blade_bite', make((0, smp('sq07'), 1.0), (0, smp('rpg/wood_02', 0.8), 0.6)))
    add('blade_flow', make((0, smp('slime/slime_09', 0.8), 0.8), (0.3, smp('slime/slime_05', 0.75), 0.7),
                           (0.65, smp('slime/slime_10', 0.85), 0.8), (0, smp('slime/bubble_02', 0.7), 0.4), level=0.55))
    add('blade_gather', make((0, smp('slime/splash_04', 0.8, back=True), 1.0),
                             (0.1, smp('slime/slime_15', 0.9, back=True), 0.7), level=0.6))
    add('blade_erupt', make((0, smp('slime/splash_07'), 0.9), (0, smp('sq01', 0.9), 0.8),
                            (0, smp('rpg/misc_02', 0.8), 0.8), level=0.75))
    add('blade_harden', make((0, smp('rpg/stones_04', 1.2), 0.6), (0.12, smp('rpg/blade_01', 0.85), 1.0),
                             (0.12, smp('rpg/metal_02', 0.9), 0.45), hall=0.25, level=0.75))
    add('blade_finish', make((0, smp('rpg/blade_03', 0.7), 0.8), (0, smp('rpg/misc_02', 0.6), 1.0), hall=0.4, level=0.6))
    add('blade_break', make((0, smp('rpg/stones_02', 1.25), 0.8), (0, smp('rpg/item_gem_03', 1.1), 0.6),
                            (0.05, smp('slime/splash_14'), 0.9), level=0.7))
    # 血の技
    add('blood_hit', make((0, smp('sq06', 1.1, sec=0.45), 1.0), (0, smp('rpg/blade_02', 0.9, sec=0.2), 0.45), level=0.65),
        make((0, smp('sq03', 1.15, sec=0.45), 1.0), (0, smp('rpg/blade_01', 1.0, sec=0.2), 0.45), level=0.65))
    add('blood_burst', make((0, smp('sq02'), 1.0), (0, smp('slime/splash_05'), 0.7), (0, smp('rpg/misc_02', 0.7), 0.8),
                            level=0.75))
    add('blood_splash', make((0, smp('slime/splash_06'), 1.0), level=0.55), make((0, smp('slime/splash_14'), 1.0), level=0.55),
        make((0, smp('slime/splash_08'), 1.0), level=0.55))
    add('blood_shoot', make((0, smp('slime/slime_07', 1.1), 1.0), (0, swish(0.22, 700, 2600), 0.6), level=0.6),
        make((0, smp('slime/slime_02', 1.2), 1.0), (0, swish(0.22, 800, 2900), 0.6), level=0.6))
    add('blood_place', make((0, smp('slime/slime_13', 0.85), 1.0), (0.04, smp('slime/splash_10', 0.8), 0.7), level=0.55))
    add('blood_explode', make((0, s['rocket_explode'][0].astype(float), 1.0), (0, smp('slime/splash_07', 0.8), 0.6),
                              (0, smp('sq05', 0.8, sec=0.9), 0.5), level=0.8))
    add('blood_switch', make((0, smp('slime/slime_06'), 1.0), level=0.45))
    add('bottle_fill', make((0, smp('slime/bubble_01', 1.2), 1.0), (0.25, smp('slime/bubble_02', 1.4), 0.8), level=0.5))
    add('heat_shoot', make((0, smp('rpg/spell_fire_01', 1.15, sec=0.6), 1.0), (0, smp('slime/slime_07'), 0.6), level=0.65))
    add('cold_shoot', make((0, smp('rpg/item_gem_01', 1.1), 0.8), (0, swish(0.25, 2200, 5200), 0.5),
                           (0, smp('slime/slime_02'), 0.5), level=0.6))
    add('boil', make((0, smp('slime/bubble_02', 0.9), 1.0), level=0.4), make((0, smp('slime/bubble_03', 1.0), 1.0), level=0.4))
    add('frost_shatter', make((0, smp('rpg/item_gem_03', 0.9), 0.8), (0, smp('rpg/stones_02', 1.4), 0.7),
                              (0.03, smp('rpg/item_gem_02', 0.8), 0.7), (0, smp('rpg/misc_02', 0.9), 0.7), level=0.75, hall=0.2))
    add('switch_cold', make((0, smp('rpg/item_gem_04', 0.9), 1.0), level=0.45))
    add('switch_heat', make((0, smp('rpg/spell_fire_07', 1.1), 1.0), level=0.45))
    # 影の技: 低く、こもった音にする
    add('shadow_rise', make((0, smp('rpg/spell_01', 0.55, hi=1800), 1.0),
                            (0, smp('rpg/creature_roar_01', 0.6, hi=500), 0.6), hall=0.45, level=0.6))
    add('shadow_stab', make((0, smp('rpg/blade_02', 0.6), 0.8), (0, smp('rpg/misc_02', 0.55), 1.0),
                            (0, smp('rpg/stones_01', 0.7, hi=2500, sec=0.5), 0.5), hall=0.35, level=0.75))
    add('shadow_growl', make((0, smp('rpg/creature_roar_02', 0.75), 1.0), (0, smp('rpg/creature_roar_01', 0.6), 0.5),
                             hall=0.3, level=0.55))
    add('shadow_bite', make((0, smp('rpg/creature_monster_03', 0.8), 0.5), (0.05, smp('sq04', 0.7, sec=0.7), 1.0),
                            (0.05, smp('rpg/wood_03', 0.55), 0.8), (0.05, smp('rpg/misc_02', 0.5), 0.9), hall=0.3, level=0.75))
    add('shadow_swallow', make((0, smp('slime/slime_16', 0.55), 1.0), (0.12, smp('slime/bubble_01', 0.55), 0.7),
                               (0, smp('rpg/creature_misc_01', 0.6), 0.5), hall=0.25, level=0.6))
    add('shadow_hit', make((0, smp('rpg/misc_02', 0.85), 1.0), (0, smp('sq07', 0.7, hi=2200), 0.5), level=0.55),
        make((0, smp('rpg/misc_02', 0.95), 1.0), (0, smp('rpg/wood_03', 0.7), 0.4), level=0.55))
    add('shadow_smash', make((0, smp('rpg/misc_02', 0.65), 1.0), (0, smp('rpg/wood_01', 0.5), 0.7),
                             (0, smp('sq03', 0.7, sec=0.4), 0.5), hall=0.2, level=0.7))
    add('shadow_step', make((0, smp('rpg/misc_02', 1.3, hi=600, sec=0.12), 1.0), level=0.3))
    add('shadow_swing', make((0, swish(0.24, 300, 1300), 1.0), level=0.4), make((0, swish(0.2, 400, 1700), 1.0), level=0.4))
    add('shadow_break', make((0, smp('rpg/stones_02', 0.65, hi=3000), 1.0), (0, smp('rpg/item_gem_03', 0.55), 0.5),
                             (0, smp('rpg/spell_02', 0.6, hi=1500), 0.4), hall=0.35, level=0.65))
    add('shadow_bind', make((0, smp('rpg/spell_02', 0.6, hi=2200, back=True), 1.0),
                            (0.3, smp('slime/slime_10', 0.5), 0.8), hall=0.4, level=0.6))
    add('shadow_bloom', make((0, smp('rpg/spell_01', 0.5, hi=1500, back=True), 1.0),
                             (0.2, smp('rpg/creature_roar_03', 0.65, hi=700), 0.8), hall=0.45, level=0.65))
    add('shadow_change', make((0, smp('rpg/spell_02', 0.75, hi=2500), 1.0), level=0.45))
    # 髪の技: 糸や布がこすれる乾いた音
    add('hair_bind', make((0, swish(0.28, 900, 3800), 0.8), (0.16, smp('rpg/chain_01', 0.55, hi=5000), 0.5),
                          (0.18, smp('rpg/wood_03', 0.6), 0.6), level=0.6))
    add('hair_whip', make((0, swish(0.3, 500, 4200), 1.0), (0.24, smp('rpg/wood_02', 1.3), 0.8), level=0.7))
    add('hair_needle', make((0, swish(0.16, 2600, 7000), 1.0), (0, smp('rpg/blade_02', 1.6, lo=1500), 0.5), level=0.55),
        make((0, swish(0.16, 3000, 7600), 1.0), (0, smp('rpg/blade_01', 1.7, lo=1500), 0.5), level=0.55))
    add('hair_hit', make((0, smp('rpg/wood_01', 0.9), 1.0), (0, smp('rpg/blade_01', 1.3, sec=0.1), 0.35), level=0.5))
    add('hair_shield', make((0, swish(0.35, 600, 2200), 0.9), (0.1, swish(0.3, 900, 2800), 0.7),
                            (0.22, smp('rpg/wood_05', 0.7), 0.5), level=0.55))
    add('hair_block', make((0, smp('rpg/wood_02', 0.65), 1.0), (0, smp('rpg/wood_01', 0.6, hi=2500), 0.6), level=0.6))
    add('hair_snap', make((0, smp('rpg/wood_01', 1.4), 1.0), (0.05, smp('rpg/wood_03', 1.6), 0.7),
                          (0.02, swish(0.2, 4000, 1200), 0.5), level=0.65))
    add('hair_switch', make((0, swish(0.22, 1200, 3000), 1.0), level=0.35))
    # 音魔法: 手拍子・指鳴らし・舌打ちは短い破裂音。大声は獣の声を高くした仮の音
    def pop(sec, lo, hi, decay):
        n = int(SR * sec)
        x = filt(rng.uniform(-1, 1, n), lo, hi) * np.exp(-np.arange(n) / (SR * decay))
        return x / (np.abs(x).max() + 1e-9)

    add('voice_clap', make((0, pop(0.12, 700, 3600, 0.014), 1.0), (0.008, pop(0.12, 900, 5000, 0.02), 0.8),
                           (0, smp('rpg/wood_02', 1.1, sec=0.12), 0.35), level=0.8, hall=0.3))
    add('voice_snap', make((0, pop(0.05, 1800, 7000, 0.004), 1.0), (0, smp('rpg/wood_02', 2.0, sec=0.06), 0.4),
                           level=0.65, hall=0.15))
    add('voice_echo', make((0, pop(0.05, 1200, 3200, 0.006), 1.0), (0.22, pop(0.05, 1200, 3000, 0.006), 0.45),
                           (0.46, pop(0.05, 1100, 2700, 0.006), 0.2), level=0.6, hall=0.35))
    add('voice_shout', make((0, smp('rpg/creature_roar_02', 1.35), 1.0), (0, smp('rpg/creature_roar_03', 1.7), 0.7),
                            (0, swish(0.5, 300, 1500), 0.6), level=0.85, hall=0.4, drive=2.0))
    add('shadow_store', make((0, smp('slime/slime_04', 0.6, hi=1800), 1.0), (0, smp('rpg/misc_02', 1.1, hi=800), 0.6), level=0.45))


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
