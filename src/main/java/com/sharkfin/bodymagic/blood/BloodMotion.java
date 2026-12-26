package com.sharkfin.bodymagic.blood;

import net.minecraft.world.phys.Vec3;

/** 血の武器を作る時の形。世界(サーバー)と一人称(クライアント)で同じ形を使う */
public final class BloodMotion {
    /** 振り抜く → 吸い込む → 噴き出す → 固まる */
    public static final int SWING = 18, GATHER = 24, ERUPT = 28, HARD = 38;

    public static final int DARK = 0, RED = 1, EDGE = 2;

    public interface Sink {
        /** weaponは武器側の部品、toneは色(DARK・RED・EDGE) */
        void seg(boolean weapon, Vec3 a, Vec3 b, double width, int tone);
    }

    /**
     * 形を置く場所。handは手、bladeは刃の向き、acrossは振り抜く向き、bulgeは弧のふくらむ向き、
     * centerは弧の中心。sizeは全体の大きさ、thickは太さの倍率
     */
    public record Frame(Vec3 hand, Vec3 blade, Vec3 across, Vec3 bulge, Vec3 center, double size, double thick) {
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
        if (t >= SWING && t < ERUPT + 2) crescent(f, t, sink);
        if (t >= ERUPT) {
            if (blade) blade(f, t, sink);
            else whip(f, t, sink);
        }
    }

    /** 振り抜いた血の三日月。そのあと手に吸い込まれる */
    private static void crescent(Frame f, double t, Sink sink) {
        double head = smooth((t - SWING) / 4.0);
        double pull = smooth((t - GATHER) / 5.0);
        if (head <= 0.02) return;
        Vec3 up = f.across.cross(f.bulge).normalize();
        // 薄い帯に見えるように、細い線を3本並べる(内側は暗く、外の縁は明るい)
        double[] offset = {-0.13, 0, 0.09};
        double[] thickness = {0.09, 0.11, 0.035};
        int[] tone = {DARK, RED, EDGE};
        Vec3[] last = new Vec3[3];
        int n = 18;
        for (int i = 0; i <= n; i++) {
            double k = head * i / n;
            Vec3 at = f.center.add(f.across.scale((k - 0.5) * 2 * f.size))
                    .add(f.bulge.scale(Math.sin(Math.PI * k) * 0.7 * f.size));
            Vec3 in = f.hand.add(f.blade.scale(k * 0.3 * f.size));
            double twist = pull * (1 - pull) * f.size;
            at = at.lerp(in, pull).add(up.scale(Math.sin(k * 14 + t) * twist * 0.8))
                    .add(f.across.scale(Math.cos(k * 14 + t) * twist * 0.8));
            // 真ん中が太くて両端がとがる
            double taper = Math.sin(Math.PI * clamp(i / (double) n * 0.94 + 0.03));
            double keep = (1 - pull * 0.55) * (1 - smooth((t - ERUPT) / 2.0));
            for (int s = 0; s < 3; s++) {
                Vec3 point = at.add(f.bulge.scale(offset[s] * taper * f.size * keep));
                if (last[s] != null) sink.seg(false, last[s], point, thickness[s] * taper * f.thick * keep, tone[s]);
                last[s] = point;
            }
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
