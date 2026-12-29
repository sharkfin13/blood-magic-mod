package com.sharkfin.bodymagic.blood;

import com.sharkfin.bodymagic.Net;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** 硬血の銃型: 固めた血の銃で、血の弾を撃つ。当たった血は起爆できる */
public final class Gun {
    /** 銃ごとの数字。弾の数、1発の威力、次に撃てるまで、届く距離、ばらつき、貫く人数、音が出る遠さ */
    private record Kind(int pellets, float damage, int delay, double range, double spread, int pierce, double muzzle) {
    }

    private static Kind kind(Blade gun) {
        return switch (gun) {
            case RIFLE -> new Kind(1, 12, 20, 64, 0, 3, 1.6);
            case SHOTGUN -> new Kind(8, 2, 18, 16, 0.09, 1, 1.4);
            case DUAL -> new Kind(1, 3, 3, 32, 0.015, 1, 1.0);
            case SNIPER -> new Kind(1, 28, 32, 128, 0, 2, 1.8);
            case MG -> new Kind(1, 2.5F, 2, 40, 0.045, 1, 1.5);
            // ロケットは弾が飛んでいって爆発する(威力は爆発のもの)
            case ROCKET -> new Kind(1, 22, 30, 60, 0, 1, 1.3);
            default -> new Kind(1, 5, 6, 40, 0, 1, 1.0);
        };
    }

    /** 次に撃てるまでのtick。画面側の反動も同じ間隔にする */
    public static int wait(Blade gun) {
        return kind(gun).delay;
    }

    /** 手に持っている銃。二丁拳銃は右が砕けても左で撃てる。なければnull */
    public static Blade held(Player p) {
        Blade main = Blade.of(p.getMainHandItem());
        if (main != null && main.isGun()) return main;
        return p.getMainHandItem().isEmpty() && Blade.of(p.getOffhandItem()) == Blade.DUAL ? Blade.DUAL : null;
    }

    /** 頭に当たった時の威力の倍率。銃だけにある */
    private static final float HEAD = 2;
    private static final Map<UUID, Long> NEXT = new HashMap<>();
    /** 二丁拳銃は右と左を交互に撃つ */
    private static final Map<UUID, Boolean> LEFT = new HashMap<>();

