package com.sharkfin.bodymagic.client;

import com.sharkfin.bodymagic.Magic;
import com.sharkfin.bodymagic.Moves;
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

/** クリエイティブ専用の石で開く画面。魔法、血の系統と刃と温度、影の型をクリックで選ぶ */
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
        super(Component.literal("能力を選ぶ(クリエ専用)"));
    }

    @Override
    public boolean isPauseScreen() {
        return false;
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
        boolean hair = BodyMagicClient.magic == Magic.HAIR;
        boolean voice = BodyMagicClient.magic == Magic.VOICE;
        g.renderOutline(left, top, 360, 224, shadow ? 0xFF5C3496 : hair ? 0xFF8A6030 : voice ? 0xFF1C827C : 0xFF8A1020);
        g.drawCenteredString(font, title, width / 2, top + 7, TEXT);
        g.drawCenteredString(font, "クリックで選ぶ / Esc で閉じる", width / 2, top + 211, DIM);

        small(g, left + 8, top + 20, "血魔法", !shadow && !hair && !voice, BLOOD, Magic.BLOOD, mouseX, mouseY);
        small(g, left + 95, top + 20, "影魔法", shadow, SHADOW, Magic.SHADOW, mouseX, mouseY);
        small(g, left + 182, top + 20, "髪魔法", hair, 0xD8A860, Magic.HAIR, mouseX, mouseY);
        small(g, left + 269, top + 20, "音魔法", voice, 0x60E0D0, Magic.VOICE, mouseX, mouseY);

        if (voice || hair) {
            Moves.Type[] types = Moves.of(BodyMagicClient.magic);
            int color = hair ? 0xD8A860 : 0x60E0D0;
            int form = Math.floorMod(BodyMagicClient.form, 2);
            tab(g, left + 8, top + 44, types[0].name(), form == 0, color, Net.Choose.KIND, 0, mouseX, mouseY);
            tab(g, right, top + 44, types[1].name(), form == 1, color, Net.Choose.KIND, 1, mouseX, mouseY);
            String[] keys = {"V", "しゃがみ+V", "Z", "X"};
            for (int i = 0; i < 4; i++) {
                Moves.Move move = types[form].moves()[i];
                g.drawString(font, keys[i] + ": " + move.name(), left + 8, top + 72 + i * 28, color);
                g.drawString(font, move.text(), left + 18, top + 84 + i * 28, TEXT);
            }
            return;
        }

        if (shadow) {
            // 左の列が外影、右の列が内影
            g.drawString(font, "外影(影を体の外へ)", left + 8, top + 45, SHADOW);
            g.drawString(font, "共通技: 影の槍(N)", left + 8, top + 56, DIM);
            g.drawString(font, "内影(影を自分に)", right, top + 45, SHADOW);
            g.drawString(font, "共通技: 影にしまう(C)", right, top + 56, DIM);
            int outer = 0, inner = 0;
            for (ShadowStyle style : ShadowStyle.values()) {
                int x = style.inner ? right : left + 8;
                int y = top + 68 + (style.inner ? inner++ : outer++) * 36;
                card(g, x, y, 170, 32, style == BodyMagicClient.style, SHADOW,
                        Net.Choose.STYLE, style.ordinal(), mouseX, mouseY);
                g.drawString(font, style.label, x + 8, y + 5, style == BodyMagicClient.style ? SHADOW : TEXT);
                g.drawString(font, style.summary.substring(3), x + 8, y + 19, DIM);
            }
            return;
        }

        boolean changing = BodyMagicClient.changing;
        int kind = BodyMagicClient.kind;
        tab(g, left + 8, top + 44, "硬血(血を固めて武器に)", !changing, BLOOD, Net.Choose.LINEAGE, 0, mouseX, mouseY);
        tab(g, right, top + 44, "変血(血の性質を変える)", changing, BLOOD, Net.Choose.LINEAGE, 1, mouseX, mouseY);
        tab(g, left + 8, top + 66, changing ? "温度型" : "刃型", kind < 2, BLOOD, Net.Choose.LINEAGE, changing ? 1 : 0, mouseX, mouseY);
        tab(g, right, top + 66, changing ? "爆型" : "銃型", kind >= 2, BLOOD, Net.Choose.LINEAGE, changing ? 3 : 2, mouseX, mouseY);

        if (kind == 2) {
            g.drawString(font, "V: 手を噛んで銃を作る / 左クリック: 血の弾を撃つ", left + 8, top + 94, TEXT);
            g.drawString(font, "しゃがみ+Vで銃を選ぶ / X: 起爆", left + 8, top + 108, TEXT);
            return;
        }
        if (kind == 3) {
            g.drawString(font, "V: 爆血を飛ばして付ける / Z: 爆血だまりを仕掛ける", left + 8, top + 94, TEXT);
            g.drawString(font, "X: 付けた血を全部起爆する", left + 8, top + 108, TEXT);
            return;
        }
        if (changing) {
            g.drawString(font, "温度", left + 8, top + 91, BLOOD);
            boolean cold = BodyMagicClient.cold;
            card(g, left + 8, top + 102, 170, 32, !cold, 0xFFA050, Net.Choose.COLD, 0, mouseX, mouseY);
            g.drawString(font, "熱", left + 16, top + 107, 0xFFA050);
            g.drawString(font, "沸かしてやけどさせる", left + 16, top + 120, TEXT);
            card(g, right, top + 102, 170, 32, cold, 0xA8C8FF, Net.Choose.COLD, 1, mouseX, mouseY);
            g.drawString(font, "冷", right + 8, top + 107, 0xA8C8FF);
            g.drawString(font, "固めて鈍らせる", right + 8, top + 120, TEXT);
            return;
        }

        g.drawString(font, "次に作る刃", left + 8, top + 91, BLOOD);
        var a = BodyMagicClient.arsenal;
        for (Blade b : Blade.values()) {
            if (b.isGun()) continue;
            int x = b.ordinal() % 2 == 0 ? left + 8 : right;
            int y = top + 102 + b.ordinal() / 2 * 34;
            boolean open = (a.unlocked() & 1 << b.ordinal()) != 0;
            boolean now = open && a.selected() == b.ordinal();
            card(g, x, y, 170, 31, now, BLOOD, open ? Net.Choose.BLADE : -1, b.ordinal(), mouseX, mouseY);
            g.drawString(font, b.label, x + 8, y + 5, now ? BLOOD : open ? TEXT : DIM);
            String cost = open ? "血" + b.cost : "未解放";
            g.drawString(font, cost, x + 162 - font.width(cost), y + 5, DIM);
            String detail = open ? "攻撃力" + b.damage + "  " + b.uses + "回で砕ける"
                    : "当て" + Math.min(a.hits(), b.hits) + "/" + b.hits + " 倒し" + Math.min(a.kills(), b.kills) + "/" + b.kills
                    + " 血" + Math.min(a.blood(), b.blood) + "/" + b.blood;
            g.drawString(font, detail, x + 8, y + 18, DIM);
        }
    }

    /** 横に4つ並ぶ、魔法の切り替え */
    private void small(GuiGraphics g, int x, int y, String text, boolean now, int color, int magic, int mx, int my) {
        card(g, x, y, 83, 18, now, color, Net.Choose.MAGIC, magic, mx, my);
        g.drawCenteredString(font, text, x + 41, y + 5, now ? color : DIM);
    }

    /** 横に2つ並ぶ、系統の切り替え */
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
