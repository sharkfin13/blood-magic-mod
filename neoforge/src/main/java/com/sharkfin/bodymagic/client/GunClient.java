package com.sharkfin.bodymagic.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.sharkfin.bodymagic.Net;
import com.sharkfin.bodymagic.blood.Blade;
import com.sharkfin.bodymagic.blood.Gun;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;

/** 血の銃: 左クリックで撃つ。撃つと画面と銃が跳ねる */
public final class GunClient {
    private static long shotAt = -100;
    private static Blade shotGun = Blade.GUN;
    private static boolean shotLeft;
    /** 跳ね上がった分のうち、まだ戻していない角度 */
    private static float lifted;

    static boolean holding(Player player) {
        return Gun.held(player) != null;
    }

    private static float power(Blade gun) {
        return switch (gun) {
            case RIFLE -> 2.2F;
            case SHOTGUN -> 2.8F;
            case DUAL -> 0.7F;
            default -> 1F;
        };
    }

    static void register(IEventBus bus) {
        bus.addListener((RegisterClientExtensionsEvent event) -> {
            for (Blade gun : Blade.values()) {
                if (!gun.isGun()) continue;
                event.registerItem(new IClientItemExtensions() {
                    @Override
                    public HumanoidModel.ArmPose getArmPose(LivingEntity entity, InteractionHand hand, ItemStack stack) {
                        return gun == Blade.DUAL ? HumanoidModel.ArmPose.ITEM : HumanoidModel.ArmPose.CROSSBOW_HOLD;
                    }

                    @Override
                    public boolean applyForgeHandTransform(PoseStack pose, LocalPlayer player, HumanoidArm arm,
                                                           ItemStack stack, float partial, float equip, float swing) {
                        recoil(pose, player, arm, partial);
                        return false; // このあと普通の持ち方をする
                    }
                }, gun.item.get());
            }
        });
        NeoForge.EVENT_BUS.addListener((InputEvent.InteractionKeyMappingTriggered event) -> {
            Minecraft mc = Minecraft.getInstance();
            if (!event.isAttack() || mc.player == null || !holding(mc.player)) return;
            // 殴る代わりに撃つ(地面も掘らない)
            event.setCanceled(true);
            event.setSwingHand(false);
            shoot(mc.player);
        });
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) -> {
            LocalPlayer player = Minecraft.getInstance().player;
            if (player == null || lifted < 0.01F) return;
            // 跳ねた分を少しずつ戻す
            float back = lifted * 0.3F;
            player.setXRot(player.getXRot() + back);
            lifted -= back;
        });
    }

    private static void shoot(LocalPlayer player) {
        Blade gun = Gun.held(player);
        long now = player.level().getGameTime();
        if (now >= shotAt && now - shotAt < Gun.wait(shotGun)) return;
        shotAt = now;
        shotGun = gun;
        shotLeft = gun == Blade.DUAL && Blade.of(player.getOffhandItem()) == Blade.DUAL
                && (!shotLeft || player.getMainHandItem().isEmpty());
        PacketDistributor.sendToServer(new Net.Fire(0));
        float kick = 1.6F * power(gun);
        player.setXRot(player.getXRot() - kick);
        lifted += kick * 0.75F;
    }

    private static void recoil(PoseStack pose, LocalPlayer player, HumanoidArm arm, float partial) {
        if (shotGun == Blade.DUAL && (arm != player.getMainArm()) != shotLeft) return;
        float age = player.level().getGameTime() - shotAt + partial;
        float length = 3F + 2F * power(shotGun);
        if (age < 0 || age >= length) return;
        float k = (1 - age / length) * (1 - age / length) * power(shotGun);
        float side = arm == HumanoidArm.RIGHT ? 1 : -1;
        // 後ろへ下がって、握りを中心に銃口が跳ね上がる
        pose.translate(0.56F * side, -0.52F + 0.02F * k, -0.72F + 0.09F * k);
        pose.mulPose(Axis.XP.rotationDegrees(9F * k));
        pose.translate(-0.56F * side, 0.52F, 0.72F);
    }
}
