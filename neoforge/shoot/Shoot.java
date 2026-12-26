package com.sharkfin.bodymagic;

import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** 確認用(配るjarには入れない): 世界を作り、血の刃を持って振り、画面を撮って終わる */
@EventBusSubscriber(modid = BodyMagic.ID, value = Dist.CLIENT)
public class Shoot {
    private static boolean created;
    private static int t;

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (!created && mc.screen instanceof TitleScreen && mc.getOverlay() == null) {
            created = true;
            LevelSettings settings = new LevelSettings("shoot", GameType.CREATIVE, false, Difficulty.NORMAL, true,
                    new GameRules(), WorldDataConfiguration.DEFAULT);
            mc.createWorldOpenFlows().createFreshLevel("shoot", settings, new WorldOptions(1L, false, false),
                    r -> r.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value()
                            .createWorldDimensions(), mc.screen);
            return;
        }
        if (mc.player == null || mc.level == null || mc.screen != null) return;
        t++;
        if (t == 60) {
            command(mc, "time set day");
            command(mc, "gamerule doMobSpawning false");
            command(mc, "kill @e[type=!player]");
            command(mc, "give @s bodymagic:blood_blade");
            command(mc, "tp @s ~ ~ ~ 0 10");
            for (KeyMapping k : mc.options.keyMappings) {
                if (k.getName().contains("epicfight")) System.out.println("[shoot] key " + k.getName() + " " + k.saveString());
            }
        }
        if (t >= 90) mc.gui.getChat().clearMessages(false);
        // エピックファイトは最初から戦闘モードなので、切り替えない
        if (t == 100) shot(mc, "idle_first");
        if (t == 105) {
            mc.options.fov().set(40);
            mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
        }
        if (t == 140) shot(mc, "idle_front");
        if (t == 150 || t == 162 || t == 174) attack(mc, true);
        if (t == 152 || t == 164 || t == 176) attack(mc, false);
        if (t > 150 && t <= 190 && t % 3 == 0) shot(mc, "front_" + t);
        if (t == 230) mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        if (t == 250 || t == 262 || t == 274) attack(mc, true);
        if (t == 252 || t == 264 || t == 276) attack(mc, false);
        if (t > 250 && t <= 290 && t % 3 == 0) shot(mc, "back_" + t);
        if (t == 320) {
            mc.options.fov().set(70);
            mc.options.setCameraType(CameraType.FIRST_PERSON);
        }
        if (t == 350) attack(mc, true);
        if (t == 352) attack(mc, false);
        if (t > 350 && t <= 366 && t % 3 == 0) shot(mc, "first_" + t);
        if (t == 390) mc.stop();
    }

    private static void attack(Minecraft mc, boolean down) {
        KeyMapping.set(mc.options.keyAttack.getKey(), down);
        if (down) KeyMapping.click(mc.options.keyAttack.getKey());
    }

    private static void command(Minecraft mc, String c) {
        mc.player.connection.sendCommand(c);
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, name + ".png", mc.getMainRenderTarget(), m -> {});
    }
}
