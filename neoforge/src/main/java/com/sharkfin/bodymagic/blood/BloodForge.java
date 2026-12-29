package com.sharkfin.bodymagic.blood;

import com.sharkfin.bodymagic.BodyMagic;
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
import org.joml.Quaternionf;
import org.joml.Vector3f;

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

    static boolean busy(ServerPlayer p) {
        return FORGING.containsKey(p.getUUID());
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
            p.displayClientMessage(Component.literal("武器が崩れて血が垂れた").withStyle(style -> style.withColor(0xFF6070)), true);
            return;
        }
        if (FORGING.containsKey(p.getUUID())) return;
        // 切り替えの石を持ったままでも作れるように、石は空いている場所へよける
        if (p.getMainHandItem().is(BodyMagic.STONE.get())) {
            int free = inv.getFreeSlot();
            if (free >= 0) {
                inv.setItem(free, p.getMainHandItem().copy());
                inv.setItem(inv.selected, ItemStack.EMPTY);
            }
        }
        if (!p.getMainHandItem().isEmpty()) {
            p.displayClientMessage(Component.literal("手が空いていないと噛めない").withStyle(style -> style.withColor(0xFF6070)), true);
            return;
        }
        Blade blade = Mastery.selected(p);
        if (!p.isCreative() && Gauge.get(p) < blade.cost) {
            p.displayClientMessage(Component.literal("血が足りない").withStyle(style -> style.withColor(0xFF6070)), true);
            return;
        }
        FORGING.put(p.getUUID(), new Forge(blade));
        p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, FORGE_TICKS, 2, false, false, false));
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(p, new Net.Forging(p.getId(), blade.ordinal()));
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
    static void splash(ServerPlayer p, Vec3 pos, int count, double spread, double size) {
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

    private static double ease(double t, double from, double to) {
        double k = Math.max(0, Math.min(1, (t - from) / (to - from)));
        return k * k * (3 - 2 * k);
    }

    /** 銃の上を top、銃身を dir に向ける回転 */
    public static Quaternionf gunTurn(Vec3 top, Vec3 dir) {
        Vector3f x = new Vector3f((float) top.x, (float) top.y, (float) top.z);
        Vector3f y = new Vector3f((float) dir.x, (float) dir.y, (float) dir.z);
        Vector3f z = new Vector3f(x).cross(y);
        return new Quaternionf().setFromNormalized(new org.joml.Matrix3f(x, y, z));
    }

    /** 握りが hand に来る時の、銃の中心。握りはモデルの (4, 0.5) にある */
    public static Vec3 gunCenter(Vec3 hand, Vec3 top, Vec3 dir, double size) {
        return hand.add(top.scale(0.25 * size)).add(dir.scale(0.47 * size));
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
        // 体の向きも顔に合わせる
        p.setYBodyRot(p.getYRot());
        float yaw = p.getYRot() * ((float) Math.PI / 180F);
        Vec3 forward = new Vec3(-Math.sin(yaw), 0, Math.cos(yaw));
        Vec3 right = new Vec3(-forward.z, 0, forward.x);
        Vec3 up = new Vec3(0, 1, 0);
        Vec3 mouth = p.getEyePosition().add(forward.scale(0.45)).add(0, -0.3, 0);
        // 三人称の右のこぶしの位置。口元 → 外へ振る → 前に突き上げる、の順に追いかける(時間はForgeAnimと同じ)
        // 表示エンティティは少し遅れて動くので、2tick先の手の位置を使う
        int lead = t + 2;
        double bite = ease(lead, 0, 10) * (1 - ease(lead, 18, 22));
        double out = ease(lead, 18, 21) * (1 - ease(lead, 24, 28));
        double lift = ease(lead, 27, 30) * (1 - ease(lead, 34, 42));
        double ahead = 0.56 - 0.06 * lift;
        double side = 0.3;
        double height = (p.isCrouching() ? 1.02 : 1.3) + 0.22 * lift;
        ahead += (0.17 - ahead) * out;
        side += (0.8 - side) * out;
        ahead += (0.36 - ahead) * bite;
        side += (0.08 - side) * bite;
        height += 0.14 * bite;
        Vec3 hand = p.position().add(0, height, 0).add(forward.scale(ahead)).add(right.scale(side));
        Vec3 feet = p.position().add(0, 0.08, 0);

        if (t == BITE) {
            // 代償: 血ゲージを使う
            if (!p.isCreative()) Gauge.spend(p, f.blade.cost);
            Mastery.add(p, "blood", f.blade.cost);
            if (f.blade.isGun()) sound(p, BloodSounds.BITE.get(), 1.0F, 1.0F);
            else sound(p, SoundEvents.FOX_BITE, 1.0F, 0.8F);
            drop(level, mouth, 10, 0.05);
        }
        if (t > BITE && t < PULL) drop(level, mouth.add(0, -0.05, 0), 2, 0.04);
        // 心臓の音がだんだん速くなる
        if (t == 14 || t == 23 || t == 30 || t == 34) {
            if (f.blade.isGun()) sound(p, BloodSounds.HEARTBEAT.get(), 1.6F, 0.8F + t * 0.012F);
            else sound(p, SoundEvents.WARDEN_HEARTBEAT, 1.6F, 0.8F + t * 0.012F);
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
        if (t == BloodMotion.START) {
            if (f.blade.isGun()) sound(p, BloodSounds.FORGE_FLOW.get(), 1.2F, 1.0F);
            else sound(p, SoundEvents.HONEY_BLOCK_SLIDE, 1.2F, 0.7F);
        }
        // 渦からこぼれた分は下へ垂れる
        if (t >= BloodMotion.START && t < BloodMotion.HARD && t % 2 == 0) drop(level, hand.add(0, -0.08, 0), 3, 0.12);
        if (t == BloodMotion.GATHER) {
            if (f.blade.isGun()) sound(p, BloodSounds.FORGE_GATHER.get(), 1.0F, 1.0F);
            else sound(p, SoundEvents.RESPAWN_ANCHOR_CHARGE, 0.9F, 1.5F);
        }
        if (t == BloodMotion.ERUPT) {
            drop(level, hand, 25, 0.25);
            if (f.blade.isGun()) {
                sound(p, BloodSounds.FORGE_ERUPT.get(), 1.4F, 1.0F);
            } else {
                sound(p, SoundEvents.PLAYER_ATTACK_CRIT, 1.4F, 0.6F);
                sound(p, SoundEvents.SLIME_BLOCK_BREAK, 1.3F, 0.7F);
                sound(p, SoundEvents.TRIDENT_RETURN, 1.6F, 0.6F);
            }
        }
        if (t == BloodMotion.HARD) {
            // 伸びきったら、そのまま手に収まる
            var inv = p.getInventory();
            ItemStack stack = new ItemStack(f.blade.item.get());
            if (p.getMainHandItem().isEmpty()) inv.setItem(inv.selected, stack);
            else if (!inv.add(stack)) p.drop(stack, false);
            if (f.blade == Blade.DUAL) {
                ItemStack second = new ItemStack(f.blade.item.get());
                if (p.getOffhandItem().isEmpty()) p.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND, second);
                else if (!inv.add(second)) p.drop(second, false);
            }
            if (f.blade.isGun()) {
                p.displayClientMessage(Component.literal("左クリックで撃つ").withStyle(style -> style.withColor(0xFF6070)), true);
            }
            if (f.blade.isGun()) {
                sound(p, BloodSounds.FORGE_HARDEN.get(), 1.6F, 1.0F);
            } else {
                sound(p, SoundEvents.AMETHYST_BLOCK_CHIME, 1.4F, 0.5F);
                sound(p, SoundEvents.ANVIL_LAND, 0.5F, 1.8F);
            }
            drop(level, hand, 30, 0.35);
            splash(p, p.position(), 22, 3.0, 1.6);
            if (!f.blade.isGun()) sound(p, SoundEvents.WARDEN_SONIC_BOOM, 0.5F, 1.5F);
            drop(level, p.position().add(0, 1.2, 0), 50, 1.2);
        }
        // 渦は刃の通り道に巻く。handは実際に武器を握る位置
        // 刃は上へ、銃は前(少し内向き)へ伸びる
        boolean gun = f.blade.isGun();
        // 1丁の銃は横向き気味にして形が見えるようにする。二丁は並ぶので前向き
        boolean single = f.blade != Blade.DUAL;
        Vec3 dir = gun ? forward.scale(single ? 0.6 : 0.9).add(right.scale(single ? -0.8 : -0.45)).add(up.scale(0.12)).normalize()
                : up.add(forward.scale(0.3)).normalize();
        BloodMotion.Frame frame = new BloodMotion.Frame(hand, dir, right.add(up.scale(0.6)).normalize(),
                gun ? up : forward, 1.0, 1.0);
        BloodMotion.draw(frame, t, (a, b, width, tone) -> shapes.seg(level, a, b, width, BloodRegistry.tone(tone)));
        // 本物の武器の形が、手元から伸びていく
        if (gun && t >= BloodMotion.ERUPT && t < BloodMotion.HARD) {
            float size = 0.65F;
            Vec3 top = up.subtract(dir.scale(dir.y)).normalize();
            // 表示エンティティは前後逆に描くので、半回転を足して打ち消す
            Quaternionf turn = gunTurn(top, dir).rotateY((float) Math.PI);
            Item part = BloodRegistry.gunPart(f.blade, t);
            weapon.shape(level, gunCenter(hand, top, dir, size), turn, size, part);
            if (f.blade == Blade.DUAL) {
                weapon.shape(level, gunCenter(hand.add(right.scale(-0.6)), top, dir, size), turn, size, part);
            }
        } else if (t >= BloodMotion.ERUPT && t < BloodMotion.HARD) {
            float size = 0.8F * BloodMotion.grow(t);
            Quaternionf turn = new Quaternionf().rotationTo(new Vector3f(0, 1, 0),
                            new Vector3f((float) dir.x, (float) dir.y, (float) dir.z))
                    .rotateY(-yaw - (float) Math.PI / 2);
            // 握る所が手から離れないように、大きくなる分だけ中心を先へずらす
            weapon.shape(level, hand.add(dir.scale(0.375 * size)), turn, size, f.blade.item.get());
        }
        shapes.end();
        floor.end();
        weapon.end();
        if (t >= FORGE_TICKS) {
            f.clear();
            FORGING.remove(p.getUUID());
        }
    }
}
