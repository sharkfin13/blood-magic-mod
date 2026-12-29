package com.sharkfin.bodymagic.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.sharkfin.bodymagic.BodyMagic;
import com.sharkfin.bodymagic.Net;
import com.sharkfin.bodymagic.blood.Blade;
import com.sharkfin.bodymagic.blood.BloodMotion;
import com.sharkfin.bodymagic.blood.BloodRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import com.sharkfin.bodymagic.blood.BloodSounds;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Map;

/** 撃った後の銃の動き(遊底・引き手・先台)と、撃ち切った銃が血に戻って崩れる演出 */
public final class GunFx {
    /** 崩れ終わるまでのtick */
    private static final float BREAK = 18;

    private record Last(Blade gun, long at, boolean broke, int shooter, boolean left) {
    }

    /** 撃った人と左右ごとの、最後の1発 */
    private static final Map<Integer, Last> LAST = new HashMap<>();

    private static int key(int shooter, boolean left) {
        return shooter * 2 + (left ? 1 : 0);
    }

    static void shot(Net.Shot data) {
        Minecraft mc = Minecraft.getInstance();
        LAST.put(key(data.shooter(), data.left()), new Last(Blade.values()[data.gun()], mc.level.getGameTime(),
                data.broke(), data.shooter(), data.left()));
    }

    /** 撃ち切った銃が崩れている途中か。エピックファイトに手の描画を取られないようにする */
    static boolean breaking(int shooter) {
        for (Last l : LAST.values()) {
            if (l.broke && l.shooter == shooter && age(l) < BREAK) return true;
        }
        return false;
    }

    /** 先台や引き手を引いている度合い(0〜1)。三人称の腕の動きに使う */
    public static float pull(int shooter) {
        Last l = LAST.get(key(shooter, false));
        return l == null || l.broke || l.gun != Blade.SHOTGUN && l.gun != Blade.RIFLE && l.gun != Blade.SNIPER ? 0 : slide(l.gun, age(l));
    }

    private static float age(Last last) {
        Minecraft mc = Minecraft.getInstance();
        return mc.level.getGameTime() - last.at + mc.getTimer().getGameTimeDeltaPartialTick(false);
    }

    /** 動く所がどれだけ下がっているか(0, 0.5, 1)。銃の形(_k1, _k2)の切り替えに使う */
    private static float slide(Blade gun, float t) {
        return switch (gun) {
            // 先台と引き手は、撃った少し後に手で引いて戻す
            case SHOTGUN -> t < 3 || t >= 13 ? 0 : t < 5 || t >= 10 ? 0.5F : 1;
            case RIFLE -> t < 5 || t >= 17 ? 0 : t < 7 || t >= 14 ? 0.5F : 1;
            case SNIPER -> t < 8 || t >= 26 ? 0 : t < 11 || t >= 22 ? 0.5F : 1;
            // マシンガンは撃っている間、銃身の束が回る(0, 0.5, 1 を順に)
            case MG -> t < 4 ? (Minecraft.getInstance().level.getGameTime() % 3) * 0.5F : 0;
            // ロケットは撃つと弾頭がなくなり、次の弾が差し込まれる
            case ROCKET -> t < 22 ? 1 : t < 28 ? 0.5F : 0;
            // 拳銃の遊底は撃った瞬間に下がる
            default -> t < 1.6F ? 1 : t < 3 ? 0.5F : 0;
        };
    }

