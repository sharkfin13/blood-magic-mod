package com.sharkfin.bodymagic.client;

import com.sharkfin.bodymagic.Net;
import com.sharkfin.bodymagic.blood.Blade;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;

/** 血の銃: 左クリックで撃つ。持つ間は両手で構える */
public final class GunClient {
    static boolean holding(Player player) {
        return Blade.of(player.getMainHandItem()) == Blade.GUN;
    }

    static void register(IEventBus bus) {
        bus.addListener((RegisterClientExtensionsEvent event) -> event.registerItem(new IClientItemExtensions() {
            @Override
            public HumanoidModel.ArmPose getArmPose(LivingEntity entity, InteractionHand hand, ItemStack stack) {
                return HumanoidModel.ArmPose.CROSSBOW_HOLD;
            }
        }, Blade.GUN.item.get()));
        NeoForge.EVENT_BUS.addListener((InputEvent.InteractionKeyMappingTriggered event) -> {
            Minecraft mc = Minecraft.getInstance();
            if (!event.isAttack() || mc.player == null || !holding(mc.player)) return;
            // 殴る代わりに撃つ(地面も掘らない)
            event.setCanceled(true);
            event.setSwingHand(false);
            PacketDistributor.sendToServer(new Net.Fire(0));
        });
    }
}
