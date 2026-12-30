package com.sharkfin.bodymagic.art;

import com.sharkfin.bodymagic.Magic;
import com.sharkfin.bodymagic.Net;
import com.sharkfin.bodymagic.blood.Arts;
import com.sharkfin.bodymagic.blood.BloodRegistry;
import com.sharkfin.bodymagic.blood.BloodShapes;
import com.sharkfin.bodymagic.blood.BloodSounds;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** 水魔法。体の水分を使う。水を飲むか、水や雨の中にいると戻る。減りすぎると脱水で体が重くなる */
public final class WaterArt {
    private static final int DRY = 15;
    private static final Meter WATER = new Meter("water", 0x60A8FF);
    private static final Map<UUID, Body> BODIES = new HashMap<>();

    private static final class Body {
        final ServerPlayer owner;
        final Meter.Effects effects = new Meter.Effects();
        int wait;
        /** 水の膜と霧の残り時間 */
        int veil, mist;
        Vec3 mistAt;

        Body(ServerPlayer owner) {
            this.owner = owner;
        }

        void clear() {
            effects.clear();
            veil = mist = 0;
        }
    }

    private static Body body(ServerPlayer p) {
        Body b = BODIES.get(p.getUUID());
        if (b == null || b.owner != p) {
            if (b != null) b.clear();
            b = new Body(p);
            BODIES.put(p.getUUID(), b);
        }
        return b;
    }

    private static boolean pay(ServerPlayer p, int cost) {
        return WATER.pay(p, cost, "水分が足りない");
    }

    /** slot は 0: V、1: しゃがみ+V、2: Z、3: X */
    public static void act(ServerPlayer p, int slot) {
        if (!p.isAlive() || p.isSpectator()) return;
        Body b = body(p);
        if (b.wait > 0) return;
        if (Magic.type(p, Magic.WATER) == 0) {
            if (slot == 0) slip(p, b);
            else if (slot == 1) veil(p, b);
            else if (slot == 2) mist(p, b);
            else glide(p, b);
        } else if (slot == 0) drop(p, b);
        else if (slot == 1) heal(p, b);
        else if (slot == 2) lance(p, b);
        else bubble(p, b);
    }

    private static void splash(ServerLevel level, Vec3 at, int count, double spread) {
        level.sendParticles(ParticleTypes.SPLASH, at.x, at.y, at.z, count, spread, 0.1, spread, 0.1);
    }

