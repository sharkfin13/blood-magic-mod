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
            command(mc, "tp @s ~ ~ ~ 0 10");
            for (KeyMapping k : mc.options.keyMappings) {
                if (k.getName().contains("epicfight")) System.out.println("[shoot] key " + k.getName() + " " + k.saveString());
            }
        }
        if (t >= 90) mc.gui.getChat().clearMessages(false);
        // エピックファイトは最初から戦闘モードなので、切り替えない
        // 一人称で作る → 戻す → 正面から作る
        if (t == 80) weapon(mc);
        if (t > 80 && t <= 136 && t % 4 == 0) shot(mc, "bite1_" + t);
        if (t == 138) weapon(mc);
        if (t == 140) {
            mc.options.fov().set(40);
            mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
        }
        if (t == 146) weapon(mc);
        if (t > 146 && t <= 202 && t % 4 == 0) shot(mc, "bite3_" + t);
        if (t == 220 || t == 232 || t == 244) attack(mc, true);
        if (t == 222 || t == 234 || t == 246) attack(mc, false);
        if (t > 220 && t <= 260 && t % 3 == 0) shot(mc, "front_" + t);
        if (t == 300) mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        if (t == 320 || t == 332 || t == 344) attack(mc, true);
        if (t == 322 || t == 334 || t == 346) attack(mc, false);
        if (t > 320 && t <= 360 && t % 3 == 0) shot(mc, "back_" + t);
        if (t == 390) {
            mc.options.fov().set(70);
            mc.options.setCameraType(CameraType.FIRST_PERSON);
        }
        if (t == 420) attack(mc, true);
        if (t == 422) attack(mc, false);
        if (t > 420 && t <= 436 && t % 3 == 0) shot(mc, "first_" + t);
        // 剣の見た目の確認: 通常モードの一人称、持ち物画面、正面の拡大
        if (t == 444) key(mc, "key.epicfight.switch_mode");
        if (t == 480) shot(mc, "look_first");
        if (t == 482) mc.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player));
        if (t == 500) shot(mc, "look_inventory");
        if (t == 502) {
            mc.setScreen(null);
            mc.options.fov().set(30);
            mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
        }
        if (t == 530) shot(mc, "look_front");
        if (t == 550) mc.stop();
    }

    private static void weapon(Minecraft mc) {
        key(mc, "key.bodymagic.weapon");
    }

    private static void key(Minecraft mc, String name) {
        for (KeyMapping k : mc.options.keyMappings) {
            if (k.getName().equals(name)) KeyMapping.click(k.getKey());
        }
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
