package com.sharkfin.bodymagic.shadow;

import com.sharkfin.bodymagic.blood.BloodShapes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/** 影分身。影が立ち上がって人の形になり、敵を引きつける */
final class ShadowClone {
    private static final int LIFE = 160;
    private static final int HITS = 4;

    final BloodShapes shapes = new BloodShapes();
    final Set<UUID> lured = new HashSet<>();
    final ServerLevel level;
    final Vec3 pos;
    private final Vec3 side;
    private final Vec3 front;
    private int age;
    private int hits;

    ShadowClone(ServerPlayer owner) {
        level = owner.serverLevel();
        double yaw = Math.toRadians(owner.getYRot());
        side = new Vec3(Math.cos(yaw), 0, Math.sin(yaw));
        front = new Vec3(-Math.sin(yaw), 0, Math.cos(yaw));
        pos = place(owner);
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
                ShadowShards.burst(level, pos.add(0, 1.1, 0), 8);
                level.playSound(null, pos.x, pos.y, pos.z, SoundEvents.SCULK_BLOCK_HIT, SoundSource.PLAYERS, 1.2F, 0.7F);
            }
        }
        return false;
    }

    /** 足元から人の形に立ち上がる */
    private void draw() {
        double rise = Math.min(1, age / 8.0);
        shapes.begin();
        shapes.flatMark(level, pos.add(0, 0.03, 0), 1.3, 0, ShadowRegistry.BLOB.get());
        for (int s = -1; s <= 1; s += 2) {
            part(0.13 * s, 0.0, 0.13 * s, 0.75, 0.22, rise);
            part(0.33 * s, 1.45, 0.38 * s, 0.75, 0.17, rise);
        }
        part(0, 0.72, 0, 1.47, 0.44, rise);
        part(0, 1.47, 0, 1.95, 0.46, rise);
        if (rise >= 1) {
            for (int s = -1; s <= 1; s += 2) {
                Vec3 eye = pos.add(front.scale(0.24)).add(side.scale(0.11 * s)).add(0, 1.72, 0);
                shapes.seg(level, eye.subtract(side.scale(0.03)), eye.add(side.scale(0.03)), 0.035,
                        ShadowRegistry.RIM.get());
            }
        }
        shapes.end();
    }

    private void part(double x0, double y0, double x1, double y1, double width, double rise) {
        Vec3 from = pos.add(side.scale(x0)).add(0, y0 * rise, 0);
        Vec3 d = pos.add(side.scale(x1)).add(0, y1 * rise, 0).subtract(from).scale(1 / 1.36);
        // seg は両端を少し伸ばすので、その分だけ内側を渡す
        Vec3 a = from.add(d.scale(0.18));
        shapes.seg(level, a, a.add(d), width, ShadowRegistry.DARK.get());
    }

    void shatter() {
        shapes.clear();
        ShadowShards.burst(level, pos.add(0, 0.9, 0), 26);
        level.playSound(null, pos.x, pos.y, pos.z, SoundEvents.SCULK_BLOCK_BREAK, SoundSource.PLAYERS, 1.4F, 0.6F);
    }
}
