package com.sharkfin.bodymagic.voice;

import com.sharkfin.bodymagic.Magic;
import com.sharkfin.bodymagic.Net;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.projectile.Projectile;
import com.sharkfin.bodymagic.blood.Arts;
import com.sharkfin.bodymagic.blood.BloodRegistry;
import com.sharkfin.bodymagic.blood.BloodShapes;
import com.sharkfin.bodymagic.blood.BloodSounds;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 音魔法。自分の体から出る音を使う。
 * 手の音(手拍子・指鳴らし)は続けると手がしびれる。声(大声・舌打ち)は喉を使い、使い切ると声がかれる。水の中では出せない
 */
public final class VoiceArt {
    public static final int MAX = 100;
    public static final int SHOUT_COST = 35, ECHO_COST = 10, LULLABY_COST = 25, THROW_COST = 10;
    /** かれた声は、ここまで戻るまで出ない */
    public static final int HOARSE = 30;
    /** 手の疲れがこれに届くとしびれる */
    private static final int HAND_LIMIT = 100, NUMB_TICKS = 80;
    private static final int COLOR = 0x60E0D0;

    private static final Map<UUID, Body> BODIES = new HashMap<>();

    private static final class Body {
        final ServerPlayer owner;
        final List<Wave> waves = new ArrayList<>();
        int wait;
        int hand;
        int numb;
        /** 声飛ばしで呼び寄せている場所と残り時間 */
        Vec3 lure;
        int lured;
        /** 子守歌で眠たくしている相手と残り時間 */
        final List<Mob> sleepy = new ArrayList<>();
        int sleep;

        Body(ServerPlayer owner) {
            this.owner = owner;
        }

        void clear() {
            waves.forEach(w -> w.shapes.clear());
            waves.clear();
            lured = 0;
            sleepy.clear();
            sleep = 0;
        }
    }

    /** 広がっていく音の輪。kind 0: 手拍子(前へ)、1: 大声(全方向)、2: 指鳴らし(当たった所)、3: 舌打ち(地面) */
    private static final class Wave {
        final BloodShapes shapes = new BloodShapes();
        final int kind;
        final Vec3 at;
        final Vec3 way;
        int age;

        Wave(int kind, Vec3 at, Vec3 way) {
            this.kind = kind;
            this.at = at;
            this.way = way;
        }
    }

    public static int get(ServerPlayer p) {
        CompoundTag kept = p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        return kept.contains("bodymagic_throat") ? kept.getInt("bodymagic_throat") : MAX;
    }

