package com.sharkfin.bodymagic.blood;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** 硬血の銃型: 固めた血の銃で、血の弾を撃つ。当たった血は起爆できる */
public final class Gun {
    /** 銃ごとの数字。弾の数、1発の威力、次に撃てるまで、届く距離、ばらつき、貫く人数、銃口の遠さ、弾の太さ */
    private record Kind(int pellets, float damage, int delay, double range, double spread, int pierce, double muzzle,
                        double width) {
    }

    private static Kind kind(Blade gun) {
        return switch (gun) {
            case RIFLE -> new Kind(1, 12, 20, 64, 0, 3, 1.6, 0.14);
            case SHOTGUN -> new Kind(8, 2, 18, 16, 0.09, 1, 1.4, 0.05);
            case DUAL -> new Kind(1, 3, 3, 32, 0.015, 1, 1.0, 0.07);
            default -> new Kind(1, 5, 6, 40, 0, 1, 1.0, 0.09);
        };
    }

    /** 次に撃てるまでのtick。画面側の反動も同じ間隔にする */
    public static int wait(Blade gun) {
        return kind(gun).delay;
    }

    /** 手に持っている銃。二丁拳銃は右が砕けても左で撃てる。なければnull */
    public static Blade held(Player p) {
        Blade main = Blade.of(p.getMainHandItem());
        if (main != null && main.isGun()) return main;
        return p.getMainHandItem().isEmpty() && Blade.of(p.getOffhandItem()) == Blade.DUAL ? Blade.DUAL : null;
    }

    /** 弾の通った跡と、銃口と当たった所の閃光。短い間で消える */
    private static final class Trace {
        final BloodShapes shapes = new BloodShapes();
        final ServerLevel level;
        final Vec3 from;
        final List<Vec3> ends = new ArrayList<>();
        final List<Vec3> hits = new ArrayList<>();
        final double width;
        int age;

        Trace(ServerLevel level, Vec3 from, double width) {
            this.level = level;
            this.from = from;
            this.width = width;
        }
    }

    private static final List<Trace> TRACES = new ArrayList<>();
    private static final Map<UUID, Long> NEXT = new HashMap<>();
    /** 二丁拳銃は右と左を交互に撃つ */
    private static final Map<UUID, Boolean> LEFT = new HashMap<>();

