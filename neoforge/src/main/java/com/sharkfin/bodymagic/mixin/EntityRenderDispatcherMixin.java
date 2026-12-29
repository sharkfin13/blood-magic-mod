package com.sharkfin.bodymagic.mixin;

import com.sharkfin.bodymagic.blood.Blade;
import com.sharkfin.bodymagic.blood.BloodMotion;
import com.sharkfin.bodymagic.blood.BloodRegistry;
import com.sharkfin.bodymagic.client.FirstPersonBlood;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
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
        ItemStack stack = display.getSlot(0).get();
        if (stack.is(BloodRegistry.FLUID.get()) || stack.is(BloodRegistry.CLOT.get()) || stack.is(BloodRegistry.EDGE.get())
                || Blade.of(stack) != null || bodymagic$gunPart(stack)) {
            cir.setReturnValue(false);
        }
    }

    /** 銃を組み上げる途中の部品も、自分の画面では隠す */
    @Unique
    private static boolean bodymagic$gunPart(ItemStack stack) {
        for (Blade blade : Blade.values()) {
            if (blade.isGun() && (stack.is(BloodRegistry.gunPart(blade, BloodMotion.ERUPT))
                    || stack.is(BloodRegistry.gunPart(blade, BloodMotion.ERUPT + 3)))) return true;
        }
        return false;
    }
}
