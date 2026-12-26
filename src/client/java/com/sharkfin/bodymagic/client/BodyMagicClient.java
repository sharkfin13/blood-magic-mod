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
        KeyMapping look = key("inspect", GLFW.GLFW_KEY_H, category);
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.player == null) return;
            for (int i = 0; i < keys.length; i++) {
                while (keys[i].consumeClick()) ClientPlayNetworking.send(new Net.Action(0, i));
            }
            while (look.consumeClick()) ComboAnim.inspect();
            while (menu.consumeClick()) client.setScreen(new StyleScreen());
        });
        ClientPlayNetworking.registerGlobalReceiver(Net.State.TYPE, (payload, context) -> {
            blood = payload.blood();
            style = payload.style();
        });
        ClientPlayNetworking.registerGlobalReceiver(Net.Forging.TYPE,
                (payload, context) -> ForgeAnim.start(payload.entityId()));
        DropParticle.register();
        AttackAnim.register();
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
        // 血を固めている間は画面の上下が赤くにじみ、固まった瞬間に光る
        float t = ForgeAnim.time(mc.player.getId());
        if (t > 16 && t < 38) {
            int a = (int) (Math.min(1F, (t - 16) / 20F) * 70);
            g.fillGradient(0, 0, w, h / 4, a << 24 | 0x8A0010, 0x008A0010);
            g.fillGradient(0, h - h / 4, w, h, 0x008A0010, a << 24 | 0x8A0010);
        } else if (t >= 38 && t < 43) {
            g.fill(0, 0, w, h, (int) ((43 - t) / 5F * 100) << 24 | 0xB00018);
        }
        int x = 8;
        int y = h - 22;
        g.drawString(mc.font, "血 " + blood + "  型:" + Style.of(style).label + (style == 0 ? " (Kで選ぶ)" : ""), x, y - 11, 0xFFFF9AA2);
        g.fill(x - 1, y - 1, x + 101, y + 7, 0xFF2A0A0C);
        g.fill(x, y, x + blood, y + 6, blood <= 25 ? 0xFFFFB000 : 0xFFC4162B);
    }
}
