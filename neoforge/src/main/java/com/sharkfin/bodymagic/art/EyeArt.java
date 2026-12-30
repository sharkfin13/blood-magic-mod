package com.sharkfin.bodymagic.art;

import com.sharkfin.bodymagic.Magic;
import com.sharkfin.bodymagic.Net;
import com.sharkfin.bodymagic.blood.Arts;
import com.sharkfin.bodymagic.blood.BloodRegistry;
import com.sharkfin.bodymagic.blood.BloodSounds;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** 目魔法。目を使いすぎるとかすんで、戻るまで使えない */
public final class EyeArt {
    /** かすんだ目は、ここまで戻るまで使えない */
    private static final int BLUR = 30;
    private static final Meter EYE = new Meter("eye", 0xE8C040);
    private static final Map<UUID, Sight> SIGHTS = new HashMap<>();

    private static final class Sight {
        final ServerPlayer owner;
        final Meter.Effects effects = new Meter.Effects();
        int wait;
        boolean blurred, through, zoom;
        LivingEntity held, marked;
        int holding, marking, dodging, dodges, fleeing;
        /** 怯えた敵と、逃げる先 */
        final Map<Mob, Vec3> feared = new HashMap<>();

        Sight(ServerPlayer owner) {
            this.owner = owner;
        }

        void clear() {
            effects.clear();
            through = zoom = false;
            held = marked = null;
            holding = marking = dodging = dodges = fleeing = 0;
            feared.clear();
        }
    }

    private static Sight sight(ServerPlayer p) {
        Sight s = SIGHTS.get(p.getUUID());
        if (s == null || s.owner != p) {
            if (s != null) s.clear();
            s = new Sight(p);
            SIGHTS.put(p.getUUID(), s);
        }
        return s;
    }

    private static boolean pay(ServerPlayer p, Sight s, int cost) {
        if (p.isCreative()) return true;
        if (s.blurred) {
            EYE.say(p, "目がかすんでいる");
            return false;
        }
        return EYE.pay(p, cost, "目がもたない");
    }

    /** 両目の前から相手へ伸びる光 */
    private static void gaze(ServerPlayer p, Sight s, Vec3 to, int life) {
        ServerLevel level = p.serverLevel();
        Vec3 eye = p.getEyePosition();
        Vec3 look = p.getLookAngle();
        Vec3 right = look.cross(new Vec3(0, 1, 0)).normalize();
        s.effects.add(life, (shapes, age) -> {
            double reach = Math.min(1, age / 3.0);
            for (int side = -1; side <= 1; side += 2) {
                Vec3 from = eye.add(look.scale(0.5)).add(right.scale(side * 0.16)).add(0, -0.08, 0);
                // 目の前は描かない(一人称で太い棒に見えないように)
                Vec3 start = from.lerp(to, 0.4);
                shapes.seg(level, start, start.lerp(to, reach), 0.02, BloodRegistry.EYE.get());
            }
            Meter.ring(shapes, level, to, look, 0.2 + age * 0.05, 0.05, BloodRegistry.EYE.get());
        });
    }

    private static Vec3 chest(LivingEntity e) {
        return e.position().add(0, e.getBbHeight() * 0.7, 0);
    }

    /** slot は 0: V、1: しゃがみ+V、2: Z、3: X */
    public static void act(ServerPlayer p, int slot) {
        if (!p.isAlive() || p.isSpectator()) return;
        Sight s = sight(p);
        if (s.wait > 0) return;
        boolean glare = Magic.type(p, Magic.EYE) == 0;
        if (glare) {
            if (slot == 0) freeze(p, s);
            else if (slot == 1) fear(p, s);
            else if (slot == 2) press(p, s);
            else daunt(p, s);
        } else if (slot == 0) through(p, s);
        else if (slot == 1) weak(p, s);
        else if (slot == 2) foresee(p, s);
        else {
            s.zoom = !s.zoom;
            s.wait = 5;
        }
    }

    private static LivingEntity target(ServerPlayer p, double range) {
        LivingEntity target = Meter.aimed(p, range);
        if (target == null) EYE.say(p, "見る相手がいない");
        return target;
    }

    private static void freeze(ServerPlayer p, Sight s) {
        LivingEntity t = target(p, 16);
        if (t == null || !pay(p, s, 25)) return;
        s.wait = 20;
        s.held = t;
        s.holding = 60;
        gaze(p, s, chest(t), 10);
        Meter.sound(p.serverLevel(), t.position(), BloodSounds.SHADOW_CHANGE.get(), 1.2F, 1.4F);
    }

