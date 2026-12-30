package com.sharkfin.bodymagic.hair;

import com.sharkfin.bodymagic.Magic;
import com.sharkfin.bodymagic.Net;
import com.sharkfin.bodymagic.blood.Arts;
import com.sharkfin.bodymagic.blood.BloodRegistry;
import com.sharkfin.bodymagic.blood.BloodShapes;
import com.sharkfin.bodymagic.blood.BloodSounds;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.event.entity.item.ItemTossEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** 髪魔法。髪の量がそのまま使える分。切れた分は時間で伸びるのを待つ。火に弱い。大技はない */
public final class HairArt {
    public static final int MAX = 100;
    public static final int BIND_COST = 20, NEEDLE_COST = 6, WHIP_COST = 8, SHIELD_MIN = 10;
    public static final int SWING_COST = 8, TRAP_COST = 15, BLADE_COST = 20, FIST_COST = 18;
    /** 縛っていられる時間。過ぎると髪が切れて戻らない */
    private static final int BIND_TICKS = 120;
    private static final double BIND_RANGE = 10;
    private static final int COLOR = 0xD8A860;

    private static final Map<UUID, Head> HEADS = new HashMap<>();

    /** 1人分の、出している髪 */
    private static final class Head {
        final ServerPlayer owner;
        Bind bind;
        boolean shield;
        final BloodShapes shieldShapes = new BloodShapes();
        final List<Needle> needles = new ArrayList<>();
        Whip whip;
        /** 髪渡りで張っている髪と、落ちても痛くない残り時間 */
        final BloodShapes rope = new BloodShapes();
        Vec3 anchor;
        int roped;
        int soft;
        final List<Trap> traps = new ArrayList<>();
        Fist fist;
        /** 続けて出せないようにする待ち時間 */
        int wait;

        Head(ServerPlayer owner) {
            this.owner = owner;
        }

        void clear() {
            if (bind != null) bind.shapes.clear();
            bind = null;
            shield = false;
            shieldShapes.clear();
            needles.forEach(n -> n.shapes.clear());
            needles.clear();
            if (whip != null) whip.shapes.clear();
            whip = null;
            rope.clear();
            roped = 0;
            traps.forEach(t -> t.shapes.clear());
            traps.clear();
            if (fist != null) fist.shapes.clear();
            fist = null;
        }
    }

    private static final class Trap {
        final BloodShapes shapes = new BloodShapes();
        final Vec3 at;
        LivingEntity caught;
        int age;

        Trap(Vec3 at) {
            this.at = at;
        }
    }

    private static final class Fist {
        final BloodShapes shapes = new BloodShapes();
        final Set<UUID> hit = new HashSet<>();
        final Vec3 way;
        int age;

        Fist(Vec3 way) {
            this.way = way;
        }
    }

    private static final class Bind {
        final LivingEntity target;
        final BloodShapes shapes = new BloodShapes();
        int age;

        Bind(LivingEntity target) {
            this.target = target;
        }
    }

    private static final class Needle {
        final BloodShapes shapes = new BloodShapes();
        final Set<UUID> hit = new HashSet<>();
        Vec3 pos;
        final Vec3 step;
        int age;

        Needle(Vec3 pos, Vec3 step) {
            this.pos = pos;
            this.step = step;
        }
    }

    private static final class Whip {
        final BloodShapes shapes = new BloodShapes();
        final Set<UUID> hit = new HashSet<>();
        final float yaw;
        int age;

        Whip(float yaw) {
            this.yaw = yaw;
        }
    }

    public static int get(ServerPlayer p) {
        CompoundTag kept = p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        return kept.contains("bodymagic_hair") ? kept.getInt("bodymagic_hair") : MAX;
    }

    private static void set(ServerPlayer p, int value) {
        value = Math.max(0, Math.min(MAX, value));
        CompoundTag kept = p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        kept.putInt("bodymagic_hair", value);
        p.getPersistentData().put(Player.PERSISTED_NBT_TAG, kept);
    }

    private static Head head(ServerPlayer p) {
        Head h = HEADS.get(p.getUUID());
        if (h == null || h.owner != p) {
            if (h != null) h.clear();
            h = new Head(p);
            HEADS.put(p.getUUID(), h);
        }
        return h;
    }

