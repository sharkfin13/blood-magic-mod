package com.sharkfin.bodymagic.blood;

import com.sharkfin.bodymagic.BodyMagic;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** 血の技: 付着と起爆、血の瓶 */
public final class Arts {
    private static final int DETONATE_COST = 10;
    private static final int MAX_STACKS = 5;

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

    private static final Map<UUID, Mark> MARKS = new LinkedHashMap<>();
    private static final List<Burst> BURSTS = new ArrayList<>();
    /** 血の技でダメージを与えている最中 */
    private static boolean casting;

    static boolean canHit(ServerPlayer owner, LivingEntity e) {
        if (e == owner || !e.isAlive() || e instanceof ArmorStand || owner.isAlliedTo(e)) return false;
        if (e instanceof OwnableEntity pet && owner.getUUID().equals(pet.getOwnerUUID())) return false;
        return !(e instanceof Player other) || owner.canHarmPlayer(other);
    }

    static void hurt(ServerPlayer owner, LivingEntity victim, float damage) {
        casting = true;
        victim.invulnerableTime = 0;
        victim.hurt(victim.damageSources().indirectMagic(owner, owner), damage);
        casting = false;
    }

    static void sound(ServerLevel level, Vec3 pos, SoundEvent sound, float volume, float pitch) {
        level.playSound(null, pos.x, pos.y, pos.z, sound, SoundSource.PLAYERS, volume, pitch);
    }

    static void drops(ServerLevel level, Vec3 pos, int count, double spread) {
        level.sendParticles(BloodRegistry.DROP.get(), pos.x, pos.y, pos.z, count, spread, spread, spread, 0);
    }

    static boolean enough(ServerPlayer p, int cost) {
        if (p.isCreative() || Gauge.get(p) >= cost) return true;
        p.displayClientMessage(Component.literal("血が足りない").withStyle(style -> style.withColor(0xFF6070)), true);
        return false;
    }

    static void pay(ServerPlayer p, int cost) {
        if (p.isCreative()) return;
        Gauge.spend(p, cost);
        Mastery.add(p, "blood", cost);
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
            p.displayClientMessage(Component.literal("血が付いた敵がいない").withStyle(style -> style.withColor(0xFF6070)), true);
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

    /** 根元が太くて先がとがった刃 */
    private static void spike(BloodShapes shapes, ServerLevel level, Vec3 from, Vec3 to, double width) {
        shapes.seg(level, from, to, width, BloodRegistry.SPIKE.get());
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
            spike(b.shapes, level, center, center.add(dir.scale(length)), 0.26);
        }
        b.shapes.end();
        return false;
    }

    private static void tick() {
        BURSTS.removeIf(b -> {
            boolean done = tickBurst(b);
            if (done) b.shapes.clear();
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
        BURSTS.forEach(b -> b.shapes.clear());
        BURSTS.clear();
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
            p.displayClientMessage(Component.literal("血を瓶にためた").withStyle(style -> style.withColor(0xFF6070)), true);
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
    }
}