    public static void fire(ServerPlayer p) {
        Blade gun = held(p);
        if (!p.isAlive() || p.isSpectator() || gun == null) return;
        Kind k = kind(gun);
        long now = p.level().getGameTime();
        if (NEXT.getOrDefault(p.getUUID(), 0L) > now) return;
        NEXT.put(p.getUUID(), now + k.delay);
        boolean left = false;
        if (gun == Blade.DUAL) {
            left = !LEFT.getOrDefault(p.getUUID(), true);
            if (Blade.of(p.getOffhandItem()) != Blade.DUAL) left = false;
            if (p.getMainHandItem().isEmpty()) left = true;
            LEFT.put(p.getUUID(), left);
        }
        ServerLevel level = p.serverLevel();
        var random = level.getRandom();
        Vec3 eye = p.getEyePosition();
        Vec3 look = p.getLookAngle();
        float yaw = p.getYRot() * ((float) Math.PI / 180F);
        Vec3 right = new Vec3(-Math.cos(yaw), 0, -Math.sin(yaw));
        Vec3 muzzle = eye.add(look.scale(k.muzzle)).add(right.scale(left ? -0.25 : 0.25)).add(0, -0.25, 0);
        Trace trace = new Trace(level, muzzle, k.width);
        Map<LivingEntity, Float> damage = new HashMap<>();
        for (int i = 0; i < k.pellets; i++) {
            Vec3 dir = look.add(random.nextGaussian() * k.spread * 0.6, random.nextGaussian() * k.spread * 0.6,
                    random.nextGaussian() * k.spread * 0.6).normalize();
            Vec3 end = eye.add(dir.scale(k.range));
            BlockHitResult wall = level.clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
            boolean onWall = wall.getType() != HitResult.Type.MISS;
            if (onWall) end = wall.getLocation();
            record Hit(LivingEntity e, Vec3 at, double distance) {
            }
            List<Hit> found = new ArrayList<>();
            for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class,
                    p.getBoundingBox().expandTowards(end.subtract(eye)).inflate(1), e -> Arts.canHit(p, e))) {
                var hit = e.getBoundingBox().inflate(0.3).clip(eye, end);
                if (hit.isPresent()) found.add(new Hit(e, hit.get(), eye.distanceToSqr(hit.get())));
            }
            found.sort(Comparator.comparingDouble(Hit::distance));
            int through = Math.min(k.pierce, found.size());
            for (int n = 0; n < through; n++) {
                damage.merge(found.get(n).e, k.damage, Float::sum);
                trace.hits.add(found.get(n).at);
            }
            // 貫ききれなかった所で弾は止まる
            if (through >= k.pierce && through > 0) end = found.get(through - 1).at;
            else if (onWall) trace.hits.add(end);
            trace.ends.add(end);
        }
        damage.forEach((victim, amount) -> {
            Arts.hurt(p, victim, amount);
            Arts.mark(p, victim);
        });
        TRACES.add(trace);
        switch (gun) {
            case RIFLE -> {
                Arts.sound(level, muzzle, SoundEvents.FIREWORK_ROCKET_LARGE_BLAST, 1.6F, 0.7F);
                Arts.sound(level, muzzle, SoundEvents.CROSSBOW_SHOOT, 1.4F, 0.5F);
                Arts.sound(level, muzzle, SoundEvents.TRIDENT_THROW.value(), 1.0F, 0.6F);
            }
            case SHOTGUN -> {
                Arts.sound(level, muzzle, SoundEvents.GENERIC_EXPLODE.value(), 0.8F, 1.5F);
                Arts.sound(level, muzzle, SoundEvents.FIREWORK_ROCKET_BLAST, 1.6F, 0.6F);
                Arts.sound(level, muzzle, SoundEvents.SLIME_BLOCK_BREAK, 1.2F, 0.6F);
            }
            default -> {
                Arts.sound(level, muzzle, SoundEvents.FIREWORK_ROCKET_BLAST, 1.1F, gun == Blade.DUAL ? 1.4F : 1.0F);
                Arts.sound(level, muzzle, SoundEvents.CROSSBOW_SHOOT, 0.9F, 0.9F);
            }
        }
        // 弾の数だけ脆くなって、撃ち切ると砕ける
        EquipmentSlot slot = left ? EquipmentSlot.OFFHAND : EquipmentSlot.MAINHAND;
        p.getItemBySlot(slot).hurtAndBreak(1, p, slot);
    }

    /** 放射状に飛び出す短い光の筋 */
    private static void flash(Trace t, Vec3 at, Vec3 forward, double size) {
        Vec3 a = forward.cross(new Vec3(0, 1, 0));
        if (a.lengthSqr() < 0.001) a = new Vec3(1, 0, 0);
        a = a.normalize();
        Vec3 b = a.cross(forward).normalize();
        for (int i = 0; i < 5; i++) {
            double angle = i * Math.PI * 0.4 + 0.5;
            Vec3 out = a.scale(Math.cos(angle)).add(b.scale(Math.sin(angle)));
            t.shapes.seg(t.level, at, at.add(out.scale(size * (i % 2 == 0 ? 1 : 0.6))).add(forward.scale(size * 0.5)),
                    size * 0.2, BloodRegistry.EDGE.get());
        }
        t.shapes.seg(t.level, at, at.add(forward.scale(size * 1.6)), size * 0.3, BloodRegistry.EDGE.get());
    }

    public static void register() {
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) -> TRACES.removeIf(t -> {
            if (++t.age > 4) {
                t.shapes.clear();
                return true;
            }
            t.shapes.begin();
            double head = Math.min(1, t.age / 2.0);
            double tail = Math.max(0, (t.age - 1) / 3.0);
            for (Vec3 end : t.ends) {
                Vec3 dir = end.subtract(t.from);
                t.shapes.seg(t.level, t.from.add(dir.scale(Math.min(tail, head - 0.05))), t.from.add(dir.scale(head)),
                        t.width, BloodRegistry.EDGE.get());
            }
            if (t.age <= 2 && !t.ends.isEmpty()) {
                flash(t, t.from, t.ends.get(0).subtract(t.from).normalize(), t.ends.size() > 1 ? 0.16 : 0.06 + t.width * 0.6);
            }
            if (t.age >= 2) {
                for (Vec3 hit : t.hits) flash(t, hit, t.from.subtract(hit).normalize(), 0.12 + t.width);
            }
            t.shapes.end();
            return false;
        }));
        NeoForge.EVENT_BUS.addListener((ServerStoppingEvent event) -> {
            TRACES.forEach(t -> t.shapes.clear());
            TRACES.clear();
            NEXT.clear();
            LEFT.clear();
        });
    }
}
