package com.sharkfin.bodymagic.shadow;

import com.sharkfin.bodymagic.Net;
import com.sharkfin.bodymagic.blood.BloodShapes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 影魔法(サーバー側)。影は100の持ち分で、使うと減るのではなく貸し出す。
 * 解除すれば戻るが、伸ばした影が強い光に当たるとちぎれて、暗い所で休むまで戻らない。
 */
public final class ShadowArt {
    private static final int TOTAL = 100;
    private static final int BIND_COST = 30;
    private static final int BIND_TICKS = 200;
    /** 影が相手まで届くのにかかる時間 */
    private static final int REACH_TICKS = 10;
    /** この明るさ以下は暗い所 */
    private static final int DARKNESS = 7;
    /** 松明のすぐそばくらいの光で影がちぎれる */
    private static final int TEAR_LIGHT = 12;

    private static final class Bind {
        final LivingEntity target;
        final BloodShapes shapes = new BloodShapes();
        Vec3 anchor;
        int age;

        Bind(LivingEntity target) {
            this.target = target;
        }
    }

    private static final class Shadow {
        final List<Bind> binds = new ArrayList<>();
        final BloodShapes pool = new BloodShapes();
        int torn;
        int sent = -1;

        int free() {
            return TOTAL - torn - binds.size() * BIND_COST;
        }

        void clear() {
            binds.forEach(b -> b.shapes.clear());
            binds.clear();
            pool.clear();
        }
    }

    private static final Map<UUID, Shadow> SHADOWS = new HashMap<>();

