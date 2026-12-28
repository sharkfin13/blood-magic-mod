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
        if (t >= START && t < HARD + 5) veins(f, t, sink);
        if (t >= ERUPT - 5 && t < HARD + 8) crystals(f, t, sink);    }

    /** 手から血があふれて、刃の通り道に巻きつきながら渦を巻く */
    private static void vortex(Frame f, double t, Sink sink) {
        double head = clamp((t - START) / 10.0);
        double tail = clamp((t - ERUPT) / (double) (HARD - ERUPT));
        double thin = 1 - 0.65 * smooth((t - ERUPT) / 7.0); // 武器が見えるように、出てきたら渦は細くする // 刃が出たら、根元から吸い込まれて消える
        if (head - tail < 0.02) return;
        Vec3 axis = f.blade;
        Vec3 a = axis.cross(f.bulge).normalize();
        Vec3 b = axis.cross(a).normalize();
        int n = 18;
        for (int s = 0; s < 3; s++) {
            Vec3 last = null;
            for (int i = 0; i <= n; i++) {
                double k = tail + (head - tail) * i / n;
                double angle = k * 9 - t * 0.55 + s * Math.PI * 2 / 3;
                // 手元から膨らんで、先でまた一つにまとまる
                // 滑らかに回らず、荒々しく暴れる
                double jag = 1 + 0.12 * Math.sin(i * 2.9 + Math.floor(t * 0.7) * 1.7 + s * 2.1);
                double r = (0.34 * Math.sin(Math.PI * k) * jag + 0.03) * f.size;
                Vec3 at = f.hand.add(axis.scale(k * 1.4 * f.size))
                        .add(a.scale(Math.cos(angle) * r)).add(b.scale(Math.sin(angle) * r));
                double width = (0.065 * (1 - k * 0.6) + 0.012 * Math.sin(k * 14 - t * 1.3)) * f.thick * thin;
                if (last != null) sink.seg(last, at, width, s == 0 ? DARK : s == 2 ? EDGE : RED);
                last = at;
            }
        }
    }

    /** 手から腕の方へ、稲妻のように脈打って走る血 */
    private static void veins(Frame f, double t, Sink sink) {
        Vec3 a = f.bulge.cross(f.blade).normalize();
        Vec3 b = f.bulge.cross(a).normalize();
        double flicker = Math.floor(t * 0.8);
        // 腕を走る血は、全体を大きくしても腕の大きさのまま
        double size = Math.min(1.0, f.size);
        double thick = Math.min(1.2, f.thick);
        for (int s = 0; s < 4; s++) {
            Vec3 last = f.hand;
            for (int i = 1; i <= 6; i++) {
                double k = i / 6.0;
                double angle = s * Math.PI / 2 + k * 3 + Math.sin(flicker + s + i * 2.3) * 1.2;
                double r = (0.07 + 0.11 * Math.sin(i * 1.9 + flicker * 2 + s)) * size;
                Vec3 at = f.hand.add(f.bulge.scale(-k * 0.42 * size))
                        .add(a.scale(Math.cos(angle) * r)).add(b.scale(Math.sin(angle) * r));
                sink.seg(last, at, 0.055 * (1 - k * 0.6) * thick * (1 - 0.6 * smooth((t - ERUPT) / 6.0)), i % 2 == 0 ? RED : DARK);
                last = at;
            }
        }
    }

    /** 刃のまわりに結晶のような血のトゲが生え、固まった瞬間に砕けて飛ぶ */
    private static void crystals(Frame f, double t, Sink sink) {
        Vec3 a = f.blade.cross(f.bulge).normalize();
        Vec3 b = f.blade.cross(a).normalize();
        double grow = smooth((t - ERUPT + 5) / (HARD - ERUPT + 2.0));
        double fly = clamp((t - HARD) / 8.0);
        for (int i = 0; i < 11; i++) {
            double k = 0.12 + i * 0.095;
            double angle = i * 2.4;
            Vec3 out = a.scale(Math.cos(angle)).add(b.scale(Math.sin(angle))).add(f.blade.scale(0.55)).normalize();
            double length = (0.14 + 0.18 * ((i * 7) % 5) / 4.0) * f.size * grow * (1 - fly * 0.7);
            Vec3 root = f.hand.add(f.blade.scale(k * 1.25 * f.size * grow)).add(out.scale(fly * 1.9 * f.size));
            // 根元が太く、先が尖る
            for (int j = 0; j < 3; j++) {
                sink.seg(root.add(out.scale(length * j / 3)), root.add(out.scale(length * (j + 1) / 3)),
                        (0.075 - 0.03 * j) * f.thick * (1 - fly * 0.6), j == 2 ? EDGE : i % 2 == 0 ? DARK : RED);
            }
        }
    }

    /** 固まる瞬間、刃のまわりに血の輪と破片が弾ける */
    private static void burst(Frame f, double t, Sink sink) {
        double k = clamp((t - HARD + 1) / 8.0);
        double fade = 1 - k;
        if (fade <= 0.3) return; // 薄くなった輪が針金みたいに残らないように、早めに消す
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
