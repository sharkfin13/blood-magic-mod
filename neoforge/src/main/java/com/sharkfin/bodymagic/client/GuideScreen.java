package com.sharkfin.bodymagic.client;

import com.sharkfin.bodymagic.Magic;
import com.sharkfin.bodymagic.blood.Blade;
import com.sharkfin.bodymagic.shadow.ShadowStyle;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Hキーで開く手引き。使い方と、刃の解放の進み具合 */
public final class GuideScreen extends Screen {
    private static final int BLOOD = 0xFF6070;
    private static final int SHADOW = 0xB490F0;
    private static final int TEXT = 0xD8CCB0;
    private static final int DIM = 0x8A8494;

    GuideScreen() {
        super(Component.literal("体の魔法の手引き"));
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if (BodyMagicClient.GUIDE.matches(key, scan)) {
            onClose();
            return true;
        }
        return super.keyPressed(key, scan, modifiers);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        super.render(g, mouseX, mouseY, partial);
        int left = width / 2 - 205;
        int top = Math.max(4, height / 2 - 112);
        g.fill(left, top, left + 410, top + 224, 0xE8100C16);
        g.renderOutline(left, top, 410, 224, 0xFF5C3496);
        g.drawCenteredString(font, title, width / 2, top + 7, TEXT);
        g.drawCenteredString(font, "Bで切り替えの画面(血と影は、切り替えの石でも入れ替わる)", width / 2, top + 19, DIM);

        int x = left + 10;
        int y = top + 36;
        // 今使っている魔法の説明だけを出す
        if (BodyMagicClient.magic == Magic.SHADOW) {
            g.drawString(font, "影魔法(影は貸すだけ。技が終われば戻る)", x, y, SHADOW);
            String[] shadow = {
                    "V: 狙った相手を縛る / 呼び戻す   Z: 影分身が戦う",
                    "分身を右クリック: 影を纏って強くなる",
                    "N: 影の槍。暗い所では地面を走って何本も突き上げる",
                    "X: 影潜り(暗い所で影が全部の時)",
                    "潜ると壁と天井も進める(下向きで下り、しゃがむと離れる)",
                    "潜ったまま殴ると不意打ちで重い一撃",
                    "C: 手の武器を影にしまう(3つまで)。素手で取り出す",
                    "明るさが線より右なら縛りも分身も1つ",
                    "明るいほど影ゲージの上限が下がる",
                    "松明の近くを通ると影がちぎれる。暗い所で戻る"};
            for (int i = 0; i < shadow.length; i++) g.drawString(font, shadow[i], x, y + 13 + i * 10, TEXT);
            int row = y + 13 + shadow.length * 10 + 6;
            g.drawString(font, "型(Bの画面で選ぶ)", x, row, SHADOW);
            for (ShadowStyle style : ShadowStyle.values()) {
                row += 11;
                boolean now = style == BodyMagicClient.style;
                g.drawString(font, style.label, x, row, now ? SHADOW : DIM);
                g.drawString(font, style.summary, x + 48, row, now ? TEXT : DIM);
            }
            return;
        }
        if (BodyMagicClient.changing) {
            g.drawString(font, "血魔法・変血(血の性質を変える)", x, y, BLOOD);
            String[] change = {
                    "温度型",
                    "B: 切り替えの画面で熱と冷を選ぶ",
                    "V: 熱血・冷血を狙った敵に飛ばす",
                    "熱: 血が沸いて、やけどし続ける",
                    "冷: 血が結晶になって、動きが鈍る",
                    "温度差: 冷えた敵を熱する(逆も)と大ダメージ",
                    "Z: 地面に熱い・冷たい血だまりを仕掛ける",
                    "X: 敵に付いた血を、今の温度に一気に変える",
                    "",
                    "硬血(血を固めて武器にする)へはBの画面で戻る",
                    "血は時間で回復。少ないと貧血"};
            for (int i = 0; i < change.length; i++) g.drawString(font, change[i], x, y + 13 + i * 11, TEXT);
            return;
        }
        g.drawString(font, "血魔法・硬血(血を固める)  Bの画面で変血へ", x, y, BLOOD);
        String[] blood = {
                "V: 手を噛んで刃を作る / しまう",
                "B: 切り替えの画面で次に作る刃を選ぶ",
                "Z: 地面に血の罠を仕掛ける",
                "X: 斬って付けた血を起爆する",
                "血は時間で回復。少ないと貧血",
                "空き瓶があると倒した時に血がたまる"};
        for (int i = 0; i < blood.length; i++) g.drawString(font, blood[i], x, y + 13 + i * 11, TEXT);

        var a = BodyMagicClient.arsenal;
        int row = top + 122;
        g.drawString(font, "刃の解放(当てた回数・倒した数・使った血の3つ全部)", x, row, BLOOD);
        Blade[] all = Blade.values();
        for (int i = 0; i < all.length; i++) {
            Blade b = all[i];
            int ly = row + 14 + i * 14;
            boolean open = (a.unlocked() & 1 << i) != 0;
            g.drawString(font, b.label, x, ly, open ? TEXT : DIM);
            if (open) {
                g.drawString(font, a.selected() == i ? "使える(選択中)" : "使える", x + 80, ly, a.selected() == i ? BLOOD : DIM);
                continue;
            }
            bar(g, x + 80, ly, "当て", a.hits(), b.hits);
            bar(g, x + 182, ly, "倒し", a.kills(), b.kills);
            bar(g, x + 284, ly, "血", a.blood(), b.blood);
        }
    }

    private void bar(GuiGraphics g, int x, int y, String name, int now, int need) {
        g.drawString(font, name, x, y, DIM);
        int from = x + 22;
        g.fill(from, y + 1, from + 34, y + 7, 0xFF2A1014);
        g.fill(from, y + 1, from + (need == 0 ? 34 : Math.min(34, now * 34 / need)), y + 7, 0xFFC0182C);
        g.drawString(font, Math.min(now, need) + "/" + need, from + 38, y, DIM);
    }
}
