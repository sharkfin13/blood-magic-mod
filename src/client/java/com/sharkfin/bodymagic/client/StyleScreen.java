package com.sharkfin.bodymagic.client;

import com.sharkfin.bodymagic.Net;
import com.sharkfin.bodymagic.blood.Style;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** 血の型を選ぶ画面 */
final class StyleScreen extends Screen {
    StyleScreen() {
        super(Component.literal("血の書"));
    }

    @Override
    protected void init() {
        int y = height / 2 - 70;
        for (Style s : Style.values()) {
            if (s == Style.NONE) continue;
            String label = s.label + "型" + (s.ready ? "" : " (準備中)") + (s.ordinal() == BodyMagicClient.style ? " ◀今" : "");
            Button button = Button.builder(Component.literal(label), b -> {
                ClientPlayNetworking.send(new Net.Action(1, s.ordinal()));
                onClose();
            }).bounds(width / 2 - 100, y, 200, 20).build();
            button.active = s.ready;
            addRenderableWidget(button);
            y += 24;
        }
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        super.render(g, mouseX, mouseY, delta);
        g.drawCenteredString(font, title, width / 2, height / 2 - 98, 0xFFFF9AA2);
        g.drawCenteredString(font, "最初と1回目の変更は無料。そのあとはネザライトの欠片1個", width / 2, height / 2 - 86, 0xFFFFE080);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