    private static void say(ServerPlayer p, String text) {
        p.displayClientMessage(Component.literal(text).withStyle(style -> style.withColor(COLOR)), true);
    }

    private static boolean pay(ServerPlayer p, int cost) {
        if (p.isCreative()) return true;
        if (get(p) < cost) {
            say(p, "髪が足りない");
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

    /** slot は 0: V、1: しゃがみ+V、2: Z、3: X */
    public static void act(ServerPlayer p, int slot) {
        if (!p.isAlive() || p.isSpectator()) return;
        Head h = head(p);
        if (Magic.type(p, Magic.HAIR) == 0) {
            if (slot == 0) bind(p, h);
            else if (slot == 1) whip(p, h);
            else if (slot == 2) swing(p, h);
            else trap(p, h);
        } else if (slot == 0) blade(p);
        else if (slot == 1) fist(p, h);
        else if (slot == 2) needles(p, h);
        else shield(p, h);
    }

    /** 縛る。縛っている時は解く */
    private static void bind(ServerPlayer p, Head h) {
        if (h.bind != null) {
            // 自分で解いた髪は戻る
            if (!p.isCreative()) set(p, get(p) + BIND_COST);
            h.bind.shapes.clear();
            h.bind = null;
            sound(p.serverLevel(), p.position(), BloodSounds.HAIR_SWITCH.get(), 1.0F);
            return;
        }
        LivingEntity target = aimed(p, BIND_RANGE);
        if (target == null) {
            say(p, "縛る相手がいない");
            return;
        }
        if (!pay(p, BIND_COST)) return;
        h.bind = new Bind(target);
        p.swing(InteractionHand.MAIN_HAND, true);
        sound(p.serverLevel(), target.position(), BloodSounds.HAIR_BIND.get(), 1.4F);
    }

    private static BlockHitResult looking(ServerPlayer p, double range) {
        Vec3 eye = p.getEyePosition();
        return p.level().clip(new ClipContext(eye, eye.add(p.getLookAngle().scale(range)),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
    }

    /** 髪渡り: 見ている壁や木に髪を掛けて、体を引き寄せる */
    private static void swing(ServerPlayer p, Head h) {
        if (h.wait > 0) return;
        BlockHitResult hit = looking(p, 24);
        if (hit.getType() == HitResult.Type.MISS) {
            say(p, "髪を掛ける所がない");
            return;
        }
        if (!pay(p, SWING_COST)) return;
        h.wait = 10;
        h.anchor = hit.getLocation();
        h.roped = 10;
        h.soft = 80;
        Vec3 to = h.anchor.subtract(p.position());
        double speed = Math.min(2.0, 0.5 + to.length() * 0.09);
        p.setDeltaMovement(to.normalize().scale(speed).add(0, 0.3, 0));
        p.hurtMarked = true;
        p.swing(InteractionHand.MAIN_HAND, true);
        sound(p.serverLevel(), h.anchor, BloodSounds.HAIR_WHIP.get(), 1.0F);
    }

    /** 髪の罠: 見ている地面に張る */
    private static void trap(ServerPlayer p, Head h) {
        if (h.wait > 0) return;
        BlockHitResult hit = looking(p, 10);
        if (hit.getType() == HitResult.Type.MISS || hit.getDirection() != net.minecraft.core.Direction.UP) {
            say(p, "罠は地面に張る");
            return;
        }
        if (!pay(p, TRAP_COST)) return;
        h.wait = 10;
        if (h.traps.size() >= 3) h.traps.removeFirst().shapes.clear();
        h.traps.add(new Trap(hit.getLocation().add(0, 0.03, 0)));
        sound(p.serverLevel(), hit.getLocation(), BloodSounds.HAIR_SHIELD.get(), 0.8F);
    }

    /** 体に髪を巻きつける */
    private static void coil(BloodShapes s, ServerLevel level, LivingEntity t, double grow) {
        double radius = t.getBbWidth() * 0.65 + 0.04;
        for (int c = 0; c < 3; c++) {
            Vec3 last = null;
            for (int i = 0; i <= (int) (20 * grow); i++) {
                double k = i / 20.0;
                double a = k * Math.PI * 4 + c * Math.PI * 2 / 3;
                Vec3 at = t.position().add(Math.cos(a) * radius, t.getBbHeight() * (0.05 + 0.65 * k) + c * 0.06,
                        Math.sin(a) * radius);
                if (last != null) s.seg(level, last, at, 0.08, strand(c));
                last = at;
            }
        }
    }

    /** falseになったら罠は消える */
    private static boolean tickTrap(ServerPlayer p, Trap t) {
        ServerLevel level = p.serverLevel();
        if (++t.age > (t.caught == null ? 1200 : 80)) return false;
        if (t.caught == null) {
            for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(t.at, t.at).inflate(0.8, 0.5, 0.8))) {
                if (!Arts.canHit(p, e)) continue;
                t.caught = e;
                t.age = 0;
                sound(level, t.at, BloodSounds.HAIR_BIND.get(), 1.4F);
                break;
            }
        }
        LivingEntity held = t.caught;
        if (held != null && (!held.isAlive() || held.isRemoved() || held.isOnFire())) return false;
        t.shapes.begin();
        if (held == null) {
            // 地面に放射状と輪に張る
            for (int i = 0; i < 8; i++) {
                double a = i * Math.PI / 4;
                t.shapes.seg(level, t.at, t.at.add(Math.cos(a) * 0.95, 0, Math.sin(a) * 0.95), 0.03, strand(i));
            }
            for (int r = 1; r <= 2; r++) {
                Vec3 last = t.at.add(r * 0.4, 0, 0);
                for (int i = 1; i <= 12; i++) {
                    double a = i * Math.PI / 6;
                    Vec3 at = t.at.add(Math.cos(a) * r * 0.4, 0, Math.sin(a) * r * 0.4);
                    t.shapes.seg(level, last, at, 0.025, strand(1));
                    last = at;
                }
            }
        } else {
            held.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 10, 6, false, false));
            held.setDeltaMovement(0, Math.min(0, held.getDeltaMovement().y), 0);
            held.hurtMarked = true;
            if (held instanceof Mob mob) mob.getNavigation().stop();
            coil(t.shapes, level, held, Math.min(1, t.age / 6.0));
            for (int i = 0; i < 4; i++) {
                double a = i * Math.PI / 2 + 0.4;
                t.shapes.seg(level, t.at.add(Math.cos(a) * 0.9, 0, Math.sin(a) * 0.9),
                        held.position().add(0, held.getBbHeight() * 0.35, 0), 0.04, strand(i));
            }
        }
        t.shapes.end();
        return true;
    }

