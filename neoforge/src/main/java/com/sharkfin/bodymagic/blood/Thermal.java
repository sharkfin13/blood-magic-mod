package com.sharkfin.bodymagic.blood;

import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** 変血の温度型: 血を熱くしたり冷たくしたりする。冷やした敵を熱すると(逆も)温度差で大ダメージ */
public final class Thermal {
    private static final int THROW_COST = 8;
    private static final int POOL_COST = 15;
    private static final int FLIP_COST = 10;
    private static final int THROW_WAIT = 14;
    private static final int FLIGHT = 6;
    private static final int LAST = 100;
    private static final int MAX_POOLS = 3;
    private static final float SHOCK = 16;

    /** 飛んでいる血 */
    private static final class Shot {
        final BloodShapes shapes = new BloodShapes();
        final ServerPlayer owner;
        final ServerLevel level;
        final Vec3 from;
        final Vec3 to;
        final LivingEntity victim;
        final boolean cold;
        int age;

        Shot(ServerPlayer owner, Vec3 from, Vec3 to, LivingEntity victim, boolean cold) {
            this.owner = owner;
            this.level = owner.serverLevel();
            this.from = from;
            this.to = to;
            this.victim = victim;
            this.cold = cold;
        }
    }

    /** 温度の付いた血が体に残っている敵 */
    private static final class Heat {
        final BloodShapes shapes = new BloodShapes();
        final ServerPlayer owner;
        final LivingEntity victim;
        boolean cold;
        int left;

        Heat(ServerPlayer owner, LivingEntity victim) {
            this.owner = owner;
            this.victim = victim;
        }
    }

    /** 地面の血だまり */
    private static final class Pool {
        final BloodShapes shapes = new BloodShapes();
        final ServerPlayer owner;
        final ServerLevel level;
        final Vec3 pos;
        final boolean cold;
        int age;

        Pool(ServerPlayer owner, Vec3 pos, boolean cold) {
            this.owner = owner;
            this.level = owner.serverLevel();
            this.pos = pos;
            this.cold = cold;
        }
    }

    /** 温度差で弾ける形 */
    private static final class Shock {
        final BloodShapes shapes = new BloodShapes();
        final ServerLevel level;
        final Vec3 center;
        int age;

        Shock(ServerLevel level, Vec3 center) {
            this.level = level;
            this.center = center;
        }
    }

    private static final List<Shot> SHOTS = new ArrayList<>();
    private static final Map<UUID, Heat> HEATS = new LinkedHashMap<>();
    private static final List<Pool> POOLS = new ArrayList<>();
    private static final List<Shock> SHOCKS = new ArrayList<>();
    private static final Map<UUID, Long> NEXT = new java.util.HashMap<>();

    private static Item tone(boolean cold) {
        return cold ? BloodRegistry.COLD.get() : BloodRegistry.HOT.get();
    }

    private static void say(ServerPlayer p, String text) {
        p.displayClientMessage(Component.literal(text).withStyle(style -> style.withColor(0xFF6070)), true);
    }

    private static Vec3 middle(LivingEntity e) {
        return e.position().add(0, e.getBbHeight() * 0.55, 0);
    }

