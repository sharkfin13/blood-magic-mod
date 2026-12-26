package com.sharkfin.bodymagic.shoot;

import com.sharkfin.bodymagic.Net;
import com.sharkfin.bodymagic.blood.Style;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.CameraType;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import org.lwjgl.glfw.GLFW;

/** 撮影用(配布するjarには入らない)。血の武器を作る演出を視点ごとに撮る */
public class Shoot implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext context) {
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            world.getClientWorld().waitForChunksRender();
            for (String c : new String[]{"gamerule advance_time false", "time set 6000", "weather clear",
                    "gamemode creative @a", "clear @a", "tp @a ~ ~ ~ 0 15"}) {
                world.getServer().runCommand("execute as @p at @s run " + c);
            }
            context.waitTicks(60);
            for (Style style : new Style[]{Style.BLADE, Style.STRING}) {
                for (CameraType view : new CameraType[]{CameraType.FIRST_PERSON, CameraType.THIRD_PERSON_BACK,
                        CameraType.THIRD_PERSON_FRONT}) {
                    String name = style.name().toLowerCase() + "_" + view.ordinal();
                    System.out.println("[shoot] " + name);
                    world.getServer().runCommand("clear @a");
                    context.runOnClient(mc -> {
                        mc.options.setCameraType(view);
                        ClientPlayNetworking.send(new Net.Action(1, style.ordinal()));
                    });
                    context.waitTicks(40);
                    context.runOnClient(mc -> ClientPlayNetworking.send(new Net.Action(0, 0)));
                    int t = 0;
                    for (int next : new int[]{21, 23, 26, 29, 32, 35, 38, 43, 60}) {
                        context.waitTicks(next - t);
                        t = next;
                        context.takeScreenshot(name + "_t" + (next < 10 ? "0" : "") + next);
                    }
                    context.waitTicks(40);
                    {
                        boolean sideView = view == CameraType.THIRD_PERSON_BACK;
                        if (sideView) { // 横から撮る: 見えない防具立てをカメラにする
                            world.getServer().runCommand("execute as @p at @s run summon armor_stand ~-3.2 ~ ~0.6 "
                                    + "{Invisible:1b,NoGravity:1b,Rotation:[-90f,8f]}");
                            context.waitTicks(10);
                            context.runOnClient(mc -> {
                                mc.options.setCameraType(CameraType.FIRST_PERSON);
                                for (Entity e : mc.level.entitiesForRendering()) {
                                    if (e.getType() == EntityType.ARMOR_STAND) mc.setCameraEntity(e);
                                }
                            });
                            context.waitTicks(10);
                        }
                        String combo = style.name().toLowerCase() + "_c" + view.ordinal();
                        for (int step = 1; step <= 3; step++) {
                            context.runOnClient(mc -> mc.player.swing(InteractionHand.MAIN_HAND));
                            for (int at = 2; at <= 6; at += 2) {
                                context.waitTicks(2);
                                context.takeScreenshot(combo + "_t" + step + at);
                            }
                            context.waitTicks(5);
                        }
                        if (sideView) {
                            context.runOnClient(mc -> mc.setCameraEntity(mc.player));
                            world.getServer().runCommand("kill @e[type=armor_stand]");
                        }
                    }
                    if (view == CameraType.FIRST_PERSON) {
                        context.waitTicks(40);
                        context.runOnClient(mc -> KeyMapping.click(
                                InputConstants.Type.KEYSYM.getOrCreate(GLFW.GLFW_KEY_H)));
                        int at = 0;
                        for (int next : new int[]{14, 30, 45}) {
                            context.waitTicks(next - at);
                            at = next;
                            context.takeScreenshot(style.name().toLowerCase() + "_c3_t" + next);
                        }
                    }
                    context.waitTicks(100);
                }
            }
        }
    }
}
