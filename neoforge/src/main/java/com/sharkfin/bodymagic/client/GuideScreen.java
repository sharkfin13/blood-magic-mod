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
        g.drawCenteredString(font, "能力は、ワールドに初めて入った時に1つだけ決まる", width / 2, top + 19, DIM);

        int x = left + 10;
        int y = top + 36;
        // 今使っている魔法の説明だけを出す
        if (BodyMagicClient.magic == Magic.SHADOW) {
            g.drawString(font, "影魔法(影は貸すだけ。解除すれば戻る)", x, y, SHADOW);
            ShadowStyle own = BodyMagicClient.style;
            g.drawString(font, "あなたの型: " + own.side() + "・" + own.label, x, y + 16, SHADOW);
            String[] mine = switch (own) {
                case BIND -> new String[]{"V: 狙った相手を縛る。相手がいない所でVで解除", "縛った相手は締め上げて傷つける",
                        "影が松明などの光を通るとちぎれる"};
                case NINJA -> new String[]{"V: 分身を出す。もう一度で戻す", "暗い所では2体、明るい所では1体",
                        "分身が強い光に入ると消える"};
                case ASSASSIN -> new String[]{"V: 影に潜る。もう一度で出る(暗い所で影が全部の時)", "壁と天井も進める。潜ったまま殴ると4倍",
                        "足元が明るくなると解除される"};
                case BEAST -> new String[]{"V: 影を纏う。もう一度で解除", "力と速さが大きく上がる", "強い光のそばに行くと解ける"};
                case EATER -> new String[]{"V: 影の口を開く。もう一度で閉じる", "近くの敵に食いつき、弱った敵は飲み込む。矢も喰う",
                        "強い光を浴びると口が閉じる"};
            };
            String[] common = own.inner
                    ? new String[]{"内影の共通技", "C: 手の武器を影にしまう(3つまで)。素手で取り出す"}
                    : new String[]{"外影の共通技", "N: 影の槍。暗い所では何本も突き上げる"};
            for (int i = 0; i < mine.length; i++) g.drawString(font, mine[i], x, y + 29 + i * 11, TEXT);
            for (int i = 0; i < common.length; i++) g.drawString(font, common[i], x, y + 70 + i * 11, i == 0 ? SHADOW : TEXT);
            g.drawString(font, "技に時間切れはない。明るいほど影ゲージの上限が下がる", x, y + 100, DIM);
            return;
        }

        if (BodyMagicClient.magic == Magic.VOICE) {
            g.drawString(font, "音魔法(自分の体から出る音を使う)", x, y, 0x60E0D0);
            String[] lines = {
                    "V: 手拍子。前に衝撃の波を飛ばして押し返す(両手を空ける)",
                    "Z: 指鳴らし。離れた相手を一瞬止める(利き手を空ける)",
                    "手の技は続けて出すと、手がしびれて少し使えなくなる",
                    "しゃがみ+V: 大声。まわりを吹き飛ばして鈍らせる(喉35)",
                    "X: 舌打ち。響きでまわりの生き物を光らせる(喉10)",
                    "喉は時間で戻る。水の入った瓶を飲むと30戻る",
                    "喉を使い切ると声がかれる。30まで戻るまで声は出ない",
                    "水の中では音が出せない"};
            for (int i = 0; i < lines.length; i++) g.drawString(font, lines[i], x, y + 15 + i * 12, TEXT);
            return;
        }
        if (BodyMagicClient.magic == Magic.HAIR) {
            int color = 0xD8A860;
            g.drawString(font, "髪魔法(髪の量が使える分。大技はない)", x, y, color);
            String[] lines = {
                    "V: 狙った相手を髪で縛る。もう一度で解く(解けば髪は戻る)",
                    "縛れるのは6秒。過ぎると髪が切れて戻らない",
                    "しゃがみ+V: 髪の鞭で前を払う",
                    "Z: 髪の針を5本飛ばす",
                    "X: 髪を編んだ盾を出す / 戻す。正面の攻撃を防ぐと髪が減る",
                    "減った髪は時間で伸びる(盾を出している間は伸びない)",
                    "弱点は火。燃えると髪が焼けて、縛りも切れる"};
            for (int i = 0; i < lines.length; i++) g.drawString(font, lines[i], x, y + 15 + i * 12, TEXT);
            return;
        }

        if (BodyMagicClient.kind >= 2) {
            boolean gun = BodyMagicClient.kind == 2;
            g.drawString(font, gun ? "血魔法・硬血(銃)" : "血魔法・変血(爆)", x, y, BLOOD);
            String[] lines = gun
                    ? new String[]{"V: 手を噛んで銃を作る / しまう", "左クリック: 血の弾を撃つ。頭に当てると2倍", "しゃがみ+V: 次に作る銃を選ぶ(7種類)",
                    "右クリックで覗く(ライフル・スナイパー)。連射は押しっぱなし", "X: 撃ち込んだ血を起爆する", "血は時間で回復。少ないと貧血"}
                    : new String[]{"V: 爆血を飛ばして、敵や地面に付ける", "付けただけでは爆発しない", "Z: 地面に大きい爆血だまりを仕掛ける",
                    "X: 付けた血を全部起爆する(地形は壊れない)", "血は時間で回復。少ないと貧血"};
            for (int i = 0; i < lines.length; i++) g.drawString(font, lines[i], x, y + 13 + i * 11, TEXT);
            return;
        }
        if (BodyMagicClient.changing) {
            g.drawString(font, "血魔法・変血(血の性質を変える)", x, y, BLOOD);
            String[] change = {
                    "温度型",
                    "しゃがみ+V: 熱と冷を切り替える",
                    "V: 熱血・冷血を狙った敵に飛ばす",
                    "熱: 血が沸いて、やけどし続ける",
                    "冷: 血が結晶になって、動きが鈍る",
                    "温度差: 冷えた敵を熱する(逆も)と大ダメージ",
                    "Z: 地面に熱い・冷たい血だまりを仕掛ける",
                    "X: 敵に付いた血を、今の温度に一気に変える",
                    "血は時間で回復。少ないと貧血"};
            for (int i = 0; i < change.length; i++) g.drawString(font, change[i], x, y + 13 + i * 11, TEXT);
            return;
        }
        g.drawString(font, "血魔法・硬血(血を固めて刃を作る)", x, y, BLOOD);
        String[] blood = {
                "V: 手を噛んで刃を作る / しまう",
                "しゃがみ+V: 次に作る刃を選ぶ",
                "X: 斬って付けた血を起爆する",
                "血は時間で回復。少ないと貧血",
                "空き瓶があると倒した時に血がたまる"};
        for (int i = 0; i < blood.length; i++) g.drawString(font, blood[i], x, y + 13 + i * 11, TEXT);

        var a = BodyMagicClient.arsenal;
        int row = top + 122;
        g.drawString(font, "刃の解放(当てた回数・倒した数・使った血の3つ全部)", x, row, BLOOD);
        Blade[] all = Blade.values();
        for (int i = 0; i < all.length; i++) {
            if (all[i].isGun()) continue;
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
