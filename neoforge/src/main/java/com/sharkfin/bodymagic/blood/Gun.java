package com.sharkfin.bodymagic.blood;

import com.sharkfin.bodymagic.Net;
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
        NEXT.put(p.getUUID(), now + k.delay);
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
        for (int i = 0; i < k.pellets; i++) {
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

    /** 目の高さの少し下から上に当たったら頭。小さい相手は頭の幅も小さくする */
    private static boolean isHead(LivingEntity e, Vec3 at) {
        return at.y >= e.getEyeY() - Math.min(0.25, e.getBbHeight() * 0.15);
    }

    public static void register() {
        NeoForge.EVENT_BUS.addListener((ServerStoppingEvent event) -> {
            NEXT.clear();
            LEFT.clear();
        });
    }
}
