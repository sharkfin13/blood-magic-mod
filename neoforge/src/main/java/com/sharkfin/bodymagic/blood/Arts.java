package com.sharkfin.bodymagic.blood;

import com.sharkfin.bodymagic.BodyMagic;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import yesman.epicfight.api.event.EpicFightEventHooks;
import yesman.epicfight.skill.SkillCategories;
import yesman.epicfight.world.capabilities.entitypatch.player.ServerPlayerPatch;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** 血の技: 血の罠、付着と起爆、飛ぶ斬撃、血の瓶 */
public final class Arts {
    private static final int TRAP_COST = 15;
    private static final int DETONATE_COST = 10;
    private static final int MAX_TRAPS = 3;
    private static final int MAX_STACKS = 5;

    /** 地面に垂らした血の罠 */
    private static final class Trap {
        final BloodShapes shapes = new BloodShapes();
        final ServerPlayer owner;
        final ServerLevel level;
        final Vec3 pos;
        int age;
        /** 刃が飛び出してからの時間。まだなら -1 */
        int burst = -1;

        Trap(ServerPlayer owner, Vec3 pos) {
            this.owner = owner;
            this.level = owner.serverLevel();
            this.pos = pos;
        }
    }

    /** 敵に付いた血 */
    private static final class Mark {
        final ServerPlayer owner;
        final LivingEntity victim;
        int stacks;
        int left;

        Mark(ServerPlayer owner, LivingEntity victim) {
            this.owner = owner;
            this.victim = victim;
        }
    }

    /** 起爆した時の、体から突き出る刃 */
    private static final class Burst {
        final BloodShapes shapes = new BloodShapes();
        final LivingEntity victim;
        final int stacks;
        int age;

        Burst(LivingEntity victim, int stacks) {
            this.victim = victim;
            this.stacks = stacks;
        }
    }

    /** 飛んでいく血の斬撃 */
    private static final class Slash {
        final BloodShapes shapes = new BloodShapes();
        final ServerPlayer owner;
        final Set<UUID> hit = new HashSet<>();
        Vec3 pos;
        Vec3 dir;
        /** 剣を振り切るまで待つ */
        int delay = 10;
        int age;

        Slash(ServerPlayer owner) {
            this.owner = owner;
        }
    }

    private static final List<Trap> TRAPS = new ArrayList<>();
    private static final Map<UUID, Mark> MARKS = new LinkedHashMap<>();
    private static final List<Burst> BURSTS = new ArrayList<>();
    private static final List<Slash> SLASHES = new ArrayList<>();
    /** 血の技でダメージを与えている最中 */
    private static boolean casting;

    private static boolean canHit(ServerPlayer owner, LivingEntity e) {
        if (e == owner || !e.isAlive() || e instanceof ArmorStand || owner.isAlliedTo(e)) return false;
        if (e instanceof OwnableEntity pet && owner.getUUID().equals(pet.getOwnerUUID())) return false;
        return !(e instanceof Player other) || owner.canHarmPlayer(other);
    }

    private static void hurt(ServerPlayer owner, LivingEntity victim, float damage) {
        casting = true;
        victim.invulnerableTime = 0;
        victim.hurt(victim.damageSources().indirectMagic(owner, owner), damage);
        casting = false;
    }

    private static void sound(ServerLevel level, Vec3 pos, SoundEvent sound, float volume, float pitch) {
        level.playSound(null, pos.x, pos.y, pos.z, sound, SoundSource.PLAYERS, volume, pitch);
    }

    private static void drops(ServerLevel level, Vec3 pos, int count, double spread) {
        level.sendParticles(BloodRegistry.DROP.get(), pos.x, pos.y, pos.z, count, spread, spread, spread, 0);
    }

    private static boolean enough(ServerPlayer p, int cost) {
        if (p.isCreative() || Gauge.get(p) >= cost) return true;
        p.displayClientMessage(Component.literal("血が足りない"), true);
        return false;
    }

    private static void pay(ServerPlayer p, int cost) {
        if (p.isCreative()) return;
        Gauge.spend(p, cost);
        Mastery.add(p, "blood", cost);
    }