    private static boolean hoarse(ServerPlayer p) {
        return p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).getBoolean("bodymagic_hoarse");
    }

    private static void set(ServerPlayer p, int value) {
        value = Math.max(0, Math.min(MAX, value));
        CompoundTag kept = p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        kept.putInt("bodymagic_throat", value);
        if (value == 0 && !kept.getBoolean("bodymagic_hoarse")) {
            kept.putBoolean("bodymagic_hoarse", true);
            say(p, "声がかれた");
        } else if (value >= HOARSE) kept.putBoolean("bodymagic_hoarse", false);
        p.getPersistentData().put(Player.PERSISTED_NBT_TAG, kept);
    }

    private static Body body(ServerPlayer p) {
        Body b = BODIES.get(p.getUUID());
        if (b == null || b.owner != p) {
            if (b != null) b.clear();
            b = new Body(p);
            BODIES.put(p.getUUID(), b);
        }
        return b;
    }

    private static void say(ServerPlayer p, String text) {
        p.displayClientMessage(Component.literal(text).withStyle(style -> style.withColor(COLOR)), true);
    }

    private static boolean ready(ServerPlayer p, Body b) {
        if (!p.isAlive() || p.isSpectator() || b.wait > 0) return false;
        if (p.isUnderWater()) {
            say(p, "水の中では音が出せない");
            return false;
        }
        return true;
    }

    /** 手の音が出せるか。両手を使う時は両手が空いていること */
    private static boolean hands(ServerPlayer p, Body b, boolean both) {
        if (!p.getMainHandItem().isEmpty() || both && !p.getOffhandItem().isEmpty()) {
            say(p, both ? "手拍子は両手が空いていないと出せない" : "手が空いていないと鳴らせない");
            return false;
        }
        if (b.numb > 0) {
            say(p, "手がしびれている");
            return false;
        }
        return true;
    }

    private static void tire(ServerPlayer p, Body b, int amount) {
        if (p.isCreative()) return;
        b.hand += amount;
        if (b.hand >= HAND_LIMIT) {
            b.hand = 0;
            b.numb = NUMB_TICKS;
            say(p, "手がしびれた");
        }
    }

    private static boolean throat(ServerPlayer p, int cost) {
        if (p.isCreative()) return true;
        if (hoarse(p)) {
            say(p, "声がかれている");
            return false;
        }
        if (get(p) < cost) {
            say(p, "喉がもたない");
            return false;
        }
        set(p, get(p) - cost);
        return true;
    }

    private static void sound(ServerLevel level, Vec3 pos, SoundEvent sound, float volume) {
        level.playSound(null, pos.x, pos.y, pos.z, sound, SoundSource.PLAYERS, volume, 0.95F + level.random.nextFloat() * 0.1F);
    }

    private static void hurt(ServerPlayer owner, LivingEntity victim, float damage) {
        victim.invulnerableTime = 0;
        victim.hurt(victim.damageSources().indirectMagic(owner, owner), damage);
    }

    /** 壁の向こうには届かない */
    private static boolean open(ServerPlayer p, Vec3 from, LivingEntity e) {
        Vec3 to = e.position().add(0, e.getBbHeight() * 0.6, 0);
        return p.level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p)).getType()
                == HitResult.Type.MISS;
    }

    /** slot は 0: V、1: しゃがみ+V、2: Z、3: X */
    public static void act(ServerPlayer p, int slot) {
        Body b = body(p);
        if (Magic.type(p, Magic.VOICE) == 0) {
            if (slot == 0) clap(p, b);
            else if (slot == 1) stomp(p, b);
            else if (slot == 2) snap(p, b);
            else kashiwade(p, b);
        } else if (slot == 0) shout(p, b);
        else if (slot == 1) lullaby(p, b);
        else if (slot == 2) throwVoice(p, b);
        else echo(p, b);
    }

    /** 足踏み: 地面に立っている敵を打ち上げる */
    private static void stomp(ServerPlayer p, Body b) {
        if (!ready(p, b)) return;
        if (b.numb > 0) {
            say(p, "体がしびれている");
            return;
        }
        if (!p.onGround()) {
            say(p, "地面に足が着いていない");
            return;
        }
        b.wait = 30;
        tire(p, b, 40);
        b.waves.add(new Wave(4, p.position().add(0, 0.12, 0), p.getLookAngle()));
        sound(p.serverLevel(), p.position(), BloodSounds.VOICE_CLAP.get(), 1.8F);
        for (LivingEntity e : p.level().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(5, 1.5, 5))) {
            if (!Arts.canHit(p, e) || !e.onGround() || e.distanceTo(p) > 5.5) continue;
            hurt(p, e, 4.0F);
            e.setDeltaMovement(e.getDeltaMovement().x, 0.75, e.getDeltaMovement().z);
            e.hurtMarked = true;
        }
    }

    /** 柏手: 自分のものではない矢や弾を消す */
    private static void kashiwade(ServerPlayer p, Body b) {
        if (!ready(p, b) || !hands(p, b, true)) return;
        b.wait = 20;
        tire(p, b, 34);
        p.swing(InteractionHand.MAIN_HAND, true);
        p.swing(InteractionHand.OFF_HAND, true);
        Vec3 middle = p.position().add(0, 1.0, 0);
        b.waves.add(new Wave(5, middle, p.getLookAngle()));
        sound(p.serverLevel(), p.getEyePosition(), BloodSounds.VOICE_CLAP.get(), 2.0F);
        int gone = 0;
        for (Projectile shot : p.level().getEntitiesOfClass(Projectile.class, p.getBoundingBox().inflate(9))) {
            if (shot.getOwner() == p) continue;
            b.waves.add(new Wave(2, shot.position(), p.getLookAngle()));
            shot.discard();
            gone++;
        }
        if (gone > 0) say(p, gone + "個打ち消した");
    }

    /** 子守歌: まわりの敵を眠たくする */
    private static void lullaby(ServerPlayer p, Body b) {
        if (!ready(p, b) || !throat(p, LULLABY_COST)) return;
        b.wait = 60;
        b.waves.add(new Wave(6, p.position().add(0, 1.2, 0), p.getLookAngle()));
        sound(p.serverLevel(), p.getEyePosition(), BloodSounds.VOICE_ECHO.get(), 1.0F);
        b.sleepy.clear();
        b.sleep = 120;
        for (LivingEntity e : p.level().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(8))) {
            if (!Arts.canHit(p, e) || e.distanceTo(p) > 8) continue;
            e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 120, 3));
            e.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 120, 1));
            if (e instanceof Mob mob) b.sleepy.add(mob);
        }
    }

    /** 声飛ばし: 見た所で声を鳴らす */
    private static void throwVoice(ServerPlayer p, Body b) {
        if (!ready(p, b) || !throat(p, THROW_COST)) return;
        b.wait = 20;
        Vec3 eye = p.getEyePosition();
        HitResult hit = p.level().clip(new ClipContext(eye, eye.add(p.getLookAngle().scale(24)),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
        b.lure = hit.getLocation();
        b.lured = 80;
        sound(p.serverLevel(), b.lure, BloodSounds.VOICE_SHOUT.get(), 1.2F);
    }

    /** 前に衝撃の波を飛ばして押し返す */
    private static void clap(ServerPlayer p, Body b) {
        if (!ready(p, b) || !hands(p, b, true)) return;
        b.wait = 12;
        tire(p, b, 34);
        Vec3 eye = p.getEyePosition();
        Vec3 look = p.getLookAngle();
        b.waves.add(new Wave(0, eye.add(0, -0.45, 0), look));
        p.swing(InteractionHand.MAIN_HAND, true);
        p.swing(InteractionHand.OFF_HAND, true);
        sound(p.serverLevel(), eye, BloodSounds.VOICE_CLAP.get(), 1.6F);
        for (LivingEntity e : p.level().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(7))) {
            if (!Arts.canHit(p, e)) continue;
            Vec3 to = e.position().add(0, e.getBbHeight() * 0.6, 0).subtract(eye);
            if (to.length() > 6.5 || to.normalize().dot(look) < 0.75 || !open(p, eye, e)) continue;
            hurt(p, e, 4.0F);
            e.knockback(1.2, -look.x, -look.z);
            e.hurtMarked = true;
        }
    }

    /** まわり全部を吹き飛ばして鈍らせる。喉を大きく使う */
    private static void shout(ServerPlayer p, Body b) {
        if (!ready(p, b) || !throat(p, SHOUT_COST)) return;
        b.wait = 40;
        Vec3 mouth = p.getEyePosition().add(0, -0.15, 0);
        b.waves.add(new Wave(1, p.position().add(0, 1.0, 0), p.getLookAngle()));
        sound(p.serverLevel(), mouth, BloodSounds.VOICE_SHOUT.get(), 2.2F);
        for (LivingEntity e : p.level().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(6))) {
            if (!Arts.canHit(p, e) || e.distanceTo(p) > 6 || !open(p, mouth, e)) continue;
            hurt(p, e, 6.0F);
            e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 2));
            e.knockback(1.0, p.getX() - e.getX(), p.getZ() - e.getZ());
            e.hurtMarked = true;
        }
    }

    /** 指鳴らし: 離れた1人を一瞬止める */
    private static void snap(ServerPlayer p, Body b) {
        if (!ready(p, b) || !hands(p, b, false)) return;
        Vec3 eye = p.getEyePosition();
        Vec3 end = eye.add(p.getLookAngle().scale(16));
        HitResult wall = p.level().clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
        if (wall.getType() != HitResult.Type.MISS) end = wall.getLocation();
        LivingEntity best = null;
        double near = Double.MAX_VALUE;
        for (LivingEntity e : p.level().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(16))) {
            if (!Arts.canHit(p, e)) continue;
            var at = e.getBoundingBox().inflate(0.4).clip(eye, end);
            if (at.isPresent() && at.get().distanceToSqr(eye) < near) {
                near = at.get().distanceToSqr(eye);
                best = e;
            }
        }
        b.wait = 10;
        tire(p, b, 20);
        p.swing(InteractionHand.MAIN_HAND, true);
        sound(p.serverLevel(), eye, BloodSounds.VOICE_SNAP.get(), 1.4F);
        Vec3 spot = best == null ? end : best.position().add(0, best.getBbHeight() * 0.65, 0)
                .subtract(p.getLookAngle().scale(best.getBbWidth() * 0.8));
        b.waves.add(new Wave(2, spot, p.getLookAngle()));
        if (best == null) return;
        sound(p.serverLevel(), spot, BloodSounds.VOICE_SNAP.get(), 1.0F);
        hurt(p, best, 3.0F);
        best.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 25, 6));
    }

    /** 舌打ちの響きで、まわりの生き物を光らせて見つける。壁の向こうも分かる */
    private static void echo(ServerPlayer p, Body b) {
        if (!ready(p, b) || !throat(p, ECHO_COST)) return;
        b.wait = 20;
        b.waves.add(new Wave(3, p.position().add(0, 0.15, 0), p.getLookAngle()));
        sound(p.serverLevel(), p.getEyePosition(), BloodSounds.VOICE_ECHO.get(), 1.4F);
        int found = 0;
        for (LivingEntity e : p.level().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(24))) {
            if (!Arts.canHit(p, e) || e.distanceTo(p) > 24) continue;
            e.addEffect(new MobEffectInstance(MobEffects.GLOWING, 100, 0, false, false));
            found++;
        }
        say(p, found == 0 ? "何も響いてこない" : found + "体の気配がある");
    }

    public static void recall(ServerPlayer p) {
        Body b = BODIES.get(p.getUUID());
        if (b != null) b.clear();
    }

    /** centerを中心に、axisを向いた波打つ輪。gaps個の切れ目を入れて、固い輪ではなく音の波に見せる */
    private static void ring(BloodShapes s, ServerLevel level, Vec3 center, Vec3 axis, double radius, double width,
                             int gaps, int pieces, double phase) {
        Vec3 x = axis.cross(new Vec3(0, 1, 0));
        x = x.lengthSqr() < 1.0E-6 ? new Vec3(1, 0, 0) : x.normalize();
        Vec3 y = x.cross(axis).normalize();
        Vec3 last = null;
        for (int i = 0; i <= pieces; i++) {
            double turn = i / (double) pieces;
            double a = Math.PI * 2 * turn;
            double r = radius * (1 + 0.03 * Math.sin(a * 6 + phase));
            Vec3 at = center.add(x.scale(Math.cos(a) * r)).add(y.scale(Math.sin(a) * r));
            // 切れ目の所は線を引かない
            if (last != null && (turn * gaps) % 1 < 0.78) s.seg(level, last, at, width, BloodRegistry.WAVE.get());
            last = at;
        }
    }

    /** falseになったら消える */
    private static boolean draw(ServerLevel level, Wave w) {
        int life = new int[]{9, 10, 8, 18, 9, 8, 22}[w.kind];
        if (++w.age > life) return false;
        double k = w.age / (double) life;
        double thin = 1 - 0.7 * k;
        double phase = w.age * 1.3;
        BloodShapes s = w.shapes;
        s.begin();
        if (w.kind == 0) {
            // 前へ進みながら大きくなる波を3つ
            for (int i = 0; i < 3; i++) {
                double far = 1.2 + 5.3 * k - i * 0.8;
                if (far < 0.9) continue;
                ring(s, level, w.at.add(w.way.scale(far)), w.way, 0.2 + far * 0.28, 0.035 * thin, 4, 48, phase + i);
            }
        } else if (w.kind == 1) {
            // 口元の高さから、まわりへ3段の波
            for (int i = 0; i < 3; i++) {
                double r = 0.8 + 5.4 * k - i * 0.7;
                if (r < 0.6) continue;
                ring(s, level, w.at.add(0, 0.45 - i * 0.55, 0), new Vec3(0, 1, 0), r, 0.06 * thin, 8, 64, phase + i * 2);
            }
        } else if (w.kind == 2) {
            ring(s, level, w.at, w.way, 0.45 + 1.1 * k, 0.06 * thin, 3, 24, phase);
            ring(s, level, w.at, w.way, 0.25 + 0.65 * k, 0.045 * thin, 3, 20, -phase);
        } else if (w.kind == 4) {
            // 地面を走る波
            for (int i = 0; i < 2; i++) {
                double r = 0.6 + 5 * k - i * 0.8;
                if (r > 0.3) ring(s, level, w.at, new Vec3(0, 1, 0), r, 0.13 * thin, 10, 56, phase + i);
            }
        } else if (w.kind == 5) {
            // 一気に広がる、縦横の波
            double r = 0.6 + 4.5 * k;
            ring(s, level, w.at, new Vec3(0, 1, 0), r, 0.06 * thin, 6, 56, phase);
            ring(s, level, w.at.add(0, 0.7, 0), new Vec3(0, 1, 0), r * 0.75, 0.05 * thin, 6, 48, -phase);
            ring(s, level, w.at.add(0, -0.6, 0), new Vec3(0, 1, 0), r * 0.75, 0.05 * thin, 6, 48, -phase);
        } else if (w.kind == 6) {
            // ゆっくり広がって上下する、やわらかい波
            for (int i = 0; i < 3; i++) {
                double r = 0.8 + 7 * k - i * 1.2;
                if (r > 0.4) ring(s, level, w.at.add(0, Math.sin(w.age * 0.5 + i * 2) * 0.35, 0), new Vec3(0, 1, 0), r,
                        0.035 * thin, 5, 56, w.age * 0.5 + i);
            }
        } else {
            for (int i = 0; i < 3; i++) {
                double r = 1.2 + 10 * k - i * 1.5;
                if (r > 0.5) ring(s, level, w.at.add(0, 0.1, 0), new Vec3(0, 1, 0), r, 0.06 * thin, 12, 72, phase);
            }
        }
        s.end();
        return true;
    }

    private static void tick(ServerPlayer p) {
        if (Magic.get(p) != Magic.VOICE && !BODIES.containsKey(p.getUUID())) return;
        Body b = body(p);
        if (!p.isAlive() || p.isSpectator()) {
            b.clear();
            return;
        }
        if (b.wait > 0) b.wait--;
        if (b.numb > 0) b.numb--;
        if (b.hand > 0 && p.tickCount % 2 == 0) b.hand--;
        b.waves.removeIf(w -> {
            boolean done = !draw(p.serverLevel(), w);
            if (done) w.shapes.clear();
            return done;
        });
        if (b.lured > 0 && b.lured-- % 10 == 0) {
            b.waves.add(new Wave(2, b.lure.add(0, 0.9, 0), p.getLookAngle()));
            for (Mob mob : p.serverLevel().getEntitiesOfClass(Mob.class, new net.minecraft.world.phys.AABB(b.lure, b.lure).inflate(12))) {
                if (!Arts.canHit(p, mob)) continue;
                mob.setTarget(null);
                mob.getNavigation().moveTo(b.lure.x, b.lure.y, b.lure.z, 1.1);
            }
        }
        if (b.sleep > 0 && b.sleep-- % 5 == 0) {
            b.sleepy.removeIf(mob -> !mob.isAlive() || mob.isRemoved());
            b.sleepy.forEach(mob -> mob.setTarget(null));
        }
        if (p.tickCount % 20 == 0 && get(p) < MAX) set(p, get(p) + 1);
        if (Magic.get(p) == Magic.VOICE && p.tickCount % 5 == 0) {
            int flags = (hoarse(p) && !p.isCreative() ? 1 : 0) | (b.numb > 0 ? 2 : 0);
            PacketDistributor.sendToPlayer(p, new Net.Voice(p.isCreative() ? MAX : get(p), flags));
        }
    }

    public static void register() {
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) ->
                event.getServer().getPlayerList().getPlayers().forEach(VoiceArt::tick));
        // 水を飲むと喉が潤う
        NeoForge.EVENT_BUS.addListener((LivingEntityUseItemEvent.Finish event) -> {
            if (!(event.getEntity() instanceof ServerPlayer p) || Magic.get(p) != Magic.VOICE) return;
            PotionContents drink = event.getItem().get(DataComponents.POTION_CONTENTS);
            if (drink != null && drink.is(Potions.WATER)) {
                set(p, get(p) + HOARSE);
                say(p, "喉が潤った");
            }
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent event) -> {
            Body b = BODIES.remove(event.getEntity().getUUID());
            if (b != null) b.clear();
        });
        NeoForge.EVENT_BUS.addListener((ServerStoppingEvent event) -> {
            BODIES.values().forEach(Body::clear);
            BODIES.clear();
        });
    }
}