    static void register(IEventBus bus) {
        bus.addListener((FMLClientSetupEvent event) -> event.enqueueWork(() -> {
            for (Blade gun : Blade.values()) {
                if (!gun.isGun()) continue;
                ItemProperties.register(gun.item.get(), ResourceLocation.fromNamespaceAndPath(BodyMagic.ID, "slide"),
                        (stack, level, entity, seed) -> {
                            if (entity == null || level == null) return 0;
                            Last last = LAST.get(key(entity.getId(), isLeft(entity, stack)));
                            return last == null || last.gun != gun ? 0 : slide(gun, age(last));
                        });
            }
        }));
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null) {
                LAST.clear();
                return;
            }
            long now = mc.level.getGameTime();
            LAST.values().removeIf(l -> now - l.at > 40 || now < l.at);
            // 先台と引き手を引く音
            for (Last l : LAST.values()) {
                Entity shooter = mc.level.getEntity(l.shooter);
                if (shooter == null || l.broke) continue;
                long t = now - l.at;
                if (l.gun == Blade.SHOTGUN && (t == 4 || t == 10) || l.gun == Blade.RIFLE && (t == 6 || t == 14)
                        || l.gun == Blade.SNIPER && (t == 10 || t == 22)
                        || l.gun == Blade.ROCKET && t == 22) {
                    mc.level.playLocalSound(shooter.getX(), shooter.getY() + 1, shooter.getZ(),
                            l.gun == Blade.ROCKET ? BloodSounds.ROCKET_LOAD.get()
                                    : t < 10 || t == 10 && l.gun == Blade.SNIPER ? BloodSounds.PULL_BACK.get()
                                    : BloodSounds.PULL_FORWARD.get(),
                            SoundSource.PLAYERS, 0.7F, 1.0F, false);
                }
            }
        });
        NeoForge.EVENT_BUS.addListener(GunFx::firstPerson);
        NeoForge.EVENT_BUS.addListener((RenderLevelStageEvent event) -> {
            if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_PARTICLES) world(event);
        });
    }

    /** 二丁拳銃の左手の銃かどうか */
    private static boolean isLeft(LivingEntity entity, ItemStack stack) {
        ItemStack main = entity.getMainHandItem();
        ItemStack off = entity.getOffhandItem();
        if (stack == off) return true;
        return stack != main && off.is(stack.getItem())
                && (!main.is(stack.getItem()) || off.getDamageValue() == stack.getDamageValue() && main.getDamageValue() != stack.getDamageValue());
    }

    /** 崩れている間の銃の形。前(銃口側)から順になくなる */
    private static ItemStack shape(Blade gun, float t) {
        if (t < 5) return new ItemStack(gun.item.get());
        if (t < 8) return new ItemStack(BloodRegistry.gunPart(gun, BloodMotion.ERUPT + 3));
        if (t < 12) return new ItemStack(BloodRegistry.gunPart(gun, BloodMotion.ERUPT));
        return ItemStack.EMPTY;
    }

    private static void firstPerson(RenderHandEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        boolean left = event.getHand() == InteractionHand.OFF_HAND;
        Last last = LAST.get(key(mc.player.getId(), left));
        if (last == null || !last.broke || !event.getItemStack().isEmpty() && Blade.of(event.getItemStack()) != last.gun) return;
        float t = age(last);
        if (t >= BREAK) return;
        event.setCanceled(true);
        HumanoidArm arm = left ? mc.player.getMainArm().getOpposite() : mc.player.getMainArm();
        int side = arm == HumanoidArm.RIGHT ? 1 : -1;
        PoseStack pose = event.getPoseStack();
        ItemStack gun = shape(last.gun, t);
        double fall = Math.max(0, t - 6);
        if (!gun.isEmpty()) {
            pose.pushPose();
            double shake = 0.012 * Math.min(1, t / 3);
            pose.translate(side * 0.56 + Math.sin(t * 7) * shake, -0.52 + Math.cos(t * 9) * shake - fall * fall * 0.0025, -0.72);
            mc.getItemRenderer().renderStatic(mc.player, gun, side > 0 ? ItemDisplayContext.FIRST_PERSON_RIGHT_HAND
                    : ItemDisplayContext.FIRST_PERSON_LEFT_HAND, side < 0, pose, event.getMultiBufferSource(), mc.level,
                    event.getPackedLight(), OverlayTexture.NO_OVERLAY, mc.player.getId());
            pose.popPose();
        }
        Vec3 muzzle = GunTracer.firstPerson(last.gun);
        double length = switch (last.gun) {
            case RIFLE -> 1.1;
            case SHOTGUN -> 0.85;
            case SNIPER -> 1.3;
            case MG, ROCKET -> 0.9;
            default -> 0.45;
        };
        pour(pose, event.getMultiBufferSource(), t, new Vec3(side * muzzle.x, muzzle.y, muzzle.z),
                new Vec3(0, 0, length), 0.0035, 0.028);
    }

    private static void world(RenderLevelStageEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 camera = event.getCamera().getPosition();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        PoseStack pose = event.getPoseStack();
        boolean drawn = false;
        for (Last last : LAST.values()) {
            if (!last.broke) continue;
            Entity shooter = mc.level.getEntity(last.shooter);
            float t = age(last);
            // 自分の一人称の分は手の描画で出す
            if (shooter == null || t >= BREAK
                    || shooter == mc.player && mc.getCameraEntity() == shooter && mc.options.getCameraType().isFirstPerson()) continue;
            Vec3 muzzle = GunTracer.muzzle(event, shooter, last.gun, last.left, partial);
            Vec3 look = shooter.getViewVector(partial);
            double length = switch (last.gun) {
                case RIFLE -> 1.3;
                case SHOTGUN -> 1.0;
                case SNIPER -> 1.6;
                case MG, ROCKET -> 1.1;
                default -> 0.6;
            };
            double fall = Math.max(0, t - 6);
            ItemStack gun = shape(last.gun, t);
            if (!gun.isEmpty()) {
                Vec3 at = muzzle.subtract(look.scale(length * 0.55)).add(0, -fall * fall * 0.008, 0).subtract(camera);
                Vec3 top = look.cross(new Vec3(0, 1, 0)).cross(look).normalize();
                Vector3f x = new Vector3f((float) top.x, (float) top.y, (float) top.z);
                Vector3f y = new Vector3f((float) look.x, (float) look.y, (float) look.z);
                pose.pushPose();
                pose.translate(at.x, at.y, at.z);
                pose.mulPose(new Quaternionf().setFromNormalized(new Matrix3f(x, y, new Vector3f(x).cross(y))));
                pose.scale(0.62F, 0.62F, 0.62F);
                mc.getItemRenderer().renderStatic(gun, ItemDisplayContext.NONE, 0xF000F0, OverlayTexture.NO_OVERLAY,
                        pose, buffers, mc.level, 0);
                pose.popPose();
            }
            pour(pose, buffers, t, muzzle.subtract(camera), look.scale(-length), 0.011, 0.07);
            drawn = true;
        }
        if (drawn) buffers.endBatch();
    }

    /** 銃口の方から順に、血の筋になって流れ落ちる */
    private static void pour(PoseStack pose, MultiBufferSource buffers, float t, Vec3 muzzle, Vec3 back,
                             double gravity, double width) {
        ItemStack bright = new ItemStack(BloodRegistry.EDGE.get());
        ItemStack dark = new ItemStack(BloodRegistry.FLUID.get());
        Vec3 across = back.cross(new Vec3(0, 1, 0)).normalize();
        // 太さ・間隔・落ち始めをばらばらにした、下へ行くほど太い血の筋
        for (int i = 0; i < 8; i++) {
            double one = random(i, 1);
            double two = random(i, 2);
            double along = (i + 0.8 * one) / 8.0;
            double dt = t - 2.5 - along * 6 - two * 2;
            if (dt <= 0) continue;
            Vec3 start = muzzle.add(back.scale(along)).add(across.scale((two - 0.5) * width * 3));
            // 上の端は遅れて落ちるので、筋が伸びてから離れる
            double top = gravity * Math.pow(Math.max(0, dt - 2 - 3 * one), 2);
            double bottom = gravity * dt * dt * (0.7 + 0.6 * one) + gravity * dt * 3;
            double thick = width * (0.45 + 0.6 * two) * Math.max(0.3, 1 - dt / 14);
            ItemStack blood = i % 3 == 0 ? bright : dark;
            double length = Math.max(0, bottom - top);
            for (int n = 0; n < 3; n++) {
                GunTracer.seg(pose, buffers, blood, start.add(0, -top - length * n / 3.0, 0),
                        start.add(0, -top - length * (n + 1) / 3.0, 0), thick * (0.35 + 0.33 * n));
            }
        }
    }

    /** 0から1の、いつも同じばらつき */
    private static double random(int i, int salt) {
        double v = Math.sin(i * 12.9898 + salt * 78.233) * 43758.5453;
        return v - Math.floor(v);
    }
}
