package com.sharkfin.bodymagic.shadow;

import com.sharkfin.bodymagic.Net;
import com.sharkfin.bodymagic.blood.BloodShapes;
import net.minecraft.core.BlockPos;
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
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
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
    private static final int CLONE_COST = 50;
    private static final int DIVE_TICKS = 120;
    /** 潜った後、次に潜れるまで */
    private static final int DIVE_WAIT = 200;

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
        final List<ShadowClone> clones = new ArrayList<>();
        int torn;
        /** 潜っている時間。潜っていなければ -1 */
        int dive = -1;
        int wait;
        String sent = "";

        int free() {
            if (dive >= 0) return 0;
            return Math.max(0, TOTAL - torn - binds.size() * BIND_COST - clones.size() * CLONE_COST);
        }

        void clear() {
            binds.forEach(b -> b.shapes.clear());
            binds.clear();
            clones.forEach(c -> c.shapes.clear());
            clones.clear();
            pool.clear();
        }
    }

    private static final Map<UUID, Shadow> SHADOWS = new HashMap<>();

    public static void register() {
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) -> {
            for (ServerPlayer p : event.getServer().getPlayerList().getPlayers()) tick(p);
            ShadowShards.tick();
        });
        // 分身に引きつけられた敵と、潜っている相手は、狙い直せない
        NeoForge.EVENT_BUS.addListener((LivingChangeTargetEvent event) -> {
            if (!(event.getNewAboutToBeSetTarget() instanceof ServerPlayer p)) return;
            Shadow s = SHADOWS.get(p.getUUID());
            if (s == null) return;
            UUID id = event.getEntity().getUUID();
            if (s.dive >= 0 || s.clones.stream().anyMatch(c -> c.lured.contains(id))) event.setCanceled(true);
        });
        // 潜ったまま攻撃すると、影から出る
        NeoForge.EVENT_BUS.addListener((AttackEntityEvent event) -> {
            if (event.getEntity() instanceof ServerPlayer p && shadow(p).dive >= 0) surface(p);
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent event) -> {
            if (event.getEntity() instanceof ServerPlayer p) shadow(p).sent = "";
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent event) -> {
            Shadow s = SHADOWS.remove(event.getEntity().getUUID());
            if (s != null) s.clear();
        });
        NeoForge.EVENT_BUS.addListener((ServerStoppingEvent event) -> {
            SHADOWS.values().forEach(Shadow::clear);
            SHADOWS.clear();
            ShadowShards.clearAll();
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
        p.displayClientMessage(Component.literal(text).withStyle(style -> style.withColor(0xB490F0)), true);
    }

    /** キーを押した時: 狙った相手がいれば縛る。いなければ全部の影を呼び戻す */
    public static void bind(ServerPlayer p) {
        if (!p.isAlive() || p.isSpectator()) return;
        Shadow s = shadow(p);
        if (s.dive >= 0) {
            surface(p);
            return;
        }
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
        s.clones.forEach(ShadowClone::shatter);
        s.clones.clear();
        if (s.dive >= 0) surface(p);
    }

    /** Zキー: 影分身。明るい所では1体だけ */
    public static void split(ServerPlayer p) {
        if (!p.isAlive() || p.isSpectator()) return;
        Shadow s = shadow(p);
        if (s.dive >= 0) return;
        if (!dark(p) && !s.clones.isEmpty()) {
            say(p, "明るい所では自分の影ひとつだけ。分身は1体");
            return;
        }
        if (s.free() < CLONE_COST) {
            say(p, "影が足りない(分身は" + CLONE_COST + ")");
            return;
        }
        s.clones.add(new ShadowClone(p));
        // 分身と入れ替わるように、少しだけ姿が消える
        p.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 30, 0, false, false, true));
        sendDive(p, 30);
        sound(p.serverLevel(), p.position(), SoundEvents.SCULK_CATALYST_BLOOM, 1.4F, 0.6F);
        sound(p.serverLevel(), p.position(), SoundEvents.ILLUSIONER_MIRROR_MOVE, 0.8F, 0.6F);
    }

    /** Xキー: 影潜り。暗い所で、影が全部そろっている時だけの大技 */
    public static void dive(ServerPlayer p) {
        if (!p.isAlive() || p.isSpectator()) return;
        Shadow s = shadow(p);
        if (s.dive >= 0) {
            surface(p);
            return;
        }
        if (!dark(p)) {
            say(p, "影潜りは暗い所でしか使えない");
            return;
        }
        if (s.free() < TOTAL) {
            say(p, "影が全部そろっていないと潜れない");
            return;
        }
        if (s.wait > 0) {
            say(p, "まだ潜れない(あと" + (s.wait + 19) / 20 + "秒)");
            return;
        }
        s.dive = 0;
        for (Mob mob : p.level().getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(24))) {
            if (mob.getTarget() == p) mob.setTarget(null);
        }
        ShadowShards.burst(p.serverLevel(), p.position().add(0, 0.6, 0), 30);
        sound(p.serverLevel(), p.position(), SoundEvents.SCULK_BLOCK_SPREAD, 1.6F, 0.5F);
        sound(p.serverLevel(), p.position(), SoundEvents.SOUL_ESCAPE.value(), 1.2F, 0.5F);
        sendDive(p, DIVE_TICKS);
    }

    private static void surface(ServerPlayer p) {
        Shadow s = shadow(p);
        s.dive = -1;
        s.wait = DIVE_WAIT;
        p.removeEffect(MobEffects.INVISIBILITY);
        sendDive(p, 0);
        ShadowShards.burst(p.serverLevel(), p.position().add(0, 0.4, 0), 30);
        sound(p.serverLevel(), p.position(), SoundEvents.SCULK_BLOCK_BREAK, 1.6F, 0.6F);
    }

    /** 見た目を消す時間を周りの人に伝える。0なら元に戻す */
    private static void sendDive(ServerPlayer p, int ticks) {
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(p, new Net.Dive(p.getId(), ticks));
    }

    private static void diving(ServerPlayer p, Shadow s) {
        if (s.dive < 0) return;
        // 足元が明るくなったら、影にいられない
        if (++s.dive > DIVE_TICKS || !dark(p)) {
            surface(p);
            return;
        }
        p.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 10, 0, false, false, false));
        p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 10, 2, false, false, false));
        p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 10, 2, false, false, false));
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
            if (s.dive >= 0) surface(p);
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
                ShadowShards.burst(level, torn.add(0, 0.2, 0), 28);
                sound(level, torn, SoundEvents.SCULK_SHRIEKER_BREAK, 1.4F, 1.4F);
                say(p, "光で影がちぎれた");
                continue;
            }
            if (b.age >= REACH_TICKS) hold(b);
        }
        for (Iterator<ShadowClone> it = s.clones.iterator(); it.hasNext(); ) {
            ShadowClone clone = it.next();
            if (clone.tick(p)) {
                clone.shatter();
                it.remove();
            }
        }
        if (s.wait > 0) s.wait--;
        diving(p, s);
        // 足元の影は、貸し出したりちぎれたりした分だけ小さくなる
        s.pool.begin();
        Vec3 feet = ground(level, p, p.position());
        if (s.dive >= 0) {
            // 潜っている間は、大きな影だまりが動く
            s.pool.flatMark(level, feet.add(0, 0.004, 0), 2.1, 0, ShadowRegistry.BLOB.get());
            for (int i = 0; i < 20; i++) {
                double a0 = i * Math.PI / 10;
                double a1 = (i + 1) * Math.PI / 10;
                s.pool.flat(level, feet.add(Math.cos(a0) * 0.72, 0.012, Math.sin(a0) * 0.72),
                        feet.add(Math.cos(a1) * 0.72, 0.012, Math.sin(a1) * 0.72), 0.03, ShadowRegistry.RIM.get());
            }
        } else if (s.free() < TOTAL) {
            s.pool.flatMark(level, feet.add(0, 0.004, 0), 0.25 + 1.5 * s.free() / TOTAL, 0, ShadowRegistry.BLOB.get());
        }
        s.pool.end();
        int bindLeft = s.binds.isEmpty() ? 0 : Math.max(0, 100 - s.binds.get(0).age * 100 / BIND_TICKS);
        Net.ShadowGauge now = new Net.ShadowGauge(s.free(), s.torn, dark(p) ? 1 : 0,
                s.dive >= 0 ? 100 : s.binds.size() * 10 + s.clones.size(), (s.wait + 19) / 20, bindLeft);
        String key = now.toString();
        if (!key.equals(s.sent)) {
            s.sent = key;
            PacketDistributor.sendToPlayer(p, now);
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
        // 区切りの数は固定。動くたびに部品が入れ替わって揺れて見えないようにする
        int n = 24;
        Vec3[] path = new Vec3[n + 1];
        for (int i = 0; i <= n; i++) {
            double k = i / (double) n * progress;
            double wave = Math.sin(k * line.length() * 2 - b.age * 0.2) * 0.16 * Math.sin(Math.PI * k);
            path[i] = ground(level, p, from.lerp(to, k).add(side.scale(wave)));
            // 自分の足元は見ない。影が通る所の光を調べる
            if (k > 0.1 && level.getBrightness(LightLayer.BLOCK, BlockPos.containing(path[i])) >= TEAR_LIGHT) {
                return path[i];
            }
        }
        shapes.begin();
        for (int i = 0; i < n; i++) {
            double k = i / (double) n;
            double width = 0.34 - 0.14 * Math.sin(Math.PI * k);
            double next = 0.34 - 0.14 * Math.sin(Math.PI * (i + 1) / n);
            shapes.flat(level, path[i], path[i + 1], width, ShadowRegistry.DARK.get());
            for (int edge = -1; edge <= 1; edge += 2) {
                Vec3 u = path[i].add(side.scale((width / 2 + 0.015) * edge)).add(0, 0.006, 0);
                Vec3 v = path[i + 1].add(side.scale((next / 2 + 0.015) * edge)).add(0, 0.006, 0);
                shapes.flat(level, u, v, 0.025, ShadowRegistry.RIM.get());
            }
        }
        if (b.age >= REACH_TICKS) {
            Vec3 base = ground(level, b.target, to);
            double width = b.target.getBbWidth();
            shapes.flatMark(level, base.add(0, 0.008, 0), width * 2.4, 0, ShadowRegistry.BLOB.get());
            // 体を締める影の輪。下から順に締まって、あとは動かない
            double[] heights = {0.24, 0.56};
            for (int ring = 0; ring < heights.length; ring++) {
                double close = Math.min(1, Math.max(0, (b.age - REACH_TICKS - ring * 3) / 6.0));
                if (close <= 0) continue;
                double r = width * (1.2 - 0.6 * close);
                Vec3 centre = base.add(0, b.target.getBbHeight() * heights[ring] * close, 0);
                for (int i = 0; i < 16; i++) {
                    double a0 = i * Math.PI / 8;
                    double a1 = (i + 1) * Math.PI / 8;
                    Vec3 u = centre.add(Math.cos(a0) * r, 0, Math.sin(a0) * r);
                    Vec3 v = centre.add(Math.cos(a1) * r, 0, Math.sin(a1) * r);
                    shapes.seg(level, u, v, 0.07, ShadowRegistry.DARK.get());
                    shapes.seg(level, u.add(0, 0.045, 0), v.add(0, 0.045, 0), 0.018, ShadowRegistry.RIM.get());
                }
            }
        }
        shapes.end();
        return null;
    }
}
