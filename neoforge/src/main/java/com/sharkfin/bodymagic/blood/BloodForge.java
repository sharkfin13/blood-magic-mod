package com.sharkfin.bodymagic.blood;

import com.sharkfin.bodymagic.Net;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** 手を噛んで血の刃を作る(サーバー側) */
public final class BloodForge {
    private static final Map<UUID, Forge> FORGING = new HashMap<>();

    /** 手を噛んで武器を作っている途中 */
    private static final class Forge {
        final BloodShapes shapes = new BloodShapes();
        final BloodShapes floor = new BloodShapes();
        final BloodShapes weapon = new BloodShapes();
        final Blade blade;
        int age;

        Forge(Blade blade) {
            this.blade = blade;
        }

        void clear() {
            shapes.clear();
            floor.clear();
            weapon.clear();
        }
    }

    public static void register() {
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) -> {
            SPLASHES.removeIf(s -> {
                if (event.getServer().overworld().getGameTime() < s.until) return false;
                s.shapes.clear();
                return true;
            });
            for (ServerPlayer p : event.getServer().getPlayerList().getPlayers()) forge(p);
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent event) -> {
            Forge f = FORGING.remove(event.getEntity().getUUID());
            if (f != null) f.clear();
        });
        NeoForge.EVENT_BUS.addListener((ServerStoppingEvent event) -> {
            FORGING.values().forEach(Forge::clear);
            FORGING.clear();
            SPLASHES.forEach(s -> s.shapes.clear());
            SPLASHES.clear();
        });
        NeoForge.EVENT_BUS.addListener((EntityJoinLevelEvent event) -> {
            if (!event.getLevel().isClientSide() && event.loadedFromDisk() && BloodShapes.leftover(event.getEntity())) {
                event.setCanceled(true);
            }
        });
    }

    /** キーを押した時: 持っていれば崩して捨て、なければ噛んで作り始める */
    public static void toggle(ServerPlayer p) {
        if (!p.isAlive() || p.isSpectator()) return;
        var inv = p.getInventory();
        boolean returned = false;
        // 二刀流の時は両方とも戻す
        for (int i = 0; i < inv.getContainerSize(); i++) {
            if (Blade.of(inv.getItem(i)) != null) {
                inv.setItem(i, ItemStack.EMPTY);
                returned = true;
            }
        }
        if (returned) {
            // 血は体に戻らない。その場に垂れて終わり
            drop(p.serverLevel(), p.position().add(0, p.getBbHeight() * 0.55, 0), 30, 0.3);
            splash(p, p.position(), 8, 0.8, 0.9);
            sound(p, SoundEvents.SLIME_BLOCK_PLACE, 1.0F, 0.6F);
            p.displayClientMessage(Component.literal("武器が崩れて血が垂れた"), true);
            return;
        }
        if (FORGING.containsKey(p.getUUID())) return;
        if (!p.getMainHandItem().isEmpty()) {
            p.displayClientMessage(Component.literal("手が空いていないと噛めない"), true);
            return;
        }
        Blade blade = Mastery.selected(p);
        if (!p.isCreative() && Gauge.get(p) < blade.cost) {
            p.displayClientMessage(Component.literal("血が足りない"), true);
            return;
        }
        FORGING.put(p.getUUID(), new Forge(blade));
        p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, FORGE_TICKS, 2, false, false, false));
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(p, new Net.Forging(p.getId()));
    }

    public static final int FORGE_TICKS = 46;
    private static final int BITE = 12;
    private static final int PULL = 20;

    private static void sound(ServerPlayer p, SoundEvent sound, float volume, float pitch) {
        p.level().playSound(null, p.getX(), p.getY(), p.getZ(), sound, SoundSource.PLAYERS, volume, pitch);
    }

    /** 下に落ちる水滴 */
    private static void drop(ServerLevel level, Vec3 pos, int count, double spread) {
        level.sendParticles(BloodRegistry.DROP.get(), pos.x, pos.y, pos.z, count, spread, spread, spread, 0);
    }

    private static final class Splash {
        final BloodShapes shapes = new BloodShapes();
        final long until;

        Splash(long until) {
            this.until = until;
        }
    }

    /** しばらくして消える血の跡 */
    private static final List<Splash> SPLASHES = new ArrayList<>();

    private static Vec3 ground(ServerLevel level, Entity source, Vec3 pos) {
        Vec3 from = pos.add(0, 0.15, 0);
        BlockHitResult hit = level.clip(new ClipContext(from, from.add(0, -6, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, source));
        return hit.getType() == HitResult.Type.MISS ? null : hit.getLocation().add(0, 0.015, 0);
    }

    /** 地面に血を飛び散らせる */
    private static void splash(ServerPlayer p, Vec3 pos, int count, double spread, double size) {
        ServerLevel level = p.serverLevel();
        var random = level.getRandom();
        Splash splash = new Splash(level.getGameTime() + 80);
        splash.shapes.begin();
        for (int i = 0; i < count; i++) {
            double a = random.nextDouble() * Math.PI * 2;
            double r = i == 0 ? 0 : spread * (0.3 + 0.7 * random.nextDouble());
            Vec3 at = ground(level, p, pos.add(Math.cos(a) * r, 0.3, Math.sin(a) * r));
            if (at != null) splash.shapes.splat(level, at.add(0, i * 0.0015, 0), i == 0 ? size : size * (0.3 + 0.4 * random.nextDouble()), a);
        }
        splash.shapes.end();
        SPLASHES.add(splash);
        if (SPLASHES.size() > 40) SPLASHES.remove(0).shapes.clear();
    }

    /** 手から出た血が、体のまわりを大きく回ってから手に吸い込まれる */
    private static void whirl(ServerLevel level, BloodShapes shapes, Vec3 base, Vec3 hand, int t) {
        if (t < 15 || t >= BloodMotion.ERUPT + 3) return;
        double head = Math.min(1, (t - 14) / 9.0);
        double pull = Math.max(0, Math.min(1, (t - 24) / 7.0));
        for (int s = 0; s < 4; s++) {
            Vec3 last = null;
            for (int i = 0; i <= 16; i++) {
                double k = head * i / 16.0;
                double a = k * 6 + t * 0.5 + s * Math.PI / 2;
                double r = 1.5 * Math.sin(Math.PI * Math.min(1, k * 0.85 + 0.05));
                Vec3 around = base.add(Math.cos(a) * r, 0.2 + k * 2.2, Math.sin(a) * r);
                // 根元は手につながっている
                Vec3 at = hand.lerp(around, Math.min(1, k * 3)).lerp(hand, pull);
                double width = 0.13 * (1 - k * 0.6) * (1 - pull * 0.5);
                if (last != null) shapes.seg(level, last, at, width, BloodRegistry.tone(s % 2 == 0 ? BloodMotion.DARK : BloodMotion.RED));
                last = at;
            }
        }
    }

    /** 刃が噴き出す時、足元のまわりに血の刃が突き上がる */
    private static void spikes(ServerLevel level, BloodShapes shapes, Vec3 base, int t) {
        if (t < BloodMotion.ERUPT) return;
        double grow = Math.min(1, (t - BloodMotion.ERUPT) / 4.0);
        double sink = Math.max(0, (t - (FORGE_TICKS - 4)) / 4.0);
        double length = grow * (1 - sink);
        for (int i = 0; i < 12; i++) {
            double a = Math.PI * 2 * i / 12;
            Vec3 out = new Vec3(Math.cos(a), 0, Math.sin(a));
            Vec3 from = base.add(out.scale(1.6));
            double height = (i % 2 == 0 ? 1.7 : 1.0) * length;
            shapes.seg(level, from, from.add(out.scale(height * 0.45)).add(0, height, 0),
                    (i % 2 == 0 ? 0.36 : 0.24) * length, BloodRegistry.SPIKE.get());
        }
    }

    /** 固まる瞬間に、地面を血の輪が広がる */
    private static void shockwave(ServerLevel level, BloodShapes shapes, Vec3 base, int t) {
        if (t < BloodMotion.HARD) return;
        double k = Math.min(1, (t - BloodMotion.HARD) / 7.0);
        double r = 0.6 + 3.6 * k;
        Vec3 last = null;
        for (int i = 0; i <= 32; i++) {
            double a = Math.PI * 2 * i / 32;
            Vec3 at = base.add(Math.cos(a) * r, 0.15, Math.sin(a) * r);
            if (last != null) shapes.seg(level, last, at, 0.24 * (1 - k) + 0.02, BloodRegistry.tone(BloodMotion.RED));
            last = at;
        }
    }

    /** 噛む → 手から出た血が渦を巻く → 根元から武器が伸びる → 固まって血が飛び散る */
    private static void forge(ServerPlayer p) {
        Forge f = FORGING.get(p.getUUID());
        if (f == null) return;
        if (!p.isAlive()) {
            f.clear();
            FORGING.remove(p.getUUID());
            return;
        }
        int t = ++f.age;
        BloodShapes shapes = f.shapes;
        shapes.begin();
        BloodShapes floor = f.floor;
        floor.begin();
        BloodShapes weapon = f.weapon;
        weapon.begin();
        ServerLevel level = p.serverLevel();
        float yaw = p.getYRot() * ((float) Math.PI / 180F);
        Vec3 forward = new Vec3(-Math.sin(yaw), 0, Math.cos(yaw));
        Vec3 right = new Vec3(-forward.z, 0, forward.x);
        Vec3 up = new Vec3(0, 1, 0);
        Vec3 mouth = p.getEyePosition().add(forward.scale(0.45)).add(0, -0.3, 0);
        Vec3 hand = p.position().add(0, p.getBbHeight() * 0.68, 0).add(forward.scale(0.75)).add(right.scale(0.34));
        Vec3 feet = p.position().add(0, 0.08, 0);

        if (t == BITE) {
            // 代償: 血ゲージを使う
            if (!p.isCreative()) Gauge.spend(p, f.blade.cost);
            Mastery.add(p, "blood", f.blade.cost);
            sound(p, SoundEvents.FOX_BITE, 1.0F, 0.8F);
            drop(level, mouth, 10, 0.05);
        }
        if (t > BITE && t < PULL) drop(level, mouth.add(0, -0.05, 0), 2, 0.04);
        // 心臓の音がだんだん速くなる
        if (t == 14 || t == 23 || t == 30 || t == 34) {
            sound(p, SoundEvents.WARDEN_HEARTBEAT, 1.6F, 0.8F + t * 0.012F);
        }
        // 足元の血だまりが、ぼたぼた広がっていく
        if (t >= 14 && t < FORGE_TICKS) {
            double size = Math.min(1, (t - 14) / 12.0) * (t > 40 ? (FORGE_TICKS - t) / 6.0 : 1);
            floor.splat(level, feet.add(0, -0.065, 0), 1.9 * size, 0.6);
            for (int i = 0; i < 7; i++) {
                double a = i * 2.4;
                double r = 0.55 + (i % 3) * 0.25;
                double s = t >= 15 + i * 2 ? (0.3 + (i % 2) * 0.2) * Math.min(1, size + 0.2) : 0.001;
                floor.splat(level, feet.add(Math.cos(a) * r, -0.06 + i * 0.001, Math.sin(a) * r), s, a);
            }
        }
        if (t == BloodMotion.START) sound(p, SoundEvents.HONEY_BLOCK_SLIDE, 1.2F, 0.7F);
        // 渦からこぼれた分は下へ垂れる
        if (t >= BloodMotion.START && t < BloodMotion.HARD && t % 2 == 0) drop(level, hand.add(0, -0.08, 0), 3, 0.12);
        if (t == BloodMotion.GATHER) sound(p, SoundEvents.RESPAWN_ANCHOR_CHARGE, 0.9F, 1.5F);
        if (t == BloodMotion.ERUPT) {
            sound(p, SoundEvents.PLAYER_ATTACK_CRIT, 1.4F, 0.6F);
            sound(p, SoundEvents.SLIME_BLOCK_BREAK, 1.3F, 0.7F);
            drop(level, hand, 25, 0.25);
            sound(p, SoundEvents.TRIDENT_RETURN, 1.6F, 0.6F);
        }
        if (t == BloodMotion.HARD) {
            sound(p, SoundEvents.AMETHYST_BLOCK_CHIME, 1.4F, 0.5F);
            sound(p, SoundEvents.ANVIL_LAND, 0.5F, 1.8F);
            drop(level, hand, 30, 0.35);
            splash(p, p.position(), 22, 3.0, 1.6);
            sound(p, SoundEvents.WARDEN_SONIC_BOOM, 0.5F, 1.5F);
            drop(level, p.position().add(0, 1.2, 0), 50, 1.2);
        }
        whirl(level, shapes, p.position(), hand, t);
        spikes(level, shapes, p.position(), t);
        shockwave(level, shapes, p.position(), t);
        Vec3 dir = forward.add(up.scale(0.75)).normalize();
        // 渦は刃の通り道に巻く
        BloodMotion.Frame frame = new BloodMotion.Frame(hand, dir, right.add(up.scale(0.6)).normalize(), forward, 1.0, 1.0);
        BloodMotion.draw(frame, true, t, (isWeapon, a, b, width, tone) ->
                (isWeapon ? weapon : shapes).seg(level, a, b, width, BloodRegistry.tone(tone)));
        shapes.end();
        floor.end();
        weapon.end();
        if (t == FORGE_TICKS) {
            Item item = f.blade.item.get();
            var inv = p.getInventory();
            ItemStack stack = new ItemStack(item);
            if (p.getMainHandItem().isEmpty()) inv.setItem(inv.selected, stack);
            else if (!inv.add(stack)) p.drop(stack, false);
        }
        if (t >= FORGE_TICKS) {
            f.clear();
            FORGING.remove(p.getUUID());
        }
    }
}
