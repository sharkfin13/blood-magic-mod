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
            command(mc, "bloodmagic mastery 600 100 1000");
        }
        if (t >= 90 && t < 1155 || t > 1216 && t < 1232) mc.gui.getChat().clearMessages(false);
        if (t == 90) {
            mc.options.fov().set(45);
            mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
        }
        // 6つの型を順番に作って、構えと攻撃を撮る
        for (int i = 0; i < 6; i++) {
            int k = t - (100 + i * 140);
            if (k == 0 && i > 0) key(mc, "key.bodymagic.select");
            if (k == 3) shot(mc, "select_" + i);
            if (k == 8) weapon(mc);
            if (k == 80) {
                System.out.println("[shoot] type " + i + " holds " + mc.player.getMainHandItem());
                shot(mc, "hold_" + i);
            }
            if (k == 84 || k == 96 || k == 108) attack(mc, true);
            if (k == 86 || k == 98 || k == 110) attack(mc, false);
            if (k > 84 && k <= 116 && k % 4 == 0) shot(mc, "swing_" + i + "_" + k);
            if (k == 130) weapon(mc);
        }
        // 熟練度が増えることと、出血の確認(豚を斬る)
        if (t == 945) {
            mc.options.fov().set(70);
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            command(mc, "bloodmagic mastery 250 40 350");
            command(mc, "tp @s ~ ~ ~ 0 30");
            command(mc, "gamemode survival");
            for (int i = 0; i < 4; i++) key(mc, "key.bodymagic.select");
        }
        if (t == 952) shot(mc, "gauge_full");
        if (t == 955) weapon(mc);
        if (t == 1015) shot(mc, "gauge_used");
        if (t == 1025) command(mc, "summon minecraft:iron_golem ~ ~ ~1.8 {NoAI:1b}");
        if (t >= 1040 && t < 1140 && t % 20 == 0) attack(mc, true);
        if (t >= 1040 && t < 1140 && t % 20 == 2) attack(mc, false);
        if (t > 1040 && t <= 1140 && t % 10 == 5) shot(mc, "golem_" + t);
        if (t == 1160) command(mc, "data get entity @e[type=iron_golem,limit=1] Health");
        if (t == 1170) command(mc, "data get entity @s NeoForgeData.PlayerPersisted.bodymagic");
        if (t == 1180) shot(mc, "data");
        // 貧血と、血が足りない時の確認
        if (t == 1185) command(mc, "bloodmagic gauge 5");
        if (t == 1215) attributes(mc);
        if (t == 1225) shot(mc, "anemia");
        if (t == 1232) weapon(mc);
        if (t == 1245) weapon(mc);
        if (t == 1252) shot(mc, "noblood");
        if (t == 1260) command(mc, "bloodmagic gauge 100");
        if (t == 1295) attributes(mc);
        if (t == 1305) shot(mc, "recovered");
        if (t == 1315) mc.stop();
    }

    private static void attributes(Minecraft mc) {
        command(mc, "attribute @s minecraft:generic.movement_speed get");
        command(mc, "attribute @s minecraft:generic.attack_speed get");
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
