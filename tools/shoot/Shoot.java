package com.sharkfin.bodymagic.shoot;

import com.sharkfin.bodymagic.Net;
import com.sharkfin.bodymagic.blood.Style;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.CameraType;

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
                    context.waitTicks(100);
                }
            }
        }
    }
}
