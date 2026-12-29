package com.sharkfin.bodymagic.shadow;

import com.sharkfin.bodymagic.blood.BloodShapes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** 喰い型の影の口。地面を滑って敵に食いつき、近くに飛んできた矢などは飲み込む */
final class ShadowMaw {
    private static final double RANGE = 8;
    private static final int BITE = 12;
    private static final int STRIKE = 7;
    private static final int WAIT = 30;
    /** この体力以下の敵は丸呑みする */
    private static final float SWALLOW = 8;

    private final BloodShapes shapes = new BloodShapes();
    private Vec3 pos;
    private LivingEntity prey;
    /** 噛んでいる時間。噛んでいなければ -1 */
    private int bite = -1;
    private int wait;
    private int age;

    ShadowMaw(Vec3 pos) {
        this.pos = pos;
    }

    Vec3 pos() {
        return pos;
    }

    void clear() {
        shapes.clear();
    }

    void tick(ServerPlayer p, boolean dark) {
        ServerLevel level = p.serverLevel();
        age++;
        if (wait > 0) wait--;
        swallowShots(p, level);
        if (prey != null && (!prey.isAlive() || prey.level() != level || prey.distanceToSqr(p) > (RANGE + 3) * (RANGE + 3))) {
            prey = null;
            bite = -1;
        }
        if (prey == null && wait == 0 && age % 5 == 0) prey = find(p, level);
        if (pos.distanceToSqr(p.position()) > 20 * 20) pos = p.position();
        float yaw = p.getYRot() * ((float) Math.PI / 180F);
        Vec3 beside = p.position().add(Math.cos(yaw) * 1.6, 0, Math.sin(yaw) * 1.6);
        Vec3 goal = prey != null ? prey.position() : beside;
        // 噛み始めたら、口はその場で閉じる
        if (bite < 0) {
            Vec3 to = goal.subtract(pos);
            double far = to.length();
            pos = far < 0.7 ? goal : pos.add(to.scale(0.7 / far));
            pos = ground(level, p, pos);
            if (prey != null && pos.distanceToSqr(ground(level, p, prey.position())) < 0.8) {
                bite = 0;
                sound(level, SoundEvents.WARDEN_TENDRIL_CLICKS, 1.6F, 0.5F);
            }
        } else if (++bite == STRIKE) {
            strike(p, level, dark);
        }
        draw(level);
        if (bite >= BITE) {
            bite = -1;
            prey = null;
            wait = WAIT;
        }
    }

    private LivingEntity find(ServerPlayer p, ServerLevel level) {
        LivingEntity best = null;
        double nearest = RANGE * RANGE;
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(RANGE))) {
            if (e == p || !e.isAlive() || p.isAlliedTo(e)) continue;
            if (!(e instanceof Enemy) && !(e instanceof Mob mob && mob.getTarget() == p)) continue;
            double d = e.distanceToSqr(p);
            if (d < nearest) {
                nearest = d;
                best = e;
            }
        }
        return best;
    }

    private void strike(ServerPlayer p, ServerLevel level, boolean dark) {
        sound(level, SoundEvents.EVOKER_FANGS_ATTACK, 1.6F, 0.5F);
        sound(level, SoundEvents.SCULK_SHRIEKER_BREAK, 1.2F, 0.6F);
        ShadowShards.burst(level, pos.add(0, 0.6, 0), 20);
        if (prey == null || prey.position().distanceToSqr(pos) > 2.5) return;
        boolean whole = prey.getHealth() <= SWALLOW && prey.canChangeDimensions(level, level);
        prey.invulnerableTime = 0;
        prey.hurt(level.damageSources().indirectMagic(p, p), whole ? 1000F : dark ? 10 : 6);
        if (whole && !prey.isAlive()) {
            p.displayClientMessage(net.minecraft.network.chat.Component.literal("影が敵を飲み込んだ")
                    .withStyle(style -> style.withColor(0xB490F0)), true);
            // 倒れる姿を残さず、影の中に消える
            ShadowShards.burst(level, prey.position().add(0, 0.5, 0), 30);
            prey.discard();
            sound(level, SoundEvents.GENERIC_EAT, 1.8F, 0.4F);
        }
    }

    /** 持ち主の近くに飛んできた矢などを飲み込む */
    private void swallowShots(ServerPlayer p, ServerLevel level) {
        for (Projectile shot : level.getEntitiesOfClass(Projectile.class, p.getBoundingBox().inflate(3.5))) {
            if (shot.getOwner() == p || shot.getDeltaMovement().lengthSqr() < 0.09) continue;
            ShadowShards.burst(level, shot.position(), 12);
            level.playSound(null, shot.getX(), shot.getY(), shot.getZ(), SoundEvents.GENERIC_EAT, SoundSource.PLAYERS, 1.4F, 0.5F);
            shot.discard();
        }
    }

    /** 黒い口と、まわりの牙。噛む時は大きく開いてから閉じる */
    private void draw(ServerLevel level) {
        double open = bite < 0 ? 0 : Math.min(1, bite / 4.0);
        double shut = bite < STRIKE - 2 ? 0 : Math.min(1, (bite - STRIKE + 2) / 2.0);
        double radius = 0.65 + open * 0.55;
        double height = bite < 0 ? 0.28 + 0.05 * Math.sin(age * 0.2) : 0.3 + open * 1.3 - Math.max(0, bite - 9) * 0.45;
        shapes.begin();
        shapes.flatMark(level, pos.add(0, 0.006, 0), radius * 2.6, age * 0.02, ShadowRegistry.BLOB.get());
        for (int i = 0; i < 10; i++) {
            double a = i * Math.PI / 5;
            Vec3 out = new Vec3(Math.cos(a), 0, Math.sin(a));
            Vec3 base = pos.add(out.scale(radius));
            double h = Math.max(0.05, height * (i % 2 == 0 ? 1 : 0.7));
            // 閉じる時は、牙の先が真ん中の上に集まる
            Vec3 tip = base.add(out.scale(0.25 * open * (1 - shut) - (radius - 0.08) * shut)).add(0, h, 0);
            shapes.seg(level, base, tip, 0.2 + open * 0.14, ShadowRegistry.SPIKE.get());
            shapes.seg(level, base.add(0, 0.03, 0), tip, 0.03, ShadowRegistry.RIM.get());
        }
        shapes.end();
    }

    private Vec3 ground(ServerLevel level, ServerPlayer p, Vec3 at) {
        var hit = level.clip(new ClipContext(at.add(0, 1.2, 0), at.add(0, -4, 0), ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, p));
        return hit.getType() == HitResult.Type.MISS ? at : hit.getLocation().add(0, 0.02, 0);
    }

    private void sound(ServerLevel level, SoundEvent event, float volume, float pitch) {
        level.playSound(null, pos.x, pos.y, pos.z, event, SoundSource.PLAYERS, volume, pitch);
    }
}
