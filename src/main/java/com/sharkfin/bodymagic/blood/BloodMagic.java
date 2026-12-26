package com.sharkfin.bodymagic.blood;

import com.sharkfin.bodymagic.Net;
import net.fabricmc.fabric.api.entity.event.v1.EntitySleepEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.particles.DustParticleOptions;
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
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** 血魔法の本体。垂らす・付ける・固めるは全部の型で共通 */
public final class BloodMagic {
    private static final DustParticleOptions RED = new DustParticleOptions(0x9B0F1E, 1.2F);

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
        if (d.blood() - cost == 0) p.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 600, 0));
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

    private static void dot(ServerLevel level, Vec3 pos, int count, double spread) {
        level.sendParticles(BloodParticles.BEAD, pos.x, pos.y, pos.z, count, spread, spread, spread, 0);
    }

    /** 下に落ちる水滴 */
    private static void drop(ServerLevel level, Vec3 pos, int count, double spread) {
        level.sendParticles(BloodParticles.DROP, pos.x, pos.y, pos.z, count, spread, spread, spread, 0);
    }

    /** 噛む → 血が滴る → 手を前に出して血を集める → 武器になる */
    private static void forge(ServerPlayer p) {
        Forge f = FORGING.get(p.getUUID());
        if (f == null) return;
        if (!p.isAlive() || data(p).style() != f.style) {
            FORGING.remove(p.getUUID());
            return;
        }
        int t = ++f.age;
        Style style = Style.of(f.style);
        ServerLevel level = p.level();
        float yaw = p.getYRot() * ((float) Math.PI / 180F);
        Vec3 forward = new Vec3(-Math.sin(yaw), 0, Math.cos(yaw));
        Vec3 right = new Vec3(-forward.z, 0, forward.x);
        Vec3 mouth = p.getEyePosition().add(forward.scale(0.45)).add(0, -0.3, 0);
        Vec3 hand = p.position().add(0, p.getBbHeight() * 0.68, 0).add(forward.scale(0.75)).add(right.scale(0.34));

        if (t == BITE) {
            sound(p, SoundEvents.FOX_BITE, 1.0F, 0.8F);
            drop(level, mouth, 8, 0.05);
        }
        if (t > BITE && t < PULL && t % 2 == 0) {
            drop(level, mouth.add(0, -0.05, 0), 3, 0.04);
        }
        if (t == PULL) {
            sound(p, SoundEvents.HONEY_BLOCK_BREAK, 0.9F, 1.4F);
            // 口元から前に出した手まで、血が弧を描く
            for (int i = 0; i <= 12; i++) {
                double k = i / 12.0;
                dot(level, mouth.lerp(hand, k).add(0, Math.sin(k * Math.PI) * 0.18, 0), 2, 0.015);
            }
        }
        if (t > PULL && t < FORGE_TICKS) {
            double grow = Math.min(1, (t - PULL) / 20.0);
            // 手の下に垂れる血
            if (t % 2 == 0) drop(level, hand.add(0, -0.15, 0), 1, 0.04);
            // 周りから渦を巻いて集まる血
            double r = 0.6 * (1 - grow) + 0.08;
            for (int i = 0; i < 3; i++) {
                double a = t * 0.55 + i * 2.1;
                dot(level, hand.add(right.scale(Math.cos(a) * r)).add(0, Math.sin(a) * r, 0), 1, 0.01);
            }
            // 武器の形が手元から伸びていく
            int points = (int) (grow * 14);
            for (int i = 0; i <= points; i++) {
                double k = i / 14.0;
                Vec3 at = style == Style.BLADE
                        ? hand.add(forward.scale(k * 1.1)).add(0, k * 0.35, 0)
                        : hand.add(forward.scale(k * 0.9)).add(right.scale(Math.sin(k * 9 + t * 0.4) * 0.18))
                                .add(0, -k * k * 0.5, 0);
                if (t % 2 == 0) dot(level, at, 1, 0.004);
            }
            if (t % 7 == 0) sound(p, SoundEvents.HONEY_BLOCK_SLIDE, 0.6F, 0.8F + (float) grow);
        }
        if (t >= FORGE_TICKS) {
            FORGING.remove(p.getUUID());
            Item item = BloodItems.weaponOf(style);
            var inv = p.getInventory();
            ItemStack stack = new ItemStack(item);
            if (p.getMainHandItem().isEmpty()) inv.setItem(inv.getSelectedSlot(), stack);
            else if (!inv.add(stack)) p.drop(stack, false);
            sound(p, SoundEvents.AMETHYST_BLOCK_CHIME, 1.2F, 0.6F);
            sound(p, SoundEvents.PLAYER_ATTACK_SWEEP, 0.8F, 1.2F);
            burst(level, hand.add(forward.scale(0.5)).add(0, -0.3, 0), 30, 0.25, 0.6);
        }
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
        level.sendParticles(RED, pos.x, pos.y + height / 2, pos.z, count / 2, width, height / 2, width, 0);
        level.sendParticles(BloodParticles.DROP, pos.x, pos.y + height / 2, pos.z, (count + 1) / 2, width, height / 2, width, 0);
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
            for (LivingEntity e : enemies(p, new AABB(d.pos(), d.pos()).inflate(style == Style.STRING ? 4 : 1.5))) {
                if (style == Style.BLADE) {
                    hurt(p, e, 8);
                } else {
                    pull(e, d.pos(), 0.5);
                    e.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 60, 6));
                    hurt(p, e, 2);
                }
            }
        }
        for (LivingEntity e : marked) {
            burst(level, e.position(), 40, 0.4, e.getBbHeight());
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
                if (to.length() <= 7 && to.normalize().dot(look) > 0.8 && p.hasLineOfSight(e)) hurt(p, e, 7);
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
        pull(target, p.position(), 1.0);
        mark(p, target);
        return true;
    }

    private static void tick(MinecraftServer server) {
        ticks++;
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
                        burst(level, x.pos(), 4, 0.2, 0.05);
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
