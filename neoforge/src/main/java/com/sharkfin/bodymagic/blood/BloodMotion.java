package com.sharkfin.bodymagic.blood;

import net.minecraft.world.phys.Vec3;

/** 血の武器を作る時の形。世界(サーバー)と一人称(クライアント)で同じ形を使う */
public final class BloodMotion {
    /** 渦を巻く → 集まる → 噴き出す → 固まる */
    public static final int START = 14, GATHER = 24, ERUPT = 28, HARD = 38;

    public static final int DARK = 0, RED = 1, EDGE = 2;

    public interface Sink {
        /** toneは色(DARK・RED・EDGE) */
        void seg(Vec3 a, Vec3 b, double width, int tone);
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

    /** 武器が伸びてきた大きさ(0.2〜1) */
    public static float grow(double t) {
        return (float) (0.2 + 0.8 * smooth((t - ERUPT) / (HARD - ERUPT - 2.0)));
    }

    public static void draw(Frame f, double t, Sink sink) {
        if (t >= START && t < HARD) vortex(f, t, sink);
        if (t >= HARD - 1) burst(f, t, sink);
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
                if (last != null) sink.seg(last, at, width, s == 0 ? DARK : s == 3 ? EDGE : RED);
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
                if (last != null) sink.seg(last, at, 0.09 * fade * f.thick, ring == 0 ? RED : EDGE);
                last = at;
            }
        }
        for (int i = 0; i < 16; i++) {
            double angle = i * 2.4;
            Vec3 out = a.scale(Math.cos(angle)).add(b.scale(Math.sin(angle))).add(axis.scale((i % 5 - 2) * 0.4)).normalize();
            Vec3 from = mid.add(out.scale((0.2 + k * (1.1 + (i % 3) * 0.3)) * f.size));
            sink.seg(from, from.add(out.scale(0.45 * fade * f.size)), 0.1 * fade * f.thick, i % 4 == 0 ? EDGE : RED);
        }
    }
}
