package com.sharkfin.bodymagic;

import com.sharkfin.bodymagic.blood.BloodItems;
import com.sharkfin.bodymagic.blood.BloodMagic;
import com.sharkfin.bodymagic.blood.BloodParticles;
import net.fabricmc.api.ModInitializer;
import net.minecraft.resources.Identifier;

/** 属性ごとにパッケージを分けて、後から足せるようにする */
public final class BodyMagic implements ModInitializer {
    public static final String ID = "bodymagic";

    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(ID, path);
    }

    @Override
    public void onInitialize() {
        Net.register();
        BloodItems.register();
        BloodParticles.register();
        BloodMagic.register();
        com.sharkfin.bodymagic.blood.Slash.register();
    }
}
