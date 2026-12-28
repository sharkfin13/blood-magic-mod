package com.sharkfin.bodymagic.shadow;

import com.sharkfin.bodymagic.blood.BloodShapes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.Item;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/** 影分身。影が立ち上がって人の形になり、敵を引きつける */
final class ShadowClone {
    private static final int LIFE = 160;
    private static final int HITS = 5;
    private static final double SPEED = 0.18;

    final BloodShapes shapes = new BloodShapes();
    final Set<UUID> lured = new HashSet<>();
    final ServerLevel level;
    Vec3 pos;
    private final Vec3 anchor;
    private Vec3 side;
    private Vec3 front;
    private float yaw;
    private double phase;
    private double swing;
    private int struck = -100;
    private int age;
    private int hits;

    ShadowClone(ServerPlayer owner) {
        level = owner.serverLevel();
        face((float) Math.toRadians(owner.getYRot()));
        pos = place(owner);
        anchor = pos;
    }

    private void face(float value) {
        yaw = value;
        side = new Vec3(Math.cos(yaw), 0, Math.sin(yaw));
        front = new Vec3(-Math.sin(yaw), 0, Math.cos(yaw));
    }

    /** 自分と重なると、体がはみ出してちらつく。前、左右の順に空いている所を探す */
    private Vec3 place(ServerPlayer owner) {
        for (Vec3 offset : new Vec3[]{front.scale(1.6), side.scale(1.4), side.scale(-1.4), front.scale(-1.4)}) {
            Vec3 at = owner.position().add(offset);
            if (level.noCollision(owner.getBoundingBox().move(offset))) return at;
        }
        return owner.position();
    }

    /** 消える時は true */
    boolean tick(ServerPlayer owner) {
        if (++age > LIFE || hits >= HITS || owner.level() != level) return true;
        walk(owner);
        draw();
        for (Mob mob : level.getEntitiesOfClass(Mob.class, new AABB(pos, pos).inflate(12, 5, 12))) {
            if (!(mob instanceof Enemy) && mob.getTarget() != owner) continue;
            lured.add(mob.getUUID());
            mob.setTarget(null);
            mob.getLookControl().setLookAt(pos.x, pos.y + 1.5, pos.z);
            if (age % 10 == 1) mob.getNavigation().moveTo(pos.x, pos.y, pos.z, 1.0);
            if (age % 20 == 0 && mob.position().distanceToSqr(pos) < 3.2) {
                mob.swing(InteractionHand.MAIN_HAND);
                hits++;
                struck = age;
                ShadowShards.burst(level, pos.add(0, 1.1, 0), 8);
                level.playSound(null, pos.x, pos.y, pos.z, SoundEvents.SCULK_BLOCK_HIT, SoundSource.PLAYERS, 1.2F, 0.7F);
            }
        }
        return false;
    }

    /** 立ち上がったら、一番近い敵へ歩いていく。敵がいなければ少し前へ歩いて止まる */
    private void walk(ServerPlayer owner) {
        if (age <= 8) return;
        Mob nearest = null;
        for (Mob mob : level.getEntitiesOfClass(Mob.class, new AABB(pos, pos).inflate(12, 4, 12))) {
            if (!mob.isAlive() || !(mob instanceof Enemy) && mob.getTarget() != owner) continue;
            if (nearest == null || mob.position().distanceToSqr(pos) < nearest.position().distanceToSqr(pos)) nearest = mob;
        }
        boolean go = age < 48;
        if (nearest != null) {
            Vec3 to = nearest.position().subtract(pos);
            if (to.horizontalDistanceSqr() > 0.01) face((float) Math.atan2(-to.x, to.z));
            go = to.horizontalDistance() > 1.3;
        }
        boolean moved = false;
        if (go) {
            Vec3 next = pos.add(front.scale(SPEED));
            // 1段までは上り、壁は通らない
            if (open(next)) {
                pos = next;
                moved = true;
            } else if (open(next.add(0, 1, 0))) {
                pos = next.add(0, 1, 0);
                moved = true;
            }
        }
        if (open(pos.add(0, -0.25, 0))) pos = pos.add(0, -0.25, 0);
        if (moved) {
            phase += 0.55;
            swing = Math.sin(phase) * 0.34;
        } else {
            swing *= 0.6;
        }
    }

    private boolean open(Vec3 at) {
        return level.noCollision(new AABB(at.x - 0.28, at.y, at.z - 0.28, at.x + 0.28, at.y + 1.9, at.z + 0.28));
    }

    /** 足元から人の形に立ち上がり、手足を振って歩く */
    private void draw() {
        double rise = Math.min(1, age / 8.0);
        shapes.begin();
        shapes.mark(level, anchor, pos.add(0, 0.03, 0), 1.3, ShadowRegistry.BLOB.get());
        boolean punch = age - struck < 6;
        for (int s = -1; s <= 1; s += 2) {
            double step = swing * s;
            double lift = Math.max(0, Math.cos(phase) * s) * Math.abs(swing) * 0.3;
            limb(point(0.13 * s, 0.76, 0, rise), point(0.13 * s, lift, step, rise), 0.21, 0.21);
            Vec3 hand = punch && s > 0 ? point(0.24, 1.32, 0.68, rise) : point(0.37 * s, 0.76, -step * 0.8, rise);
            limb(point(0.32 * s, 1.44, 0, rise), hand, 0.17, 0.17);
        }
        limb(point(0, 0.72, 0, rise), point(0, 1.48, 0, rise), 0.46, 0.27);
        limb(point(0, 1.48, 0, rise), point(0, 1.94, 0, rise), 0.46, 0.46);
        if (rise >= 1) {
            for (int s = -1; s <= 1; s += 2) {
                limb(point(0.07 * s, 1.72, 0.235, rise), point(0.16 * s, 1.72, 0.235, rise), 0.035, 0.035,
                        ShadowRegistry.RIM.get());
            }
        }
        shapes.end();
    }

    /** 体の向きに合わせた場所。右がx、上がy、前がz */
    private Vec3 point(double x, double y, double z, double rise) {
        return pos.add(side.scale(x)).add(front.scale(z)).add(0, y * rise, 0);
    }

    private void limb(Vec3 from, Vec3 to, double width, double depth) {
        limb(from, to, width, depth, ShadowRegistry.DARK.get());
    }

    private void limb(Vec3 from, Vec3 to, double width, double depth, Item item) {
        shapes.limb(level, anchor, from, to, width, depth, yaw, item);
    }

    void shatter() {
        shapes.clear();
        ShadowShards.burst(level, pos.add(0, 0.9, 0), 26);
        level.playSound(null, pos.x, pos.y, pos.z, SoundEvents.SCULK_BLOCK_BREAK, SoundSource.PLAYERS, 1.4F, 0.6F);
    }
}
