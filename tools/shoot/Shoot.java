package com.sharkfin.bodymagic.shoot;

import com.sharkfin.bodymagic.Net;
import com.sharkfin.bodymagic.client.ComboAnim;
import com.sharkfin.bodymagic.blood.Style;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.CameraType;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.world.InteractionHand;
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
                        String combo = style.name().toLowerCase() + "_c" + view.ordinal();
                        for (int step = 1; step <= 3; step++) {
                            context.runOnClient(mc -> mc.player.swing(InteractionHand.MAIN_HAND));
                            for (int at = 2; at <= 6; at += 2) {
                                context.waitTicks(2);
                                context.takeScreenshot(combo + "_t" + step + at);
                            }
                            context.waitTicks(5);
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
            record(context, world);
        }
    }

    /** 動画用。3段コンボを1tickごとに撮る(一人称→三人称の後ろ→前) */
    private void record(ClientGameTestContext context, TestSingleplayerContext world) {
        world.getServer().runCommand("execute as @p at @s run tp @s ~ ~ ~ 0 5");
        int frame = 0;
        for (CameraType view : new CameraType[]{CameraType.FIRST_PERSON, CameraType.THIRD_PERSON_BACK,
                CameraType.THIRD_PERSON_FRONT}) {
            System.out.println("[shoot] record " + view);
            world.getServer().runCommand("clear @a");
            // 型の変更にはネザライトの欠片が必要
            world.getServer().runCommand("give @a netherite_scrap");
            context.waitTicks(10);
            context.runOnClient(mc -> {
                mc.options.setCameraType(view);
                ClientPlayNetworking.send(new Net.Action(1, Style.BLADE.ordinal()));
            });
            context.waitTicks(40);
            // 型がもう刃なら欠片が残るので、手を空けてから作る
            world.getServer().runCommand("clear @a");
            context.waitTicks(10);
            context.runOnClient(mc -> ClientPlayNetworking.send(new Net.Action(0, 0)));
            context.waitTicks(100);
            for (int step = 0; step < 3; step++) {
                context.runOnClient(mc -> mc.player.swing(InteractionHand.MAIN_HAND));
                for (int at = 0; at < (step < 2 ? 11 : 18); at++) {
                    context.waitTicks(1);
                    context.runOnClient(mc -> System.out.println("[shoot] time " + mc.level.getGameTime()));
                    context.takeScreenshot(String.format("mov_%04d", frame++));
                }
            }
            context.waitTicks(60);
        }
        // 一人称の構えの角度の見本(A〜D)
        context.runOnClient(mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));
        float[][] angles = {{-0.16F, 0.91F, -0.38F}, {-0.62F, 0.72F, -0.30F}, {-0.30F, 0.45F, -0.84F},
                {-0.95F, 0.25F, -0.20F}};
        for (int i = 0; i < angles.length; i++) {
            float[] a = angles[i];
            context.runOnClient(mc -> System.arraycopy(a, 0, ComboAnim.REST, 4, 3));
            context.waitTicks(5);
            context.takeScreenshot("angle_" + i);
        }
    }
}
