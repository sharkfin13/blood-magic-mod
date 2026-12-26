package com.sharkfin.bodymagic.blood;

import com.sharkfin.bodymagic.BodyMagic;
import net.fabricmc.fabric.api.particle.v1.FabricParticleTypes;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.BuiltInRegistries;

/** 血の水滴。DROPは落ちる、BEADは宙にとどまる */
public final class BloodParticles {
    public static final SimpleParticleType DROP = FabricParticleTypes.simple();
    public static final SimpleParticleType BEAD = FabricParticleTypes.simple();

    public static void register() {
        Registry.register(BuiltInRegistries.PARTICLE_TYPE, BodyMagic.id("blood_drop"), DROP);
        Registry.register(BuiltInRegistries.PARTICLE_TYPE, BodyMagic.id("blood_bead"), BEAD);
    }
}
