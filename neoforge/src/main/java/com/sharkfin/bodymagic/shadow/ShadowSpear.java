package com.sharkfin.bodymagic.shadow;

import com.sharkfin.bodymagic.blood.BloodShapes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

/** 影の槍。影が地面を走り、とげになって突き上がる */
final class ShadowSpear {
    static final int COST = 30;
    static final int WAIT = 100;
    private static final int RISE = 3;
    private static final int STAY = 10;
    private static final int SINK = 4;
    private static final List<ShadowSpear> LIVE = new ArrayList<>();

    private record Spike(Vec3 base, Vec3 lean, double height, double width, int delay) {
    }

    private final BloodShapes shapes = new BloodShapes();
    private final List<Spike> spikes = new ArrayList<>();
    private final ServerPlayer owner;
    private final ServerLevel level;
    private final LivingEntity aimed;
    private final Vec3 center;
    private final float damage;
    private final int hit;
    private final int life;
    private int age;

    private ShadowSpear(ServerPlayer owner, LivingEntity aimed, Vec3 center, boolean dark) {
        this.owner = owner;
        this.level = owner.serverLevel();
        this.aimed = aimed;
        this.center = center;
        this.damage = dark ? 12 : 6;
        Random random = new Random();
        int delay = 0;
        if (dark) {
            // 足元から相手まで、小さいとげが走る
            Vec3 from = owner.position();
            double far = center.subtract(from).horizontalDistance();
            for (double d = 1.4; d < far - 1; d += 1.2) {
                Vec3 at = ground(from.lerp(center, d / far));
                Vec3 lean = center.subtract(from).multiply(1, 0, 1).normalize().scale(0.35);
                spikes.add(new Spike(at, lean, 0.7 + random.nextDouble() * 0.35, 0.28, delay++));
            }
        }
        hit = delay + 2;
        spikes.add(new Spike(center, Vec3.ZERO, dark ? 2.8 : 2.0, 0.55, delay));
        if (dark) {
            for (int i = 0; i < 6; i++) {
                double a = i * Math.PI / 3 + random.nextDouble() * 0.4;
                Vec3 out = new Vec3(Math.cos(a), 0, Math.sin(a));
                spikes.add(new Spike(ground(center.add(out.scale(0.85))), out.scale(0.55),
                        1.2 + random.nextDouble() * 0.6, 0.32, delay + 1));
            }
        }
        life = delay + 1 + RISE + STAY + SINK;
    }

    /** 影を貸している時間を返す */
    static int cast(ServerPlayer owner, LivingEntity aimed, Vec3 center, boolean dark) {
        ShadowSpear spear = new ShadowSpear(owner, aimed, center, dark);
        LIVE.add(spear);
        spear.sound(owner.position(), SoundEvents.SCULK_BLOCK_SPREAD, 1.6F, 0.6F);
        return spear.life;
    }

    static void tick() {
        for (Iterator<ShadowSpear> it = LIVE.iterator(); it.hasNext(); ) {
            ShadowSpear spear = it.next();
            if (!spear.step()) {
                spear.shapes.clear();
                it.remove();
            }
        }
    }

    static void clearAll() {
        LIVE.forEach(s -> s.shapes.clear());
        LIVE.clear();
    }

    private Vec3 ground(Vec3 at) {
        BlockHitResult found = level.clip(new ClipContext(at.add(0, 1.2, 0), at.add(0, -4, 0),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, owner));
        return found.getType() == HitResult.Type.MISS ? at : found.getLocation();
    }

    private boolean step() {
        if (++age > life) return false;
        shapes.begin();
        for (Spike s : spikes) {
            int t = age - s.delay;
            if (t <= 0) continue;
            double up = t <= RISE ? t / (double) RISE : t <= RISE + STAY ? 1 : 1 - (t - RISE - STAY) / (double) SINK;
            if (up <= 0) continue;
            if (t == 1) ShadowShards.burst(level, s.base.add(0, 0.15, 0), s.height > 1.5 ? 16 : 5);
            Vec3 tip = s.base.add(s.lean.add(0, 1, 0).normalize().scale(s.height * up));
            shapes.seg(level, s.base, tip, s.width, ShadowRegistry.SPIKE.get());
            // 暗い所でも形が分かるように、両側に紫の筋
            for (int side = -1; side <= 1; side += 2) {
                shapes.seg(level, s.base.add(s.width * 0.42 * side, 0.02, 0), tip, 0.035, ShadowRegistry.RIM.get());
            }
            shapes.flatMark(level, s.base.add(0, 0.012 + s.delay * 0.0003, 0), s.width * 2.6, s.delay, ShadowRegistry.BLOB.get());
        }
        shapes.end();
        if (age == hit) strike();
        return true;
    }

    private void strike() {
        sound(center, SoundEvents.SCULK_SHRIEKER_BREAK, 1.6F, 0.6F);
        sound(center, SoundEvents.TRIDENT_HIT, 1.2F, 0.6F);
        AABB area = new AABB(center, center).inflate(1.8, 2.0, 1.8);
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, area)) {
            if (e == owner || !e.isAlive()) continue;
            // 狙った相手と敵だけに当てる。味方やペットは傷つけない
            if (e != aimed && !(e instanceof Enemy) && !(e instanceof Mob mob && mob.getTarget() == owner)) continue;
            e.invulnerableTime = 0;
            if (e.hurt(level.damageSources().indirectMagic(owner, owner), damage)) {
                e.setDeltaMovement(e.getDeltaMovement().add(0, 0.6, 0));
                e.hurtMarked = true;
            }
        }
    }

    private void sound(Vec3 at, net.minecraft.sounds.SoundEvent event, float volume, float pitch) {
        level.playSound(null, at.x, at.y, at.z, event, SoundSource.PLAYERS, volume, pitch);
    }
}
