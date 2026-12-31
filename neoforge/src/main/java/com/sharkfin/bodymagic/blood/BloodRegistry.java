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

    /** 銃を組み上げる途中の形(握りだけ → 胴まで)。全体は銃そのもの */
    public static final DeferredItem<Item> GUN_A = ITEMS.registerSimpleItem("blood_gun_a");
    public static final DeferredItem<Item> GUN_B = ITEMS.registerSimpleItem("blood_gun_b");
    public static final DeferredItem<Item> RIFLE_A = ITEMS.registerSimpleItem("blood_rifle_a");
    public static final DeferredItem<Item> RIFLE_B = ITEMS.registerSimpleItem("blood_rifle_b");
    public static final DeferredItem<Item> SHOTGUN_A = ITEMS.registerSimpleItem("blood_shotgun_a");
    public static final DeferredItem<Item> SHOTGUN_B = ITEMS.registerSimpleItem("blood_shotgun_b");

    public static final DeferredItem<Item> SNIPER_A = ITEMS.registerSimpleItem("blood_sniper_a");
    public static final DeferredItem<Item> SNIPER_B = ITEMS.registerSimpleItem("blood_sniper_b");
    public static final DeferredItem<Item> MG_A = ITEMS.registerSimpleItem("blood_mg_a");
    public static final DeferredItem<Item> MG_B = ITEMS.registerSimpleItem("blood_mg_b");
    public static final DeferredItem<Item> ROCKET_A = ITEMS.registerSimpleItem("blood_rocket_a");
    public static final DeferredItem<Item> ROCKET_B = ITEMS.registerSimpleItem("blood_rocket_b");

    /** 作っている途中の tick に合わせた銃の形 */
    public static Item gunPart(Blade gun, double t) {
        int stage = t < BloodMotion.ERUPT + 3 ? 0 : t < BloodMotion.ERUPT + 6 ? 1 : 2;
        if (stage == 2) return gun.item.get();
        return switch (gun) {
            case RIFLE -> (stage == 0 ? RIFLE_A : RIFLE_B).get();
            case SHOTGUN -> (stage == 0 ? SHOTGUN_A : SHOTGUN_B).get();
            case SNIPER -> (stage == 0 ? SNIPER_A : SNIPER_B).get();
            case MG -> (stage == 0 ? MG_A : MG_B).get();
            case ROCKET -> (stage == 0 ? ROCKET_A : ROCKET_B).get();
            default -> (stage == 0 ? GUN_A : GUN_B).get();
        };
    }

    /** 髪魔法の見た目 */
    public static final DeferredItem<Item> HAIR = ITEMS.registerSimpleItem("hair_strand");
    public static final DeferredItem<Item> HAIR_LIGHT = ITEMS.registerSimpleItem("hair_light");
    public static final DeferredItem<Item> HAIR_NEEDLE = ITEMS.registerSimpleItem("hair_needle");

    /** 目魔法の光と、水魔法の水 */
    public static final DeferredItem<Item> EYE = ITEMS.registerSimpleItem("eye_light");
    public static final DeferredItem<Item> WATER = ITEMS.registerSimpleItem("magic_water");

    /** 剣が当たった時の斬り筋の光 */
    public static final DeferredItem<Item> MARK_RED = ITEMS.registerSimpleItem("slash_red");
    public static final DeferredItem<Item> MARK_GOLD = ITEMS.registerSimpleItem("slash_gold");

    /** 硬め髪型の刀 */
    public static final DeferredItem<Item> HAIR_BLADE = ITEMS.registerItem("hair_blade",
            properties -> new com.sharkfin.bodymagic.hair.HairBlade(properties.stacksTo(1)
                    .attributes(net.minecraft.world.item.SwordItem.createAttributes(net.minecraft.world.item.Tiers.IRON, 3, -2.4F))));

    /** 音魔法の輪 */
    public static final DeferredItem<Item> WAVE = ITEMS.registerSimpleItem("sound_wave");

    public static final DeferredItem<Item> HOT = ITEMS.registerSimpleItem("blood_hot");
    public static final DeferredItem<Item> COLD = ITEMS.registerSimpleItem("blood_cold");
    public static final DeferredItem<Item> ICE = ITEMS.registerSimpleItem("blood_ice");

    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> DROP =
            PARTICLES.register("blood_drop", () -> new SimpleParticleType(false) {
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