    /** Zキー: 見ている地面に血を垂らして罠にする */
    public static void trap(ServerPlayer p) {
        if (!p.isAlive() || p.isSpectator() || !enough(p, TRAP_COST)) return;
        ServerLevel level = p.serverLevel();
        Vec3 eye = p.getEyePosition();
        BlockHitResult hit = level.clip(new ClipContext(eye, eye.add(p.getLookAngle().scale(10)),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
        Vec3 at = hit.getLocation();
        if (hit.getType() == HitResult.Type.MISS || hit.getDirection() != net.minecraft.core.Direction.UP) {
            p.displayClientMessage(Component.literal("地面を見て使う"), true);
            return;
        }
        pay(p, TRAP_COST);
        long mine = TRAPS.stream().filter(t -> t.owner.getUUID().equals(p.getUUID())).count();
        if (mine >= MAX_TRAPS) {
            for (Trap old : TRAPS) {
                if (old.owner.getUUID().equals(p.getUUID())) {
                    old.shapes.clear();
                    TRAPS.remove(old);
                    break;
                }
            }
        }
        Trap trap = new Trap(p, at.add(0, 0.02, 0));
        trap.shapes.begin();
        trap.shapes.splat(level, trap.pos.add(0, -0.065, 0), 1.6, 0.4);
        for (int i = 0; i < 5; i++) {
            double a = i * 2.4;
            trap.shapes.splat(level, trap.pos.add(Math.cos(a) * 0.7, -0.06 + i * 0.001, Math.sin(a) * 0.7), 0.45, a);
        }
        trap.shapes.end();
        TRAPS.add(trap);
        drops(level, p.position().add(0, 0.9, 0), 8, 0.15);
        drops(level, trap.pos.add(0, 0.3, 0), 12, 0.3);
        sound(level, trap.pos, SoundEvents.SLIME_BLOCK_PLACE, 1, 0.6F);
    }

    /** 血の武器で斬った相手に血を付ける */
    static void mark(ServerPlayer p, LivingEntity victim) {
        Mark m = MARKS.get(victim.getUUID());
        if (m == null || m.owner != p) {
            m = new Mark(p, victim);
            MARKS.put(victim.getUUID(), m);
        }
        m.stacks = Math.min(MAX_STACKS, m.stacks + 1);
        m.left = 600;
    }

    /** Xキー: 付けた血を、内側から刃にする */
    public static void detonate(ServerPlayer p) {
        if (!p.isAlive() || p.isSpectator()) return;
        List<Mark> targets = MARKS.values().stream().filter(m -> m.owner == p && m.victim.isAlive()
                && m.victim.level() == p.level() && m.victim.distanceToSqr(p) < 24 * 24).toList();
        if (targets.isEmpty()) {
            p.displayClientMessage(Component.literal("血が付いた敵がいない"), true);
            return;
        }
        if (!enough(p, DETONATE_COST)) return;
        pay(p, DETONATE_COST);
        for (Mark m : targets) {
            MARKS.remove(m.victim.getUUID());
            ServerLevel level = p.serverLevel();
            Vec3 center = m.victim.position().add(0, m.victim.getBbHeight() * 0.55, 0);
            BURSTS.add(new Burst(m.victim, m.stacks));
            drops(level, center, 10 + m.stacks * 6, 0.35);
            sound(level, center, SoundEvents.PLAYER_ATTACK_CRIT, 1.2F, 0.5F);
            sound(level, center, SoundEvents.SLIME_BLOCK_BREAK, 1.2F, 0.6F);
            hurt(p, m.victim, 4.0F * m.stacks);
        }
    }

    private static boolean tickTrap(Trap t) {
        if (t.owner.hasDisconnected() || !t.owner.isAlive() || t.age++ > 1200) return true;
        if (t.burst < 0) {
            if (t.age < 20 || t.age % 4 != 0) return false;
            boolean near = !t.level.getEntitiesOfClass(LivingEntity.class, new AABB(t.pos, t.pos).inflate(1.4, 1.5, 1.4),
                    e -> canHit(t.owner, e) && (e instanceof Enemy || e instanceof Player
                            || e instanceof Mob mob && mob.getTarget() == t.owner)).isEmpty();
            if (!near) return false;
            t.burst = 0;
            sound(t.level, t.pos, SoundEvents.PLAYER_ATTACK_CRIT, 1.4F, 0.6F);
            sound(t.level, t.pos, SoundEvents.AMETHYST_BLOCK_BREAK, 1.4F, 0.5F);
            drops(t.level, t.pos.add(0, 0.5, 0), 40, 0.6);
            for (LivingEntity e : t.level.getEntitiesOfClass(LivingEntity.class,
                    new AABB(t.pos, t.pos).inflate(1.8, 2.0, 1.8), e -> canHit(t.owner, e))) {
                hurt(t.owner, e, 8.0F);
            }
        }
        // 地面から刃が突き出す
        double grow = Math.min(1, (++t.burst) / 3.0);
        t.shapes.begin();
        t.shapes.splat(t.level, t.pos.add(0, -0.065, 0), 1.8, 0.4);
        for (int i = 0; i < 9; i++) {
            double a = i * 2.4;
            double r = i == 0 ? 0 : 0.35 + (i % 3) * 0.3;
            Vec3 base = t.pos.add(Math.cos(a) * r, 0, Math.sin(a) * r);
            double height = (i == 0 ? 2.3 : 1.7 - (i % 3) * 0.3) * grow;
            spike(t.shapes, t.level, base, base.add(Math.cos(a) * r * 0.35, height, Math.sin(a) * r * 0.35), 0.2);
        }
        t.shapes.end();
        return t.burst > 25;
    }

    /** 根元が太くて先がとがった刃 */
    private static void spike(BloodShapes shapes, ServerLevel level, Vec3 from, Vec3 to, double width) {
        Vec3 d = to.subtract(from);
        shapes.seg(level, from, from.add(d.scale(0.45)), width, BloodRegistry.CLOT.get());
        shapes.seg(level, from.add(d.scale(0.45)), from.add(d.scale(0.75)), width * 0.65, BloodRegistry.FLUID.get());
        shapes.seg(level, from.add(d.scale(0.75)), to, width * 0.3, BloodRegistry.EDGE.get());
    }

    private static boolean tickBurst(Burst b) {
        if (++b.age > 14 || b.victim.isRemoved()) return true;
        ServerLevel level = (ServerLevel) b.victim.level();
        Vec3 center = b.victim.position().add(0, b.victim.getBbHeight() * 0.55, 0);
        double length = (b.victim.getBbWidth() * 0.6 + 0.6 + b.stacks * 0.12) * Math.min(1, b.age / 3.0);
        b.shapes.begin();
        int count = 4 + b.stacks * 2;
        for (int i = 0; i < count; i++) {
            double a = i * 2.4;
            double y = 1 - 2.0 * (i + 0.5) / count;
            double r = Math.sqrt(1 - y * y);
            Vec3 dir = new Vec3(Math.cos(a) * r, y, Math.sin(a) * r);
            spike(b.shapes, level, center, center.add(dir.scale(length)), 0.14);
        }
        b.shapes.end();
        return false;
    }

    private static boolean tickSlash(Slash s) {
        if (!s.owner.isAlive() || s.owner.hasDisconnected()) return true;
        ServerLevel level = s.owner.serverLevel();
        if (s.delay-- > 0) return false;
        if (s.pos == null) {
            s.dir = s.owner.getLookAngle();
            s.pos = s.owner.getEyePosition().add(0, -0.4, 0).add(s.dir);
            sound(level, s.pos, SoundEvents.PLAYER_ATTACK_SWEEP, 1.6F, 0.5F);
        }
        Vec3 next = s.pos.add(s.dir.scale(1.3));
        if (++s.age > 16 || level.clip(new ClipContext(s.pos, next, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, s.owner)).getType() != HitResult.Type.MISS) {
            drops(level, s.pos, 25, 0.5);
            return true;
        }
        s.pos = next;
        Vec3 flat = new Vec3(-s.dir.z, 0, s.dir.x);
        Vec3 right = flat.lengthSqr() < 0.001 ? new Vec3(1, 0, 0) : flat.normalize();
        s.shapes.begin();
        Vec3 last = null;
        for (int k = -6; k <= 6; k++) {
            double u = k / 6.0;
            Vec3 point = s.pos.add(right.scale(u * 1.7)).add(s.dir.scale(-u * u * 1.1)).add(0, u * 0.45, 0);
            if (last != null) {
                double thick = 0.26 * (1 - Math.abs(u - 1.0 / 12)) + 0.04;
                s.shapes.seg(level, last, point, thick, BloodRegistry.FLUID.get());
                s.shapes.seg(level, last.add(s.dir.scale(thick * 0.7)), point.add(s.dir.scale(thick * 0.7)),
                        thick * 0.35, BloodRegistry.EDGE.get());
            }
            last = point;
        }
        s.shapes.end();
        drops(level, s.pos, 2, 0.6);
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(s.pos, s.pos).inflate(1.6, 1.2, 1.6),
                e -> canHit(s.owner, e) && !s.hit.contains(e.getUUID()))) {
            s.hit.add(e.getUUID());
            hurt(s.owner, e, 8.0F);
        }
        return false;
    }

