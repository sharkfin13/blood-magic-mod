package com.sharkfin.bodymagic.blood;

import com.sharkfin.bodymagic.Net;
import net.fabricmc.fabric.api.entity.event.v1.EntitySleepEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** 血魔法の本体。垂らす・付ける・固めるは全部の型で共通 */
public final class BloodMagic {
    private record Drop(ResourceKey<Level> level, Vec3 pos, long until) {
    }

    private record Mark(UUID target, ResourceKey<Level> level, long until) {
    }

    private static final Map<UUID, List<Drop>> DROPS = new HashMap<>();
    private static final Map<UUID, List<Mark>> MARKS = new HashMap<>();
    private static final Map<UUID, Forge> FORGING = new HashMap<>();
    private static int ticks;

    /** 手を噛んで武器を作っている途中 */
    private static final class Forge {
        final int style;
        final BloodShapes shapes = new BloodShapes();
        int age;

        Forge(int style) {
            this.style = style;
        }
    }

    public static void register() {
        ServerPlayNetworking.registerGlobalReceiver(Net.Action.TYPE, (payload, context) -> {
            ServerPlayer p = context.player();
            if (!p.isAlive() || p.isSpectator()) return;
            if (payload.kind() == 1) choose(p, Style.of(payload.value()));
            else action(p, payload.value());
        });
        AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
            ItemStack stack = player.getItemInHand(hand);
            if (player instanceof ServerPlayer p && entity instanceof LivingEntity target
                    && (stack.is(BloodItems.BLADE) || stack.is(BloodItems.WHIP)) && enemy(p, target)) {
                mark(p, target);
            }
            return InteractionResult.PASS;
        });
        ServerTickEvents.END_SERVER_TICK.register(BloodMagic::tick);
        EntitySleepEvents.STOP_SLEEPING.register((entity, pos) -> {
            // 朝まで眠れた時だけ全回復
            if (entity instanceof ServerPlayer p && p.getSleepTimer() >= 100) set(p, data(p).withBlood(100));
        });
        ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, p, alive) -> {
            if (!alive) set(p, data(p).withBlood(100));
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            DROPS.clear();
            MARKS.clear();
            FORGING.clear();
        });
        // ワールドが保存される前に、作りかけの立体を消す
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> clearFloor());
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> FORGING.values().forEach(f -> f.shapes.clear()));
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            Forge f = FORGING.remove(handler.getPlayer().getUUID());
            if (f != null) f.shapes.clear();
        });
        BloodShapes.register();
    }

    static BloodData data(ServerPlayer p) {
        return p.getAttachedOrCreate(BloodData.TYPE);
    }

    private static void set(ServerPlayer p, BloodData d) {
        p.setAttached(BloodData.TYPE, d);
    }

    private static void say(ServerPlayer p, String text) {
        p.displayClientMessage(Component.literal(text), true);
    }

    /** 型を選ぶ。最初と1回目の変更は無料、それ以降はネザライトの欠片 */
    private static void choose(ServerPlayer p, Style style) {
        BloodData d = data(p);
        if (style == Style.NONE || !style.ready || style.ordinal() == d.style()) return;
        if (d.changes() >= 2 && !take(p, Items.NETHERITE_SCRAP)) {
            say(p, "型の変更にはネザライトの欠片が1個必要");
            return;
        }
        DROPS.remove(p.getUUID());
        MARKS.remove(p.getUUID());
        set(p, new BloodData(d.blood(), style.ordinal(), d.changes() + 1));
        say(p, "血の型: " + style.label);
    }

    private static boolean take(ServerPlayer p, Item item) {
        var inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            if (inv.getItem(i).is(item)) {
                inv.getItem(i).shrink(1);
                return true;
            }
        }
        return false;
    }

    /** 血を使う。足りなければ使わない。0になった後は25まで戻るまで使えない */
    private static boolean spend(ServerPlayer p, int cost) {
        BloodData d = data(p);
        if (p.isCreative()) return true;
        if (p.hasEffect(MobEffects.WEAKNESS) && d.blood() < 25) {
            say(p, "貧血で血魔法が使えない");
            return false;
        }
        if (d.blood() < cost) {
            say(p, "血が足りない");
            return false;
        }
        set(p, d.withBlood(d.blood() - cost));
        if (d.blood() - cost == 0) p.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 600, 0, false, false, true));
        return true;
    }

    /** 0=武器 1=垂らす 2=付ける 3=固める */
    private static void action(ServerPlayer p, int action) {
        Style style = Style.of(data(p).style());
        if (style == Style.NONE) {
            say(p, "先に型を選ぶ(Kキー)");
            return;
        }
        switch (action) {
            case 0 -> weapon(p, style);
            case 1 -> drip(p);
            case 2 -> attach(p);
            case 3 -> harden(p, style);
            default -> {
            }
        }
    }

    private static void weapon(ServerPlayer p, Style style) {
        Item item = BloodItems.weaponOf(style);
        if (item == null) return;
        var inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            if (inv.getItem(i).is(item)) {
                inv.setItem(i, ItemStack.EMPTY);
                say(p, "武器を血に戻した");
                return;
            }
        }
        if (FORGING.containsKey(p.getUUID())) return;
        if (!p.getMainHandItem().isEmpty()) {
            say(p, "手が空いていないと噛めない");
            return;
        }
        if (!spend(p, 10)) return;
        FORGING.put(p.getUUID(), new Forge(style.ordinal()));
        p.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, FORGE_TICKS, 2, false, false, false));
        Net.Forging packet = new Net.Forging(p.getId());
        ServerPlayNetworking.send(p, packet);
        for (ServerPlayer other : PlayerLookup.tracking(p)) {
            if (other != p) ServerPlayNetworking.send(other, packet);
        }
    }

    public static final int FORGE_TICKS = 46;
    private static final int BITE = 12;
    private static final int PULL = 20;

    private static void sound(ServerPlayer p, SoundEvent sound, float volume, float pitch) {
        p.level().playSound(null, p.getX(), p.getY(), p.getZ(), sound, SoundSource.PLAYERS, volume, pitch);
    }

    /** 下に落ちる水滴 */
    private static void drop(ServerLevel level, Vec3 pos, int count, double spread) {
        level.sendParticles(BloodParticles.DROP, pos.x, pos.y, pos.z, count, spread, spread, spread, 0);
    }

    private static final class Splash {
        final BloodShapes shapes = new BloodShapes();
        final long until;

        Splash(long until) {
            this.until = until;
        }
    }

    /** 垂らした血の血だまり */
    private static final Map<Drop, BloodShapes> PUDDLES = new HashMap<>();
    /** しばらくして消える血の跡 */
    private static final List<Splash> SPLASHES = new ArrayList<>();

    private static Vec3 ground(ServerLevel level, Entity source, Vec3 pos) {
        Vec3 from = pos.add(0, 0.15, 0);
        BlockHitResult hit = level.clip(new ClipContext(from, from.add(0, -6, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, source));
        return hit.getType() == HitResult.Type.MISS ? null : hit.getLocation().add(0, 0.015, 0);
    }

    /** 地面に血を飛び散らせる */
    private static void splash(ServerPlayer p, Vec3 pos, int count, double spread, double size) {
        ServerLevel level = p.level();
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
        if (SPLASHES.size() > 40) SPLASHES.removeFirst().shapes.clear();
    }

    private static void puddles(MinecraftServer server) {
        Set<Drop> alive = new HashSet<>();
        DROPS.values().forEach(alive::addAll);
        PUDDLES.entrySet().removeIf(e -> {
            if (alive.contains(e.getKey())) return false;
            e.getValue().clear();
            return true;
        });
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            for (Drop d : DROPS.getOrDefault(p.getUUID(), List.of())) {
                if (PUDDLES.containsKey(d) || d.level() != p.level().dimension()) continue;
                Vec3 at = ground(p.level(), p, d.pos());
                if (at == null) continue;
                BloodShapes shapes = new BloodShapes();
                shapes.begin();
                shapes.splat(p.level(), at, 1.1, d.until() % 7);
                shapes.splat(p.level(), at.add(0.3, 0.003, -0.2), 0.55, d.until() % 5);
                shapes.end();
                PUDDLES.put(d, shapes);
            }
        }
        SPLASHES.removeIf(s -> {
            if (server.overworld().getGameTime() < s.until) return false;
            s.shapes.clear();
            return true;
        });
    }

    private static void clearFloor() {
        PUDDLES.values().forEach(BloodShapes::clear);
        PUDDLES.clear();
        SPLASHES.forEach(s -> s.shapes.clear());
        SPLASHES.clear();
    }

    /** 噛む → 手から血があふれる → 根元から武器が伸びる → 固まって血が飛び散る */
    private static void forge(ServerPlayer p) {
        Forge f = FORGING.get(p.getUUID());
        if (f == null) return;
        if (!p.isAlive() || data(p).style() != f.style) {
            f.shapes.clear();
            FORGING.remove(p.getUUID());
            return;
        }
        int t = ++f.age;
        BloodShapes shapes = f.shapes;
        shapes.begin();
        Style style = Style.of(f.style);
        ServerLevel level = p.level();
        float yaw = p.getYRot() * ((float) Math.PI / 180F);
        Vec3 forward = new Vec3(-Math.sin(yaw), 0, Math.cos(yaw));
        Vec3 right = new Vec3(-forward.z, 0, forward.x);
        Vec3 up = new Vec3(0, 1, 0);
        Vec3 mouth = p.getEyePosition().add(forward.scale(0.45)).add(0, -0.3, 0);
        Vec3 hand = p.position().add(0, p.getBbHeight() * 0.68, 0).add(forward.scale(0.75)).add(right.scale(0.34));
        Vec3 feet = p.position().add(0, 0.08, 0);

        if (t == BITE) {
            sound(p, SoundEvents.FOX_BITE, 1.0F, 0.8F);
            drop(level, mouth, 10, 0.05);
        }
        if (t > BITE && t < PULL) drop(level, mouth.add(0, -0.05, 0), 2, 0.04);
        // 心臓の音がだんだん速くなる
        if (t == 14 || t == 24 || t == 32 || t == 38 || t == 42) {
            sound(p, SoundEvents.WARDEN_HEARTBEAT, 1.6F, 0.8F + t * 0.012F);
        }
        // 足元の血だまりが、ぼたぼた広がっていく
        if (t >= 14 && t < FORGE_TICKS) {
            double size = Math.min(1, (t - 14) / 12.0) * (t > 38 ? (FORGE_TICKS - t) / 8.0 : 1);
            shapes.splat(level, feet.add(0, -0.065, 0), 1.9 * size, 0.6);
            for (int i = 0; i < 7; i++) {
                double a = i * 2.4;
                double r = 0.55 + (i % 3) * 0.25;
                double s = t >= 15 + i * 2 ? (0.3 + (i % 2) * 0.2) * Math.min(1, size + 0.2) : 0.001;
                shapes.splat(level, feet.add(Math.cos(a) * r, -0.06 + i * 0.001, Math.sin(a) * r), s, a);
            }
        }
        // 手から血があふれて、腕に巻きつきながら刃の通り道に集まっていく
        if (t >= BITE + 2 && t < 41) {
            Vec3 axis = style == Style.BLADE ? forward.add(up.scale(0.75)).normalize() : forward;
            Vec3 sideA = axis.cross(right).normalize();
            Vec3 sideB = axis.cross(sideA).normalize();
            double head = Math.min(1, (t - BITE - 2) / 10.0);
            double tail = Math.max(0, (t - 32) / 9.0);
            double reach = style == Style.BLADE ? 1.1 : 1.3;
            for (int s = 0; s < 3; s++) {
                Vec3 last = null;
                for (int i = 0; i <= 10; i++) {
                    double k = tail + (head - tail) * i / 10.0;
                    double a = k * 8 - t * 0.5 + s * Math.PI * 2 / 3;
                    // 手元から膨らんで、先でまた一つにまとまる
                    double r = 0.34 * Math.sin(Math.PI * Math.min(1, k)) + 0.02;
                    Vec3 at = hand.add(axis.scale(k * reach))
                            .add(sideA.scale(Math.cos(a) * r)).add(sideB.scale(Math.sin(a) * r));
                    double width = 0.085 * (1 - k * 0.55) + 0.018 * Math.sin(k * 14 - t * 1.3);
                    if (last != null) shapes.seg(level, last, at, width, s == 0 ? BloodItems.CLOT : BloodItems.FLUID);
                    last = at;
                }
            }
            // 手からこぼれた分は下へ垂れる
            if (t % 2 == 0) drop(level, hand.add(0, -0.08, 0), 3, 0.07);
        }
        if (t == 22) sound(p, SoundEvents.RESPAWN_ANCHOR_CHARGE, 0.9F, 1.3F);
        // 手の中で血の塊がふくれて脈打つ
        if (t >= BITE + 2 && t < 36) {
            double r = Math.min(1, (t - BITE) / 8.0) * (0.14 + 0.05 * Math.sin(t * 1.5));
            for (int i = 0; i < 3; i++) {
                double a = t * 0.5 + i * 1.05;
                Vec3 half = new Vec3(Math.cos(a), Math.sin(a * 1.7) * 0.6, Math.sin(a)).normalize().scale(r / 2);
                shapes.seg(level, hand.subtract(half), hand.add(half), r, i == 0 ? BloodItems.CLOT : BloodItems.FLUID);
            }
        }
        // 根元から切っ先へ、立体の武器が伸びる
        if (t >= 24 && t < FORGE_TICKS) {
            double grow = Math.max(0.05, Math.min(1, (t - 24) / 17.0));
            // 固まる直前に、液体が固体に変わる
            boolean hard = t >= 41;
            Vec3 tip;
            if (style == Style.BLADE) {
                Vec3 dir = forward.add(up.scale(0.75)).normalize();
                Vec3 side = dir.cross(right).normalize();
                for (int i = 0; i < 8 && i / 8.0 < grow; i++) {
                    Vec3 from = hand.add(dir.scale(1.5 * i / 8.0));
                    Vec3 to = hand.add(dir.scale(1.5 * Math.min(grow, (i + 1) / 8.0)));
                    double ripple = hard ? 0 : 0.03 * Math.sin(i * 2 - t * 1.4);
                    shapes.seg(level, from, to, 0.11 * (1 - i / 10.0) + ripple, hard ? BloodItems.CLOT : BloodItems.FLUID);
                    // 刃先の明るい線
                    shapes.seg(level, from.add(side.scale(0.07 * (1 - i / 9.0))),
                            to.add(side.scale(0.07 * (1 - (i + 1) / 9.0))), 0.03, BloodItems.FLUID);
                }
                double guard = Math.min(1, grow * 3) * 0.24;
                shapes.seg(level, hand.add(side.scale(-guard)), hand.add(side.scale(guard)), 0.08, BloodItems.CLOT);
                shapes.seg(level, hand.subtract(dir.scale(0.28)), hand, 0.07, BloodItems.CLOT);
                tip = hand.add(dir.scale(1.5 * grow));
            } else {
                Vec3 last = hand;
                for (int i = 1; i <= 18 && i / 18.0 <= grow + 0.01; i++) {
                    double k = i / 18.0;
                    double a = k * 11 - t * 0.7;
                    double r = 0.38 * Math.sin(Math.PI * k);
                    Vec3 at = hand.add(forward.scale(k * 1.9)).add(right.scale(Math.cos(a) * r))
                            .add(up.scale(Math.sin(a) * r - k * k * 0.35));
                    shapes.seg(level, last, at, 0.09 * (1 - k * 0.6), hard ? BloodItems.CLOT : BloodItems.FLUID);
                    last = at;
                }
                shapes.seg(level, hand.subtract(forward.scale(0.25)), hand, 0.09, BloodItems.CLOT);
                tip = last;
            }
            // 武器から血の糸が垂れて、ちぎれて落ちる
            Vec3 along = tip.subtract(hand);
            for (int i = 0; i < 4; i++) {
                Vec3 from = hand.add(along.scale(0.2 + i * 0.25));
                double k = ((t + i * 3) % 9) / 9.0;
                double fall = k * k * 0.9;
                shapes.seg(level, from.add(0, -fall, 0), from.add(0, -fall - 0.05 - k * 0.2, 0), 0.035 * (1 - k * 0.6), BloodItems.FLUID);
            }
            drop(level, tip, 1, 0.04);
            if (t % 3 == 0) sound(p, SoundEvents.HONEY_BLOCK_SLIDE, 0.6F, 0.8F + (float) grow);
        }
        shapes.end();
        if (t == FORGE_TICKS) {
            Item item = BloodItems.weaponOf(style);
            var inv = p.getInventory();
            ItemStack stack = new ItemStack(item);
            if (p.getMainHandItem().isEmpty()) inv.setItem(inv.getSelectedSlot(), stack);
            else if (!inv.add(stack)) p.drop(stack, false);
            sound(p, SoundEvents.AMETHYST_BLOCK_CHIME, 1.4F, 0.5F);
            sound(p, SoundEvents.PLAYER_ATTACK_SWEEP, 1.0F, 0.7F);
            sound(p, SoundEvents.ANVIL_LAND, 0.35F, 1.8F);
            drop(level, hand, 40, 0.35);
            splash(p, p.position(), 14, 2.2, 1.4);
            sound(p, SoundEvents.SLIME_BLOCK_BREAK, 1.3F, 0.7F);
        }
        if (t >= FORGE_TICKS) FORGING.remove(p.getUUID());
    }

    private static Vec3 lookPoint(ServerPlayer p, double range) {
        Vec3 from = p.getEyePosition();
        Vec3 to = from.add(p.getLookAngle().scale(range));
        BlockHitResult hit = p.level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
        return hit.getType() == HitResult.Type.MISS ? null : hit.getLocation();
    }

    /** 視線の先にいる敵 */
    private static LivingEntity lookTarget(ServerPlayer p, double range) {
        Vec3 from = p.getEyePosition();
        Vec3 wall = lookPoint(p, range);
        double limit = wall == null ? range : from.distanceTo(wall);
        Vec3 to = from.add(p.getLookAngle().scale(limit));
        LivingEntity best = null;
        double near = Double.MAX_VALUE;
        for (LivingEntity e : enemies(p, new AABB(from, to).inflate(1.0))) {
            var hit = e.getBoundingBox().inflate(0.4).clip(from, to);
            if (hit.isPresent() && from.distanceToSqr(hit.get()) < near) {
                near = from.distanceToSqr(hit.get());
                best = e;
            }
        }
        return best;
    }

    private static boolean enemy(ServerPlayer p, LivingEntity e) {
        if (e == p || !e.isAlive() || e instanceof ArmorStand) return false;
        if (p.isAlliedTo(e)) return false;
        if (e instanceof Player other && (other.isSpectator() || other.isCreative() || !p.canHarmPlayer(other))) return false;
        return !(e instanceof TamableAnimal pet && pet.isTame());
    }

    private static List<LivingEntity> enemies(ServerPlayer p, AABB box) {
        return p.level().getEntitiesOfClass(LivingEntity.class, box, e -> enemy(p, e));
    }

    private static void drip(ServerPlayer p) {
        Vec3 pos = lookPoint(p, 8);
        if (pos == null) pos = p.position();
        if (!spend(p, 5)) return;
        List<Drop> list = DROPS.computeIfAbsent(p.getUUID(), k -> new ArrayList<>());
        if (list.size() >= 5) list.removeFirst();
        list.add(new Drop(p.level().dimension(), pos, p.level().getGameTime() + 1200));
        say(p, "血を垂らした (" + list.size() + "/5)");
    }

    private static void attach(ServerPlayer p) {
        LivingEntity target = lookTarget(p, 16);
        if (target == null) {
            say(p, "相手がいない");
            return;
        }
        if (!spend(p, 6)) return;
        mark(p, target);
        say(p, "血を付けた");
    }

    private static void mark(ServerPlayer p, LivingEntity target) {
        List<Mark> list = MARKS.computeIfAbsent(p.getUUID(), k -> new ArrayList<>());
        list.removeIf(m -> m.target().equals(target.getUUID()));
        if (list.size() >= 5) list.removeFirst();
        list.add(new Mark(target.getUUID(), p.level().dimension(), p.level().getGameTime() + 600));
    }

    private static void hurt(ServerPlayer p, LivingEntity e, float damage) {
        ServerLevel level = p.level();
        e.hurtServer(level, level.damageSources().indirectMagic(p, p), damage);
    }

    private static void burst(ServerLevel level, Vec3 pos, int count, double width, double height) {
        level.sendParticles(BloodParticles.DROP, pos.x, pos.y + height / 2, pos.z, count, width, height / 2, width, 0);
    }

    private static void pull(LivingEntity e, Vec3 to, double power) {
        Vec3 v = to.subtract(e.position());
        if (v.lengthSqr() < 0.25) return;
        v = v.normalize().scale(power);
        e.setDeltaMovement(v.x, v.y * 0.5 + 0.25, v.z);
        e.hurtMarked = true;
    }

    /** 垂らした血と付けた血を一斉に固める。起きることは型ごとに違う */
    private static void harden(ServerPlayer p, Style style) {
        ServerLevel level = p.level();
        List<Drop> drops = DROPS.getOrDefault(p.getUUID(), new ArrayList<>());
        List<Mark> marks = MARKS.getOrDefault(p.getUUID(), new ArrayList<>());
        List<Drop> here = drops.stream().filter(d -> d.level() == level.dimension()).toList();
        List<LivingEntity> marked = new ArrayList<>();
        for (Mark m : marks) {
            Entity e = level.getEntity(m.target());
            if (e instanceof LivingEntity living && living.distanceToSqr(p) < 64 * 64 && enemy(p, living)) marked.add(living);
        }
        if (here.isEmpty() && marked.isEmpty()) {
            say(p, "固める血がない");
            return;
        }
        if (!spend(p, 8)) return;
        for (Drop d : here) {
            burst(level, d.pos(), 60, 0.5, 2.0);
            splash(p, d.pos(), 10, 1.6, 1.2);
            for (LivingEntity e : enemies(p, new AABB(d.pos(), d.pos()).inflate(style == Style.STRING ? 4 : 1.5))) {
                if (style == Style.BLADE) {
                    hurt(p, e, 8);
                } else {
                    pull(e, d.pos(), 0.5);
                    e.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 60, 6, false, false, true));
                    hurt(p, e, 2);
                }
            }
        }
        for (LivingEntity e : marked) {
            burst(level, e.position(), 40, 0.4, e.getBbHeight());
            splash(p, e.position(), 7, 1.0, 0.9);
            if (style == Style.BLADE) {
                hurt(p, e, 9);
            } else {
                pull(e, p.position(), 1.2);
                hurt(p, e, 3);
            }
        }
        drops.removeAll(here);
        marks.clear();
    }

    /** 武器の右クリック */
    static boolean weaponSkill(ServerPlayer p, Item item) {
        Style style = Style.of(data(p).style());
        if (BloodItems.weaponOf(style) != item) return false;
        ServerLevel level = p.level();
        Vec3 look = p.getLookAngle();
        if (style == Style.BLADE) {
            if (!spend(p, 8)) return false;
            for (int i = 2; i <= 7; i++) burst(level, p.getEyePosition().add(look.scale(i)).add(0, -0.6, 0), 12, 0.5, 0.2);
            for (LivingEntity e : enemies(p, p.getBoundingBox().inflate(7))) {
                Vec3 to = e.getBoundingBox().getCenter().subtract(p.getEyePosition());
                if (to.length() <= 7 && to.normalize().dot(look) > 0.8 && p.hasLineOfSight(e)) {
                    hurt(p, e, 7);
                    splash(p, e.position(), 5, 0.8, 0.7);
                }
            }
            return true;
        }
        LivingEntity target = lookTarget(p, 12);
        if (target == null) {
            say(p, "届く相手がいない");
            return false;
        }
        if (!spend(p, 6)) return false;
        Vec3 from = p.getEyePosition().add(0, -0.4, 0);
        Vec3 line = target.getBoundingBox().getCenter().subtract(from);
        for (int i = 1; i <= 16; i++) burst(level, from.add(line.scale(i / 16.0)), 2, 0.05, 0.05);
        hurt(p, target, 3);
        splash(p, target.position(), 5, 0.8, 0.7);
        pull(target, p.position(), 1.0);
        mark(p, target);
        return true;
    }

    private static void tick(MinecraftServer server) {
        ticks++;
        puddles(server);
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            forge(p);
            BloodData d = data(p);
            ServerLevel level = p.level();
            long now = level.getGameTime();
            if (ticks % 40 == 0 && d.blood() < 100 && p.getFoodData().getFoodLevel() > 6) {
                d = d.withBlood(d.blood() + 1);
                set(p, d);
            }
            // 貧血
            if (ticks % 20 == 0 && !p.isCreative() && d.blood() <= 25) {
                p.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 40, d.blood() == 0 ? 1 : 0, false, false, true));
            }
            if (ticks % 10 == 0) {
                Item allowed = BloodItems.weaponOf(Style.of(d.style()));
                var inv = p.getInventory();
                for (int i = 0; i < inv.getContainerSize(); i++) {
                    ItemStack s = inv.getItem(i);
                    if ((s.is(BloodItems.BLADE) || s.is(BloodItems.WHIP)) && !s.is(allowed)) inv.setItem(i, ItemStack.EMPTY);
                }
                List<Drop> drops = DROPS.get(p.getUUID());
                if (drops != null) {
                    drops.removeIf(x -> server.getLevel(x.level()) == null || now > x.until());
                    for (Drop x : drops) if (x.level() == level.dimension()) {
                        drop(level, x.pos().add(0, 0.6, 0), 1, 0.1);
                    }
                }
                List<Mark> marks = MARKS.get(p.getUUID());
                if (marks != null) {
                    marks.removeIf(m -> now > m.until());
                    for (Mark m : marks) {
                        if (level.getEntity(m.target()) instanceof LivingEntity e && e.isAlive()) {
                            drop(level, e.position().add(0, e.getBbHeight() * 0.6, 0), 2, 0.25);
                        }
                    }
                }
            }
            if (ticks % 5 == 0) ServerPlayNetworking.send(p, new Net.State(d.blood(), d.style()));
        }
    }
}
