package com.sharkfin.bodymagic.blood;

import net.minecraft.world.phys.Vec3;

/** 血の武器を作る時の形。世界(サーバー)と一人称(クライアント)で同じ形を使う */
public final class BloodMotion {
    /** 渦を巻く → 集まる → 噴き出す → 固まる */
    public static final int START = 14, GATHER = 24, ERUPT = 28, HARD = 38;

    public static final int DARK = 0, RED = 1, EDGE = 2;

    public interface Sink {
        /** weaponは武器側の部品、toneは色(DARK・RED・EDGE) */
        void seg(boolean weapon, Vec3 a, Vec3 b, double width, int tone);
    }

    /**
     * 形を置く場所。handは手、bladeは刃の向き、acrossは横の向き、bulgeは前の向き。
     * sizeは全体の大きさ、thickは太さの倍率
     */
    public record Frame(Vec3 hand, Vec3 blade, Vec3 across, Vec3 bulge, double size, double thick) {
    }

    private static double clamp(double k) {
        return Math.max(0, Math.min(1, k));
    }

    private static double smooth(double k) {
        k = clamp(k);
        return k * k * (3 - 2 * k);
    }

    /** 行き過ぎてから戻る。勢いを出す */
    private static double snap(double k) {
        k = clamp(k) - 1;
        return 1 + k * k * (2.9 * k + 1.9);
    }

    public static void draw(Frame f, boolean blade, double t, Sink sink) {
        if (t >= START && t < HARD) vortex(f, t, sink);
        if (t >= HARD - 1) burst(f, t, sink);
        if (t >= ERUPT) {
            if (blade) blade(f, t, sink);
            else whip(f, t, sink);
        }
    }

    /** 手から血があふれて、刃の通り道に巻きつきながら渦を巻く */
    private static void vortex(Frame f, double t, Sink sink) {
        double head = clamp((t - START) / 10.0);
        double tail = clamp((t - 30) / 8.0); // 刃が出たら、根元から吸い込まれて消える
        if (head - tail < 0.02) return;
        Vec3 axis = f.blade;
        Vec3 a = axis.cross(f.bulge).normalize();
        Vec3 b = axis.cross(a).normalize();
        int n = 18;
        for (int s = 0; s < 5; s++) {
            Vec3 last = null;
            for (int i = 0; i <= n; i++) {
                double k = tail + (head - tail) * i / n;
                double angle = k * 9 - t * 0.55 + s * Math.PI * 2 / 5;
                // 手元から膨らんで、先でまた一つにまとまる
                double r = (0.65 * Math.sin(Math.PI * k) + 0.03) * f.size;
                Vec3 at = f.hand.add(axis.scale(k * 1.4 * f.size))
                        .add(a.scale(Math.cos(angle) * r)).add(b.scale(Math.sin(angle) * r));
                double width = (0.11 * (1 - k * 0.55) + 0.022 * Math.sin(k * 14 - t * 1.3)) * f.thick;
                if (last != null) sink.seg(false, last, at, width, s == 0 ? DARK : s == 3 ? EDGE : RED);
                last = at;
            }
        }
    }

    /** 固まる瞬間、刃のまわりに血の輪と破片が弾ける */
    private static void burst(Frame f, double t, Sink sink) {
        double k = clamp((t - HARD + 1) / 8.0);
        double fade = 1 - k;
        if (fade <= 0.02) return;
        Vec3 axis = f.blade;
        Vec3 a = axis.cross(f.bulge).normalize();
        Vec3 b = axis.cross(a).normalize();
        Vec3 mid = f.hand.add(axis.scale(0.75 * f.size));
        for (int ring = 0; ring < 2; ring++) {
            Vec3 center = f.hand.add(axis.scale((0.4 + ring * 0.7) * f.size));
            double r = (0.2 + (1.0 - ring * 0.3) * k) * f.size;
            Vec3 last = null;
            for (int i = 0; i <= 18; i++) {
                double angle = Math.PI * 2 * i / 18;
                Vec3 at = center.add(a.scale(Math.cos(angle) * r)).add(b.scale(Math.sin(angle) * r));
                if (last != null) sink.seg(false, last, at, 0.09 * fade * f.thick, ring == 0 ? RED : EDGE);
                last = at;
            }
        }
        for (int i = 0; i < 16; i++) {
            double angle = i * 2.4;
            Vec3 out = a.scale(Math.cos(angle)).add(b.scale(Math.sin(angle))).add(axis.scale((i % 5 - 2) * 0.4)).normalize();
            Vec3 from = mid.add(out.scale((0.2 + k * (1.1 + (i % 3) * 0.3)) * f.size));
            sink.seg(false, from, from.add(out.scale(0.45 * fade * f.size)), 0.1 * fade * f.thick, i % 4 == 0 ? EDGE : RED);
        }
    }

