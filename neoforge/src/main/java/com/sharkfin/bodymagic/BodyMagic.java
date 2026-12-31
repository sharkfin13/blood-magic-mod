package com.sharkfin.bodymagic;

import com.sharkfin.bodymagic.blood.Arts;
import com.sharkfin.bodymagic.blood.Blade;
import com.sharkfin.bodymagic.blood.BloodBlade;
import com.sharkfin.bodymagic.blood.BloodBottle;
import com.sharkfin.bodymagic.blood.BloodForge;
import com.sharkfin.bodymagic.blood.BloodRegistry;
import com.sharkfin.bodymagic.blood.Gauge;
import com.sharkfin.bodymagic.blood.Impact;
import com.sharkfin.bodymagic.blood.Mastery;
import com.sharkfin.bodymagic.blood.Thermal;
import com.sharkfin.bodymagic.client.BodyMagicClient;
import com.sharkfin.bodymagic.shadow.ShadowArt;
import com.sharkfin.bodymagic.shadow.ShadowRegistry;
import com.sharkfin.bodymagic.shadow.ShadowStore;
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

    public static final DeferredItem<Item> BOTTLE =
            ITEMS.registerItem("blood_bottle", BloodBottle::new, new Item.Properties().stacksTo(16));

    public static final DeferredItem<Item> STONE =
            ITEMS.registerItem("magic_stone", MagicStone::new, new Item.Properties().stacksTo(1));

    /** 血の刃の型ごとのアイテム。振り方はエピックファイト(data/.../capabilities/weapons) */
    static {
        for (Blade b : Blade.values()) {
            b.item = ITEMS.registerItem(b.id, p -> new BloodBlade(b,
                    p.attributes(SwordItem.createAttributes(Tiers.IRON, b.damage, b.speed))));
        }
    }

    /** Weapons of Miracles が入っていれば、血の刀・大刀・髪の刀の攻撃をそちらの動きにする */
    private static void womPack(net.neoforged.neoforge.event.AddPackFindersEvent event) {
        if (!net.neoforged.fml.ModList.get().isLoaded("wom")) return;
        event.addPackFinders(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(ID, "wom_pack"),
                net.minecraft.server.packs.PackType.SERVER_DATA,
                net.minecraft.network.chat.Component.literal("体の魔法 x Weapons of Miracles"),
                net.minecraft.server.packs.repository.PackSource.BUILT_IN, true,
                net.minecraft.server.packs.repository.Pack.Position.TOP);
    }

    public BodyMagic(IEventBus bus) {
        ITEMS.register(bus);
        bus.addListener(BodyMagic::womPack);
        bus.addListener(this::tab);
        BloodRegistry.register(bus);
        com.sharkfin.bodymagic.blood.BloodSounds.register(bus);
        ShadowRegistry.register(bus);
        bus.addListener(Net::register);
        BloodForge.register();
        Mastery.register();
        Gauge.register();
        Arts.register();
        Thermal.register();
        com.sharkfin.bodymagic.blood.Blast.register();
        com.sharkfin.bodymagic.blood.Gun.register();
        Impact.register();
        ShadowArt.register();
        ShadowStore.register();
        com.sharkfin.bodymagic.hair.HairArt.register();
        com.sharkfin.bodymagic.voice.VoiceArt.register();
        com.sharkfin.bodymagic.art.HitFx.register();
        com.sharkfin.bodymagic.art.EyeArt.register();
        com.sharkfin.bodymagic.art.WaterArt.register();
        Magic.register();
        if (FMLEnvironment.dist == Dist.CLIENT) BodyMagicClient.register(bus);
    }

    private void tab(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() != CreativeModeTabs.COMBAT) return;
        for (Blade b : Blade.values()) event.accept(b.item.get());
        event.accept(BOTTLE.get());
        event.accept(STONE.get());
    }
}
