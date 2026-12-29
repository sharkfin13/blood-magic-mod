package com.sharkfin.bodymagic.blood;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** 硬血の銃型: 固めた血の銃で、血の弾を撃つ。当たった血は起爆できる */
public final class Gun {
    private static final double RANGE = 40;
    private static final float DAMAGE = 5;
    private static final int WAIT = 6;

    /** 弾の通った跡。短い間で消える */
    private static final class Trace {
        final BloodShapes shapes = new BloodShapes();
        final ServerLevel level;
        final Vec3 from;
        final Vec3 to;
        int age;

        Trace(ServerLevel level, Vec3 from, Vec3 to) {
            this.level = level;
            this.from = from;
            this.to = to;
        }
    }

    private static final List<Trace> TRACES = new ArrayList<>();
    private static final Map<UUID, Long> NEXT = new HashMap<>();

    public static void fire(ServerPlayer p) {
        ItemStack held = p.getMainHandItem();
        if (!p.isAlive() || p.isSpectator() || Blade.of(held) != Blade.GUN) return;
        long now = p.level().getGameTime();
        if (NEXT.getOrDefault(p.getUUID(), 0L) > now) return;
        NEXT.put(p.getUUID(), now + WAIT);
        ServerLevel level = p.serverLevel();
        Vec3 eye = p.getEyePosition();
        Vec3 look = p.getLookAngle();
        Vec3 end = eye.add(look.scale(RANGE));
        BlockHitResult wall = level.clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
        if (wall.getType() != HitResult.Type.MISS) end = wall.getLocation();
        LivingEntity victim = null;
        double best = Double.MAX_VALUE;
        Vec3 at = end;
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class,
                p.getBoundingBox().expandTowards(end.subtract(eye)).inflate(1), e -> Arts.canHit(p, e))) {
            var hit = e.getBoundingBox().inflate(0.3).clip(eye, end);
            if (hit.isEmpty()) continue;
            double d = eye.distanceToSqr(hit.get());
            if (d < best) {
                best = d;
                victim = e;
                at = hit.get();
            }
        }
        float yaw = p.getYRot() * ((float) Math.PI / 180F);
        Vec3 right = new Vec3(-Math.cos(yaw), 0, -Math.sin(yaw));
        Vec3 muzzle = eye.add(look.scale(1.0)).add(right.scale(0.25)).add(0, -0.25, 0);
        TRACES.add(new Trace(level, muzzle, at));
        Arts.drops(level, muzzle, 6, 0.06);
        Arts.drops(level, at, 12, 0.15);
        Arts.sound(level, muzzle, SoundEvents.CROSSBOW_SHOOT, 1.0F, 0.6F);
        Arts.sound(level, muzzle, SoundEvents.SLIME_BLOCK_BREAK, 0.9F, 1.6F);
        if (victim != null) {
            Arts.hurt(p, victim, DAMAGE);
            Arts.mark(p, victim);
        }
        // 弾の数だけ脆くなって、撃ち切ると砕ける
        held.hurtAndBreak(1, p, EquipmentSlot.MAINHAND);
        p.swing(InteractionHand.OFF_HAND, false);
    }

    public static void register() {
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) -> TRACES.removeIf(t -> {
            if (++t.age > 4) {
                t.shapes.clear();
                return true;
            }
            Vec3 dir = t.to.subtract(t.from);
            double head = Math.min(1, t.age / 2.0);
            double tail = Math.max(0, (t.age - 1) / 3.0);
            t.shapes.begin();
            t.shapes.seg(t.level, t.from.add(dir.scale(Math.min(tail, head - 0.05))), t.from.add(dir.scale(head)), 0.09,
                    BloodRegistry.EDGE.get());
            t.shapes.end();
            return false;
        }));
        NeoForge.EVENT_BUS.addListener((ServerStoppingEvent event) -> {
            TRACES.forEach(t -> t.shapes.clear());
            TRACES.clear();
            NEXT.clear();
        });
    }
}
