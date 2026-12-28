package com.sharkfin.bodymagic.shadow;

import com.sharkfin.bodymagic.BodyMagic;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/** 影の見た目専用のアイテム */
public final class ShadowRegistry {
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(BodyMagic.ID);

    static final DeferredItem<Item> DARK = ITEMS.registerSimpleItem("shadow_dark");
    static final DeferredItem<Item> RIM = ITEMS.registerSimpleItem("shadow_rim");
    static final DeferredItem<Item> BLOB = ITEMS.registerSimpleItem("shadow_blob");
    static final DeferredItem<Item> SPIKE = ITEMS.registerSimpleItem("shadow_spike");

    private static final DeferredRegister<EntityType<?>> ENTITIES =
            DeferredRegister.create(Registries.ENTITY_TYPE, BodyMagic.ID);

    public static final DeferredHolder<EntityType<?>, EntityType<ShadowCloneEntity>> CLONE =
            ENTITIES.register("shadow_clone", () -> EntityType.Builder
                    .<ShadowCloneEntity>of(ShadowCloneEntity::new, MobCategory.MISC)
                    .sized(0.6F, 1.9F).clientTrackingRange(8).updateInterval(1).noSave().noSummon()
                    .build("shadow_clone"));

    public static void register(IEventBus bus) {
        ITEMS.register(bus);
        ENTITIES.register(bus);
    }
}