    private static void tick() {
        TRAPS.removeIf(t -> {
            boolean done = tickTrap(t);
            if (done) t.shapes.clear();
            return done;
        });
        BURSTS.removeIf(b -> {
            boolean done = tickBurst(b);
            if (done) b.shapes.clear();
            return done;
        });
        SLASHES.removeIf(s -> {
            boolean done = tickSlash(s);
            if (done) s.shapes.clear();
            return done;
        });
        MARKS.values().removeIf(m -> {
            if (!m.victim.isAlive() || m.victim.isRemoved() || --m.left < 0 || m.owner.hasDisconnected()) return true;
            // 付いた血がしたたる
            if (m.left % 8 == 0 && m.victim.level() instanceof ServerLevel level) {
                drops(level, m.victim.position().add(0, m.victim.getBbHeight() * 0.6, 0), m.stacks, 0.25);
            }
            return false;
        });
    }

    private static void clearAll() {
        TRAPS.forEach(t -> t.shapes.clear());
        BURSTS.forEach(b -> b.shapes.clear());
        SLASHES.forEach(s -> s.shapes.clear());
        TRAPS.clear();
        BURSTS.clear();
        SLASHES.clear();
        MARKS.clear();
    }

    /** 倒した敵の血を、空のガラス瓶にためる */
    private static void bottle(ServerPlayer p) {
        var inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack stack = inv.getItem(i);
            if (!stack.is(Items.GLASS_BOTTLE)) continue;
            stack.shrink(1);
            ItemStack filled = new ItemStack(BodyMagic.BOTTLE.get());
            if (!inv.add(filled)) p.drop(filled, false);
            p.displayClientMessage(Component.literal("血を瓶にためた"), true);
            sound(p.serverLevel(), p.position(), SoundEvents.BOTTLE_FILL, 1, 0.7F);
            return;
        }
    }

    public static void register() {
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) -> tick());
        NeoForge.EVENT_BUS.addListener((ServerStoppingEvent event) -> clearAll());
        NeoForge.EVENT_BUS.addListener((LivingDeathEvent event) -> {
            if (event.getSource().getEntity() instanceof ServerPlayer p && event.getEntity() != p
                    && (casting || Blade.of(p.getMainHandItem()) != null)) {
                bottle(p);
            }
        });
        // 溜め技を出すと、血の斬撃が飛ぶ(刀は居合のまま)
        EpicFightEventHooks.Player.CAST_SKILL.registerEvent(event -> {
            if (!(event.getEntityPatch() instanceof ServerPlayerPatch patch) || !event.isExecutable()) return;
            var container = event.getSkillContainer();
            if (container.getSkill() == null || container.getSkill().getCategory() != SkillCategories.WEAPON_INNATE) return;
            ServerPlayer p = patch.getOriginal();
            Blade blade = Blade.of(p.getMainHandItem());
            if (blade == null || blade == Blade.KATANA || !p.isCreative() && container.getStack() < 1) return;
            if (SLASHES.stream().noneMatch(s -> s.owner == p)) SLASHES.add(new Slash(p));
        });
    }
}