    public static void register() {
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) -> {
            for (ServerPlayer p : event.getServer().getPlayerList().getPlayers()) tick(p);
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent event) -> {
            if (event.getEntity() instanceof ServerPlayer p) shadow(p).sent = -1;
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent event) -> {
            Shadow s = SHADOWS.remove(event.getEntity().getUUID());
            if (s != null) s.clear();
        });
        NeoForge.EVENT_BUS.addListener((ServerStoppingEvent event) -> {
            SHADOWS.values().forEach(Shadow::clear);
            SHADOWS.clear();
        });
    }

    private static Shadow shadow(ServerPlayer p) {
        return SHADOWS.computeIfAbsent(p.getUUID(), id -> new Shadow());
    }

    private static int light(ServerLevel level, Vec3 pos) {
        return level.getMaxLocalRawBrightness(BlockPos.containing(pos));
    }

    private static boolean dark(ServerPlayer p) {
        return light(p.serverLevel(), p.position().add(0, 0.5, 0)) <= DARKNESS;
    }

    private static void sound(ServerLevel level, Vec3 pos, SoundEvent sound, float volume, float pitch) {
        level.playSound(null, pos.x, pos.y, pos.z, sound, SoundSource.PLAYERS, volume, pitch);
    }

    private static void say(ServerPlayer p, String text) {
        p.displayClientMessage(Component.literal(text), true);
    }

    /** キーを押した時: 狙った相手がいれば縛る。いなければ全部の影を呼び戻す */
    public static void bind(ServerPlayer p) {
        if (!p.isAlive() || p.isSpectator()) return;
        Shadow s = shadow(p);
        boolean dark = dark(p);
        LivingEntity target = aim(p, dark ? 16 : 8);
        if (target != null && s.binds.stream().noneMatch(b -> b.target == target)) {
            if (!dark && !s.binds.isEmpty()) {
                say(p, "明るい所では自分の影ひとつだけ。縛れるのは1体");
                return;
            }
            if (s.free() < BIND_COST) {
                say(p, "影が足りない");
                return;
            }
            s.binds.add(new Bind(target));
            sound(p.serverLevel(), p.position(), SoundEvents.SCULK_BLOCK_SPREAD, 1.4F, 0.5F);
            sound(p.serverLevel(), p.position(), SoundEvents.SOUL_ESCAPE.value(), 0.8F, 0.6F);
            return;
        }
        if (s.binds.isEmpty()) {
            say(p, "影を伸ばす相手がいない");
            return;
        }
        recall(p);
        sound(p.serverLevel(), p.position(), SoundEvents.SCULK_BLOCK_BREAK, 1.2F, 0.5F);
    }

    /** 伸ばしている影を全部戻す */
    public static void recall(ServerPlayer p) {
        Shadow s = shadow(p);
        s.binds.forEach(b -> b.shapes.clear());
        s.binds.clear();
    }

    /** 視線の先の生き物。少しずれていても当たるようにする */
    private static LivingEntity aim(ServerPlayer p, double range) {
        Vec3 eye = p.getEyePosition();
        Vec3 end = eye.add(p.getLookAngle().scale(range));
        BlockHitResult wall = p.level().clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
        if (wall.getType() != HitResult.Type.MISS) end = wall.getLocation();
        LivingEntity best = null;
        double nearest = Double.MAX_VALUE;
        for (LivingEntity e : p.level().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(range))) {
            if (e == p || !e.isAlive() || e instanceof ArmorStand || e.isSpectator() || p.isAlliedTo(e)) continue;
            if (e instanceof Player other && other.isCreative()) continue;
            var hit = e.getBoundingBox().inflate(0.5).clip(eye, end);
            if (hit.isEmpty()) continue;
            double distance = eye.distanceToSqr(hit.get());
            if (distance < nearest) {
                nearest = distance;
                best = e;
            }
        }
        return best;
    }

    private static Vec3 ground(ServerLevel level, Entity source, Vec3 pos) {
        Vec3 from = pos.add(0, 0.7, 0);
        BlockHitResult hit = level.clip(new ClipContext(from, from.add(0, -5, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, source));
        return hit.getType() == HitResult.Type.MISS ? pos.add(0, 0.02, 0) : hit.getLocation().add(0, 0.02, 0);
    }

    private static void tick(ServerPlayer p) {
        Shadow s = shadow(p);
        ServerLevel level = p.serverLevel();
        if (!p.isAlive() || p.isSpectator()) {
            s.clear();
        }
        if (p.isCreative()) s.torn = 0;
        // ちぎれた影は、暗い所で休んでいると戻る
        if (s.torn > 0 && level.getGameTime() % 4 == 0 && dark(p)) s.torn--;
        for (Iterator<Bind> it = s.binds.iterator(); it.hasNext(); ) {
            Bind b = it.next();
            LivingEntity target = b.target;
            boolean lost = !target.isAlive() || target.isRemoved() || target.level() != level || target.distanceToSqr(p) > 24 * 24;
            if (lost || ++b.age > BIND_TICKS) {
                b.shapes.clear();
                it.remove();
                continue;
            }
            Vec3 torn = draw(level, p, b);
            if (torn != null) {
                b.shapes.clear();
                it.remove();
                if (!p.isCreative()) s.torn += BIND_COST;
                level.sendParticles(ParticleTypes.SQUID_INK, torn.x, torn.y + 0.2, torn.z, 30, 0.2, 0.2, 0.2, 0.08);
                sound(level, torn, SoundEvents.SCULK_SHRIEKER_BREAK, 1.4F, 1.4F);
                say(p, "光で影がちぎれた");
                continue;
            }
            if (b.age >= REACH_TICKS) hold(b);
        }
        // 足元の影は、貸し出したりちぎれたりした分だけ小さくなる
        s.pool.begin();
        if (s.free() < TOTAL) {
            Vec3 feet = ground(level, p, p.position());
            s.pool.flatMark(level, feet.add(0, 0.004, 0), 0.25 + 1.5 * s.free() / TOTAL,
                    level.getGameTime() * 0.01, ShadowRegistry.BLOB.get());
        }
        s.pool.end();
        int packed = Math.max(0, s.free()) * 1000 + s.torn;
        if (packed != s.sent) {
            s.sent = packed;
            PacketDistributor.sendToPlayer(p, new Net.ShadowGauge(Math.max(0, s.free()), s.torn));
        }
    }

    /** 影が届いた相手は、その場から動けない */
    private static void hold(Bind b) {
        LivingEntity target = b.target;
        if (b.anchor == null) {
            b.anchor = target.position();
            sound((ServerLevel) target.level(), b.anchor, SoundEvents.WARDEN_TENDRIL_CLICKS, 1.6F, 0.6F);
        }
        target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 5, 6, false, false, false));
        target.setDeltaMovement(0, Math.min(0, target.getDeltaMovement().y), 0);
        if (target instanceof Mob mob) {
            mob.getNavigation().stop();
            mob.teleportTo(b.anchor.x, mob.getY(), b.anchor.z);
        }
        target.hurtMarked = true;
    }

    /** 足元から相手まで地面を這う影と、からみつく影の手。ちぎれた時はその場所を返す */
    private static Vec3 draw(ServerLevel level, ServerPlayer p, Bind b) {
        BloodShapes shapes = b.shapes;
        Vec3 from = p.position();
        Vec3 to = b.target.position();
        Vec3 line = new Vec3(to.x - from.x, 0, to.z - from.z);
        Vec3 side = line.lengthSqr() < 0.001 ? new Vec3(1, 0, 0) : new Vec3(-line.z, 0, line.x).normalize();
        double progress = Math.min(1, b.age / (double) REACH_TICKS);
        int n = Math.max(2, Math.min(40, (int) (line.length() / 0.4)));
        Vec3[] path = new Vec3[n + 1];
        for (int i = 0; i <= n; i++) {
            double k = i / (double) n * progress;
            double wave = Math.sin(k * n * 0.8 - b.age * 0.2) * 0.16 * Math.sin(Math.PI * k);
            path[i] = ground(level, p, from.lerp(to, k).add(side.scale(wave)));
            // 自分の足元は見ない。影が通る所の光を調べる
            if (k > 0.1 && level.getBrightness(LightLayer.BLOCK, BlockPos.containing(path[i])) >= TEAR_LIGHT) {
                return path[i];
            }
        }
        shapes.begin();
        for (int i = 0; i < n; i++) {
            double k = i / (double) n;
            double width = 0.42 - 0.18 * Math.sin(Math.PI * k);
            shapes.flat(level, path[i], path[i + 1], width, ShadowRegistry.DARK.get());
            for (int edge = -1; edge <= 1; edge += 2) {
                double a = width / 2 + 0.05 + 0.07 * Math.sin(i * 1.7 + edge + b.age * 0.3);
                double c = width / 2 + 0.05 + 0.07 * Math.sin((i + 1) * 1.7 + edge + b.age * 0.3);
                Vec3 u = path[i].add(side.scale(a * edge)).add(0, 0.006, 0);
                Vec3 v = path[i + 1].add(side.scale(c * edge)).add(0, 0.006, 0);
                shapes.flat(level, u, v, 0.035, ShadowRegistry.RIM.get());
            }
        }
        if (b.age >= REACH_TICKS) {
            Vec3 base = ground(level, b.target, to);
            double width = b.target.getBbWidth();
            shapes.flatMark(level, base.add(0, 0.008, 0), width * 2.8, b.age * 0.02, ShadowRegistry.BLOB.get());
            double rise = Math.min(1, (b.age - REACH_TICKS) / 8.0);
            double height = b.target.getBbHeight() * 0.85 * rise;
            for (int s = 0; s < 4; s++) {
                Vec3 last = null;
                Vec3 lastRim = null;
                for (int i = 0; i <= 12; i++) {
                    double k = i / 12.0;
                    double angle = s * Math.PI / 2 + k * 4.2 + Math.sin(b.age * 0.09 + s) * 0.5;
                    double r = width * 0.62 + 0.22 * (1 - k) * (1 - k) - 0.06 * k;
                    Vec3 out = new Vec3(Math.cos(angle), 0, Math.sin(angle));
                    Vec3 at = base.add(out.scale(r)).add(0, height * k * (s % 2 == 0 ? 1 : 0.75), 0);
                    Vec3 rim = at.add(out.scale(0.07 * (1 - k * 0.7))).add(0, 0.03, 0);
                    if (last != null && rise > 0.05) {
                        shapes.seg(level, last, at, 0.14 * (1 - k * 0.75), ShadowRegistry.DARK.get());
                        shapes.seg(level, lastRim, rim, 0.024 * (1 - k * 0.5), ShadowRegistry.RIM.get());
                    }
                    last = at;
                    lastRim = rim;
                }
            }
        }
        shapes.end();
        return null;
    }
}
