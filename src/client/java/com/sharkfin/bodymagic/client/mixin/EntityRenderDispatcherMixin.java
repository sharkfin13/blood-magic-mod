package com.sharkfin.bodymagic.client.mixin;

import com.sharkfin.bodymagic.blood.BloodItems;
import com.sharkfin.bodymagic.client.FirstPersonBlood;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.SlotAccess;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 一人称で作っている間は、顔の前に浮かぶ立体の血を自分には見せない(地面の血は見える) */
@Mixin(EntityRenderDispatcher.class)
public class EntityRenderDispatcherMixin {
    @Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true)
    private void bodymagic$hide(Entity entity, Frustum frustum, double x, double y, double z,
                                CallbackInfoReturnable<Boolean> cir) {
        if (!(entity instanceof Display.ItemDisplay display) || !FirstPersonBlood.active()) return;
        if (display.distanceToSqr(Minecraft.getInstance().player) > 3.2 * 3.2) return;
        SlotAccess slot = display.getSlot(0);
        if (slot == null) return;
        ItemStack stack = slot.get();
        if (stack.is(BloodItems.FLUID) || stack.is(BloodItems.CLOT) || stack.is(BloodItems.EDGE)) cir.setReturnValue(false);
    }
}
