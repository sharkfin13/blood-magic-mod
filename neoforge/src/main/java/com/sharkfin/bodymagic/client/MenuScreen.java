package com.sharkfin.bodymagic.client;

import com.sharkfin.bodymagic.Magic;
import com.sharkfin.bodymagic.Net;
import com.sharkfin.bodymagic.blood.Blade;
import com.sharkfin.bodymagic.shadow.ShadowStyle;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.List;

/** Bキーで開く切り替えの画面。魔法、血の系統と刃と温度、影の型をクリックで選ぶ */
public final class MenuScreen extends Screen {
    private static final int BLOOD = 0xFF6070;
    private static final int SHADOW = 0xB490F0;
    private static final int TEXT = 0xD8CCB0;
    private static final int DIM = 0x8A8494;

    /** クリックできる場所。描くたびに作り直す */
    private record Spot(int x, int y, int w, int h, int what, int value) {
    }

    private final List<Spot> spots = new ArrayList<>();

    MenuScreen() {
        super(Component.literal("切り替え"));
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if (BodyMagicClient.SELECT.matches(key, scan)) {
            onClose();
            return true;
        }
        return super.keyPressed(key, scan, modifiers);
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        if (button == 0) {
            for (Spot s : spots) {
                if (x < s.x || x >= s.x + s.w || y < s.y || y >= s.y + s.h) continue;
                PacketDistributor.sendToServer(new Net.Choose(s.what, s.value));
                minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
                return true;
            }
        }
        return super.mouseClicked(x, y, button);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        super.render(g, mouseX, mouseY, partial);
        spots.clear();
        int left = width / 2 - 180;
        int top = Math.max(4, height / 2 - 112);
        int right = left + 182;
        boolean shadow = BodyMagicClient.magic == Magic.SHADOW;
        g.fill(left, top, left + 360, top + 224, 0xE8100C16);
        g.renderOutline(left, top, 360, 224, shadow ? 0xFF5C3496 : 0xFF8A1020);
        g.drawCenteredString(font, title, width / 2, top + 7, TEXT);
        g.drawCenteredString(font, "クリックで選ぶ / B か Esc で閉じる", width / 2, top + 211, DIM);

        tab(g, left + 8, top + 20, "血魔法", !shadow, BLOOD, Net.Choose.MAGIC, Magic.BLOOD, mouseX, mouseY);
        tab(g, right, top + 20, "影魔法", shadow, SHADOW, Net.Choose.MAGIC, Magic.SHADOW, mouseX, mouseY);

        if (shadow) {
            g.drawString(font, "影の型", left + 8, top + 45, SHADOW);
            for (ShadowStyle style : ShadowStyle.values()) {
                int y = top + 56 + style.ordinal() * 32;
                card(g, left + 8, y, 344, 28, style == BodyMagicClient.style, SHADOW,
                        Net.Choose.STYLE, style.ordinal(), mouseX, mouseY);
                g.drawString(font, style.label, left + 16, y + 10, style == BodyMagicClient.style ? SHADOW : TEXT);
                g.drawString(font, style.summary, left + 62, y + 10, TEXT);
            }
            return;
        }

        boolean changing = BodyMagicClient.changing;
        tab(g, left + 8, top + 44, "硬血(血を固めて武器に)", !changing, BLOOD, Net.Choose.LINEAGE, 0, mouseX, mouseY);
        tab(g, right, top + 44, "変血(血の性質を変える)", changing, BLOOD, Net.Choose.LINEAGE, 1, mouseX, mouseY);

        if (changing) {
            g.drawString(font, "温度", left + 8, top + 69, BLOOD);
            boolean cold = BodyMagicClient.cold;
            card(g, left + 8, top + 80, 170, 32, !cold, 0xFFA050, Net.Choose.COLD, 0, mouseX, mouseY);
            g.drawString(font, "熱", left + 16, top + 85, 0xFFA050);
            g.drawString(font, "沸かしてやけどさせる", left + 16, top + 98, TEXT);
            card(g, right, top + 80, 170, 32, cold, 0xA8C8FF, Net.Choose.COLD, 1, mouseX, mouseY);
            g.drawString(font, "冷", right + 8, top + 85, 0xA8C8FF);
            g.drawString(font, "固めて鈍らせる", right + 8, top + 98, TEXT);
            return;
        }

        g.drawString(font, "次に作る刃", left + 8, top + 69, BLOOD);
        var a = BodyMagicClient.arsenal;
        for (Blade b : Blade.values()) {
            int x = b.ordinal() % 2 == 0 ? left + 8 : right;
            int y = top + 80 + b.ordinal() / 2 * 36;
            boolean open = (a.unlocked() & 1 << b.ordinal()) != 0;
            boolean now = open && a.selected() == b.ordinal();
            card(g, x, y, 170, 32, now, BLOOD, open ? Net.Choose.BLADE : -1, b.ordinal(), mouseX, mouseY);
            g.drawString(font, b.label, x + 8, y + 5, now ? BLOOD : open ? TEXT : DIM);
            String cost = open ? "血" + b.cost : "未解放";
            g.drawString(font, cost, x + 162 - font.width(cost), y + 5, DIM);
            String detail = open ? "攻撃力" + b.damage + "  " + b.uses + "回で砕ける"
                    : "当て" + Math.min(a.hits(), b.hits) + "/" + b.hits + " 倒し" + Math.min(a.kills(), b.kills) + "/" + b.kills
                    + " 血" + Math.min(a.blood(), b.blood) + "/" + b.blood;
            g.drawString(font, detail, x + 8, y + 19, DIM);
        }
    }

    /** 横に2つ並ぶ、魔法と系統の切り替え */
    private void tab(GuiGraphics g, int x, int y, String text, boolean now, int color, int what, int value, int mx, int my) {
        card(g, x, y, 170, 18, now, color, what, value, mx, my);
        g.drawCenteredString(font, text, x + 85, y + 5, now ? color : DIM);
    }

    /** 枠。選んでいる物は色付き、マウスを乗せると明るくなる。what が -1 は選べない */
    private void card(GuiGraphics g, int x, int y, int w, int h, boolean now, int color, int what, int value, int mx, int my) {
        boolean over = what >= 0 && mx >= x && mx < x + w && my >= y && my < y + h;
        g.fill(x, y, x + w, y + h, now ? 0x50000000 | color : over ? 0xFF2E2838 : 0xFF1C1626);
        g.renderOutline(x, y, w, h, now ? 0xFF000000 | color : over ? 0xFF8A8494 : 0xFF3A3448);
        if (what >= 0) spots.add(new Spot(x, y, w, h, what, value));
    }
}
