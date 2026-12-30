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
import net.minecraft.nbt.CompoundTag;
import yesman.epicfight.skill.SkillSlots;
import yesman.epicfight.world.capabilities.EpicFightCapabilities;
import yesman.epicfight.world.capabilities.entitypatch.player.ServerPlayerPatch;

/** 確認用(配るjarには入れない): 世界を作り、血の刃を持って振り、画面を撮って終わる */
@EventBusSubscriber(modid = BodyMagic.ID, value = Dist.CLIENT)
public class Shoot {
    private static boolean created;
    private static int t;
    private static int guide;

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
        // 切り替えの画面: 撮って、順にクリックして、閉じる
        if (mc.screen instanceof com.sharkfin.bodymagic.client.MenuScreen menu) {
            int left = menu.width / 2 - 180;
            int top = Math.max(4, menu.height / 2 - 112);
            // {x, y} はパネルの左上からの位置
            int[][] clicks = t >= 13000 ? new int[0][] : t > 10000 ? new int[][]{{90, 29}, {90, 53}}
                    : t == 9030 ? new int[][]{{90, 132}}
                    : t == 9040 ? new int[][]{{267, 53}, {267, 96}}
                    : new int[][]{{267, 29}, {180, 102}};
            guide++;
            if (guide == 20) shot(mc, "menu_" + t + "_0");
            for (int i = 0; i < clicks.length; i++) {
                if (guide == 24 + i * 20) menu.mouseClicked(left + clicks[i][0], top + clicks[i][1], 0);
                if (guide == 40 + i * 20) shot(mc, "menu_" + t + "_" + (i + 1));
            }
            if (guide == 24 + clicks.length * 20) {
                mc.setScreen(null);
                guide = 0;
            }
            return;
        }
        // 手引きを開いている間は時間を進めずに、撮って閉じる
        if (mc.screen instanceof com.sharkfin.bodymagic.client.GuideScreen) {
            if (++guide == 20) shot(mc, t > 4900 ? "guide_change" : t > 3900 ? "guide_shadow" : "guide");
            if (guide == 30) {
                mc.setScreen(null);
                guide = 0;
            }
            return;
        }
        if (mc.player == null || mc.level == null || mc.screen != null) return;
        t++;
        // 今回は壁と纏いの確認だけ撮る
        if (t == 61) t = 17000;
        hair(mc);
        types(mc);
        eyes(mc);
        // 新しい型: 銃・爆・喰い
        if (t == 13005) {
            command(mc, "time set day");
            command(mc, "gamerule doDaylightCycle false");
            command(mc, "gamerule doMobSpawning false");
            command(mc, "kill @e[type=!player]");
            command(mc, "gamemode creative");
            command(mc, "tp @s 0 -60 0 0 8");
            send(new Net.Choose(0, 0));
            send(new Net.Choose(1, 2));
            mc.options.fov().set(60);
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        }
        if (t == 13012) {
            command(mc, "gamemode survival");
            command(mc, "clear @s");
            command(mc, "bloodmagic gauge 100");
        }
        if (t == 13020) weapon(mc);
        if (t == 13045) shot(mc, "gun_forging");
        if (t == 13090) shot(mc, "gun_back");
        if (t == 13091) mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
        if (t == 13100) shot(mc, "gun_front");
        if (t == 13111) command(mc, "summon minecraft:armor_stand 3 -60.2 1.2 {Invisible:1b,Marker:1b,NoGravity:1b,Rotation:[90f,5f]}");
        if (t == 13118) {
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            for (var e : mc.level.entitiesForRendering()) {
                if (e instanceof net.minecraft.world.entity.decoration.ArmorStand) mc.setCameraEntity(e);
            }
        }
        if (t == 13124) shot(mc, "gun_side");
        if (t == 13125) {
            mc.setCameraEntity(mc.player);
            command(mc, "kill @e[type=minecraft:armor_stand]");
        }
        if (t == 13101) mc.options.setCameraType(CameraType.FIRST_PERSON);
        if (t == 13110) shot(mc, "gun_first");
        if (t == 13126) command(mc, "summon minecraft:husk 0 -60 7 {Silent:1b,NoAI:1b,Health:100f,attributes:[{id:\"minecraft:generic.max_health\",base:100}]}");
        if (t == 13130) command(mc, "tp @s 0 -60 0 0 5");
        if (t == 13140 || t == 13150 || t == 13160) KeyMapping.click(mc.options.keyAttack.getKey());
        if (t == 13141) shot(mc, "gun_fire");
        if (t == 13170) report(mc, "gun");
        if (t == 13175) key(mc, "key.bodymagic.detonate");
        if (t == 13180) shot(mc, "gun_burst");
        if (t == 13195) report(mc, "gun_burst");
        if (t == 13196) com.sharkfin.bodymagic.client.BodyMagicClient.openMenu();
        if (t == 13200) {
            command(mc, "kill @e[type=!player]");
            command(mc, "clear @s");
            command(mc, "gamemode creative");
            send(new Net.Choose(1, 3));
            command(mc, "tp @s 0 -60 0 0 14");
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        }
        if (t == 13215) command(mc, "summon minecraft:husk 1 -60 6 {Silent:1b,NoAI:1b,Health:100f,attributes:[{id:\"minecraft:generic.max_health\",base:100}]}");
        if (t == 13230) command(mc, "tp @s 0 -60 0 -9.5 6");
        if (t == 13240 || t == 13260) weapon(mc);
        if (t == 13243) shot(mc, "blast_fly");
        if (t == 13268) command(mc, "tp @s 0 -60 0 0 18");
        if (t == 13275) key(mc, "key.bodymagic.trap");
        if (t == 13295) shot(mc, "blast_set");
        if (t == 13296) report(mc, "blast_before");
        if (t == 13300) key(mc, "key.bodymagic.detonate");
        if (t > 13300 && t <= 13317) shot(mc, "boomf_" + t);
        if (t == 13303) shot(mc, "blast_boom");
        if (t == 13315) report(mc, "blast_after");
        if (t == 13318) {
            command(mc, "kill @e[type=!player]");
            command(mc, "tp @s 0 -60 0 90 36");
            mc.options.setCameraType(CameraType.FIRST_PERSON);
        }
        if (t == 13321) key(mc, "key.bodymagic.trap");
        if (t == 13328) shot(mc, "pool_close");
        if (t == 13329) mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        if (t == 13330) {
            command(mc, "kill @e[type=!player]");
            command(mc, "time set midnight");
            command(mc, "effect give @s minecraft:night_vision infinite 0 true");
            command(mc, "tp @s 0 -60 0 0 25");
            send(new Net.Choose(0, 1));
            send(new Net.Choose(4, 4));
            mc.options.fov().set(70);
        }
        if (t == 13350) weapon(mc);
        if (t == 13370) shot(mc, "maw_idle");
        if (t == 13372) command(mc, "summon minecraft:husk 2 -60 5 {Silent:1b,NoAI:1b,Health:100f,attributes:[{id:\"minecraft:generic.max_health\",base:100}]}");
        if (t > 13376 && t <= 13412 && t % 3 == 0) shot(mc, "maw_bite_" + t);
        if (t == 13413) report(mc, "maw_bite");
        if (t == 13415) {
            command(mc, "kill @e[type=!player]");
            command(mc, "summon minecraft:husk -2 -60 4 {Silent:1b,NoAI:1b,Health:6f}");
        }
        if (t == 13480) report(mc, "maw_swallow");
        if (t == 13482) command(mc, "summon minecraft:arrow 0 -58.8 8 {Motion:[0.0d,0.05d,-0.8d]}");
        if (t == 13500) {
            report(mc, "maw_arrow");
            int arrows = 0;
            for (var e : mc.level.entitiesForRendering()) if (e instanceof net.minecraft.world.entity.projectile.Arrow) arrows++;
            System.out.println("[shoot] arrows left=" + arrows);
        }
        if (t == 13502) command(mc, "setblock 1 -60 0 minecraft:glowstone");
        if (t == 13520) shot(mc, "maw_light");
        if (t == 13525) com.sharkfin.bodymagic.client.BodyMagicClient.openMenu();
        if (t == 13530) {
            command(mc, "setblock 1 -60 0 minecraft:air");
            send(new Net.Choose(0, 0));
        }
        if (t == 13540) com.sharkfin.bodymagic.client.BodyMagicClient.openMenu();
        // 銃4種: 切り替え → 作る → 構え → 撃つ → 三人称と横
        if (t >= 13560 && t < 14640) {
            int i = (t - 13560) / 360, u = (t - 13560) % 360;
            String n = new String[]{"sniper", "mg", "rocket"}[i];
            if (u == 0) {
                command(mc, "kill @e[type=!player]");
                command(mc, "gamemode creative");
                command(mc, "clear @s");
                command(mc, "bloodmagic gauge 100");
                command(mc, "tp @s 0 -60 0 0 5");
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                send(new Net.Choose(0, 0));
                send(new Net.Choose(1, 2));
            }
            if (u == 5) {
                command(mc, "gamemode survival");
                var server = mc.getSingleplayerServer();
                // 拳銃から数えて5番目がスナイパー。そこから1つずつ進める
                server.execute(() -> {
                    for (int c = 0; c < (i == 0 ? 4 : 1); c++) {
                        com.sharkfin.bodymagic.blood.Mastery.cycle(server.getPlayerList().getPlayers().get(0));
                    }
                });
            }
            if (u == 10) command(mc, "summon minecraft:husk 0 -60 7 {Silent:1b,NoAI:1b,Health:100f,attributes:[{id:\"minecraft:generic.max_health\",base:100}]}");
            if (u == 20) weapon(mc);
            if (u == 40) shot(mc, "g_" + n + "_swirl");
            if (u == 50) shot(mc, "g_" + n + "_part_a");
            if (u == 53) shot(mc, "g_" + n + "_part_b");
            if (u == 56) shot(mc, "g_" + n + "_part_c");
            if (u == 85) shot(mc, "g_" + n + "_hold");
            if (u == 90 || u == 115) KeyMapping.click(mc.options.keyAttack.getKey());
            if (u == 91) shot(mc, "g_" + n + "_fire");
            if (u == 92) shot(mc, "g_" + n + "_muzzle");
            if (u == 93) shot(mc, "g_" + n + "_fire2");
            // 1発目だけ目の高さを狙って頭に当てる(体に当てた時の減り方と比べる)
            if (u == 87) command(mc, "tp @s 0 -60 0 0 0");
            if (u == 95) report(mc, "g_" + n + "_head");
            if (u == 97) command(mc, "tp @s 0 -60 0 0 5");
            // マシンガンは押しっぱなし
            if (u == 119 && i == 1) mc.options.keyAttack.setDown(true);
            if (u == 126 && i == 1) shot(mc, "g_" + n + "_auto");
            if (u == 129) mc.options.keyAttack.setDown(false);
            // 撃った後に先台と引き手が下がっている所
            if (u == 98) shot(mc, "g_" + n + "_pull");
            // 右クリックで覗く(ライフルだけ覗ける)と、横に動きながら撃った時の弾の出る位置
            if (u == 100) mc.options.keyUse.setDown(true);
            if (u == 104) shot(mc, "g_" + n + "_aim");
            if (u == 105) mc.options.keyUse.setDown(false);
            if (u == 108) mc.options.keyRight.setDown(true);
            if (u == 117) shot(mc, "g_" + n + "_move");
            if (u == 119) mc.options.keyRight.setDown(false);
            if (u == 130) {
                report(mc, "g_" + n);
                mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
            }
            if (u == 140) shot(mc, "g_" + n + "_front");
            // 右側の真横から(画面の表示と自分の手は隠す)
            if (u == 141) command(mc, "tp @s 0 -60 0 0 0");
            if (u == 142) command(mc, "summon minecraft:armor_stand -2.0 -58.9 1.2 {Invisible:1b,Marker:1b,NoGravity:1b,Rotation:[-90f,0f]}");
            if (u == 150 || u == 222) {
                mc.options.hideGui = true;
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                for (var e : mc.level.entitiesForRendering()) {
                    if (e instanceof net.minecraft.world.entity.decoration.ArmorStand) mc.setCameraEntity(e);
                }
            }
            if (u == 160) shot(mc, "g_" + n + "_side");
            if (u == 161) KeyMapping.click(mc.options.keyAttack.getKey());
            if (u == 162) shot(mc, "g_" + n + "_side_muzzle");
            if (u == 163) shot(mc, "g_" + n + "_side_fire");
            // 横から見た、先台や遊底が下がっている所
            if (u == 168) shot(mc, "g_" + n + "_side_pull");
            // 横から見た、組み上がる途中
            if (u == 170) command(mc, "clear @s");
            if (u == 171) command(mc, "bloodmagic gauge 100");
            if (u == 172) weapon(mc);
            if (u == 192) shot(mc, "g_" + n + "_side_swirl");
            if (u == 205) shot(mc, "g_" + n + "_side_part");
            // 斜め前から
            if (u == 215) {
                mc.setCameraEntity(mc.player);
                command(mc, "kill @e[type=minecraft:armor_stand]");
            }
            if (u == 217) command(mc, "summon minecraft:armor_stand -1.4 -58.7 2.7 {Invisible:1b,Marker:1b,NoGravity:1b,Rotation:[-135f,6f]}");
            if (u == 230) shot(mc, "g_" + n + "_quarter");
            if (u == 232) {
                mc.options.hideGui = false;
                mc.setCameraEntity(mc.player);
                command(mc, "kill @e[type=minecraft:armor_stand]");
            }
            // 最後の1発を撃って崩れる所。一人称と、前から
            if (u == 234 || u == 320) {
                var server = mc.getSingleplayerServer();
                server.execute(() -> {
                    var player = server.getPlayerList().getPlayers().get(0);
                    for (var stack : java.util.List.of(player.getMainHandItem(), player.getOffhandItem())) {
                        if (!stack.isEmpty()) stack.setDamageValue(stack.getMaxDamage() - 1);
                    }
                });
            }
            if (u == 238 || u == 326) KeyMapping.click(mc.options.keyAttack.getKey());
            if (u == 242) shot(mc, "g_" + n + "_break_a");
            if (u == 246) shot(mc, "g_" + n + "_break_b");
            if (u == 250) shot(mc, "g_" + n + "_break_c");
            if (u == 252) command(mc, "clear @s");
            if (u == 253) command(mc, "bloodmagic gauge 100");
            if (u == 255) weapon(mc);
            // 組み上がる(46tick)のを待ってから撃つ
            if (u == 315) mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
            if (u == 330) shot(mc, "g_" + n + "_break_front_a");
            if (u == 336) shot(mc, "g_" + n + "_break_front_b");
            if (u == 350) mc.options.setCameraType(CameraType.FIRST_PERSON);
        }
        if (t == 14640) mc.stop();
        // 影の4つの型: クリエで型を選び、Vでオン、時間が経っても続き、光で解除されるのを見る
        if (t == 11005) {
            command(mc, "time set midnight");
            command(mc, "gamerule doDaylightCycle false");
            command(mc, "gamerule doMobSpawning false");
            command(mc, "kill @e[type=!player]");
            command(mc, "gamemode creative");
            command(mc, "effect give @s minecraft:night_vision infinite 0 true");
            command(mc, "tp @s 0 -60 0 0 25");
            mc.options.fov().set(80);
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        }
        if (t >= 11010 && t < 12610) {
            // 1つの型につき400ティック
            int style = (t - 11010) / 400;
            int u = (t - 11010) % 400;
            String name = new String[]{"bind", "clone", "dive", "aura"}[style];
            if (u == 0) {
                command(mc, "kill @e[type=!player]");
                command(mc, "setblock 1 -60 0 minecraft:air");
                command(mc, "tp @s 0 -60 0 0 25");
                net.neoforged.neoforge.network.PacketDistributor.sendToServer(new com.sharkfin.bodymagic.Net.Choose(0, 1));
                net.neoforged.neoforge.network.PacketDistributor.sendToServer(new com.sharkfin.bodymagic.Net.Choose(4, style));
            }
            if (u == 5 && style == 0) command(mc, "summon minecraft:husk 0 -60 5 {Silent:1b,Health:200f,attributes:[{id:\"minecraft:generic.max_health\",base:200}]}");
            if (u == 30) command(mc, "tp @s 0 -60 0 facing 0 -60.2 5");
            if (u == 40) key(mc, "key.bodymagic.weapon");
            // 前の時間切れ(最長で35秒=700ティック)より短いが、潜り(6秒)や分身(13秒)より長く待つ
            if (u == 60) shot(mc, "on_" + name);
            if (u == 330) {
                shot(mc, "still_" + name);
                report(mc, "still_" + name);
                cloneYaw(mc, "still_" + name);
            }
            if (u == 340) command(mc, "setblock 1 -60 0 minecraft:glowstone");
            if (u == 370) {
                shot(mc, "light_" + name);
                report(mc, "light_" + name);
            }
        }
        if (t == 12620) mc.stop();
        if (t == 10005) {
            report(mc, "born");
            command(mc, "time set day");
            command(mc, "gamerule doMobSpawning false");
            command(mc, "gamemode creative");
            command(mc, "item replace entity @s weapon.mainhand with bodymagic:magic_stone");
        }
        if (t == 10015) shot(mc, "born_hud");
        if (t == 10020) KeyMapping.click(mc.options.keyUse.getKey());
        if (t == 10040) {
            command(mc, "gamemode survival");
            command(mc, "bloodmagic mastery 40 6 60");
        }
        if (t == 10055) shot(mc, "own_hud");
        if (t == 10060) mc.options.keyShift.setDown(true);
        if (t == 10070) key(mc, "key.bodymagic.weapon");
        if (t == 10080) shot(mc, "own_cycle");
        if (t == 10084) {
            mc.options.keyShift.setDown(false);
            report(mc, "cycle");
        }
        if (t == 10090) KeyMapping.click(mc.options.keyUse.getKey());
        if (t == 10098) shot(mc, "stone_survival");
        if (t == 10100) key(mc, "key.bodymagic.guide");
        if (t == 10120) mc.stop();
        if (t == 9005) {
            command(mc, "time set day");
            command(mc, "gamerule doMobSpawning false");
            command(mc, "kill @e[type=!player]");
            command(mc, "gamemode survival");
            command(mc, "bloodmagic mastery 40 6 60");
            command(mc, "tp @s 0 -60 0 0 14");
        }
        if (t == 9030 || t == 9040 || t == 9050) key(mc, "key.bodymagic.select");
        if (t == 9036 || t == 9046 || t == 9060) shot(mc, "menu_hud_" + t);
        if (t == 9070) mc.stop();
        if (t == 8005) {
            command(mc, "time set midnight");
            command(mc, "gamerule doDaylightCycle false");
            command(mc, "gamerule doMobSpawning false");
            command(mc, "kill @e[type=!player]");
            command(mc, "effect give @s minecraft:night_vision infinite 0 true");
            command(mc, "tp @s 0 -60 0 0 30");
            mc.options.fov().set(100);
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        }
        if (t == 8020) KeyMapping.click(mc.options.keyUse.getKey());
        if (t == 8030) {
            command(mc, "fill -4 -60 4 4 -58 4 minecraft:stone_bricks");
            command(mc, "summon minecraft:husk 0 -60 7 {Silent:1b,NoAI:1b,Health:200f,attributes:[{id:\"minecraft:generic.max_health\",base:200}]}");
        }
        if (t == 8040) key(mc, "key.bodymagic.trap");
        if (t == 8045) command(mc, "tp @s 0 -60 -2 0 55");
        if (t >= 8050 && t <= 8140 && t % 6 == 0) {
            shot(mc, "path_" + t);
            cloneYaw(mc, "path_" + t);
        }
        if (t == 8140) report(mc, "path");
        if (t == 8160) mc.stop();
        if (t == 7005) {
            command(mc, "time set midnight");
            command(mc, "gamerule doDaylightCycle false");
            command(mc, "gamerule doMobSpawning false");
            command(mc, "kill @e[type=!player]");
            command(mc, "effect give @s minecraft:night_vision infinite 0 true");
            command(mc, "tp @s 0 -60 0 0 30");
            mc.options.fov().set(70);
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        }
        if (t == 7020) KeyMapping.click(mc.options.keyUse.getKey());
        if (t == 7030) {
            command(mc, "fill -5 -60 4 5 -58 4 minecraft:stone_bricks");
            command(mc, "summon minecraft:husk 0 -60 7 {Silent:1b,NoAI:1b,Health:100f,attributes:[{id:\"minecraft:generic.max_health\",base:100}]}");
        }
        if (t == 7040) key(mc, "key.bodymagic.trap");
        if (t == 7070 || t == 7100) shot(mc, "wall_" + t);
        if (t == 7070 || t == 7085 || t == 7100) cloneYaw(mc, "wall_" + t);
        if (t == 7105) command(mc, "fill -5 -60 4 5 -58 4 air");
        if (t == 7130) shot(mc, "open");
        if (t == 7130) cloneYaw(mc, "open");
        if (t == 7135) command(mc, "kill @e[type=husk]");
        if (t == 7140) {
            command(mc, "kill @e[type=slime]");
            command(mc, "tp @s 30 -60 0 0 10");
        }
        if (t == 7146) key(mc, "key.bodymagic.trap");
        if (t == 7166) command(mc, "tp @s ~ ~ ~ facing entity @e[type=bodymagic:shadow_clone,limit=1,sort=nearest] feet");
        // 照準は撮影だと外れやすいので、右クリックと同じ通信を直接送る
        if (t == 7172) {
            for (var e : mc.level.entitiesForRendering()) {
                if (e instanceof com.sharkfin.bodymagic.shadow.ShadowCloneEntity && e.distanceToSqr(mc.player) < 100) {
                    net.neoforged.neoforge.network.PacketDistributor.sendToServer(new Net.Power(2, e.getId()));
                    System.out.println("[shoot] clone absorb " + e.position() + " from " + mc.player.position());
                    break;
                }
            }
        }
        if (t == 7178) System.out.println("[shoot] clone aura=" + mc.player.getActiveEffects().stream()
                .map(e -> e.getDescriptionId()).toList());
        if (t == 7180) {
            command(mc, "tp @s ~ ~ ~ 0 5");
            mc.options.fov().set(45);
            mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
        }
        if (t == 7205) shot(mc, "aura_front");
        if (t == 7206) mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        if (t == 7215) shot(mc, "aura_back");
        if (t == 7218 || t == 7260) {
            var patch = EpicFightCapabilities.getEntityPatch(mc.player,
                    yesman.epicfight.client.world.capabilites.entitypatch.player.LocalPlayerPatch.class);
            if (t == 7218) patch.toEpicFightMode(true);
            else patch.toVanillaMode(true);
            mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
        }
        if (t == 7240) shot(mc, "aura_ef_front");
        if (t == 7241) mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        if (t == 7250) shot(mc, "aura_ef_back");
        if (t == 7270) {
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            command(mc, "item replace entity @s weapon.mainhand with minecraft:air");
        }
        if (t == 7280) shot(mc, "aura_first");
        if (t == 7285) mc.stop();
        if (t == 6005) {
            command(mc, "time set midnight");
            command(mc, "gamerule doDaylightCycle false");
            command(mc, "gamerule doMobSpawning false");
            command(mc, "kill @e[type=!player]");
            command(mc, "effect give @s minecraft:night_vision infinite 0 true");
            command(mc, "tp @s 0 -60 0 0 35");
            mc.options.fov().set(70);
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        }
        if (t == 6020) KeyMapping.click(mc.options.keyUse.getKey());
        if (t == 6030) command(mc, "summon minecraft:husk 6 -60 2 {Silent:1b,NoAI:1b,Health:100f,attributes:[{id:\"minecraft:generic.max_health\",base:100}]}");
        if (t == 6040) key(mc, "key.bodymagic.trap");
        if (t == 6064 || t == 6076 || t == 6090) shot(mc, "face_left_" + t);
        if (t == 6064 || t == 6090) cloneYaw(mc, "left");
        if (t == 6100) {
            command(mc, "kill @e[type=husk]");
            command(mc, "summon minecraft:husk -6 -60 2 {Silent:1b,NoAI:1b,Health:100f,attributes:[{id:\"minecraft:generic.max_health\",base:100}]}");
        }
        if (t == 6130 || t == 6145 || t == 6160) shot(mc, "face_right_" + t);
        if (t == 6130 || t == 6160) cloneYaw(mc, "right");
        if (t == 6180) mc.stop();
        if (t == 5005) {
            command(mc, "time set day");
            command(mc, "gamerule doMobSpawning false");
            command(mc, "gamerule doMobLoot false");
            command(mc, "kill @e[type=!player]");
            command(mc, "gamemode survival");
            command(mc, "tp @s 0 -60 0 0 14");
            command(mc, "bloodmagic gauge 100");
            mc.options.fov().set(60);
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        }
        if (t == 5030) command(mc, "summon minecraft:husk 1.5 -60 6 {Silent:1b,NoAI:1b,Rotation:[180f,0f],Health:100f,attributes:[{id:\"minecraft:generic.max_health\",base:100}]}");
        if (t == 5058) shot(mc, "hard_hud");
        if (t == 5060) mc.options.keyShift.setDown(true);
        if (t == 5070) key(mc, "key.bodymagic.select");
        if (t == 5076) mc.options.keyShift.setDown(false);
        if (t == 5090) command(mc, "tp @s 0 -60 0 facing 1.5 -60.6 6");
        if (t == 5092) mc.options.setCameraType(CameraType.FIRST_PERSON);
        if (t == 5096) shot(mc, "change_hud");
        if (t == 5100) weapon(mc);
        if (t == 5103) shot(mc, "throw_hot");
        if (t == 5112 || t == 5130) shot(mc, "burn_" + t);
        if (t == 5135) report(mc, "hot");
        if (t == 5140) key(mc, "key.bodymagic.select");
        if (t == 5150) weapon(mc);
        if (t == 5158 || t == 5160) shot(mc, "shock_" + t);
        if (t == 5180) report(mc, "shock");
        if (t == 5185) weapon(mc);
        if (t == 5205) shot(mc, "frozen");
        if (t == 5210) key(mc, "key.bodymagic.select");
        if (t == 5220) key(mc, "key.bodymagic.detonate");
        if (t == 5224) shot(mc, "flip");
        if (t == 5240) report(mc, "flip");
        if (t == 5245) {
            command(mc, "kill @e[type=husk]");
            command(mc, "bloodmagic gauge 100");
            command(mc, "tp @s 20 -60 0 0 35");
        }
        if (t == 5265) key(mc, "key.bodymagic.trap");
        if (t == 5290) shot(mc, "pool_hot");
        if (t == 5295) command(mc, "summon minecraft:husk 20 -60 2.6 {Silent:1b,NoAI:1b,Rotation:[180f,0f],Health:100f,attributes:[{id:\"minecraft:generic.max_health\",base:100}]}");
        if (t == 5325) shot(mc, "pool_hit");
        if (t == 5330) report(mc, "pool");
        if (t == 5335) {
            command(mc, "kill @e[type=husk]");
            command(mc, "tp @s 40 -60 0 0 35");
            key(mc, "key.bodymagic.select");
        }
        if (t == 5355) key(mc, "key.bodymagic.trap");
        if (t == 5380) shot(mc, "pool_cold");
        if (t == 5385) key(mc, "key.bodymagic.guide");
        if (t == 5400) mc.stop();
        if (t == 60) {
            command(mc, "time set day");
            command(mc, "gamerule doMobSpawning false");
            command(mc, "gamerule doMobLoot false");
            command(mc, "kill @e[type=!player]");
            command(mc, "tp @s ~ ~ ~ 0 10");
            command(mc, "bloodmagic mastery 600 100 1000");
        }
        if (t >= 90 && t < 1155 || t > 1216 && t < 1232 || t >= 1320) mc.gui.getChat().clearMessages(false);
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
            if (i == 0 && k >= 24 && k <= 56 && k % 2 == 0) shot(mc, "vortex_" + k);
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
        if (t == 975 || t == 980 || t == 986) shot(mc, "vortex_first_" + t);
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
        // 血の罠
        if (t == 1320) {
            command(mc, "kill @e[type=!player]");
            command(mc, "clear @s");
            command(mc, "item replace entity @s inventory.0 with minecraft:glass_bottle");
            command(mc, "bloodmagic gauge 100");
            command(mc, "tp @s ~ ~ ~ 0 35");
        }
        if (t == 1340) key(mc, "key.bodymagic.trap");
        if (t == 1368) shot(mc, "trap_placed");
        if (t == 1370) command(mc, "summon minecraft:husk ~ ~ ~2.3 {NoAI:1b,Health:100f,attributes:[{id:\"minecraft:generic.max_health\",base:100}]}");
        if (t > 1370 && t <= 1400 && t % 3 == 0) shot(mc, "trap_" + t);
        if (t == 1402) report(mc, "trap");
        // 付着と起爆
        if (t == 1404) command(mc, "clear @s minecraft:iron_ingot");
        if (t == 1405) weapon(mc);
        if (t == 1470 || t == 1500) attack(mc, true);
        if (t == 1472 || t == 1502) attack(mc, false);
        if (t == 1530) shot(mc, "marked");
        if (t == 1535) key(mc, "key.bodymagic.detonate");
        if (t > 1535 && t <= 1550 && t % 3 == 0) shot(mc, "burst_" + t);
        if (t == 1532) report(mc, "marked");
        if (t == 1555) report(mc, "burst");
        // 飛ぶ斬撃(クリエイティブなら溜めなしで出せる)
        if (t == 1565) {
            command(mc, "kill @e[type=!player]");
            command(mc, "gamemode creative");
            command(mc, "tp @s ~ ~ ~ 0 8");
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        }
        if (t == 1575) command(mc, "summon minecraft:husk ~ ~ ~8 {NoAI:1b,Health:6f}");
        if (t == 1600) cast(mc);
        if (t > 1606 && t <= 1630 && t % 2 == 0) shot(mc, "slash_" + t);
        // 血の瓶を飲む
        if (t == 1650) {
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            report(mc, "slash");
            command(mc, "gamemode survival");
            command(mc, "kill @e[type=!player]");
        }
        if (t == 1660) shot(mc, "inventory");
        if (t == 1665) {
            command(mc, "item replace entity @s weapon.mainhand with bodymagic:blood_bottle");
            command(mc, "bloodmagic gauge 30");
        }
        if (t == 1680) KeyMapping.set(mc.options.keyUse.getKey(), true);
        if (t == 1700) shot(mc, "drinking");
        if (t == 1725) KeyMapping.set(mc.options.keyUse.getKey(), false);
        if (t == 1730) command(mc, "data get entity @s NeoForgeData.PlayerPersisted.bodymagic");
        if (t == 1740) shot(mc, "drunk");
        if (t == 1742) report(mc, "drunk");
        // 比べる用に、バニラのポーションを飲むところも撮る
        if (t == 1745) command(mc, "item replace entity @s weapon.mainhand with minecraft:potion");
        if (t == 1755) KeyMapping.set(mc.options.keyUse.getKey(), true);
        if (t == 1775) shot(mc, "vanilla_drinking");
        if (t == 1777) KeyMapping.set(mc.options.keyUse.getKey(), false);
        // 砕けるかの確認: 残り1回の短剣で斬る
        if (t == 1790) {
            command(mc, "clear @s");
            command(mc, "tp @s ~ ~ ~ 0 20");
            command(mc, "summon minecraft:husk ~ ~ ~2 {NoAI:1b,Health:100f,attributes:[{id:\"minecraft:generic.max_health\",base:100}]}");
        }
        if (t == 1800) command(mc, "item replace entity @s weapon.mainhand with bodymagic:blood_dagger[damage=29]");
        if (t == 1810) report(mc, "beforebreak");
        if (t == 1820) attack(mc, true);
        if (t == 1822) attack(mc, false);
        if (t == 1830) shot(mc, "broken");
        if (t == 1840) report(mc, "broken");
        // 敵を消した時の煙が、次の撮影に写らないように先に消す
        if (t == 1842) command(mc, "kill @e[type=!player]");
        // 飛ぶ斬撃の向きを横から確認する
        if (t == 2350) {
            command(mc, "kill @e[type=!player]");
            command(mc, "gamemode creative");
            command(mc, "item replace entity @s weapon.mainhand with bodymagic:blood_blade");
            command(mc, "tp @s ~ ~ ~ 0 5");
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        }
        if (t == 2390) cast(mc);
        // 斬撃が飛び出した後で、横に回って見る
        if (t == 2402) {
            command(mc, "tp @s ~9 ~ ~9 90 12");
            mc.options.setCameraType(CameraType.FIRST_PERSON);
        }
        if (t > 2402 && t <= 2416) shot(mc, "side_" + t);
        // 撃った本人の後ろから(一人称)の見え方
        if (t == 2420) command(mc, "tp @s ~-9 ~ ~-9 0 3");
        if (t == 2445) cast(mc);
        if (t > 2455 && t <= 2465) shot(mc, "back_" + t);
        // 斬った時の血のトゲと、一人称で作り終わる瞬間
        if (t == 2490) {
            command(mc, "kill @e[type=!player]");
            command(mc, "tp @s ~ ~ ~ 0 12");
            command(mc, "item replace entity @s weapon.mainhand with bodymagic:blood_great");
            command(mc, "summon minecraft:husk ~ ~ ~2 {NoAI:1b,Silent:1b,Health:200f,attributes:[{id:\"minecraft:generic.max_health\",base:200}]}");
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        }
        if (t == 2530 || t == 2550 || t == 2570) attack(mc, true);
        if (t == 2532 || t == 2552 || t == 2572) attack(mc, false);
        if (t > 2530 && t <= 2590 && t % 3 == 0) shot(mc, "impact_" + t);
        // 倒れた時の白い煙が写らないように、敵は遠くへどかす
        if (t == 2594) command(mc, "tp @e[type=!player] ~ -300 ~");
        if (t == 2600) {
            command(mc, "clear @s");
            command(mc, "kill @e[type=!player]");
            command(mc, "tp @s ~ ~ ~ 0 15");
            command(mc, "bloodmagic gauge 100");
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            mc.options.fov().set(70);
        }
        if (t == 2615) weapon(mc);
        if (t > 2628 && t <= 2670 && t % 3 == 0) shot(mc, "finish_" + t);
        // 三人称(後ろ)で作る途中の位置を確認する
        if (t == 2690) {
            command(mc, "clear @s");
            command(mc, "tp @s ~ ~ ~ 0 10");
            command(mc, "bloodmagic gauge 100");
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            mc.options.fov().set(70);
        }
        if (t == 2710) weapon(mc);
        if (t > 2722 && t <= 2756 && t % 2 == 0) shot(mc, "forgeback_" + t);
        // 上から見下ろして、体と違う向きを向いた状態で作る
        if (t == 2780) {
            command(mc, "clear @s");
            command(mc, "tp @s ~ ~ ~ 0 10");
            command(mc, "bloodmagic gauge 100");
        }
        if (t == 2830) command(mc, "tp @s ~ ~ ~ 45 65");
        if (t == 2850) weapon(mc);
        if (t > 2860 && t <= 2896 && t % 4 == 0) shot(mc, "forgetop_" + t);
        // 影縛り: 夜に2体、松明でちぎれる、昼は1体
        if (t == 2910) {
            command(mc, "clear @s");
            command(mc, "kill @e[type=!player]");
            command(mc, "time set midnight");
            command(mc, "effect give @s minecraft:night_vision 999 0 true");
            command(mc, "tp @s ~ ~ ~ 0 10");
        }
        if (t == 2940) command(mc, "summon minecraft:husk ~ ~ ~6 {Silent:1b,NoAI:1b,Rotation:[180f,0f]}");
        if (t == 2942) command(mc, "summon minecraft:husk ~3 ~ ~6 {Silent:1b,NoAI:1b,Rotation:[180f,0f]}");
        if (t == 2946) command(mc, "item replace entity @s weapon.mainhand with bodymagic:magic_stone");
        if (t == 2950) KeyMapping.click(mc.options.keyUse.getKey());
        if (t == 2955) weapon(mc);
        if (t == 2959 || t == 2963 || t == 2975) shot(mc, "shadow_" + t);
        if (t == 2976) command(mc, "tp @s ~ ~ ~ 60 35");
        if (t == 2979) shot(mc, "shadow_side");
        if (t == 2980) command(mc, "tp @s ~ ~ ~ -27 10");
        if (t == 2985) weapon(mc);
        if (t == 2992) command(mc, "tp @s ~ ~ ~ 60 35");
        if (t == 3005) shot(mc, "shadow_two");
        if (t == 3006) command(mc, "effect clear @s minecraft:night_vision");
        if (t == 3012) shot(mc, "shadow_night");
        if (t == 3014) command(mc, "effect give @s minecraft:night_vision 999 0 true");
        if (t == 3020) command(mc, "setblock ~1 ~ ~3 minecraft:torch");
        if (t == 3030) shot(mc, "shadow_torch");
        if (t == 3040) {
            command(mc, "setblock ~1 ~ ~3 minecraft:air");
            command(mc, "tp @s ~ ~ ~ 0 10");
        }
        if (t == 3045) weapon(mc);
        if (t == 3050) {
            command(mc, "kill @e[type=!player]");
            command(mc, "time set day");
            command(mc, "effect clear @s");
        }
        if (t == 3090) command(mc, "summon minecraft:husk ~ ~ ~5 {Silent:1b,NoAI:1b,Rotation:[180f,0f]}");
        if (t == 3092) command(mc, "summon minecraft:husk ~3 ~ ~5 {Silent:1b,NoAI:1b,Rotation:[180f,0f]}");
        if (t == 3105) weapon(mc);
        if (t == 3115) command(mc, "tp @s ~ ~ ~ 60 35");
        if (t == 3122) shot(mc, "shadow_day_side");
        if (t == 3125) command(mc, "tp @s ~ ~ ~ -31 10");
        if (t == 3130) weapon(mc);
        if (t == 3140) shot(mc, "shadow_day");
        if (t == 3145) KeyMapping.click(mc.options.keyUse.getKey());
        if (t == 3160) shot(mc, "switched_back");
        // 手引き、狙いの目印、分身、潜り
        if (t == 3170) key(mc, "key.bodymagic.guide");
        if (t == 3175) {
            command(mc, "kill @e[type=!player]");
            command(mc, "time set midnight");
            command(mc, "effect give @s minecraft:night_vision 999 0 true");
            command(mc, "tp @s ~ ~ ~ 0 12");
        }
        if (t == 3180) command(mc, "summon minecraft:husk ~ ~ ~10 {Silent:1b,NoAI:1b,Rotation:[180f,0f],Health:100f,attributes:[{id:\"minecraft:generic.max_health\",base:100}]}");
        if (t == 3182) KeyMapping.click(mc.options.keyUse.getKey());
        if (t == 3186) shot(mc, "banner");
        if (t == 3190) mc.options.setCameraType(CameraType.FIRST_PERSON);
        if (t == 3192) command(mc, "tp @s ~ ~ ~ 0 8");
        if (t == 3196) shot(mc, "aim");
        if (t == 3198) mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        if (t == 3200) key(mc, "key.bodymagic.trap");
        if (t == 3202) command(mc, "tp @s ~-6 ~ ~4 -90 20");
        if (t == 3204) shot(mc, "acro_00");
        if (t == 3208) shot(mc, "acro_01");
        if (t == 3212) shot(mc, "acro_02");
        if (t == 3216) shot(mc, "acro_03");
        if (t == 3220) shot(mc, "acro_04");
        if (t == 3224) shot(mc, "acro_05");
        if (t == 3228) shot(mc, "acro_06");
        if (t == 3232) shot(mc, "acro_07");
        if (t == 3236) shot(mc, "acro_08");
        if (t == 3240) shot(mc, "acro_09");
        if (t == 3244) shot(mc, "acro_10");
        if (t == 3248) shot(mc, "acro_11");
        if (t == 3252) shot(mc, "acro_12");
        if (t == 3256) shot(mc, "acro_13");
        if (t == 3260) shot(mc, "clone_lure");
        if (t == 3198) report(mc, "clone_before");
        if (t == 3366) report(mc, "clone_after");
        if (t == 3366) shot(mc, "clone_end");
        if (t == 3370) {
            command(mc, "kill @e[type=husk]");
            command(mc, "tp @s ~ ~ ~ 0 25");
        }
        if (t == 3390) key(mc, "key.bodymagic.detonate");
        if (t == 3393) shot(mc, "dive_start");
        // 曲がりながら進んで、尾を引く形を見る
        if (t == 3394) {
            command(mc, "tp @s ~ ~ ~ 0 45");
            mc.options.keyUp.setDown(true);
        }
        if (t >= 3395 && t < 3416 && mc.player != null) mc.player.setYRot((t - 3394) * 5F);
        if (t == 3404) shot(mc, "dive_move");
        if (t == 3409) shot(mc, "dive_move2");
        if (t == 3416) {
            mc.options.keyUp.setDown(false);
            shot(mc, "dive");
        }
        if (t == 3417) mc.options.setCameraType(CameraType.FIRST_PERSON);
        if (t == 3419) shot(mc, "dive_first");
        if (t == 3420) mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        if (t == 3424) key(mc, "key.bodymagic.detonate");
        if (t == 3427) shot(mc, "dive_end");
        if (t == 3450) shot(mc, "after");
        // 壁と天井を移動できるか
        if (t == 3455) command(mc, "tp @s 100 -60 100 0 0");
        if (t == 3465) command(mc, "fill 96 -60 104 104 -55 104 stone");
        if (t == 3466) command(mc, "fill 96 -55 96 104 -55 103 stone");
        if (t == 3640) key(mc, "key.bodymagic.detonate");
        if (t == 3646) mc.options.keyUp.setDown(true);
        if (t == 3660) shot(mc, "climb_wall");
        if (t == 3660 || t == 3674 || t == 3695 || t == 3710) report(mc, "climb_" + t);
        if (t == 3680) command(mc, "tp @s ~ ~ ~ 180 10");
        if (t == 3692) shot(mc, "climb_roof");
        if (t == 3700) mc.options.keyUp.setDown(false);
        if (t == 3712) shot(mc, "climb_hang");
        // 分身を纏う・影の槍・影にしまう
        if (t == 3735) key(mc, "key.bodymagic.detonate");
        if (t == 3742) command(mc, "tp @s 200 -60 200 0 15");
        if (t == 3748) {
            for (KeyMapping k : mc.options.keyMappings) {
                String n = k.getKey().getName();
                if (n.equals("key.keyboard.c") || n.equals("key.keyboard.n") || n.equals("key.keyboard.b")) System.out.println("[shoot] bound " + n + " " + k.getName());
            }
        }
        if (t == 3760) key(mc, "key.bodymagic.trap");
        if (t == 3815) command(mc, "tp @s ~ ~ ~ facing entity @e[type=bodymagic:shadow_clone,limit=1] eyes");
        if (t == 3818) shot(mc, "clone_aim");
        if (t == 3820) KeyMapping.click(mc.options.keyUse.getKey());
        if (t == 3826) shot(mc, "aura_start");
        if (t == 3840) shot(mc, "aura");
        if (t == 3841) report(mc, "aura");
        if (t == 3844) mc.options.setCameraType(CameraType.FIRST_PERSON);
        if (t == 3850) shot(mc, "aura_first");
        if (t == 3852) mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        if (t == 3855) command(mc, "tp @s 220 -60 200 0 18");
        if (t == 3860) command(mc, "summon minecraft:husk 220 -60 207 {Silent:1b,NoAI:1b,Rotation:[180f,0f],Health:100f,attributes:[{id:\"minecraft:generic.max_health\",base:100}]}");
        if (t == 3880) key(mc, "key.bodymagic.spear");
        if (t == 3884) shot(mc, "spear_a");
        if (t == 3889) shot(mc, "spear_b");
        if (t == 3894) shot(mc, "spear_c");
        if (t == 3920) report(mc, "spear");
        if (t == 3925) command(mc, "item replace entity @s weapon.mainhand with minecraft:diamond_sword");
        if (t == 3940) key(mc, "key.bodymagic.store");
        if (t == 3955) report(mc, "stored");
        if (t == 3956) shot(mc, "stored");
        if (t == 3958) key(mc, "key.bodymagic.store");
        if (t == 3975) report(mc, "taken");
        // 型の切り替えと手引き
        if (t == 3980) key(mc, "key.bodymagic.select");
        if (t == 3992) shot(mc, "style");
        if (t == 3994) key(mc, "key.bodymagic.guide");
        // 影の槍を横から見る
        if (t == 4012) command(mc, "kill @e[type=husk]");
        if (t == 4014) command(mc, "tp @s 240 -60 200 0 25");
        if (t == 4018) command(mc, "summon minecraft:husk 244 -60 205 {Silent:1b,NoAI:1b,Health:100f,attributes:[{id:\"minecraft:generic.max_health\",base:100}]}");
        if (t == 4030) command(mc, "tp @s 240 -60 200 facing 244 -59 205");
        if (t == 4060) key(mc, "key.bodymagic.spear");
        if (t == 4063) command(mc, "tp @s 236 -60 207 -105 15");
        if (t == 4067) shot(mc, "spear_side");
        if (t == 4072) shot(mc, "spear_side2");
        if (t == 4090) mc.stop();
    }

    /** 髪魔法: 縛る・針・盾・鞭 */
    private static void hair(Minecraft mc) {
        int t = Shoot.t - 700;
        if (t == 14005) {
            command(mc, "time set day");
            command(mc, "gamerule doDaylightCycle false");
            command(mc, "gamerule doMobSpawning false");
            command(mc, "kill @e[type=!player]");
            command(mc, "tp @s 0 -60 0 0 8");
            send(new Net.Choose(0, 2));
            mc.options.fov().set(70);
            mc.options.setCameraType(CameraType.FIRST_PERSON);
        }
        if (t == 14010) {
            command(mc, "gamemode survival");
            command(mc, "clear @s");
            command(mc, "summon minecraft:husk 0 -60 6 {Silent:1b,Health:100f,attributes:[{id:\"minecraft:generic.max_health\",base:100}]}");
        }
        if (t == 14020) command(mc, "tp @s 0 -60 0 0 8");
        if (t == 14025) weapon(mc);
        if (t == 14028) shot(mc, "hair_bind_reach");
        if (t == 14050) {
            shot(mc, "hair_bind_first");
            report(mc, "hair_bind");
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        }
        if (t == 14060) shot(mc, "hair_bind_back");
        if (t == 14061) command(mc, "summon minecraft:armor_stand 7 -60.3 3 {Invisible:1b,Marker:1b,NoGravity:1b,Rotation:[90f,8f]}");
        if (t == 14068) watch(mc);
        if (t == 14075) shot(mc, "hair_bind_side");
        if (t == 14076) {
            mc.setCameraEntity(mc.player);
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            weapon(mc);
        }
        if (t == 14080) command(mc, "summon minecraft:armor_stand 8 -60.3 3 {Invisible:1b,Marker:1b,NoGravity:1b,Rotation:[90f,8f]}");
        if (t == 14086) watch(mc);
        if (t == 14090) key(mc, "key.bodymagic.trap");
        if (t == 14092 || t == 14094) shot(mc, "hair_needle_" + t);
        if (t == 14098) {
            mc.setCameraEntity(mc.player);
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        }
        if (t == 14110) {
            report(mc, "hair_needle");
            key(mc, "key.bodymagic.detonate");
        }
        if (t == 14125) shot(mc, "hair_shield_back");
        if (t == 14126) watch(mc);
        if (t == 14135) shot(mc, "hair_shield_side");
        if (t == 14136) {
            mc.setCameraEntity(mc.player);
            mc.options.setCameraType(CameraType.FIRST_PERSON);
        }
        if (t == 14145) shot(mc, "hair_shield_first");
        if (t == 14150) report(mc, "hair_shield");
        if (t == 14240) {
            report(mc, "hair_shield_hit");
            key(mc, "key.bodymagic.detonate");
            command(mc, "tp @s 0 -60 2.5 0 15");
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        }
        if (t == 14242) {
            command(mc, "kill @e[type=!player]");
            command(mc, "tp @s 0 -60 2.5 0 15");
            command(mc, "summon minecraft:husk 0 -60 5.5 {Silent:1b,NoAI:1b,Health:100f,attributes:[{id:\"minecraft:generic.max_health\",base:100}]}");
        }
        if (t == 14250) KeyMapping.set(mc.options.keyShift.getKey(), true);
        if (t == 14254) weapon(mc);
        if (t == 14257 || t == 14259 || t == 14261) shot(mc, "hair_whip_" + t);
        if (t == 14265) {
            KeyMapping.set(mc.options.keyShift.getKey(), false);
            report(mc, "hair_whip");
        }
        if (t == 14270) com.sharkfin.bodymagic.client.BodyMagicClient.openMenu();
        if (t == 14272) mc.stop();
    }

    /** 型ごとの新しい技 */
    private static void types(Minecraft mc) {
        if (t == 16005) {
            command(mc, "time set day");
            command(mc, "gamerule doDaylightCycle false");
            command(mc, "gamerule doMobSpawning false");
            command(mc, "kill @e[type=!player]");
            command(mc, "gamemode creative");
            send(new Net.Choose(0, 3));
            send(new Net.Choose(5, 0));
            mc.options.fov().set(70);
        }
        // 手鳴らし型: 足踏みと柏手
        if (t == 16010) scene(mc, 4);
        if (t == 16025) KeyMapping.set(mc.options.keyShift.getKey(), true);
        if (t == 16030) weapon(mc);
        if (t == 16036 || t == 16040) shot(mc, "type_stomp_" + t);
        if (t == 16045) {
            KeyMapping.set(mc.options.keyShift.getKey(), false);
            report(mc, "type_stomp");
        }
        if (t == 16080) command(mc, "summon minecraft:arrow 0 -58.5 6 {Motion:[0.0,0.05,-0.2]}");
        if (t == 16084) key(mc, "key.bodymagic.detonate");
        if (t == 16090) shot(mc, "type_kashiwade");
        // 声使い型: 子守歌と声飛ばし
        if (t == 16110) {
            command(mc, "gamemode creative");
            send(new Net.Choose(5, 1));
            scene(mc, 5);
        }
        if (t == 16125) KeyMapping.set(mc.options.keyShift.getKey(), true);
        if (t == 16130) weapon(mc);
        if (t == 16140) shot(mc, "type_lullaby");
        if (t == 16145) {
            KeyMapping.set(mc.options.keyShift.getKey(), false);
            report(mc, "type_lullaby");
            command(mc, "tp @s 0 -60 0 -35 12");
        }
        if (t == 16160) key(mc, "key.bodymagic.trap");
        if (t == 16168) shot(mc, "type_throw");
        if (t == 16166) command(mc, "execute as @e[type=minecraft:husk] run data merge entity @s {NoAI:0b}");
        if (t == 16196) shot(mc, "type_throw_after");
        // 操り髪型: 罠と髪渡り
        if (t == 16200) {
            command(mc, "gamemode creative");
            send(new Net.Choose(0, 2));
            send(new Net.Choose(5, 0));
            scene(mc, 7);
            command(mc, "tp @s 0 -60 0 0 30");
        }
        if (t == 16212) mc.options.setCameraType(CameraType.FIRST_PERSON);
        if (t == 16215) key(mc, "key.bodymagic.detonate");
        if (t == 16225) {
            shot(mc, "type_trap");
            command(mc, "tp @e[type=minecraft:husk,limit=1] 0 -60 2.5");
        }
        if (t == 16245) {
            shot(mc, "type_trap_caught");
            report(mc, "type_trap");
            command(mc, "kill @e[type=!player]");
            command(mc, "fill -3 -60 14 3 -50 14 minecraft:oak_planks");
            command(mc, "tp @s 0 -60 0 0 -20");
        }
        if (t == 16260) key(mc, "key.bodymagic.trap");
        if (t == 16264 || t == 16267) shot(mc, "type_swing_" + t);
        if (t == 16274) {
            shot(mc, "type_swing_after");
            report(mc, "type_swing");
        }
        // 硬め髪型: 刀と大拳
        if (t == 16300) {
            command(mc, "fill -3 -60 14 3 -50 14 minecraft:air");
            command(mc, "gamemode creative");
            send(new Net.Choose(5, 1));
            scene(mc, 5);
        }
        if (t == 16315) weapon(mc);
        if (t == 16330) shot(mc, "type_blade_back");
        if (t == 16332) mc.options.setCameraType(CameraType.FIRST_PERSON);
        if (t == 16345) shot(mc, "type_blade_first");
        if (t == 16347) mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
        if (t == 16360) {
            shot(mc, "type_blade_front");
            report(mc, "type_blade");
        }
        if (t == 16362) {
            weapon(mc);
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        }
        if (t == 16372) mc.options.setCameraType(CameraType.FIRST_PERSON);
        if (t == 16375) KeyMapping.set(mc.options.keyShift.getKey(), true);
        if (t == 16380) weapon(mc);
        if (t == 16385 || t == 16388) shot(mc, "type_fist_" + t);
        if (t == 16400) {
            KeyMapping.set(mc.options.keyShift.getKey(), false);
            report(mc, "type_fist");
            command(mc, "gamemode creative");
        }
        if (t == 16405) com.sharkfin.bodymagic.client.BodyMagicClient.openMenu();
        if (t == 16406) mc.stop();
    }

    /** 敵を3体、前に並べる */
    private static void scene(Minecraft mc, int far) {
        command(mc, "kill @e[type=!player]");
        command(mc, "gamemode survival");
        command(mc, "clear @s");
        command(mc, "tp @s 0 -60 0 0 14");
        mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        for (int x = -2; x <= 2; x += 2) {
            command(mc, "summon minecraft:husk " + x + " -60 " + far + " {Silent:1b,NoAI:" + (far == 4 ? "0b" : "1b")
                    + ",Health:100f,attributes:[{id:\"minecraft:generic.max_health\",base:100}]}");
        }
    }

    /** 目と水: 1つの技ごとに、敵を並べ直して使い、2回撮る */
    private static void eyes(Minecraft mc) {
        int[][] list = {
                {4, 0, 0, 1, 8},
                {4, 0, 1, 0, 14},
                {4, 0, 2, 1, 8},
                {4, 0, 3, 0, 14},
                {4, 1, 0, 0, 14},
                {4, 1, 1, 1, 8},
                {4, 1, 2, 0, 14},
                {4, 1, 3, 1, 8},
                {5, 0, 0, 0, 22},
                {5, 0, 1, 0, 14},
                {5, 0, 2, 0, 14},
                {5, 0, 3, 0, 14},
                {5, 1, 0, 1, 8},
                {5, 1, 2, 1, 8},
                {5, 1, 3, 1, 8},
                {5, 1, 1, 0, 14}};
        String[] names = {"eye_freeze", "eye_fear", "eye_press", "eye_daunt", "eye_through", "eye_weak", "eye_foresee", "eye_zoom", "water_slip", "water_veil", "water_mist", "water_glide", "water_drop", "water_lance", "water_bubble", "water_heal"};
        if (t < 17010) return;
        int at = (t - 17010) / 60;
        int step = (t - 17010) % 60;
        if (at >= list.length) {
            // 一人称で剣が映るかを、鉄の剣と髪の刃で見比べる
            int k = t - 17010 - list.length * 60;
            if (k == 2) {
                command(mc, "gamemode creative");
                send(new Net.Choose(0, 2));
                scene(mc, 5);
                command(mc, "tp @s 0 -60 0 0 8");
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                command(mc, "item replace entity @s weapon.mainhand with minecraft:iron_sword");
            }
            if (k == 50) shot(mc, "first_iron");
            if (k == 52) command(mc, "item replace entity @s weapon.mainhand with bodymagic:hair_blade");
            if (k == 100) shot(mc, "first_hair");
            if (k == 101) command(mc, "gamemode creative");
            if (k == 102) {
                command(mc, "item replace entity @s weapon.mainhand with minecraft:air");
                send(new Net.Choose(0, 4));
            }
            if (k == 110) com.sharkfin.bodymagic.client.BodyMagicClient.openMenu();
            if (k == 120) shot(mc, "menu_eye");
            if (k == 124) mc.stop();
            return;
        }
        int[] row = list[at];
        if (step == 0) {
            command(mc, "gamemode creative");
            gauges(mc, false, names[at]);
        }
        if (step == 2) {
            send(new Net.Choose(0, row[0]));
            send(new Net.Choose(5, row[1]));
        }
        if (step == 4) {
            command(mc, "time set day");
            command(mc, "gamerule doMobSpawning false");
            // 恐怖・見切りは動く敵で確かめる
            scene(mc, names[at].equals("eye_fear") || names[at].equals("eye_foresee") ? 4 : 5);
            command(mc, "tp @s 0 -60 0 0 " + row[4]);
            if (row[3] == 1) mc.options.setCameraType(CameraType.FIRST_PERSON);
        }
        if (step == 20 && row[2] == 1) KeyMapping.set(mc.options.keyShift.getKey(), true);
        if (step == 24) {
            if (row[2] < 2) weapon(mc);
            else key(mc, row[2] == 2 ? "key.bodymagic.trap" : "key.bodymagic.detonate");
        }
        if (step == 30 || step == 40) shot(mc, names[at] + "_" + step);
        if (step == 42) {
            KeyMapping.set(mc.options.keyShift.getKey(), false);
            report(mc, names[at]);
        }
        if (step == 58) {
            var server = mc.getSingleplayerServer();
            String name = names[at];
            server.execute(() -> {
                var player = server.getPlayerList().getPlayers().get(0);
                System.out.println("[shoot] after " + name + " hp=" + player.getHealth() + " husk=" + player.serverLevel()
                        .getEntitiesOfClass(net.minecraft.world.entity.monster.Husk.class, player.getBoundingBox().inflate(30))
                        .stream().filter(h -> h.isAlive()).map(h -> String.format("%.1f/%.1f", h.getX(), h.getZ())).toList());
            });
            gauges(mc, true, names[at]);
        }
    }

    /** 目と水のゲージを読む。readでなければ満タンに戻す */
    private static void gauges(Minecraft mc, boolean read, String name) {
        var server = mc.getSingleplayerServer();
        server.execute(() -> {
            var kept = server.getPlayerList().getPlayers().get(0).getPersistentData().getCompound("PlayerPersisted");
            if (read) System.out.println("[shoot] gauge " + name + " eye=" + kept.getInt("bodymagic_eye")
                    + " water=" + kept.getInt("bodymagic_water"));
            else {
                kept.remove("bodymagic_eye");
                kept.remove("bodymagic_water");
            }
        });
    }

    private static void watch(Minecraft mc) {
        mc.options.setCameraType(CameraType.FIRST_PERSON);
        for (var e : mc.level.entitiesForRendering()) {
            if (e instanceof net.minecraft.world.entity.decoration.ArmorStand) mc.setCameraEntity(e);
        }
    }

    /** 敵の体力と血ゲージをログに出す */
    private static void cloneYaw(Minecraft mc, String when) {
        for (var e : mc.level.entitiesForRendering()) {
            if (e instanceof com.sharkfin.bodymagic.shadow.ShadowCloneEntity) {
                System.out.println("[shoot] clone " + when + " yaw=" + e.getYRot() + " pos=" + e.position());
            }
        }
    }

    private static void report(Minecraft mc, String when) {
        var server = mc.getSingleplayerServer();
        server.execute(() -> {
            var player = server.getPlayerList().getPlayers().get(0);
            var husks = player.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.monster.Husk.class,
                    player.getBoundingBox().inflate(30)).stream().map(h -> h.getHealth()).toList();
            var data = player.getPersistentData().getCompound("PlayerPersisted").getCompound("bodymagic");
            System.out.println("[shoot] " + when + " fx=" + player.getActiveEffects().stream().map(e -> e.getDescriptionId() + e.getAmplifier()).toList() + " pos=" + player.position() + " husk=" + husks + " data=" + data
                    + " items=" + player.getInventory().items.stream().filter(i -> !i.isEmpty()).toList()
                    + " main=" + player.getMainHandItem() + ":" + player.getMainHandItem().getDamageValue()
                    + " off=" + player.getOffhandItem() + ":" + player.getOffhandItem().getDamageValue()
                    + " style=" + EpicFightCapabilities.getEntityPatch(player, ServerPlayerPatch.class)
                            .getSkill(SkillSlots.WEAPON_INNATE).getSkill());
        });
    }

    private static void select(Minecraft mc, int index) {
        var server = mc.getSingleplayerServer();
        server.execute(() -> server.getPlayerList().getPlayers().get(0).getPersistentData()
                .getCompound("PlayerPersisted").getCompound("bodymagic").putInt("selected", index));
    }

    private static void cast(Minecraft mc) {
        var server = mc.getSingleplayerServer();
        server.execute(() -> {
            var player = server.getPlayerList().getPlayers().get(0);
            var patch = EpicFightCapabilities.getEntityPatch(player, ServerPlayerPatch.class);
            var container = patch.getSkill(SkillSlots.WEAPON_INNATE);
            System.out.println("[shoot] cast " + container.getSkill() + " " + container.requestCasting(patch, new CompoundTag()));
        });
    }

    private static void attributes(Minecraft mc) {
        command(mc, "attribute @s minecraft:generic.movement_speed get");
        command(mc, "attribute @s minecraft:generic.attack_speed get");
    }

    private static void send(net.minecraft.network.protocol.common.custom.CustomPacketPayload payload) {
        net.neoforged.neoforge.network.PacketDistributor.sendToServer(payload);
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
