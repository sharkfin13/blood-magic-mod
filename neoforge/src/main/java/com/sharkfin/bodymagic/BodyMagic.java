package com.sharkfin.bodymagic;

import com.sharkfin.bodymagic.blood.BloodForge;
import com.sharkfin.bodymagic.blood.BloodRegistry;
import com.sharkfin.bodymagic.client.BodyMagicClient;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tiers;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

@Mod(BodyMagic.ID)
public class BodyMagic {
    public static final String ID = "bodymagic";
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(ID);

    /** 血の刃。振り方はエピックファイトの剣(data/.../blood_blade.json) */
    public static final DeferredItem<Item> BLOOD_BLADE = ITEMS.registerItem("blood_blade",
            p -> new SwordItem(Tiers.IRON, p.attributes(SwordItem.createAttributes(Tiers.IRON, 3, -2.4F))));

    public BodyMagic(IEventBus bus) {
        ITEMS.register(bus);
        bus.addListener(this::tab);
        BloodRegistry.register(bus);
        bus.addListener(Net::register);
        BloodForge.register();
        if (FMLEnvironment.dist == Dist.CLIENT) BodyMagicClient.register(bus);
    }

    private void tab(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.COMBAT) event.accept(BLOOD_BLADE.get());
    }
}
