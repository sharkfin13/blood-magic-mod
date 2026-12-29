package com.sharkfin.bodymagic.blood;

import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** 変血の爆型: 血を爆ぜる性質に変えて付け、好きな時に起爆する。地形は壊さない */
public final class Blast {
    private static final int THROW_COST = 8;
    private static final int POOL_COST = 15;
    private static final int FIRE_COST = 5;
    private static final int THROW_WAIT = 14;
    private static final int FLIGHT = 6;
    private static final int LIFE = 600;
    private static final int MAX = 8;
    private static final float DAMAGE = 7;

    /** 敵か地面に付いた爆血。power は爆発の大きさ */
    private static final class Charge {
        final BloodShapes shapes = new BloodShapes();
        final ServerPlayer owner;
        final ServerLevel level;
        final LivingEntity victim;
        Vec3 pos;
        int power;
        int age;

        Charge(ServerPlayer owner, LivingEntity victim, Vec3 pos, int power) {
            this.owner = owner;
            this.level = owner.serverLevel();
            this.victim = victim;
            this.pos = pos;
            this.power = power;
        }
    }

    /** 飛んでいる血 */
    private static final class Shot {
        final BloodShapes shapes = new BloodShapes();
        final ServerPlayer owner;
        final Vec3 from;
        final Vec3 to;
        final LivingEntity victim;
        int age;

        Shot(ServerPlayer owner, Vec3 from, Vec3 to, LivingEntity victim) {
            this.owner = owner;
            this.from = from;
            this.to = to;
            this.victim = victim;
        }
    }

    /** 爆発の形 */
    private static final class Boom {
        final BloodShapes shapes = new BloodShapes();
        final ServerLevel level;
        final Vec3 center;
        final double size;
        int age;

        Boom(ServerLevel level, Vec3 center, double size) {
            this.level = level;
            this.center = center;
            this.size = size;
        }
    }

    private static final List<Charge> CHARGES = new ArrayList<>();
    private static final List<Shot> SHOTS = new ArrayList<>();
    private static final List<Boom> BOOMS = new ArrayList<>();
    private static final Map<UUID, Long> NEXT = new HashMap<>();

    private static void say(ServerPlayer p, String text) {
        p.displayClientMessage(Component.literal(text).withStyle(style -> style.withColor(0xFF6070)), true);
    }

    private static Vec3 middle(LivingEntity e) {
        return e.position().add(0, e.getBbHeight() * 0.55, 0);
    }

    /** Vキー: 爆血を飛ばして付ける */
    public static void shoot(ServerPlayer p) {
        if (!p.isAlive() || p.isSpectator()) return;
        long now = p.level().getGameTime();
        if (NEXT.getOrDefault(p.getUUID(), 0L) > now || !Arts.enough(p, THROW_COST)) return;
        NEXT.put(p.getUUID(), now + THROW_WAIT);
        Arts.pay(p, THROW_COST);
        ServerLevel level = p.serverLevel();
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
        // 何にも当たらない時は、その下の地面に落ちる
        if (victim == null && wall.getType() == HitResult.Type.MISS) {
            BlockHitResult down = level.clip(new ClipContext(end, end.add(0, -12, 0), ClipContext.Block.COLLIDER,
                    ClipContext.Fluid.NONE, p));
            end = down.getLocation();
        }
        SHOTS.add(new Shot(p, from, victim == null ? end : middle(victim), victim));
        p.swing(net.minecraft.world.InteractionHand.MAIN_HAND, true);
        Arts.drops(level, from, 8, 0.08);
        Arts.sound(level, from, SoundEvents.SLIME_BLOCK_PLACE, 1, 0.9F);
    }

