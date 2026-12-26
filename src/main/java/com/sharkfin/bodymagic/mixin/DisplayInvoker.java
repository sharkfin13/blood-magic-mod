package com.sharkfin.bodymagic.mixin;

import com.mojang.math.Transformation;
import net.minecraft.util.Brightness;
import net.minecraft.world.entity.Display;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(Display.class)
public interface DisplayInvoker {
    @Invoker("setTransformation")
    void bodymagic$transform(Transformation transformation);

    @Invoker("setTransformationInterpolationDuration")
    void bodymagic$duration(int ticks);

    @Invoker("setTransformationInterpolationDelay")
    void bodymagic$delay(int ticks);

    @Invoker("setPosRotInterpolationDuration")
    void bodymagic$moveDuration(int ticks);

    @Invoker("setBrightnessOverride")
    void bodymagic$brightness(Brightness brightness);
}
