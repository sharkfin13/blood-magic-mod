package com.sharkfin.bodymagic.client;

import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;

import java.util.HashMap;
import java.util.Map;

/** 手を噛んで武器を作る動きの時間と、姿勢の強さ */
public final class ForgeAnim {
    private static final float LENGTH = 46;
    private static final Map<Integer, Long> STARTS = new HashMap<>();

    private static final Map<Integer, Integer> BLADES = new HashMap<>();

    /** 作っている型の番号 */
    public static int blade(int entityId) {
        return BLADES.getOrDefault(entityId, 0);
    }

    public static void start(int entityId, int blade) {
        Minecraft mc = Minecraft.getInstance();
        BLADES.put(entityId, blade);
        if (mc.level != null) STARTS.put(entityId, mc.level.getGameTime());
    }

    /** 始まってからのtick。動いていなければ -1 */
    public static float time(int entityId) {
        Long start = STARTS.get(entityId);
        Minecraft mc = Minecraft.getInstance();
        if (start == null || mc.level == null) return -1;
        float t = mc.level.getGameTime() - start + mc.getTimer().getGameTimeDeltaPartialTick(false);
        if (t < 0 || t > LENGTH + 6) {
            STARTS.remove(entityId);
            return -1;
        }
        return t;
    }

    private static float ease(float t, float from, float to) {
        float k = Mth.clamp((t - from) / (to - from), 0, 1);
        return k * k * (3 - 2 * k);
    }

    /** 手が口元にある強さ */
    public static float bite(float t) {
        return ease(t, 0, 10) * (1 - ease(t, 18, 22));
    }

    /** 手を前に突き出している強さ */
    public static float reach(float t) {
        return ease(t, 18, 23) * (1 - ease(t, 46, 52));
    }

    /** 噛んだ手を外へ振り抜く強さ */
    public static float swing(float t) {
        return ease(t, 18, 21) * (1 - ease(t, 24, 28));
    }

    /** 刃を噴き出す瞬間に突き出す強さ */
    public static float thrust(float t) {
        return ease(t, 27, 30) * (1 - ease(t, 34, 42));
    }

    /** 噛んでいる間と、血を固めている間の震え */
    public static float shake(float t) {
        if (t > 11 && t < 18) return Mth.sin(t * 2.8F) * 0.09F;
        if (t > 30 && t < 39) return Mth.sin(t * 3.4F) * 0.05F * ease(t, 30, 38);
        return 0;
    }
}