    /** Vキー: 熱血か冷血を狙った所へ飛ばす */
    public static void shoot(ServerPlayer p) {
        if (!p.isAlive() || p.isSpectator()) return;
        long now = p.level().getGameTime();
        if (NEXT.getOrDefault(p.getUUID(), 0L) > now || !Arts.enough(p, THROW_COST)) return;
        NEXT.put(p.getUUID(), now + THROW_WAIT);
        Arts.pay(p, THROW_COST);
        ServerLevel level = p.serverLevel();
        boolean cold = Lineage.cold(p);
        Vec3 eye = p.getEyePosition();
        Vec3 look = p.getLookAngle();
        Vec3 end = eye.add(look.scale(16));
        BlockHitResult wall = level.clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
        if (wall.getType() != HitResult.Type.MISS) end = wall.getLocation();
        LivingEntity victim = null;
        double best = Double.MAX_VALUE;
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(17),
                e -> Arts.canHit(p, e))) {
            if (e.getBoundingBox().inflate(0.5).clip(eye, end).isEmpty()) continue;
            double d = e.distanceToSqr(p);
            if (d < best) {
                best = d;
                victim = e;
            }
        }
        float yaw = p.getYRot() * ((float) Math.PI / 180F);
        Vec3 right = new Vec3(-Math.cos(yaw), 0, -Math.sin(yaw));
        Vec3 from = eye.add(look.scale(0.6)).add(right.scale(0.35)).add(0, -0.35, 0);
        SHOTS.add(new Shot(p, from, victim == null ? end : middle(victim), victim, cold));
        p.swing(net.minecraft.world.InteractionHand.MAIN_HAND, true);
        Arts.drops(level, from, 8, 0.08);
        Arts.sound(level, from, SoundEvents.SLIME_BLOCK_PLACE, 1, 0.9F);
        Arts.sound(level, from, cold ? SoundEvents.GLASS_HIT : SoundEvents.BUCKET_EMPTY_LAVA, 0.6F, 1.4F);
    }

    /** Zキー: 見ている地面に、熱い(冷たい)血だまりを作る */
    public static void pool(ServerPlayer p) {
        if (!p.isAlive() || p.isSpectator() || !Arts.enough(p, POOL_COST)) return;
        ServerLevel level = p.serverLevel();
        Vec3 eye = p.getEyePosition();
        BlockHitResult hit = level.clip(new ClipContext(eye, eye.add(p.getLookAngle().scale(10)),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
        if (hit.getType() == HitResult.Type.MISS || hit.getDirection() != Direction.UP) {
            say(p, "地面を見て使う");
            return;
        }
        Arts.pay(p, POOL_COST);
        if (POOLS.stream().filter(o -> o.owner.getUUID().equals(p.getUUID())).count() >= MAX_POOLS) {
            for (Pool old : POOLS) {
                if (old.owner.getUUID().equals(p.getUUID())) {
                    old.shapes.clear();
                    POOLS.remove(old);
                    break;
                }
            }
        }
        Pool pool = new Pool(p, hit.getLocation().add(0, 0.02, 0), Lineage.cold(p));
        drawPool(pool);
        POOLS.add(pool);
        Arts.drops(level, pool.pos.add(0, 0.3, 0), 14, 0.3);
        Arts.sound(level, pool.pos, SoundEvents.SLIME_BLOCK_PLACE, 1, 0.6F);
    }

    /** Xキー: 敵に付いている血の温度を、今の温度に一気に変える。変わった敵は温度差を受ける */
    public static void flip(ServerPlayer p) {
        if (!p.isAlive() || p.isSpectator()) return;
        boolean cold = Lineage.cold(p);
        List<Heat> targets = HEATS.values().stream().filter(h -> h.owner == p && h.cold != cold && h.victim.isAlive()
                && h.victim.level() == p.level() && h.victim.distanceToSqr(p) < 24 * 24).toList();
        if (targets.isEmpty()) {
            say(p, cold ? "冷やせる熱い血がない(Bで熱に)" : "熱せる冷たい血がない(Bで冷に)");
            return;
        }
        if (!Arts.enough(p, FLIP_COST)) return;
        Arts.pay(p, FLIP_COST);
        for (Heat h : targets) apply(p, h.victim, cold);
    }

    /** 敵に温度の付いた血を付ける。逆の温度が残っていれば温度差で弾ける */
    private static void apply(ServerPlayer owner, LivingEntity victim, boolean cold) {
        ServerLevel level = (ServerLevel) victim.level();
        Heat h = HEATS.get(victim.getUUID());
        if (h != null && h.cold != cold) {
            HEATS.remove(victim.getUUID());
            h.shapes.clear();
            victim.removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
            Vec3 center = middle(victim);
            SHOCKS.add(new Shock(level, center));
            Arts.drops(level, center, 50, 0.5);
            level.sendParticles(ParticleTypes.CRIT, center.x, center.y, center.z, 30, 0.4, 0.4, 0.4, 0.5);
            Arts.sound(level, center, SoundEvents.GLASS_BREAK, 1.4F, 0.6F);
            Arts.sound(level, center, SoundEvents.GENERIC_EXPLODE.value(), 0.6F, 1.6F);
            say(owner, "温度差!");
            Arts.hurt(owner, victim, SHOCK);
            return;
        }
        if (h == null || h.owner != owner) {
            if (h != null) h.shapes.clear();
            h = new Heat(owner, victim);
            HEATS.put(victim.getUUID(), h);
        }
        boolean fresh = h.left <= 0;
        h.cold = cold;
        h.left = LAST;
        if (cold) victim.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, LAST, 3), owner);
        if (fresh) Arts.hurt(owner, victim, 3);
    }

    private static boolean tickShot(Shot s) {
        s.age++;
        Vec3 to = s.victim != null && s.victim.isAlive() ? middle(s.victim) : s.to;
        double head = Math.min(1, s.age / (double) FLIGHT);
        double tail = Math.max(0, head - 0.45);
        Vec3 dir = to.subtract(s.from);
        Vec3 side = new Vec3(-dir.z, 0, dir.x).normalize();
        s.shapes.begin();
        int pieces = 8;
        Vec3 last = null;
        for (int i = 0; i <= pieces; i++) {
            double k = tail + (head - tail) * i / pieces;
            double wave = Math.sin(k * 14 - s.age) * 0.12 * (1 - k);
            Vec3 at = s.from.add(dir.scale(k)).add(side.scale(wave)).add(0, Math.sin(k * Math.PI) * 0.35, 0);
            if (last != null) s.shapes.seg(s.level, last, at, 0.04 + 0.14 * i / pieces, tone(s.cold));
            last = at;
        }
        s.shapes.end();
        if (s.age < FLIGHT) return false;
        Arts.drops(s.level, to, 14, 0.25);
        Arts.sound(s.level, to, SoundEvents.SLIME_BLOCK_BREAK, 1, 0.8F);
        if (s.victim != null && s.victim.isAlive()) apply(s.owner, s.victim, s.cold);
        return true;
    }

    /** 体に付いた血。熱い血は泡立って跳ね、冷たい血は結晶になって生える */
    private static boolean tickHeat(Heat h) {
        LivingEntity v = h.victim;
        if (!v.isAlive() || v.isRemoved() || --h.left < 0 || h.owner.hasDisconnected()) return true;
        ServerLevel level = (ServerLevel) v.level();
        double radius = v.getBbWidth() * 0.55;
        h.shapes.begin();
        for (int i = 0; i < 9; i++) {
            double a = i * 2.4;
            double y = v.getBbHeight() * (0.15 + 0.75 * (i / 9.0));
            Vec3 out = new Vec3(Math.cos(a), 0, Math.sin(a));
            Vec3 base = v.position().add(out.scale(radius)).add(0, y, 0);
            if (h.cold) {
                h.shapes.seg(level, base, base.add(out.scale(0.28)).add(0, 0.16, 0), 0.11, tone(true));
                h.shapes.seg(level, base.add(out.scale(0.24)).add(0, 0.14, 0), base.add(out.scale(0.42)).add(0, 0.25, 0),
                        0.04, tone(true));
            } else {
                double k = ((h.left + i * 5) % 12) / 12.0;
                Vec3 at = base.add(out.scale(k * 0.2)).add(0, k * 0.45, 0);
                h.shapes.seg(level, at, at.add(0, 0.11 * (1 - k) + 0.04, 0), 0.13 * (1 - k) + 0.03, tone(false));
            }
        }
        h.shapes.end();
        if (h.left % 20 == 0 && !h.cold) {
            Arts.hurt(h.owner, v, 2);
            level.sendParticles(ParticleTypes.SMALL_FLAME, v.getX(), v.getY(0.6), v.getZ(), 8, 0.25, 0.35, 0.25, 0.02);
            Arts.sound(level, v.position(), SoundEvents.LAVA_POP, 0.8F, 1.2F);
        }
        if (h.left % 10 == 0 && h.cold) {
            level.sendParticles(ParticleTypes.SNOWFLAKE, v.getX(), v.getY(0.6), v.getZ(), 4, 0.3, 0.4, 0.3, 0.01);
        }
        return false;
    }

    private static void drawPool(Pool o) {
        o.shapes.begin();
        o.shapes.splat(o.level, o.pos, 1.8, 0.4);
        for (int i = 0; i < 12; i++) {
            double a = i * 2.4;
            double r = 0.2 + (i % 4) * 0.25;
            Vec3 base = o.pos.add(Math.cos(a) * r, 0, Math.sin(a) * r);
            if (o.cold) {
                double height = 0.2 + (i % 3) * 0.14;
                Vec3 tip = base.add(Math.cos(a) * 0.1, height, Math.sin(a) * 0.1);
                o.shapes.seg(o.level, base, base.lerp(tip, 0.65), 0.13, tone(true));
                o.shapes.seg(o.level, base.lerp(tip, 0.55), tip, 0.05, tone(true));
            } else {
                double k = ((o.age + i * 7) % 16) / 16.0;
                Vec3 at = base.add(0, k * 0.4, 0);
                o.shapes.seg(o.level, at, at.add(0, 0.05 + 0.08 * (1 - k), 0), 0.17 * (1 - k) + 0.02, tone(false));
            }
        }
        o.shapes.end();
    }

    private static boolean tickPool(Pool o) {
        if (o.owner.hasDisconnected() || !o.owner.isAlive() || o.age++ > 400) return true;
        if (!o.cold && o.age % 2 == 0) drawPool(o);
        if (!o.cold && o.age % 14 == 0) Arts.sound(o.level, o.pos, SoundEvents.LAVA_POP, 0.5F, 0.8F);
        if (o.age % 5 != 0) return false;
        for (LivingEntity e : o.level.getEntitiesOfClass(LivingEntity.class, new AABB(o.pos, o.pos).inflate(1.2, 1.2, 1.2),
                e -> Arts.canHit(o.owner, e) && (e instanceof Enemy || e instanceof Player
                        || e instanceof Mob mob && mob.getTarget() == o.owner))) {
            Heat h = HEATS.get(e.getUUID());
            // 同じ温度が十分残っている間は、付け直さない
            if (h == null || h.cold != o.cold || h.left < LAST - 30) apply(o.owner, e, o.cold);
        }
        return false;
    }

    private static boolean tickShock(Shock s) {
        if (++s.age > 9) return true;
        double grow = Math.min(1, s.age / 3.0);
        double fade = Math.max(0, (s.age - 4) / 6.0);
        s.shapes.begin();
        for (int i = 0; i < 16; i++) {
            double a = i * 2.4;
            double y = 1 - 2.0 * (i + 0.5) / 16;
            double r = Math.sqrt(1 - y * y);
            Vec3 dir = new Vec3(Math.cos(a) * r, y, Math.sin(a) * r);
            Vec3 from = s.center.add(dir.scale(fade * 1.4));
            s.shapes.seg(s.level, from, s.center.add(dir.scale(2.0 * grow)), 0.2 * (1 - fade), tone(i % 2 == 0));
        }
        s.shapes.end();
        return false;
    }

    private static void tick() {
        // ダメージで他の一覧が変わることがあるので、写しを回す
        for (Shot s : new ArrayList<>(SHOTS)) {
            if (tickShot(s)) {
                s.shapes.clear();
                SHOTS.remove(s);
            }
        }
        for (Heat h : new ArrayList<>(HEATS.values())) {
            if (HEATS.get(h.victim.getUUID()) == h && tickHeat(h)) {
                h.shapes.clear();
                HEATS.remove(h.victim.getUUID(), h);
            }
        }
        for (Pool o : new ArrayList<>(POOLS)) {
            if (tickPool(o)) {
                o.shapes.clear();
                POOLS.remove(o);
            }
        }
        SHOCKS.removeIf(s -> {
            boolean done = tickShock(s);
            if (done) s.shapes.clear();
            return done;
        });
    }

    private static void clearAll() {
        SHOTS.forEach(s -> s.shapes.clear());
        HEATS.values().forEach(h -> h.shapes.clear());
        POOLS.forEach(o -> o.shapes.clear());
        SHOCKS.forEach(s -> s.shapes.clear());
        SHOTS.clear();
        HEATS.clear();
        POOLS.clear();
        SHOCKS.clear();
        NEXT.clear();
    }

    public static void register() {
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) -> tick());
        NeoForge.EVENT_BUS.addListener((ServerStoppingEvent event) -> clearAll());
    }
}
