package com.sharkfin.bodymagic.blood;

import com.sharkfin.bodymagic.BodyMagic;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ToolMaterial;

public final class BloodItems {
    public static Item BLADE;
    public static Item WHIP;
    /** ここから下は演出の見た目専用 */
    public static Item FLUID;
    public static Item CLOT;
    public static Item SPLAT;
    public static Item EDGE;
    /** 斬撃の軌跡のコマ(刃と鞭) */
    public static final Item[] SLASH = new Item[5];
    public static final Item[] LASH = new Item[5];

    public static void register() {
        BLADE = add("blood_blade", new Item.Properties().sword(ToolMaterial.DIAMOND, 3.0F, -2.4F));
        WHIP = add("blood_whip", new Item.Properties().sword(ToolMaterial.STONE, 2.0F, -2.0F));
        FLUID = plain("blood_fluid");
        CLOT = plain("blood_clot");
        SPLAT = plain("blood_splat");
        EDGE = plain("blood_edge");
        for (int i = 0; i < 5; i++) {
            SLASH[i] = plain("blood_slash" + i);
            LASH[i] = plain("blood_lash" + i);
        }
    }

    /** BloodMotionの色番号から絵へ */
    public static Item tone(int tone) {
        return tone == BloodMotion.DARK ? CLOT : tone == BloodMotion.RED ? FLUID : EDGE;
    }

    private static Item plain(String name) {
        ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, BodyMagic.id(name));
        return Registry.register(BuiltInRegistries.ITEM, key, new Item(new Item.Properties().setId(key)));
    }

    private static Item add(String name, Item.Properties props) {
        ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, BodyMagic.id(name));
        return Registry.register(BuiltInRegistries.ITEM, key, new Item(props.setId(key)));
    }

    public static Item weaponOf(Style style) {
        return switch (style) {
            case BLADE -> BLADE;
            case STRING -> WHIP;
            default -> null;
        };
    }
}
