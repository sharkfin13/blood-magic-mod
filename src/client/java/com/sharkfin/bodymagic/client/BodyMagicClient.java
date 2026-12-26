package com.sharkfin.bodymagic.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.sharkfin.bodymagic.BodyMagic;
import com.sharkfin.bodymagic.Net;
import com.sharkfin.bodymagic.blood.Style;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import org.lwjgl.glfw.GLFW;

public final class BodyMagicClient implements ClientModInitializer {
    static int blood = 100;
    static int style = 0;

    @Override
    public void onInitializeClient() {
        KeyMapping.Category category = KeyMapping.Category.register(BodyMagic.id("blood"));
        KeyMapping[] keys = {
                key("weapon", GLFW.GLFW_KEY_R, category),
                key("drip", GLFW.GLFW_KEY_V, category),
                key("attach", GLFW.GLFW_KEY_B, category),
                key("harden", GLFW.GLFW_KEY_G, category),
        };
        KeyMapping menu = key("menu", GLFW.GLFW_KEY_K, category);
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.player == null) return;
            for (int i = 0; i < keys.length; i++) {
                while (keys[i].consumeClick()) ClientPlayNetworking.send(new Net.Action(0, i));
            }
            while (menu.consumeClick()) client.setScreen(new StyleScreen());
        });
        ClientPlayNetworking.registerGlobalReceiver(Net.State.TYPE, (payload, context) -> {
            blood = payload.blood();
            style = payload.style();
        });
        ClientPlayNetworking.registerGlobalReceiver(Net.Forging.TYPE,
                (payload, context) -> ForgeAnim.start(payload.entityId()));
        DropParticle.register();
        HudElementRegistry.addLast(BodyMagic.id("blood"), (g, delta) -> hud(g));
        Updater.register();
    }

    private static KeyMapping key(String name, int code, KeyMapping.Category category) {
        return KeyBindingHelper.registerKeyBinding(
                new KeyMapping("key.bodymagic." + name, InputConstants.Type.KEYSYM, code, category));
    }

    private static void hud(GuiGraphics g) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui) return;
        int w = g.guiWidth();
        int h = g.guiHeight();
        // 貧血は画面の端を暗くする
        if (blood <= 50 && style != 0) {
            int alpha = blood <= 25 ? 0x90 : 0x50;
            int edge = blood <= 25 ? 28 : 16;
            int color = alpha << 24;
            g.fill(0, 0, w, edge, color);
            g.fill(0, h - edge, w, h, color);
            g.fill(0, edge, edge, h - edge, color);
            g.fill(w - edge, edge, w, h - edge, color);
        }
        int x = 8;
        int y = h - 22;
        g.drawString(mc.font, "血 " + blood + "  型:" + Style.of(style).label + (style == 0 ? " (Kで選ぶ)" : ""), x, y - 11, 0xFFFF9AA2);
        g.fill(x - 1, y - 1, x + 101, y + 7, 0xFF2A0A0C);
        g.fill(x, y, x + blood, y + 6, blood <= 25 ? 0xFFFFB000 : 0xFFC4162B);
    }
}
