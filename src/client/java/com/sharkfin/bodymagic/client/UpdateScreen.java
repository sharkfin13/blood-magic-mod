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
    private volatile Step step = Step.ASK;
    private Step drawn;

    UpdateScreen(Screen parent, String current, Updater.Release release) {
        super(Component.literal("体の魔法MODの更新"));
        this.parent = parent;
        this.current = current;
        this.release = release;
    }

    @Override
    protected void init() {
        drawn = step;
        int x = width / 2 - 100;
        int y = height / 2 + 10;
        if (step == Step.ASK) {
            addRenderableWidget(Button.builder(Component.literal("更新する"), b -> download()).bounds(x, y, 200, 20).build());
            addRenderableWidget(Button.builder(Component.literal("あとで"), b -> onClose()).bounds(x, y + 24, 200, 20).build());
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
                Updater.install(release);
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
            case ASK -> "新しいバージョンがあります  " + current + " → " + release.version();
            case LOADING -> "ダウンロード中...";
            case DONE -> "できました。ゲームを閉じて、もう一度開いてください";
            case FAILED -> "更新できませんでした。今のバージョンのまま遊べます";
        };
        ctx.drawCenteredString(font, title, width / 2, height / 2 - 40, 0xFFFFE080);
        ctx.drawCenteredString(font, message, width / 2, height / 2 - 16, 0xFFFFFF80);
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
