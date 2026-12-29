package com.sharkfin.bodymagic.blood;

import com.sharkfin.bodymagic.BodyMagic;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/** 演出で使う見た目専用のアイテムと、血の水滴 */
public final class BloodRegistry {
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(BodyMagic.ID);
    private static final DeferredRegister<ParticleType<?>> PARTICLES =
            DeferredRegister.create(Registries.PARTICLE_TYPE, BodyMagic.ID);

    public static final DeferredItem<Item> FLUID = ITEMS.registerSimpleItem("blood_fluid");
    public static final DeferredItem<Item> CLOT = ITEMS.registerSimpleItem("blood_clot");
    public static final DeferredItem<Item> SPLAT = ITEMS.registerSimpleItem("blood_splat");
    public static final DeferredItem<Item> EDGE = ITEMS.registerSimpleItem("blood_edge");
    public static final DeferredItem<Item> SPIKE = ITEMS.registerSimpleItem("blood_spike");
    public static final DeferredItem<Item> SLASH = ITEMS.registerSimpleItem("blood_slash");

    public static final DeferredItem<Item> RING = ITEMS.registerSimpleItem("blood_ring");

    public static final DeferredItem<Item> HOT = ITEMS.registerSimpleItem("blood_hot");
    public static final DeferredItem<Item> COLD = ITEMS.registerSimpleItem("blood_cold");
    public static final DeferredItem<Item> ICE = ITEMS.registerSimpleItem("blood_ice");

    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> DROP =
            PARTICLES.register("blood_drop", () -> new SimpleParticleType(false) {
            });

    /** 爆血の爆発。遠くからでも見える */
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> BURST =
            PARTICLES.register("blood_burst", () -> new SimpleParticleType(true) {
            });

    public static void register(IEventBus bus) {
        ITEMS.register(bus);
        PARTICLES.register(bus);
    }

    /** BloodMotionの色番号から絵へ */
    public static Item tone(int tone) {
        return tone == BloodMotion.DARK ? CLOT.get() : tone == BloodMotion.RED ? FLUID.get() : EDGE.get();
    }
}
