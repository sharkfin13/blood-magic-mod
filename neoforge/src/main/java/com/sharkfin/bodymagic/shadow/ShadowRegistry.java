package com.sharkfin.bodymagic.shadow;

import com.sharkfin.bodymagic.BodyMagic;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/** 影の見た目専用のアイテム */
public final class ShadowRegistry {
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(BodyMagic.ID);

    static final DeferredItem<Item> DARK = ITEMS.registerSimpleItem("shadow_dark");
    static final DeferredItem<Item> RIM = ITEMS.registerSimpleItem("shadow_rim");
    static final DeferredItem<Item> BLOB = ITEMS.registerSimpleItem("shadow_blob");

    public static void register(IEventBus bus) {
        ITEMS.register(bus);
    }
}
