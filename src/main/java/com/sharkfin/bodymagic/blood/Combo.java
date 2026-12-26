package com.sharkfin.bodymagic.blood;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;

import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.BiConsumer;

/** 血の武器の3段コンボ。サーバーと画面側で同じ数え方をする */
public final class Combo {
    /** 1回の振りの長さ(tick) */
    public static final int LENGTH = 11;
    private static final int MIN_GAP = 7;
    private static final int RESET = 25;

    public record Swing(int step, long start) {
    }

    private static final Map<LivingEntity, Swing> CLIENT = new WeakHashMap<>();
    private static final Map<LivingEntity, Swing> SERVER = new WeakHashMap<>();

    private static BiConsumer<LivingEntity, Integer> listener = (entity, step) -> {
    };

    /** 画面側で、振り始めた時の動きを受け持つ */
    public static void listen(BiConsumer<LivingEntity, Integer> onSwing) {
        listener = onSwing;
    }

    public static boolean weapon(LivingEntity entity) {
        return entity.getMainHandItem().is(BloodItems.BLADE) || entity.getMainHandItem().is(BloodItems.WHIP);
    }

    /** 腕を振った時に呼ぶ */
    public static void swing(LivingEntity entity, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND || !weapon(entity)) return;
        boolean client = entity.level().isClientSide();
        Map<LivingEntity, Swing> map = client ? CLIENT : SERVER;
        long now = entity.level().getGameTime();
        Swing last = map.get(entity);
        long gap = last == null ? RESET + 1 : now - last.start();
        if (gap >= 0 && gap < MIN_GAP) return; // 連打は今の振りを続ける
        int step = gap >= 0 && gap <= RESET ? (last.step() + 1) % 3 : 0;
        map.put(entity, new Swing(step, now));
        if (client) listener.accept(entity, step);
        if (!client && entity instanceof ServerPlayer p) {
            Slash.start(p, step, entity.getMainHandItem().is(BloodItems.WHIP));
        }
    }

    public static Swing client(LivingEntity entity) {
        return CLIENT.get(entity);
    }
}