    private static void blade(Frame f, double t, Sink sink) {
        double length = 1.5 * f.size * snap((t - ERUPT) / 5.0);
        Vec3 dir = f.blade;
        Vec3 side = dir.cross(f.bulge).normalize();
        double guard = 0.3 * f.size * smooth((t - ERUPT) / 3.0);
        sink.seg(true, f.hand.subtract(dir.scale(0.3 * f.size)), f.hand, 0.08 * f.thick, DARK);
        // 鍔は刃の側へ反り返る
        sink.seg(true, f.hand, f.hand.add(side.scale(guard)).add(dir.scale(guard * 0.55)), 0.065 * f.thick, DARK);
        sink.seg(true, f.hand, f.hand.subtract(side.scale(guard)).add(dir.scale(guard * 0.55)), 0.065 * f.thick, DARK);
        for (int i = 0; i < 10; i++) {
            Vec3 from = f.hand.add(dir.scale(length * i / 10.0));
            Vec3 to = f.hand.add(dir.scale(length * (i + 1) / 10.0));
            double width = 0.12 * f.thick * (i < 7 ? 1 - i * 0.04 : (10 - i) * 0.22);
            double ripple = t < HARD ? 0.025 * f.thick * Math.sin(i * 2 - t * 1.8) : 0;
            sink.seg(true, from, to, width + ripple, DARK);
            // 両側の明るい刃先
            for (int s = -1; s <= 1; s += 2) {
                sink.seg(true, from.add(side.scale(s * width * 0.68)), to.add(side.scale(s * width * 0.55)), width * 0.3, EDGE);
            }
        }
        // 噴き出した勢いのとげ。固まる前に刃へ吸い込まれる
        double spike = snap((t - ERUPT - 1) / 3.0) * (1 - smooth((t - 33) / 5.0));
        for (int i = 0; i < 6 && spike > 0.03; i++) {
            Vec3 from = f.hand.add(dir.scale(length * (0.16 + i * 0.13)));
            Vec3 out = side.scale(i % 2 == 0 ? 1 : -1).add(dir.scale(0.8)).normalize()
                    .scale((0.42 - i * 0.035) * f.size * spike);
            Vec3 mid = from.add(out.scale(0.55));
            sink.seg(true, from, mid, 0.055 * f.thick, DARK);
            sink.seg(true, mid, from.add(out), 0.028 * f.thick, EDGE);
        }
    }

    private static void whip(Frame f, double t, Sink sink) {
        double length = 2.1 * f.size * snap((t - ERUPT) / 6.0);
        Vec3 dir = f.blade;
        Vec3 a = dir.cross(f.across).normalize();
        // 打ち出した波が先へ走って、しなりながら落ち着く
        double force = 1 - smooth((t - 33) / 9.0) * 0.75;
        sink.seg(true, f.hand.subtract(dir.scale(0.28 * f.size)), f.hand, 0.11 * f.thick, DARK);
        Vec3 last = f.hand;
        for (int i = 1; i <= 22; i++) {
            double k = i / 22.0;
            double wave = Math.sin(k * 8 - (t - ERUPT) * 1.3) * 0.45 * f.size * force * Math.sin(Math.PI * k * 0.9);
            Vec3 at = f.hand.add(dir.scale(length * k)).add(a.scale(wave))
                    .add(f.across.scale(Math.cos(k * 8 - (t - ERUPT) * 1.3) * 0.22 * f.size * force * k));
            sink.seg(true, last, at, 0.11 * f.thick * (1 - k * 0.7), i % 4 == 0 ? EDGE : RED);
            last = at;
        }
    }
}