    /** 滑る汗: 地面に広げて、踏んだ敵の足を取る */
    private static void slip(ServerPlayer p, Body b) {
        BlockHitResult hit = Meter.looking(p, 12);
        if (hit.getType() == HitResult.Type.MISS || hit.getDirection() != net.minecraft.core.Direction.UP) {
            WATER.say(p, "地面に向けて使う");
            return;
        }
        if (!pay(p, 15)) return;
        b.wait = 20;
        ServerLevel level = p.serverLevel();
        Vec3 at = hit.getLocation().add(0, 0.04, 0);
        b.effects.add(120, (shapes, age) -> {
            double r = 2.5 * Math.min(1, age / 6.0);
            for (int i = 1; i <= 3; i++) {
                Meter.ring(shapes, level, at, new Vec3(0, 1, 0), r * i / 3, 0.11, BloodRegistry.WATER.get());
            }
            if (age % 4 == 0) splash(level, at, 8, r * 0.5);
            for (Mob mob : level.getEntitiesOfClass(Mob.class, new AABB(at, at).inflate(r, 0.6, r))) {
                if (!Arts.canHit(p, mob) || mob.position().distanceTo(at) > r + 0.3) continue;
                if (!mob.hasEffect(MobEffects.MOVEMENT_SLOWDOWN)) Meter.hurt(p, mob, 2.0F);
                mob.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 30, 2));
                if (age % 8 == 0) {
                    // 足を取られて、あらぬ方へ滑る
                    double a = mob.getRandom().nextDouble() * Math.PI * 2;
                    mob.setDeltaMovement(Math.cos(a) * 0.45, 0.12, Math.sin(a) * 0.45);
                    mob.hurtMarked = true;
                }
            }
        });
        Meter.sound(level, at, SoundEvents.PLAYER_SPLASH, 0.8F, 1.3F);
    }

    /** 水の膜: 体を水で覆って火を防ぐ */
    private static void veil(ServerPlayer p, Body b) {
        if (!pay(p, 25)) return;
        b.wait = 20;
        b.veil = 200;
        p.clearFire();
        p.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 200, 0, false, false));
        ServerLevel level = p.serverLevel();
        b.effects.add(14, (shapes, age) -> {
            // 足元から水が体を包み上がる
            for (int i = 0; i < 4; i++) {
                double y = Math.min(1.9, age * 0.16) - i * 0.22;
                if (y > 0) Meter.ring(shapes, level, p.position().add(0, y, 0), new Vec3(0, 1, 0), 0.6, 0.07,
                        BloodRegistry.WATER.get());
            }
        });
        Meter.sound(level, p.position(), SoundEvents.PLAYER_SPLASH, 1.0F, 1.0F);
    }

    /** 汗の霧: まわりの敵の目をくらます */
    private static void mist(ServerPlayer p, Body b) {
        if (!pay(p, 20)) return;
        b.wait = 40;
        b.mist = 80;
        b.mistAt = p.position();
        Meter.sound(p.serverLevel(), p.position(), SoundEvents.FIRE_EXTINGUISH, 1.0F, 0.8F);
    }

    /** 滑走: 足元を濡らして前へ滑る */
    private static void glide(ServerPlayer p, Body b) {
        if (!pay(p, 8)) return;
        b.wait = 15;
        Vec3 way = p.getLookAngle().multiply(1, 0, 1).normalize();
        p.setDeltaMovement(way.x * 1.5, 0.2, way.z * 1.5);
        p.hurtMarked = true;
        ServerLevel level = p.serverLevel();
        Vec3 from = p.position().add(0, 0.06, 0);
        b.effects.add(20, (shapes, age) -> {
            for (int i = -1; i <= 1; i += 2) {
                Vec3 side = new Vec3(-way.z, 0, way.x).scale(i * 0.22);
                shapes.seg(level, from.add(side), from.add(side).add(way.scale(Math.min(5, age * 0.8))), 0.09,
                        BloodRegistry.WATER.get());
            }
            if (age < 8) splash(level, p.position(), 10, 0.3);
        });
        Meter.sound(level, from, SoundEvents.PLAYER_SPLASH, 0.7F, 1.7F);
    }

    /** まっすぐ飛ぶ水。pierceなら貫く */
    private static void shoot(ServerPlayer p, Body b, double speed, int life, float damage, double width, double tail,
                              boolean pierce) {
        ServerLevel level = p.serverLevel();
        Vec3 look = p.getLookAngle();
        Vec3[] pos = {p.getEyePosition().add(look.scale(0.5)).add(0, -0.18, 0)};
        boolean[] done = {false};
        Vec3 start = pos[0];
        java.util.Set<UUID> hit = new java.util.HashSet<>();
        b.effects.add(life, (shapes, age) -> {
            if (done[0]) return;
            Vec3 next = pos[0].add(look.scale(speed));
            HitResult wall = level.clip(new ClipContext(pos[0], next, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
            if (wall.getType() != HitResult.Type.MISS) {
                next = wall.getLocation();
                done[0] = true;
            }
            for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(pos[0], next).inflate(1))) {
                if (!Arts.canHit(p, e) || hit.contains(e.getUUID())) continue;
                var at = e.getBoundingBox().inflate(0.25).clip(pos[0], next);
                if (at.isEmpty() && !e.getBoundingBox().inflate(0.25).contains(pos[0])) continue;
                hit.add(e.getUUID());
                e.clearFire();
                Meter.hurt(p, e, damage);
                splash(level, e.position().add(0, e.getBbHeight() * 0.6, 0), 24, 0.25);
                Meter.sound(level, e.position(), SoundEvents.PLAYER_SPLASH, 0.6F, 1.6F);
                if (!pierce) {
                    done[0] = true;
                    break;
                }
            }
            double gone = next.distanceTo(start);
            Vec3 back = next.subtract(look.scale(Math.min(tail, gone)));
            shapes.seg(level, back, next, width, BloodRegistry.WATER.get());
            if (gone > tail * 2) shapes.seg(level, next.subtract(look.scale(tail * 2)), back, width * 0.45,
                    BloodRegistry.WATER.get());
            pos[0] = next;
        });
        p.swing(net.minecraft.world.InteractionHand.MAIN_HAND, true);
        Meter.sound(level, pos[0], SoundEvents.BUCKET_EMPTY, 0.8F, 1.6F);
    }

    private static void drop(ServerPlayer p, Body b) {
        if (!pay(p, 8)) return;
        b.wait = 8;
        shoot(p, b, 1.2, 18, 5.0F, 0.34, 0.6, false);
    }

    private static void lance(ServerPlayer p, Body b) {
        if (!pay(p, 20)) return;
        b.wait = 20;
        shoot(p, b, 1.8, 12, 8.0F, 0.22, 2.4, true);
    }

    /** 涙の癒し: 自分と近くの人の体力を戻す */
    private static void heal(ServerPlayer p, Body b) {
        if (!pay(p, 35)) return;
        b.wait = 60;
        ServerLevel level = p.serverLevel();
        for (ServerPlayer near : level.players()) {
            if (near.distanceTo(p) > 6 || !near.isAlive() || near.isSpectator()) continue;
            near.heal(6.0F);
            near.clearFire();
            b.effects.add(16, (shapes, age) -> {
                for (int i = 0; i < 3; i++) {
                    double y = (age * 0.12 + i * 0.6) % 2.0;
                    Meter.ring(shapes, level, near.position().add(0, y, 0), new Vec3(0, 1, 0), 0.65 - y * 0.15, 0.07,
                            BloodRegistry.WATER.get());
                }
            });
        }
        Meter.sound(level, p.position(), SoundEvents.AMETHYST_BLOCK_CHIME, 1.6F, 1.2F);
    }

    /** 涙の泡: 敵を泡に閉じ込めて浮かせる */
    private static void bubble(ServerPlayer p, Body b) {
        LivingEntity t = Meter.aimed(p, 14);
        if (t == null) {
            WATER.say(p, "閉じ込める相手がいない");
            return;
        }
        if (!pay(p, 25)) return;
        b.wait = 30;
        ServerLevel level = p.serverLevel();
        t.addEffect(new MobEffectInstance(MobEffects.LEVITATION, 60, 0, false, false));
        t.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 6, false, false));
        b.effects.add(60, (shapes, age) -> bubbleShape(shapes, level, t, age));
        Meter.sound(level, t.position(), SoundEvents.BUCKET_FILL, 1.0F, 0.7F);
    }

    private static void bubbleShape(BloodShapes shapes, ServerLevel level, LivingEntity t, int age) {
        if (!t.isAlive()) return;
        Vec3 middle = t.position().add(0, t.getBbHeight() * 0.5, 0);
        double r = (t.getBbHeight() * 0.5 + 0.3) * Math.min(1, age / 5.0);
        for (int i = 0; i < 3; i++) {
            double a = i * Math.PI / 3 + age * 0.05;
            Meter.ring(shapes, level, middle, new Vec3(Math.cos(a), 0, Math.sin(a)), r, 0.08, BloodRegistry.WATER.get());
        }
        Meter.ring(shapes, level, middle, new Vec3(0, 1, 0), r, 0.08, BloodRegistry.WATER.get());
    }

    public static void recall(ServerPlayer p) {
        Body b = BODIES.get(p.getUUID());
        if (b != null) b.clear();
    }

    private static void tick(ServerPlayer p) {
        if (Magic.get(p) != Magic.WATER && !BODIES.containsKey(p.getUUID())) return;
        Body b = body(p);
        if (!p.isAlive() || p.isSpectator()) {
            b.clear();
            return;
        }
        ServerLevel level = p.serverLevel();
        if (b.wait > 0) b.wait--;
        if (b.veil > 0) {
            b.veil--;
            if (p.tickCount % 3 == 0) {
                level.sendParticles(ParticleTypes.FALLING_WATER, p.getX(), p.getY() + 1.4, p.getZ(), 6, 0.3, 0.5, 0.3, 0);
            }
        }
        if (b.mist > 0) {
            b.mist--;
            if (b.mist % 4 == 0) {
                level.sendParticles(ParticleTypes.CLOUD, b.mistAt.x, b.mistAt.y + 1, b.mistAt.z, 30, 2.6, 0.7, 2.6, 0.01);
                for (Mob mob : level.getEntitiesOfClass(Mob.class, new AABB(b.mistAt, b.mistAt).inflate(6, 3, 6))) {
                    if (!Arts.canHit(p, mob)) continue;
                    mob.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 40, 0));
                    mob.setTarget(null);
                }
            }
        }
        b.effects.tick();
        boolean mine = Magic.get(p) == Magic.WATER;
        if (p.tickCount % (p.isInWaterRainOrBubble() ? 4 : 40) == 0) WATER.set(p, WATER.get(p) + 1);
        boolean dry = mine && !p.isCreative() && WATER.get(p) < DRY;
        if (dry && p.tickCount % 20 == 0) p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 30, 0, false, false));
        if (mine && p.tickCount % 5 == 0) {
            int flags = (dry ? 1 : 0) | (b.veil > 0 ? 2 : 0);
            PacketDistributor.sendToPlayer(p, new Net.Meter(p.isCreative() ? Meter.MAX : WATER.get(p), flags));
        }
    }

    public static void register() {
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) ->
                event.getServer().getPlayerList().getPlayers().forEach(WaterArt::tick));
        NeoForge.EVENT_BUS.addListener((LivingIncomingDamageEvent event) -> {
            if (!(event.getEntity() instanceof ServerPlayer p)) return;
            Body b = BODIES.get(p.getUUID());
            if (b != null && b.owner == p && b.veil > 0) event.setAmount(event.getAmount() * 0.7F);
        });
        NeoForge.EVENT_BUS.addListener((LivingEntityUseItemEvent.Finish event) -> {
            if (!(event.getEntity() instanceof ServerPlayer p) || Magic.get(p) != Magic.WATER) return;
            PotionContents drink = event.getItem().get(DataComponents.POTION_CONTENTS);
            if (drink != null && drink.is(Potions.WATER)) {
                WATER.set(p, WATER.get(p) + 40);
                WATER.say(p, "水分を取り戻した");
            }
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent event) -> {
            Body b = BODIES.remove(event.getEntity().getUUID());
            if (b != null) b.clear();
        });
        NeoForge.EVENT_BUS.addListener((ServerStoppingEvent event) -> {
            BODIES.values().forEach(Body::clear);
            BODIES.clear();
        });
    }
}