    /** Zキー: 見ている地面に、大きい爆血だまりを仕掛ける */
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
        add(new Charge(p, null, hit.getLocation().add(0, 0.02, 0), 3));
        Arts.sound(level, hit.getLocation(), SoundEvents.SLIME_BLOCK_PLACE, 1, 0.5F);
    }

    /** Xキー: 付けた爆血を全部起爆する */
    public static void detonate(ServerPlayer p) {
        if (!p.isAlive() || p.isSpectator()) return;
        List<Charge> mine = CHARGES.stream().filter(c -> c.owner == p && c.level == p.level()
                && c.pos.distanceToSqr(p.position()) < 32 * 32).toList();
        if (mine.isEmpty()) {
            say(p, "起爆できる血がない");
            return;
        }
        if (!Arts.enough(p, FIRE_COST)) return;
        Arts.pay(p, FIRE_COST);
        for (Charge c : mine) {
            CHARGES.remove(c);
            c.shapes.clear();
            explode(p, c);
        }
    }

    private static void explode(ServerPlayer owner, Charge c) {
        ServerLevel level = c.level;
        Vec3 center = c.victim != null ? c.pos : c.pos.add(0, 0.3, 0);
        double radius = 1.8 + c.power * 0.5;
        BOOMS.add(new Boom(level, center, radius));
        level.sendParticles(ParticleTypes.EXPLOSION, center.x, center.y, center.z, c.power, 0.4, 0.3, 0.4, 0);
        level.sendParticles(ParticleTypes.FLAME, center.x, center.y, center.z, 12 * c.power, 0.2, 0.2, 0.2, 0.15);
        Arts.drops(level, center, 20 * c.power, 0.6);
        Arts.sound(level, center, SoundEvents.GENERIC_EXPLODE.value(), 1.4F, 1.1F);
        Arts.sound(level, center, SoundEvents.SLIME_BLOCK_BREAK, 1.4F, 0.5F);
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(center, center).inflate(radius),
                e -> Arts.canHit(owner, e) && middle(e).distanceTo(center) < radius + e.getBbWidth())) {
            Arts.hurt(owner, e, DAMAGE + c.power * 3);
            Vec3 away = e.position().subtract(center).multiply(1, 0, 1);
            if (away.lengthSqr() > 0.001) {
                away = away.normalize().scale(0.5);
                e.push(away.x, 0.35, away.z);
                e.hurtMarked = true;
            }
        }
    }

    private static void add(Charge charge) {
        List<Charge> mine = CHARGES.stream().filter(c -> c.owner.getUUID().equals(charge.owner.getUUID())).toList();
        if (mine.size() >= MAX) {
            mine.get(0).shapes.clear();
            CHARGES.remove(mine.get(0));
        }
        CHARGES.add(charge);
    }

    /** 同じ敵に何度も当てると、1つの大きい爆血になる */
    private static void stick(ServerPlayer owner, LivingEntity victim) {
        for (Charge c : CHARGES) {
            if (c.owner == owner && c.victim == victim) {
                c.power = Math.min(3, c.power + 1);
                c.age = 0;
                return;
            }
        }
        add(new Charge(owner, victim, middle(victim), 1));
    }

    private static boolean tickShot(Shot s) {
        ServerLevel level = s.owner.serverLevel();
        s.age++;
        Vec3 to = s.victim != null && s.victim.isAlive() ? middle(s.victim) : s.to;
        double head = Math.min(1, s.age / (double) FLIGHT);
        double tail = Math.max(0, head - 0.3);
        Vec3 dir = to.subtract(s.from);
        s.shapes.begin();
        Vec3 last = null;
        for (int i = 0; i <= 5; i++) {
            double k = tail + (head - tail) * i / 5;
            Vec3 at = s.from.add(dir.scale(k)).add(0, Math.sin(k * Math.PI) * 0.35, 0);
            if (last != null) s.shapes.seg(level, last, at, 0.06 + 0.04 * i, BloodRegistry.HOT.get());
            last = at;
        }
        s.shapes.end();
        if (s.age < FLIGHT) return false;
        Arts.drops(level, to, 12, 0.2);
        Arts.sound(level, to, SoundEvents.SLIME_BLOCK_BREAK, 1, 0.8F);
        if (s.victim != null && s.victim.isAlive()) stick(s.owner, s.victim);
        else add(new Charge(s.owner, null, to, 1));
        return true;
    }

    /** 付いた爆血は脈打つ。敵に付いた物は体に沿って、地面の物は血だまりになる */
    private static boolean tickCharge(Charge c) {
        if (c.owner.hasDisconnected() || !c.owner.isAlive() || ++c.age > LIFE) return true;
        if (c.victim != null) {
            // 付いた相手が先に倒れたら、血はそのまま消える
            if (!c.victim.isAlive() || c.victim.isRemoved()) return true;
            c.pos = middle(c.victim);
        }
        double beat = 1 + 0.25 * Math.max(0, Math.sin(c.age * 0.45));
        c.shapes.begin();
        if (c.victim != null) {
            double radius = c.victim.getBbWidth() * 0.55;
            for (int i = 0; i < 3 + c.power * 3; i++) {
                double a = i * 2.4;
                Vec3 base = c.pos.add(Math.cos(a) * radius, ((i % 3) - 1) * 0.3, Math.sin(a) * radius);
                c.shapes.seg(c.level, base, base.add(Math.cos(a) * 0.14 * beat, 0.03, Math.sin(a) * 0.14 * beat),
                        (0.14 + 0.03 * c.power) * beat, i % 2 == 0 ? BloodRegistry.HOT.get() : BloodRegistry.CLOT.get());
            }
        } else {
            c.shapes.splat(c.level, c.pos, 0.6 + c.power * 0.45, 0.7);
            for (int i = 0; i < 2 + c.power * 2; i++) {
                double a = i * 2.4;
                double r = i == 0 ? 0 : 0.2 + (i % 3) * 0.18;
                Vec3 base = c.pos.add(Math.cos(a) * r, 0, Math.sin(a) * r);
                c.shapes.seg(c.level, base, base.add(0, (0.12 + 0.04 * (i % 3)) * beat, 0), (0.16 + 0.02 * c.power) * beat,
                        BloodRegistry.HOT.get());
            }
        }
        c.shapes.end();
        return false;
    }

    private static boolean tickBoom(Boom b) {
        if (++b.age > 8) return true;
        double grow = Math.min(1, b.age / 3.0);
        double fade = Math.max(0, (b.age - 3) / 6.0);
        b.shapes.begin();
        for (int i = 0; i < 20; i++) {
            double a = i * 2.4;
            double y = 1 - 2.0 * (i + 0.5) / 20;
            double r = Math.sqrt(1 - y * y);
            Vec3 dir = new Vec3(Math.cos(a) * r, Math.abs(y), Math.sin(a) * r);
            b.shapes.seg(b.level, b.center.add(dir.scale(fade * b.size * 0.8)), b.center.add(dir.scale(b.size * grow)),
                    0.24 * (1 - fade), i % 2 == 0 ? BloodRegistry.HOT.get() : BloodRegistry.FLUID.get());
        }
        b.shapes.end();
        return false;
    }

    private static void tick() {
        for (Shot s : new ArrayList<>(SHOTS)) {
            if (tickShot(s)) {
                s.shapes.clear();
                SHOTS.remove(s);
            }
        }
        CHARGES.removeIf(c -> {
            boolean done = tickCharge(c);
            if (done) c.shapes.clear();
            return done;
        });
        BOOMS.removeIf(b -> {
            boolean done = tickBoom(b);
            if (done) b.shapes.clear();
            return done;
        });
    }

    public static void register() {
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) -> tick());
        NeoForge.EVENT_BUS.addListener((ServerStoppingEvent event) -> {
            SHOTS.forEach(s -> s.shapes.clear());
            CHARGES.forEach(c -> c.shapes.clear());
            BOOMS.forEach(b -> b.shapes.clear());
            SHOTS.clear();
            CHARGES.clear();
            BOOMS.clear();
            NEXT.clear();
        });
    }
}
