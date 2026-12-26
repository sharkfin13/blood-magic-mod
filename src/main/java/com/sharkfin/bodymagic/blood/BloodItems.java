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

    public static void register() {
        BLADE = add("blood_blade", new Item.Properties().sword(ToolMaterial.DIAMOND, 3.0F, -2.4F));
        WHIP = add("blood_whip", new Item.Properties().sword(ToolMaterial.STONE, 2.0F, -2.0F));
    }

    private static Item add(String name, Item.Properties props) {
        ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, BodyMagic.id(name));
        return Registry.register(BuiltInRegistries.ITEM, key, new BloodWeapon(props.setId(key)));
    }

    public static Item weaponOf(Style style) {
        return switch (style) {
            case BLADE -> BLADE;
            case STRING -> WHIP;
            default -> null;
        };
    }
}