    private static void fear(ServerPlayer p, Sight s) {
        if (!pay(p, s, 30)) return;
        s.wait = 30;
        s.fleeing = 100;
        Vec3 look = p.getLookAngle();
        for (Mob mob : p.serverLevel().getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(12))) {
            Vec3 to = mob.position().subtract(p.position());
            if (!Arts.canHit(p, mob) || to.length() > 12 || to.normalize().dot(look) < 0.5 || !p.hasLineOfSight(mob)) continue;
            Vec3 away = mob.position().add(to.multiply(1, 0, 1).normalize().scale(10));
            mob.setTarget(null);
            mob.getNavigation().moveTo(away.x, away.y, away.z, 1.4);
            s.feared.put(mob, away);
            mob.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 100, 1));
            gaze(p, s, chest(mob), 8);
        }
        Meter.sound(p.serverLevel(), p.position(), BloodSounds.SHADOW_CHANGE.get(), 1.4F, 0.6F);
    }

    private static void press(ServerPlayer p, Sight s) {
        LivingEntity t = target(p, 16);
        if (t == null || !pay(p, s, 15)) return;
        s.wait = 15;
        ServerLevel level = p.serverLevel();
        Meter.hurt(p, t, 5.0F);
        t.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 2));
        t.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 60, 0));
        gaze(p, s, chest(t), 6);
        // 頭の上から押しつぶす輪
        s.effects.add(10, (shapes, age) -> {
            for (int i = 0; i < 3; i++) {
                double y = t.getBbHeight() + 1.2 - age * 0.16 + i * 0.3;
                if (y > 0.1) Meter.ring(shapes, level, t.position().add(0, y, 0), new Vec3(0, 1, 0),
                        t.getBbWidth() + 0.15 * i, 0.06, BloodRegistry.EYE.get());
            }
        });
        Meter.sound(level, t.position(), BloodSounds.HAIR_BLOCK.get(), 1.4F, 0.5F);
    }

    private static void daunt(ServerPlayer p, Sight s) {
        if (!pay(p, s, 12)) return;
        s.wait = 20;
        ServerLevel level = p.serverLevel();
        Vec3 middle = p.position().add(0, 0.9, 0);
        for (Mob mob : level.getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(8))) {
            if (!Arts.canHit(p, mob) || mob.distanceTo(p) > 8) continue;
            mob.setTarget(null);
            mob.getNavigation().stop();
            mob.knockback(0.6, p.getX() - mob.getX(), p.getZ() - mob.getZ());
            mob.hurtMarked = true;
        }
        s.effects.add(9, (shapes, age) -> Meter.ring(shapes, level, middle, new Vec3(0, 1, 0), 0.6 + age * 0.8,
                0.025, BloodRegistry.EYE.get()));
        Meter.sound(level, middle, BloodSounds.SHADOW_CHANGE.get(), 1.0F, 1.0F);
    }

    private static void through(ServerPlayer p, Sight s) {
        if (!s.through && !pay(p, s, 0)) return;
        s.through = !s.through;
        s.wait = 5;
        EYE.say(p, s.through ? "透視を始めた" : "透視をやめた");
        Meter.sound(p.serverLevel(), p.position(), BloodSounds.VOICE_ECHO.get(), 0.8F, 1.6F);
    }

    private static void weak(ServerPlayer p, Sight s) {
        LivingEntity t = target(p, 20);
        if (t == null || !pay(p, s, 20)) return;
        s.wait = 20;
        s.marked = t;
        s.marking = 200;
        gaze(p, s, chest(t), 8);
        EYE.say(p, "弱点を見抜いた");
        Meter.sound(p.serverLevel(), t.position(), BloodSounds.VOICE_SNAP.get(), 1.2F, 1.5F);
    }

    private static void foresee(ServerPlayer p, Sight s) {
        if (!pay(p, s, 30)) return;
        s.wait = 40;
        s.dodging = 100;
        s.dodges = 3;
        EYE.say(p, "攻撃が見える(3回まで)");
        Meter.sound(p.serverLevel(), p.position(), BloodSounds.VOICE_SNAP.get(), 1.0F, 0.8F);
    }

    public static void recall(ServerPlayer p) {
        Sight s = SIGHTS.get(p.getUUID());
        if (s != null) s.clear();
    }

    private static void damage(LivingIncomingDamageEvent event) {
        // 見抜いた相手への自分の攻撃は1.5倍
        if (event.getSource().getEntity() instanceof ServerPlayer p) {
            Sight s = SIGHTS.get(p.getUUID());
            if (s != null && s.owner == p && s.marked == event.getEntity()) event.setAmount(event.getAmount() * 1.5F);
        }
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        Sight s = SIGHTS.get(p.getUUID());
        if (s == null || s.owner != p || s.dodging <= 0 || s.dodges <= 0 || event.getSource().getEntity() == null) return;
        s.dodges--;
        event.setCanceled(true);
        // 横へ身をかわす
        Vec3 side = p.getLookAngle().cross(new Vec3(0, 1, 0)).normalize().scale(s.dodges % 2 == 0 ? 0.7 : -0.7);
        p.setDeltaMovement(side.x, 0.15, side.z);
        p.hurtMarked = true;
        Meter.sound(p.serverLevel(), p.position(), BloodSounds.HAIR_WHIP.get(), 0.8F, 1.7F);
    }

    private static void tick(ServerPlayer p) {
        if (Magic.get(p) != Magic.EYE && !SIGHTS.containsKey(p.getUUID())) return;
        Sight s = sight(p);
        if (!p.isAlive() || p.isSpectator()) {
            s.clear();
            return;
        }
        ServerLevel level = p.serverLevel();
        if (s.wait > 0) s.wait--;
        if (s.dodging > 0) s.dodging--;
        if (s.fleeing > 0) {
            int left = --s.fleeing;
            s.feared.forEach((mob, away) -> {
                if (!mob.isAlive()) return;
                mob.setTarget(null);
                if (left % 5 == 0) mob.getNavigation().moveTo(away.x, away.y, away.z, 1.4);
            });
            if (left == 0) s.feared.clear();
        }
        if (s.holding > 0) {
            LivingEntity t = s.held;
            if (--s.holding == 0 || !t.isAlive() || t.isRemoved()) {
                s.holding = 0;
                s.held = null;
            } else {
                t.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 10, 6, false, false));
                t.setDeltaMovement(0, Math.min(0, t.getDeltaMovement().y), 0);
                t.hurtMarked = true;
                if (t instanceof Mob mob) {
                    mob.getNavigation().stop();
                    mob.setTarget(null);
                }
                if (s.holding % 8 == 0) s.effects.add(7, (shapes, age) -> Meter.ring(shapes, level,
                        t.position().add(0, t.getBbHeight() * (1 - age / 8.0), 0), new Vec3(0, 1, 0),
                        t.getBbWidth() * 0.8, 0.05, BloodRegistry.EYE.get()));
            }
        }
        if (s.marking > 0) {
            LivingEntity t = s.marked;
            if (--s.marking == 0 || !t.isAlive() || t.isRemoved()) {
                s.marking = 0;
                s.marked = null;
            } else if (s.marking % 10 == 0) {
                // 頭の上の目印
                s.effects.add(10, (shapes, age) -> Meter.ring(shapes, level, t.position().add(0, t.getBbHeight() + 0.45, 0),
                        p.getLookAngle(), 0.18, 0.06, BloodRegistry.EYE.get()));
            }
        }
        if (s.through && p.tickCount % 10 == 0) {
            for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(32))) {
                if (Arts.canHit(p, e)) e.addEffect(new MobEffectInstance(MobEffects.GLOWING, 15, 0, false, false));
            }
            if (!p.isCreative()) {
                EYE.set(p, EYE.get(p) - 2);
                if (EYE.get(p) <= 0) s.through = false;
            }
        }
        s.effects.tick();
        if (!p.isCreative() && EYE.get(p) <= 0 && !s.blurred) {
            s.blurred = true;
            EYE.say(p, "目がかすんだ");
        }
        if (s.blurred) {
            if (EYE.get(p) >= BLUR || p.isCreative()) s.blurred = false;
            else if (p.tickCount % 20 == 0) p.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 40, 0, false, false));
        }
        if (!s.through && p.tickCount % 20 == 0) EYE.set(p, EYE.get(p) + 1);
        if (Magic.get(p) == Magic.EYE && p.tickCount % 5 == 0) {
            int flags = (s.blurred ? 1 : 0) | (s.through ? 2 : 0) | (s.zoom ? 4 : 0);
            PacketDistributor.sendToPlayer(p, new Net.Meter(p.isCreative() ? Meter.MAX : EYE.get(p), flags));
        }
    }

    public static void register() {
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) ->
                event.getServer().getPlayerList().getPlayers().forEach(EyeArt::tick));
        NeoForge.EVENT_BUS.addListener(EyeArt::damage);
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent event) -> {
            Sight s = SIGHTS.remove(event.getEntity().getUUID());
            if (s != null) s.clear();
        });
        NeoForge.EVENT_BUS.addListener((ServerStoppingEvent event) -> {
            SIGHTS.values().forEach(Sight::clear);
            SIGHTS.clear();
        });
    }
}
