package com.sharkfin.bodymagic.art;

import com.sharkfin.bodymagic.blood.Arts;
import com.sharkfin.bodymagic.blood.BloodShapes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** 目と水の魔法で共通の道具: ゲージ、狙い、音、短く出す形 */
final class Meter {
    static final int MAX = 100;

    private final String key;
    private final int color;

    Meter(String key, int color) {
        this.key = "bodymagic_" + key;
        this.color = color;
    }

    int get(ServerPlayer p) {
        CompoundTag kept = p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        return kept.contains(key) ? kept.getInt(key) : MAX;
    }

    void set(ServerPlayer p, int value) {
        CompoundTag kept = p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        kept.putInt(key, Math.max(0, Math.min(MAX, value)));
        p.getPersistentData().put(Player.PERSISTED_NBT_TAG, kept);
    }

    void say(ServerPlayer p, String text) {
        p.displayClientMessage(Component.literal(text).withStyle(style -> style.withColor(color)), true);
    }

    boolean pay(ServerPlayer p, int cost, String lack) {
        if (p.isCreative()) return true;
        if (get(p) < cost) {
            say(p, lack);
            return false;
        }
        set(p, get(p) - cost);
        return true;
    }

    static void sound(ServerLevel level, Vec3 pos, SoundEvent sound, float volume, float pitch) {
        level.playSound(null, pos.x, pos.y, pos.z, sound, SoundSource.PLAYERS, volume, pitch);
    }

    static void hurt(ServerPlayer owner, LivingEntity victim, float damage) {
        victim.invulnerableTime = 0;
        victim.hurt(victim.damageSources().indirectMagic(owner, owner), damage);
    }

    static BlockHitResult looking(ServerPlayer p, double range) {
        Vec3 eye = p.getEyePosition();
        return p.level().clip(new ClipContext(eye, eye.add(p.getLookAngle().scale(range)),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
    }

    /** 視線の先の生き物。壁の向こうは狙えない */
    static LivingEntity aimed(ServerPlayer p, double range) {
        Vec3 eye = p.getEyePosition();
        Vec3 end = eye.add(p.getLookAngle().scale(range));
        HitResult wall = looking(p, range);
        if (wall.getType() != HitResult.Type.MISS) end = wall.getLocation();
        LivingEntity best = null;
        double near = Double.MAX_VALUE;
        for (LivingEntity e : p.level().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(range))) {
            if (!Arts.canHit(p, e)) continue;
            var at = e.getBoundingBox().inflate(0.5).clip(eye, end);
            if (at.isPresent() && at.get().distanceToSqr(eye) < near) {
                near = at.get().distanceToSqr(eye);
                best = e;
            }
        }
        return best;
    }

    /** axisを向いた輪。flatなら水平に置く */
    static void ring(BloodShapes s, ServerLevel level, Vec3 center, Vec3 axis, double radius, double width, Item item) {
        Vec3 x = axis.cross(new Vec3(0, 1, 0));
        x = x.lengthSqr() < 1.0E-6 ? new Vec3(1, 0, 0) : x.normalize();
        Vec3 y = x.cross(axis).normalize();
        Vec3 last = center.add(x.scale(radius));
        int pieces = Math.max(10, (int) (radius * 12));
        for (int i = 1; i <= pieces; i++) {
            double a = Math.PI * 2 * i / pieces;
            Vec3 at = center.add(x.scale(Math.cos(a) * radius)).add(y.scale(Math.sin(a) * radius));
            s.seg(level, last, at, width, item);
            last = at;
        }
    }

    /** 短い間だけ出す形。draw は毎tick呼ばれる */
    static final class Effects {
        interface Draw {
            void draw(BloodShapes shapes, int age);
        }

        private static final class Effect {
            final BloodShapes shapes = new BloodShapes();
            final Draw draw;
            final int life;
            int age;

            Effect(int life, Draw draw) {
                this.life = life;
                this.draw = draw;
            }
        }

        private final List<Effect> list = new ArrayList<>();

        void add(int life, Draw draw) {
            list.add(new Effect(life, draw));
        }

        void tick() {
            list.removeIf(e -> {
                if (++e.age > e.life) {
                    e.shapes.clear();
                    return true;
                }
                e.shapes.begin();
                e.draw.draw(e.shapes, e.age);
                e.shapes.end();
                return false;
            });
        }

        void clear() {
            list.forEach(e -> e.shapes.clear());
            list.clear();
        }
    }
}
