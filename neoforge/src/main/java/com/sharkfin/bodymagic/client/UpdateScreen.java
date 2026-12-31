package com.sharkfin.bodymagic.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;

/** 「新しいバージョンがあります」の画面 */
final class UpdateScreen extends Screen {
    private enum Step {ASK, LOADING, DONE, FAILED}

    private final Screen parent;
    private final String current;
    private final Updater.Release release;
    private boolean wom;
    private volatile Step step = Step.ASK;
    private volatile boolean womFailed;
    private Step drawn;

    UpdateScreen(Screen parent, String current, Updater.Release release, boolean wom) {
        super(Component.literal("体の魔法MODの更新"));
        this.parent = parent;
        this.current = current;
        this.release = release; // 新しい版がなく、WoMだけ入れる時は null
        this.wom = wom;
    }

    @Override
    protected void init() {
        drawn = step;
        int x = width / 2 - 100;
        int y = height / 2 + 10;
        if (step == Step.ASK) {
            addRenderableWidget(Button.builder(Component.literal(release != null ? "更新する" : "入れる"), b -> download()).bounds(x, y, 200, 20).build());
            addRenderableWidget(Button.builder(Component.literal("あとで"), b -> onClose()).bounds(x, y + 24, 200, 20).build());
            if (wom) {
                addRenderableWidget(Button.builder(Component.literal("WoMはいらない"), b -> {
                    WomInstall.decline();
                    wom = false;
                    if (release == null) onClose();
                    else rebuildWidgets();
                }).bounds(x, y + 48, 200, 20).build());
            }
        } else if (step == Step.DONE) {
            addRenderableWidget(Button.builder(Component.literal("ゲームを閉じる"), b -> minecraft.stop()).bounds(x, y, 200, 20).build());
        } else if (step == Step.FAILED) {
            addRenderableWidget(Button.builder(Component.literal("戻る"), b -> onClose()).bounds(x, y, 200, 20).build());
        }
    }

    private void download() {
        step = Step.LOADING;
        Updater.start(() -> {
            try {
                if (wom) {
                    try {
                        WomInstall.install();
                    } catch (Exception e) {
                        if (release == null) throw e;
                        womFailed = true; // 本体の更新は続ける
                    }
                }
                if (release != null) Updater.install(release);
                step = Step.DONE;
            } catch (Exception e) {
                step = Step.FAILED;
            }
        });
    }

    @Override
    public void tick() {
        if (drawn != step) rebuildWidgets();
    }

    @Override
    public void render(GuiGraphics ctx, int mouseX, int mouseY, float delta) {
        super.render(ctx, mouseX, mouseY, delta);
        String message = switch (step) {
            case ASK -> release != null ? "新しいバージョンがあります  " + current + " → " + release.version()
                    : "Weapons of Miracles を入れると、刀や大刀の攻撃の動きが変わります";
            case LOADING -> "ダウンロード中...";
            case DONE -> womFailed ? "更新しました(WoMは入れられませんでした)。ゲームを開き直してください"
                    : "できました。ゲームを閉じて、もう一度開いてください";
            case FAILED -> "ダウンロードできませんでした。今のバージョンのまま遊べます";
        };
        ctx.drawCenteredString(font, title, width / 2, height / 2 - 40, 0xFFFFE080);
        ctx.drawCenteredString(font, message, width / 2, height / 2 - 24, 0xFFFFFF80);
        if (wom && step == Step.ASK) {
            ctx.drawCenteredString(font, "Weapons of Miracles(約21MB)を公式の配布元 Modrinth から入れます", width / 2, height / 2 - 12, 0xFFFFE080);
            ctx.drawCenteredString(font, "マルチで遊ぶ時は、サーバーと全員に必要です", width / 2, height / 2, 0xFFFFC060);
        }
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return step == Step.ASK || step == Step.FAILED;
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }
}