    public static void fire(ServerPlayer p) {
        Blade gun = held(p);
        if (!p.isAlive() || p.isSpectator() || gun == null) return;
        Kind k = kind(gun);
        long now = p.level().getGameTime();
        if (NEXT.getOrDefault(p.getUUID(), 0L) > now) return;
        // 連射は通信の揺れで弾が抜けないように、1tick分の余裕を持たせる
        NEXT.put(p.getUUID(), now + (gun == Blade.MG ? k.delay - 1 : k.delay));
        boolean left = false;
        if (gun == Blade.DUAL) {
            left = !LEFT.getOrDefault(p.getUUID(), true);
            if (Blade.of(p.getOffhandItem()) != Blade.DUAL) left = false;
            if (p.getMainHandItem().isEmpty()) left = true;
            LEFT.put(p.getUUID(), left);
        }
        ServerLevel level = p.serverLevel();
        var random = level.getRandom();
        Vec3 eye = p.getEyePosition();
        Vec3 look = p.getLookAngle();
        float yaw = p.getYRot() * ((float) Math.PI / 180F);
        Vec3 right = new Vec3(-Math.cos(yaw), 0, -Math.sin(yaw));
        Vec3 muzzle = eye.add(look.scale(k.muzzle)).add(right.scale(left ? -0.25 : 0.25)).add(0, -0.25, 0);
        List<Vec3> ends = new ArrayList<>();
        Map<LivingEntity, Float> damage = new HashMap<>();
        boolean headshot = false;
        if (gun == Blade.ROCKET) ends.add(launch(p, eye, look, k));
        for (int i = 0; gun != Blade.ROCKET && i < k.pellets; i++) {
            Vec3 dir = look.add(random.nextGaussian() * k.spread * 0.6, random.nextGaussian() * k.spread * 0.6,
                    random.nextGaussian() * k.spread * 0.6).normalize();
            Vec3 end = eye.add(dir.scale(k.range));
            BlockHitResult wall = level.clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
            boolean onWall = wall.getType() != HitResult.Type.MISS;
            if (onWall) end = wall.getLocation();
            record Hit(LivingEntity e, Vec3 at, double distance) {
            }
            List<Hit> found = new ArrayList<>();
            for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class,
                    p.getBoundingBox().expandTowards(end.subtract(eye)).inflate(1), e -> Arts.canHit(p, e))) {
                var hit = e.getBoundingBox().inflate(0.3).clip(eye, end);
                if (hit.isPresent()) found.add(new Hit(e, hit.get(), eye.distanceToSqr(hit.get())));
            }
            found.sort(Comparator.comparingDouble(Hit::distance));
            int through = Math.min(k.pierce, found.size());
            for (int n = 0; n < through; n++) {
                boolean head = isHead(found.get(n).e, found.get(n).at);
                headshot |= head;
                damage.merge(found.get(n).e, head ? k.damage * HEAD : k.damage, Float::sum);
            }
            // 貫ききれなかった所で弾は止まる
            if (through >= k.pierce && through > 0) end = found.get(through - 1).at;
            ends.add(end);
        }
        damage.forEach((victim, amount) -> {
            Arts.hurt(p, victim, amount);
            Arts.mark(p, victim);
        });
        if (headshot) {
            // 撃った人にだけ知らせる
            p.displayClientMessage(Component.literal("ヘッドショット").withStyle(style -> style.withColor(0xFF6070)), true);
            p.playNotifySound(SoundEvents.ARROW_HIT_PLAYER, SoundSource.PLAYERS, 0.8F, 1.4F);
        }
        switch (gun) {
            case SNIPER -> {
                Arts.sound(level, muzzle, SoundEvents.GENERIC_EXPLODE.value(), 0.9F, 1.8F);
                Arts.sound(level, muzzle, SoundEvents.FIREWORK_ROCKET_LARGE_BLAST_FAR, 2.0F, 0.5F);
                Arts.sound(level, muzzle, SoundEvents.TRIDENT_THUNDER.value(), 0.5F, 1.6F);
            }
            case MG -> {
                Arts.sound(level, muzzle, SoundEvents.FIREWORK_ROCKET_BLAST, 0.7F, 1.5F);
                Arts.sound(level, muzzle, SoundEvents.CROSSBOW_SHOOT, 0.4F, 1.6F);
            }
            case ROCKET -> {
                Arts.sound(level, muzzle, SoundEvents.FIREWORK_ROCKET_LAUNCH, 2.0F, 0.5F);
                Arts.sound(level, muzzle, SoundEvents.BLAZE_SHOOT, 1.2F, 0.6F);
                // 後ろに噴き出す煙
                Vec3 back = eye.subtract(look.scale(1.2)).add(right.scale(0.3));
                level.sendParticles(ParticleTypes.LARGE_SMOKE, back.x, back.y - 0.2, back.z, 24, 0.25, 0.2, 0.25, 0.05);
            }
            case RIFLE -> {
                Arts.sound(level, muzzle, SoundEvents.FIREWORK_ROCKET_LARGE_BLAST, 1.6F, 0.7F);
                Arts.sound(level, muzzle, SoundEvents.CROSSBOW_SHOOT, 1.4F, 0.5F);
                Arts.sound(level, muzzle, SoundEvents.TRIDENT_THROW.value(), 1.0F, 0.6F);
            }
            case SHOTGUN -> {
                Arts.sound(level, muzzle, SoundEvents.GENERIC_EXPLODE.value(), 0.8F, 1.5F);
                Arts.sound(level, muzzle, SoundEvents.FIREWORK_ROCKET_BLAST, 1.6F, 0.6F);
                Arts.sound(level, muzzle, SoundEvents.SLIME_BLOCK_BREAK, 1.2F, 0.6F);
            }
            default -> {
                Arts.sound(level, muzzle, SoundEvents.FIREWORK_ROCKET_BLAST, 1.1F, gun == Blade.DUAL ? 1.4F : 1.0F);
                Arts.sound(level, muzzle, SoundEvents.CROSSBOW_SHOOT, 0.9F, 0.9F);
            }
        }
        // 弾の数だけ脆くなって、撃ち切ると血に戻って崩れる
        EquipmentSlot slot = left ? EquipmentSlot.OFFHAND : EquipmentSlot.MAINHAND;
        ItemStack stack = p.getItemBySlot(slot);
        boolean broke = false;
        if (!p.hasInfiniteMaterials()) {
            if (stack.getDamageValue() + 1 >= stack.getMaxDamage()) {
                // 普通の壊れ方だと欠片の粒が飛ぶので、自分で消して崩れる演出を出す
                stack.shrink(1);
                broke = true;
            } else {
                stack.setDamageValue(stack.getDamageValue() + 1);
            }
        }
        // 弾の跡や銃の動きは、見る人それぞれの画面で描く(銃とずれないように)
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(p, new Net.Shot(p.getId(), gun.ordinal(), left, broke,
                ends.stream().map(Vec3::toVector3f).toList()));
        if (broke) {
            Vec3 flat = look.multiply(1, 0, 1);
            BloodForge.splash(p, p.position().add(flat.lengthSqr() < 0.001 ? Vec3.ZERO : flat.normalize().scale(0.6)), 5, 0.35, 0.55);
            Arts.sound(level, muzzle, SoundEvents.GLASS_BREAK, 0.9F, 0.7F);
            Arts.sound(level, muzzle, SoundEvents.SLIME_BLOCK_BREAK, 1.3F, 0.7F);
            p.displayClientMessage(Component.literal("銃が血に戻った").withStyle(style -> style.withColor(0xFF6070)), true);
        }
    }

    /** 飛んでいるロケット。サーバーで当たりを調べる */
    private static final class Flying {
        ServerPlayer owner;
        ServerLevel level;
        Vec3 pos;
        Vec3 dir;
        double left;
    }

    private static final List<Flying> ROCKETS = new ArrayList<>();
    /** 1tickに進む距離。画面側(client/GunTracer)と同じ */
    public static final double ROCKET_SPEED = 1.6;

    /** ロケットを撃ち出して、今の時点で当たりそうな場所を返す(画面の弾はそこへ向かう) */
    private static Vec3 launch(ServerPlayer p, Vec3 eye, Vec3 look, Kind k) {
        Flying r = new Flying();
        r.owner = p;
        r.level = p.serverLevel();
        r.pos = eye;
        r.dir = look;
        r.left = k.range;
        ROCKETS.add(r);
        Vec3 end = eye.add(look.scale(k.range));
        Vec3 hit = impact(r, end);
        return hit == null ? end : hit;
    }

    /** 今の位置から to までに当たる場所。なければnull */
    private static Vec3 impact(Flying r, Vec3 to) {
        BlockHitResult wall = r.level.clip(new ClipContext(r.pos, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, r.owner));
        Vec3 best = wall.getType() == HitResult.Type.MISS ? null : wall.getLocation();
        for (LivingEntity e : r.level.getEntitiesOfClass(LivingEntity.class,
                new AABB(r.pos, to).inflate(1), e -> Arts.canHit(r.owner, e))) {
            var hit = e.getBoundingBox().inflate(0.3).clip(r.pos, to);
            if (hit.isPresent() && (best == null || r.pos.distanceToSqr(hit.get()) < r.pos.distanceToSqr(best))) {
                best = hit.get();
            }
        }
        return best;
    }

    private static void fly() {
        for (var it = ROCKETS.iterator(); it.hasNext(); ) {
            Flying r = it.next();
            if (r.owner.isRemoved() || r.owner.level() != r.level) {
                it.remove();
                continue;
            }
            double step = Math.min(ROCKET_SPEED, r.left);
            Vec3 to = r.pos.add(r.dir.scale(step));
            Vec3 hit = impact(r, to);
            r.pos = hit != null ? hit : to;
            r.left -= step;
            if (hit == null && r.left > 0) continue;
            it.remove();
            explode(r);
        }
    }

    /** 煙の多い普通の爆発。地形は壊れない */
    private static void explode(Flying r) {
        ServerLevel level = r.level;
        Vec3 c = r.pos.subtract(r.dir.scale(0.2));
        level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, c.x, c.y, c.z, 1, 0, 0, 0, 0);
        level.sendParticles(ParticleTypes.LARGE_SMOKE, c.x, c.y, c.z, 110, 0.9, 0.7, 0.9, 0.1);
        level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, c.x, c.y, c.z, 14, 1.0, 0.5, 1.0, 0.02);
        Arts.sound(level, c, SoundEvents.GENERIC_EXPLODE.value(), 2.5F, 0.8F);
        double radius = 3.5;
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(c, c).inflate(radius + 2),
                e -> Arts.canHit(r.owner, e) && e.position().add(0, e.getBbHeight() * 0.5, 0).distanceTo(c) < radius + e.getBbWidth())) {
            Arts.hurt(r.owner, e, kind(Blade.ROCKET).damage);
            Arts.mark(r.owner, e);
            Vec3 away = e.position().subtract(c).multiply(1, 0, 1);
            if (away.lengthSqr() > 0.001) {
                away = away.normalize().scale(0.8);
                e.push(away.x, 0.45, away.z);
                e.hurtMarked = true;
            }
        }
        // 画面の弾を消す
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(r.owner,
                new Net.Shot(r.owner.getId(), Blade.ROCKET.ordinal(), false, false, List.of()));
    }

    /** 目の高さの少し下から上に当たったら頭。小さい相手は頭の幅も小さくする */
    private static boolean isHead(LivingEntity e, Vec3 at) {
        return at.y >= e.getEyeY() - Math.min(0.25, e.getBbHeight() * 0.15);
    }

    public static void register() {
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) -> fly());
        NeoForge.EVENT_BUS.addListener((ServerStoppingEvent event) -> {
            NEXT.clear();
            LEFT.clear();
            ROCKETS.clear();
        });
    }
}
