package com.sharkfin.bodymagic.blood;

import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.joml.Quaternionf;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** 一滴の血を地面に垂らして、そこから二刀流できる武器(血の刃・短剣)を作る */
public final class Seed {
    /** 一滴垂らすのに使う血ゲージ */
    private static final int DROP_COST = 2;
    /** 垂らした血が残る時間 */
    private static final int LIFE = 600;
    /** 近くにいないと呼び出せない距離 */
    private static final double RANGE = 8;
    private static final int RISE = 12;
    private static final int DONE = 20;
    private static final Map<UUID, Drop> DROPS = new HashMap<>();

    private static final class Drop {
        final BloodShapes pool = new BloodShapes();
        final BloodShapes weapon = new BloodShapes();
        final ServerLevel level;
        final Vec3 pos;
        int age;
        /** 武器が出始めてからの時間。まだなら -1 */
        int rise = -1;
        Blade blade;

        Drop(ServerLevel level, Vec3 pos) {
            this.level = level;
            this.pos = pos;
        }

        void pool(double size) {
            pool.begin();
            pool.splat(level, pos, size, 0.7);
            pool.end();
        }

        void clear() {
            pool.clear();
            weapon.clear();
        }
    }

    private static boolean dual(Blade b) {
        return b == Blade.SWORD || b == Blade.DAGGER;
    }

    private static void message(ServerPlayer p, String text) {
        p.displayClientMessage(Component.literal(text), true);
    }

    private static void sound(ServerLevel level, Vec3 pos, SoundEvent sound, float volume, float pitch) {
        level.playSound(null, pos.x, pos.y, pos.z, sound, SoundSource.PLAYERS, volume, pitch);
    }

    private static void drops(ServerLevel level, Vec3 pos, int count, double spread) {
        level.sendParticles(BloodRegistry.DROP.get(), pos.x, pos.y, pos.z, count, spread, spread, spread, 0);
    }

    /** 今作れる型。片手に持っていれば、もう片手には同じ型を作る(違う型だと二刀流の動きにならない)。作れない時は null */
    private static Blade next(ServerPlayer p) {
        ItemStack main = p.getMainHandItem();
        if (main.isEmpty()) {
            Blade selected = Mastery.selected(p);
            if (dual(selected)) return selected;
            message(p, "一滴から作れるのは血の刃と短剣だけ(Bキーで選ぶ)");
            return null;
        }
        Blade held = Blade.of(main);
        if (held != null && dual(held) && p.getOffhandItem().isEmpty()) return held;
        message(p, "手が空いていない");
        return null;
    }

    /** Hキー: 血がなければ一滴垂らす。あれば、そこから武器を作る */
    public static void use(ServerPlayer p) {
        if (!p.isAlive() || p.isSpectator()) return;
        Drop drop = DROPS.get(p.getUUID());
        if (drop != null && (drop.level != p.serverLevel() || p.position().distanceTo(drop.pos) > RANGE)) {
            // 離れすぎた血は消して、足元に垂らし直せるようにする
            drop.clear();
            DROPS.remove(p.getUUID());
            drop = null;
        }
        if (drop == null) {
            place(p);
            return;
        }
        if (drop.rise >= 0) return;
        Blade blade = next(p);
        if (blade == null) return;
        if (!p.isCreative() && Gauge.get(p) < blade.cost) {
            message(p, "血が足りない");
            return;
        }
        drop.blade = blade;
        drop.rise = 0;
        sound(drop.level, drop.pos, SoundEvents.RESPAWN_ANCHOR_CHARGE, 0.9F, 1.6F);
    }

    private static void place(ServerPlayer p) {
        ServerLevel level = p.serverLevel();
        Vec3 eye = p.getEyePosition();
        BlockHitResult hit = level.clip(new ClipContext(eye, eye.add(p.getLookAngle().scale(5)),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
        if (hit.getType() == HitResult.Type.MISS || hit.getDirection() != Direction.UP) {
            message(p, "地面を見て使う");
            return;
        }
        if (!p.isCreative()) {
            if (Gauge.get(p) < DROP_COST) {
                message(p, "血が足りない");
                return;
            }
            Gauge.spend(p, DROP_COST);
            Mastery.add(p, "blood", DROP_COST);
        }
        Drop drop = new Drop(level, hit.getLocation().add(0, 0.02, 0));
        DROPS.put(p.getUUID(), drop);
        drop.pool(0.55);
        // 指先から地面まで、一滴ぶんの血が落ちる
        Vec3 from = eye.add(p.getLookAngle().scale(0.8)).add(0, -0.35, 0);
        for (int i = 0; i <= 6; i++) drops(level, from.lerp(drop.pos, i / 6.0), 1, 0.01);
        sound(level, drop.pos, SoundEvents.POINTED_DRIPSTONE_DRIP_WATER, 2.0F, 0.7F);
        message(p, "血を一滴垂らした(もう一度Hで武器を作る)");
    }

    /** 血だまりから武器がせり上がって、手元へ飛んでくる */
    private static boolean tick(ServerPlayer p, Drop d) {
        if (!p.isAlive() || p.serverLevel() != d.level) return true;
        if (d.rise < 0) {
            if (++d.age % 10 == 0) drops(d.level, d.pos.add(0, 0.1, 0), 1, 0.08);
            return d.age > LIFE;
        }
        int t = ++d.rise;
        d.pool(0.55 + Math.min(1.0, t / 6.0) * 0.8);
        Vec3 top = d.pos.add(0, 0.45, 0);
        Vec3 at;
        if (t <= RISE) {
            at = d.pos.add(0, -0.9 + 1.35 * t / RISE, 0);
            drops(d.level, d.pos.add(0, 0.15, 0), 4, 0.2);
        } else {
            Vec3 hand = p.position().add(0, p.getBbHeight() * 0.55, 0);
            at = top.lerp(hand, (t - RISE) / (double) (DONE - RISE));
            drops(d.level, at, 3, 0.08);
        }
        if (t == RISE) sound(d.level, top, SoundEvents.AMETHYST_BLOCK_CHIME, 1.4F, 0.6F);
        d.weapon.begin();
        d.weapon.shape(d.level, at, new Quaternionf().rotationY((float) Math.toRadians(-p.getYRot())), 0.7F, d.blade.item.get());
        d.weapon.end();
        if (t < DONE) return false;
        give(p, d.blade);
        return true;
    }

    private static void give(ServerPlayer p, Blade blade) {
        // 出てくる間に持ち物を変えていたら、やめる(血は使わない)
        if (next(p) != blade || !p.isCreative() && Gauge.get(p) < blade.cost) return;
        if (!p.isCreative()) Gauge.spend(p, blade.cost);
        Mastery.add(p, "blood", blade.cost);
        ItemStack stack = new ItemStack(blade.item.get());
        var inv = p.getInventory();
        if (p.getMainHandItem().isEmpty()) inv.setItem(inv.selected, stack);
        else inv.offhand.set(0, stack);
        sound(p.serverLevel(), p.position(), SoundEvents.ARMOR_EQUIP_IRON.value(), 1.0F, 0.8F);
    }

    public static void register() {
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) -> DROPS.entrySet().removeIf(e -> {
            ServerPlayer p = event.getServer().getPlayerList().getPlayer(e.getKey());
            boolean done = p == null || tick(p, e.getValue());
            if (done) e.getValue().clear();
            return done;
        }));
        NeoForge.EVENT_BUS.addListener((ServerStoppingEvent event) -> {
            DROPS.values().forEach(Drop::clear);
            DROPS.clear();
        });
    }
}
