package com.sharkfin.bodymagic.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.sharkfin.bodymagic.Net;
import com.sharkfin.bodymagic.blood.Blade;
import com.sharkfin.bodymagic.blood.Gun;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.CalculatePlayerTurnEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;

/** 血の銃: 左クリックで撃つ。撃つと画面と銃が跳ねる */
public final class GunClient {
    private static long shotAt = -100;
    private static Blade shotGun = Blade.GUN;
    private static boolean shotLeft;
    /** 跳ね上がった分のうち、まだ戻していない角度 */
    private static float lifted;

    /** ライフルかスナイパーを持って右クリックを押している間、一人称ならスコープを覗く */
    public static boolean aiming() {
        Minecraft mc = Minecraft.getInstance();
        return mc.player != null && mc.screen == null && mc.options.keyUse.isDown()
                && mc.options.getCameraType().isFirstPerson() && (Gun.held(mc.player) == Blade.RIFLE || Gun.held(mc.player) == Blade.SNIPER);
    }

    /** 覗いている間の画面。丸の外は黒く、中に照準の線 */
    private static void scope(GuiGraphics g) {
        int w = g.guiWidth();
        int h = g.guiHeight();
        int cx = w / 2;
        int cy = h / 2;
        int r = (int) (h * 0.46);
        for (int y = 0; y < h; y++) {
            int dy = y - cy;
            int half = Math.abs(dy) < r ? (int) Math.sqrt((double) r * r - (double) dy * dy) : 0;
            g.fill(0, y, cx - half, y + 1, 0xFF000000);
            g.fill(cx + half, y, w, y + 1, 0xFF000000);
            // 丸のふち
            if (half > 0) {
                g.fill(cx - half, y, cx - half + 2, y + 1, 0xFF5A0810);
                g.fill(cx + half - 2, y, cx + half, y + 1, 0xFF5A0810);
            }
        }
        int line = 0xC0E01830;
        g.fill(cx - r, cy, cx - 6, cy + 1, line);
        g.fill(cx + 7, cy, cx + r, cy + 1, line);
        g.fill(cx, cy + 7, cx + 1, cy + r, line);
        g.fill(cx, cy - r, cx + 1, cy - 6, line);
    }

    static boolean holding(Player player) {
        return Gun.held(player) != null;
    }

    private static float power(Blade gun) {
        return switch (gun) {
            case RIFLE -> 2.2F;
            case SHOTGUN -> 2.8F;
            case DUAL -> 0.7F;
            case SNIPER -> 3.2F;
            case MG -> 0.35F;
            case ROCKET -> 2.6F;
            default -> 1F;
        };
    }

    static void register(IEventBus bus) {
        bus.addListener((RegisterClientExtensionsEvent event) -> {
            for (Blade gun : Blade.values()) {
                if (!gun.isGun()) continue;
                event.registerItem(new IClientItemExtensions() {
                    @Override
                    public boolean applyForgeHandTransform(PoseStack pose, LocalPlayer player, HumanoidArm arm,
                                                           ItemStack stack, float partial, float equip, float swing) {
                        recoil(pose, player, arm, partial);
                        return false; // このあと普通の持ち方をする
                    }
                }, gun.item.get());
            }
        });
        GunTracer.register();
        GunFx.register(bus);
        NeoForge.EVENT_BUS.addListener((ViewportEvent.ComputeFov event) -> {
            if (event.usedConfiguredFov() && aiming()) event.setFOV(event.getFOV() * (Gun.held(Minecraft.getInstance().player) == Blade.SNIPER ? 0.12 : 0.25));
        });
        // 覗いている間は、狙いやすいように視点をゆっくり動かす
        NeoForge.EVENT_BUS.addListener((CalculatePlayerTurnEvent event) -> {
            if (aiming()) event.setMouseSensitivity(((event.getMouseSensitivity() * 0.6 + 0.2) * 0.63 - 0.2) / 0.6);
        });
        NeoForge.EVENT_BUS.addListener((RenderHandEvent event) -> {
            if (aiming()) event.setCanceled(true);
        });
        NeoForge.EVENT_BUS.addListener((RenderGuiEvent.Pre event) -> {
            if (aiming()) scope(event.getGuiGraphics());
        });
        NeoForge.EVENT_BUS.addListener((InputEvent.InteractionKeyMappingTriggered event) -> {
            Minecraft mc = Minecraft.getInstance();
            if (!event.isAttack() || mc.player == null || !holding(mc.player)) return;
            // 殴る代わりに撃つ(地面も掘らない)
            event.setCanceled(true);
            event.setSwingHand(false);
            shoot(mc.player);
        });
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) -> {
            LocalPlayer player = Minecraft.getInstance().player;
            Minecraft mc = Minecraft.getInstance();
            // マシンガンは押している間撃ち続ける
            if (player != null && mc.screen == null && mc.options.keyAttack.isDown() && Gun.held(player) == Blade.MG) {
                shoot(player);
            }
            if (player == null || lifted < 0.01F) return;
            // 跳ねた分を少しずつ戻す
            float back = lifted * 0.3F;
            player.setXRot(player.getXRot() + back);
            lifted -= back;
        });
    }

    private static void shoot(LocalPlayer player) {
        Blade gun = Gun.held(player);
        long now = player.level().getGameTime();
        if (now >= shotAt && now - shotAt < Gun.wait(shotGun)) return;
        shotAt = now;
        shotGun = gun;
        shotLeft = gun == Blade.DUAL && Blade.of(player.getOffhandItem()) == Blade.DUAL
                && (!shotLeft || player.getMainHandItem().isEmpty());
        PacketDistributor.sendToServer(new Net.Fire(0));
        float kick = 1.6F * power(gun);
        player.setXRot(player.getXRot() - kick);
        lifted += kick * 0.75F;
    }

    /** from から to の間だけ 0 → 1 → 0 と動く */
    private static float bump(float t, float from, float to) {
        return t <= from || t >= to ? 0 : (float) Math.sin(Math.PI * (t - from) / (to - from));
    }

    private static void recoil(PoseStack pose, LocalPlayer player, HumanoidArm arm, float partial) {
        if (shotGun == Blade.DUAL && (arm != player.getMainArm()) != shotLeft) return;
        float age = player.level().getGameTime() - shotAt + partial;
        float side = arm == HumanoidArm.RIGHT ? 1 : -1;
        // 散弾銃の先台とライフルの引き手を引く間は、銃を手前に寄せて傾ける
        float pull = shotGun == Blade.SHOTGUN ? bump(age, 3, 13) : shotGun == Blade.RIFLE ? bump(age, 5, 17)
                : shotGun == Blade.SNIPER ? bump(age, 8, 26) : 0;
        if (pull > 0) {
            pose.translate(0.56F * side - 0.04F * side * pull, -0.52F - 0.03F * pull, -0.72F + 0.13F * pull);
            pose.mulPose(Axis.ZP.rotationDegrees(22F * side * pull));
            pose.translate(-0.56F * side, 0.52F, 0.72F);
        }
        float length = 3F + 2F * power(shotGun);
        if (age < 0 || age >= length) return;
        float k = (1 - age / length) * (1 - age / length) * power(shotGun);
        // 後ろへ下がって、握りを中心に銃口が跳ね上がる
        pose.translate(0.56F * side, -0.52F + 0.02F * k, -0.72F + 0.09F * k);
        pose.mulPose(Axis.XP.rotationDegrees(9F * k));
        pose.translate(-0.56F * side, 0.52F, 0.72F);
    }
}