    private static boolean holds(ItemStack stack) {
        return stack.is(BloodRegistry.HAIR_BLADE.get());
    }

    /** 持っている髪の刀をすべて解く。残っている分の髪は戻る */
    private static boolean unmake(ServerPlayer p) {
        boolean any = false;
        var inventory = p.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack stack = inventory.getItem(i);
            if (!holds(stack)) continue;
            if (!p.isCreative()) set(p, get(p) + BLADE_COST * (HairBlade.USES - stack.getDamageValue()) / HairBlade.USES);
            inventory.setItem(i, ItemStack.EMPTY);
            any = true;
        }
        return any;
    }

    /** 髪の刀を作る / 解く */
    private static void blade(ServerPlayer p) {
        if (unmake(p)) {
            sound(p.serverLevel(), p.position(), BloodSounds.HAIR_SWITCH.get(), 1.0F);
            return;
        }
        if (!p.getMainHandItem().isEmpty()) {
            say(p, "手が空いていないと作れない");
            return;
        }
        if (!pay(p, BLADE_COST)) return;
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(BloodRegistry.HAIR_BLADE.get()));
        sound(p.serverLevel(), p.position(), BloodSounds.HAIR_SHIELD.get(), 1.2F);
    }

    /** 大拳: 束ねた髪の拳を叩きつける */
    private static void fist(ServerPlayer p, Head h) {
        if (h.fist != null || h.wait > 0 || !pay(p, FIST_COST)) return;
        h.wait = 25;
        h.fist = new Fist(p.getLookAngle());
        p.swing(InteractionHand.MAIN_HAND, true);
        sound(p.serverLevel(), p.position(), BloodSounds.HAIR_WHIP.get(), 1.5F);
    }

    private static boolean tickFist(ServerPlayer p, Fist f) {
        ServerLevel level = p.serverLevel();
        if (++f.age > 12) return false;
        double reach = 1.2 + 4.8 * Math.min(1, f.age / 6.0);
        Vec3 from = root(p, 0.3);
        Vec3 tip = p.getEyePosition().add(0, -0.45, 0).add(f.way.scale(reach));
        Vec3 x = f.way.cross(new Vec3(0, 1, 0));
        x = x.lengthSqr() < 1.0E-6 ? new Vec3(1, 0, 0) : x.normalize();
        Vec3 y = x.cross(f.way).normalize();
        f.shapes.begin();
        // 腕: ねじれた束
        for (int i = 0; i < 5; i++) {
            lock(f.shapes, level, from, tip.subtract(f.way.scale(0.5)), x.scale(0.4), 0.16, i * Math.PI * 2 / 5 + f.age * 0.6,
                    0.11, 12, strand(i));
        }
        // 拳: 向きの違う輪を重ねた玉
        for (int c = 0; c < 6; c++) {
            double tilt = c * Math.PI / 6;
            Vec3 across = x.scale(Math.cos(tilt)).add(y.scale(Math.sin(tilt)));
            Vec3 last = tip.add(f.way.scale(0.55));
            for (int i = 1; i <= 12; i++) {
                double a = i * Math.PI / 6;
                Vec3 at = tip.add(f.way.scale(Math.cos(a) * 0.55)).add(across.scale(Math.sin(a) * 0.55));
                f.shapes.seg(level, last, at, 0.14, strand(c));
                last = at;
            }
        }
        f.shapes.end();
        if (f.age <= 7) {
            for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(tip, tip).inflate(1.1))) {
                if (!Arts.canHit(p, e) || !f.hit.add(e.getUUID())) continue;
                hurt(p, e, 10.0F);
                e.knockback(1.6, -f.way.x, -f.way.z);
                e.hurtMarked = true;
                sound(level, e.position(), BloodSounds.HAIR_HIT.get(), 1.6F);
            }
        }
        return true;
    }

    /** 髪の針を5本飛ばす */
    private static void needles(ServerPlayer p, Head h) {
        if (h.wait > 0 || !pay(p, NEEDLE_COST)) return;
        h.wait = 8;
        Vec3 eye = p.getEyePosition();
        Vec3 look = p.getLookAngle();
        Vec3 right = side(p.getYRot());
        for (int i = -2; i <= 2; i++) {
            Vec3 from = eye.add(right.scale(i * 0.22)).add(0, -0.12 - Math.abs(i) * 0.04, 0).add(look.scale(0.4));
            Vec3 aim = look.add(right.scale(i * 0.035)).normalize();
            h.needles.add(new Needle(from, aim.scale(1.4)));
        }
        p.swing(InteractionHand.MAIN_HAND, true);
        sound(p.serverLevel(), eye, BloodSounds.HAIR_NEEDLE.get(), 1.1F);
    }

    /** 髪を編んだ盾を出す / 戻す */
    private static void shield(ServerPlayer p, Head h) {
        if (!h.shield && !p.isCreative() && get(p) < SHIELD_MIN) {
            say(p, "髪が足りない");
            return;
        }
        h.shield = !h.shield;
        if (!h.shield) h.shieldShapes.clear();
        sound(p.serverLevel(), p.position(), h.shield ? BloodSounds.HAIR_SHIELD.get() : BloodSounds.HAIR_SWITCH.get(), 1.0F);
    }

    private static void whip(ServerPlayer p, Head h) {
        if (h.whip != null || h.wait > 0 || !pay(p, WHIP_COST)) return;
        h.wait = 12;
        h.whip = new Whip(p.getYRot());
        p.swing(InteractionHand.MAIN_HAND, true);
        sound(p.serverLevel(), p.position(), BloodSounds.HAIR_WHIP.get(), 1.3F);
    }

    /** 魔法を切り替えた時などに、出している髪を全部戻す */
    public static void recall(ServerPlayer p) {
        unmake(p);
        Head h = HEADS.get(p.getUUID());
        if (h == null) return;
        if (h.bind != null && !p.isCreative()) set(p, get(p) + BIND_COST);
        h.clear();
    }

    private static LivingEntity aimed(ServerPlayer p, double range) {
        Vec3 eye = p.getEyePosition();
        Vec3 end = eye.add(p.getLookAngle().scale(range));
        HitResult wall = p.level().clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
        if (wall.getType() != HitResult.Type.MISS) end = wall.getLocation();
        LivingEntity best = null;
        double near = Double.MAX_VALUE;
        for (LivingEntity e : p.level().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(range))) {
            if (!Arts.canHit(p, e)) continue;
            var at = e.getBoundingBox().inflate(0.5).clip(eye, end);
            if (at.isPresent() && at.get().distanceToSqr(eye) < near) {
                near = at.get().distanceToSqr(eye);
                best = e;
            }
        }
        return best;
    }

    private static Vec3 side(float yaw) {
        double a = Math.toRadians(yaw);
        return new Vec3(-Math.cos(a), 0, -Math.sin(a));
    }

    private static Vec3 front(float yaw) {
        double a = Math.toRadians(yaw);
        return new Vec3(-Math.sin(a), 0, Math.cos(a));
    }

    /** 髪の生え際。うなじのあたり */
    private static Vec3 root(ServerPlayer p, double across) {
        return p.getEyePosition().add(front(p.getYRot()).scale(-0.3)).add(side(p.getYRot()).scale(across)).add(0, -0.3, 0);
    }

    private static Item strand(int i) {
        return i % 3 == 0 ? BloodRegistry.HAIR_LIGHT.get() : BloodRegistry.HAIR.get();
    }

    /** 1本の髪の束。aからbへ、たるみとうねりを付けてつなぐ */
    private static void lock(BloodShapes shapes, ServerLevel level, Vec3 a, Vec3 b, Vec3 bend, double wave, double phase,
                             double width, int pieces, Item item) {
        Vec3 d = b.subtract(a);
        if (d.lengthSqr() < 1.0E-4) return;
        Vec3 x = d.cross(new Vec3(0, 1, 0));
        x = x.lengthSqr() < 1.0E-6 ? new Vec3(1, 0, 0) : x.normalize();
        Vec3 y = x.cross(d).normalize();
        Vec3 last = a;
        for (int i = 1; i <= pieces; i++) {
            double k = i / (double) pieces;
            double swell = Math.sin(Math.PI * k);
            double turn = k * 7 + phase;
            Vec3 at = a.add(d.scale(k)).add(bend.scale(swell))
                    .add(x.scale(Math.cos(turn) * wave * swell)).add(y.scale(Math.sin(turn) * wave * swell));
            // 毛先ほど細い
            shapes.seg(level, last, at, width * (1.15 - 0.6 * k) * (0.3 + 0.7 * Math.min(1, k * 2.5)), item);
            last = at;
        }
    }

    private static void drawBind(ServerPlayer p, Bind b) {
        ServerLevel level = p.serverLevel();
        LivingEntity t = b.target;
        double reach = Math.min(1, (b.age + 1) / 5.0);
        double height = t.getBbHeight();
        double radius = t.getBbWidth() * 0.62 + 0.04;
        Vec3 feet = t.position();
        Vec3 grab = feet.add(0, height * 0.55, 0);
        b.shapes.begin();
        for (int i = 0; i < 6; i++) {
            double across = (i - 2.5) * 0.09;
            Vec3 from = root(p, across);
            Vec3 to = from.lerp(grab.add(side(p.getYRot()).scale(across * 0.8)).add(0, (i % 3 - 1) * 0.2, 0), reach);
            Vec3 bend = side(p.getYRot()).scale(across * 1.6).add(0, -0.25 + (i % 2) * 0.45, 0);
            lock(b.shapes, level, from, to, bend, 0.07, i * 1.9 + b.age * 0.25, 0.045, 10, strand(i));
        }
        // 届いたら、体に3本巻きつける。締めるほど細くなる
        if (b.age >= 4) {
            double squeeze = radius * (1.15 - 0.15 * Math.min(1, (b.age - 4) / 10.0));
            double grow = Math.min(1, (b.age - 3) / 7.0);
            for (int c = 0; c < 3; c++) {
                Vec3 last = null;
                int pieces = 20;
                for (int i = 0; i <= (int) (pieces * grow); i++) {
                    double k = i / (double) pieces;
                    double a = k * Math.PI * 4 + c * Math.PI * 2 / 3;
                    Vec3 at = feet.add(Math.cos(a) * squeeze, height * (0.12 + 0.62 * k) + c * 0.06, Math.sin(a) * squeeze);
                    if (last != null) b.shapes.seg(level, last, at, 0.085, c == 0 ? BloodRegistry.HAIR.get() : BloodRegistry.HAIR_LIGHT.get());
                    last = at;
                }
            }
        }
        b.shapes.end();
    }

    /** falseになったら解けた */
    private static boolean tickBind(Head h) {
        ServerPlayer p = h.owner;
        Bind b = h.bind;
        LivingEntity t = b.target;
        if (!t.isAlive() || t.isRemoved() || t.level() != p.level()) {
            // 相手が倒れた時は、髪は戻る
            if (!p.isCreative()) set(p, get(p) + BIND_COST);
            return false;
        }
        boolean burnt = t.isOnFire() || p.isOnFire();
        if (++b.age > BIND_TICKS || burnt || t.distanceTo(p) > BIND_RANGE + 4) {
            say(p, burnt ? "髪が焼き切れた" : "髪が切れた");
            sound(p.serverLevel(), t.position(), BloodSounds.HAIR_SNAP.get(), 1.3F);
            return false;
        }
        t.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 10, 6, false, false));
        t.setDeltaMovement(0, Math.min(0, t.getDeltaMovement().y), 0);
        t.hurtMarked = true;
        if (t instanceof Mob mob) mob.getNavigation().stop();
        // 締めつける
        if (b.age % 20 == 10) hurt(p, t, 1.0F);
        drawBind(p, b);
        return true;
    }

    private static boolean tickNeedle(ServerPlayer p, Needle n) {
        ServerLevel level = p.serverLevel();
        Vec3 next = n.pos.add(n.step);
        HitResult wall = level.clip(new ClipContext(n.pos, next, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
        boolean stop = wall.getType() != HitResult.Type.MISS;
        if (stop) next = wall.getLocation();
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(n.pos, next).inflate(1))) {
            if (!Arts.canHit(p, e) || n.hit.contains(e.getUUID())) continue;
            var at = e.getBoundingBox().inflate(0.15).clip(n.pos, next);
            if (at.isEmpty() && !e.getBoundingBox().inflate(0.15).contains(n.pos)) continue;
            n.hit.add(e.getUUID());
            hurt(p, e, 2.0F);
            sound(level, e.position(), BloodSounds.HAIR_HIT.get(), 0.8F);
            stop = true;
            next = at.orElse(n.pos);
            break;
        }
        Vec3 way = n.step.normalize();
        n.shapes.begin();
        n.shapes.seg(level, next.subtract(way.scale(0.9)), next, 0.09, BloodRegistry.HAIR_NEEDLE.get());
        n.shapes.seg(level, next.subtract(way.scale(1.5)), next.subtract(way.scale(0.9)), 0.016, BloodRegistry.HAIR.get());
        n.shapes.end();
        n.pos = next;
        return !stop && ++n.age < 11;
    }

    private static boolean tickWhip(ServerPlayer p, Whip w) {
        ServerLevel level = p.serverLevel();
        if (++w.age > 9) return false;
        // 右から左へ払う
        double k = Math.min(1, w.age / 8.0);
        double sweep = Math.toRadians(100 - 200 * k);
        Vec3 f = front(w.yaw);
        Vec3 r = side(w.yaw);
        Vec3 dir = f.scale(Math.cos(sweep)).add(r.scale(Math.sin(sweep)));
        Vec3 tip = p.position().add(dir.scale(4.6)).add(0, 1.0, 0);
        Vec3 from = root(p, 0.1);
        // 先が遅れてしなる
        Vec3 lag = r.scale(Math.cos(sweep)).subtract(f.scale(Math.sin(sweep))).scale(1.1).add(0, 0.35, 0);
        w.shapes.begin();
        for (int i = 0; i < 5; i++) {
            lock(w.shapes, level, from, tip.add(0, (i - 2) * 0.03, 0), lag, 0.07, i * Math.PI * 2 / 5 + w.age,
                    0.095, 14, strand(i));
        }
        w.shapes.end();
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(5.5, 2, 5.5))) {
            if (!Arts.canHit(p, e) || w.hit.contains(e.getUUID())) continue;
            Vec3 to = e.position().subtract(p.position());
            Vec3 flat = new Vec3(to.x, 0, to.z);
            if (flat.length() > 5.2 || flat.lengthSqr() < 1.0E-4) continue;
            // 鞭が通り過ぎた所にいる相手に当たる
            double angle = Math.atan2(flat.dot(r), flat.dot(f));
            if (angle < sweep - 0.25 || angle > Math.toRadians(105)) continue;
            w.hit.add(e.getUUID());
            hurt(p, e, 5.0F);
            e.knockback(0.9, -flat.x, -flat.z);
            sound(level, e.position(), BloodSounds.HAIR_HIT.get(), 1.2F);
        }
        return true;
    }

    /** 盾の上の1点。xは横、yは縦。丸い形に寄せて、中ほどを膨らませる */
    private static Vec3 woven(Vec3 middle, Vec3 r, float yaw, double x, double y, double over) {
        double bulge = 0.25 * (1 - x * x / 0.6 - y * y / 1.0) + over;
        return middle.add(r.scale(x * (1 - 0.3 * y * y))).add(0, y * (1 - 0.35 * x * x), 0).add(front(yaw).scale(bulge));
    }

    private static void drawShield(Head h) {
        ServerPlayer p = h.owner;
        ServerLevel level = p.serverLevel();
        float yaw = p.getYHeadRot();
        Vec3 middle = p.position().add(front(yaw).scale(1.15)).add(0, 0.72, 0);
        Vec3 r = side(yaw);
        BloodShapes s = h.shieldShapes;
        s.begin();
        // 細い束を詰めて、縦と横に編む。中ほどが手前に膨らむ
        for (int i = 0; i < 11; i++) {
            double x = (i - 5) * 0.135;
            Vec3 last = null;
            for (int j = 0; j <= 6; j++) {
                double y = (j - 3) * 0.21 + Math.sin(i * 2.3) * 0.05;
                Vec3 at = woven(middle, r, yaw, x, y, ((i + j) % 2 == 0 ? 0.025 : -0.025));
                if (last != null) s.seg(level, last, at, 0.034, i % 4 == 1 ? BloodRegistry.HAIR_LIGHT.get() : BloodRegistry.HAIR.get());
                last = at;
            }
        }
        for (int j = 0; j < 9; j++) {
            double y = (j - 4) * 0.145;
            Vec3 last = null;
            for (int i = 0; i <= 6; i++) {
                double x = (i - 3) * 0.235;
                Vec3 at = woven(middle, r, yaw, x, y + Math.sin(i * 1.7 + j) * 0.035, ((i + j) % 2 == 0 ? -0.025 : 0.025));
                if (last != null) s.seg(level, last, at, 0.024, BloodRegistry.HAIR.get());
                last = at;
            }
        }
        // 頭から盾へつながる髪
        for (int side = -1; side <= 1; side += 2) {
            lock(s, level, root(p, side * 0.2), middle.add(r.scale(side * 0.55)).add(0, 0.5, 0),
                    r.scale(side * 0.35).add(0, 0.25, 0), 0.04, side, 0.05, 8, BloodRegistry.HAIR.get());
        }
        s.end();
    }

    private static void damage(LivingIncomingDamageEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        Head h = HEADS.get(p.getUUID());
        if (h == null || h.owner != p || !h.shield) return;
        // 火は防げない
        if (event.getSource().is(DamageTypeTags.IS_FIRE) || event.getSource().is(DamageTypeTags.BYPASSES_SHIELD)) return;
        Vec3 from = event.getSource().getSourcePosition();
        if (from == null) return;
        Vec3 to = from.subtract(p.position()).multiply(1, 0, 1);
        if (to.lengthSqr() < 1.0E-4 || to.normalize().dot(front(p.getYHeadRot())) < 0.2) return;
        float amount = event.getAmount();
        event.setAmount(amount * 0.25F);
        sound(p.serverLevel(), p.position(), BloodSounds.HAIR_BLOCK.get(), 1.1F);
        if (p.isCreative()) return;
        set(p, get(p) - (int) Math.ceil(amount * 2));
        if (get(p) <= 0) {
            h.shield = false;
            h.shieldShapes.clear();
            say(p, "盾がほどけた");
            sound(p.serverLevel(), p.position(), BloodSounds.HAIR_SNAP.get(), 1.3F);
        }
    }

    private static void tick(ServerPlayer p) {
        if (Magic.get(p) != Magic.HAIR && !HEADS.containsKey(p.getUUID())) return;
        Head h = head(p);
        if (!p.isAlive() || p.isSpectator()) {
            h.clear();
            return;
        }
        if (h.wait > 0) h.wait--;
        if (h.bind != null && !tickBind(h)) {
            h.bind.shapes.clear();
            h.bind = null;
        }
        h.needles.removeIf(n -> {
            boolean done = !tickNeedle(p, n);
            if (done) n.shapes.clear();
            return done;
        });
        if (h.whip != null && !tickWhip(p, h.whip)) {
            h.whip.shapes.clear();
            h.whip = null;
        }
        if (h.shield) drawShield(h);
        if (h.soft > 0) {
            h.soft--;
            p.fallDistance = 0;
        }
        if (h.roped > 0) {
            h.roped--;
            h.rope.begin();
            for (int i = -1; i <= 1; i++) {
                lock(h.rope, p.serverLevel(), root(p, i * 0.15), h.anchor, new Vec3(0, -0.2, 0), 0.05, i * 2 + h.roped,
                        0.05, 14, strand(i + 1));
            }
            h.rope.end();
            if (h.roped == 0) h.rope.clear();
        }
        h.traps.removeIf(t -> {
            boolean done = !tickTrap(p, t);
            if (done) t.shapes.clear();
            return done;
        });
        if (h.fist != null && !tickFist(p, h.fist)) {
            h.fist.shapes.clear();
            h.fist = null;
        }
        // 燃えると髪が焼けて短くなる
        if (p.isOnFire() && Magic.get(p) == Magic.HAIR && !p.isCreative() && p.tickCount % 10 == 0) set(p, get(p) - 3);
        // 盾を出していない間は、少しずつ伸びる
        else if (!h.shield && !p.isOnFire() && p.tickCount % 30 == 0 && get(p) < MAX - (h.bind != null ? BIND_COST : 0)) {
            set(p, get(p) + 1);
        }
        if (Magic.get(p) == Magic.HAIR && p.tickCount % 5 == 0) {
            int flags = (h.bind != null ? 1 : 0) | (h.shield ? 2 : 0)
                    | (p.getInventory().contains(new ItemStack(BloodRegistry.HAIR_BLADE.get())) ? 4 : 0);
            PacketDistributor.sendToPlayer(p, new Net.Hair(p.isCreative() ? MAX : get(p), flags));
        }
    }

    public static void register() {
        // 髪の刀は手放すと消える
        NeoForge.EVENT_BUS.addListener((ItemTossEvent event) -> {
            if (holds(event.getEntity().getItem())) event.setCanceled(true);
        });
        NeoForge.EVENT_BUS.addListener((LivingDropsEvent event) ->
                event.getDrops().removeIf(drop -> holds(drop.getItem())));
        NeoForge.EVENT_BUS.addListener((LivingFallEvent event) -> {
            if (!(event.getEntity() instanceof ServerPlayer p)) return;
            Head h = HEADS.get(p.getUUID());
            if (h != null && h.soft > 0) event.setCanceled(true);
        });
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) ->
                event.getServer().getPlayerList().getPlayers().forEach(HairArt::tick));
        NeoForge.EVENT_BUS.addListener(HairArt::damage);
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent event) -> {
            Head h = HEADS.remove(event.getEntity().getUUID());
            if (h != null) h.clear();
        });
        NeoForge.EVENT_BUS.addListener((ServerStoppingEvent event) -> {
            HEADS.values().forEach(Head::clear);
            HEADS.clear();
        });
    }
}
