package com.sharkfin.bodymagic.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.sharkfin.bodymagic.Net;
import com.sharkfin.bodymagic.blood.Blade;
import com.sharkfin.bodymagic.blood.BloodRegistry;
import com.sharkfin.bodymagic.blood.Gun;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/** 弾の跡と銃口の光。毎フレーム、今見えている銃口の位置から描くので、動いても銃とずれない */
public final class GunTracer {
    private record Shot(Net.Shot data, long start) {
    }

    private static final List<Shot> SHOTS = new ArrayList<>();

    /** 飛んでいるロケット。撃ち出した場所は、最初に描く時の銃口 */
    private static final class Rocket {
        int shooter;
        long start;
        Vec3 from;
        Vec3 to;
    }

    private static final List<Rocket> ROCKETS = new ArrayList<>();

    private static void rockets(RenderLevelStageEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            ROCKETS.clear();
            return;
        }
        if (ROCKETS.isEmpty()) return;
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        long now = mc.level.getGameTime();
        Vec3 camera = event.getCamera().getPosition();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        PoseStack poses = event.getPoseStack();
        ItemStack bright = new ItemStack(BloodRegistry.EDGE.get());
        ItemStack dark = new ItemStack(BloodRegistry.FLUID.get());
        for (var it = ROCKETS.iterator(); it.hasNext(); ) {
            Rocket r = it.next();
            Entity shooter = mc.level.getEntity(r.shooter);
            if (r.from == null) {
                if (shooter == null) continue;
                r.from = muzzle(event, shooter, Blade.ROCKET, false, partial);
            }
            Vec3 way = r.to.subtract(r.from);
            double total = way.length();
            double gone = (now - r.start + partial) * Gun.ROCKET_SPEED;
            if (now < r.start || gone > total + 2) {
                it.remove();
                continue;
            }
            Vec3 dir = way.normalize();
            Vec3 head = r.from.add(dir.scale(Math.min(gone, total)));
            seg(poses, buffers, bright, head.subtract(dir.scale(0.45)).subtract(camera), head.subtract(camera), 0.3);
            seg(poses, buffers, dark, head.subtract(dir.scale(0.8)).subtract(camera),
                    head.subtract(dir.scale(0.45)).subtract(camera), 0.18);
            // 後ろに煙を引く
            if (!mc.isPaused() && mc.level.random.nextInt(3) == 0) {
                Vec3 at = head.subtract(dir.scale(0.9));
                mc.level.addParticle(ParticleTypes.LARGE_SMOKE, at.x, at.y, at.z, 0, 0.01, 0);
            }
        }
        buffers.endBatch();
    }

    public static void add(Net.Shot data) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        if (data.gun() == Blade.ROCKET.ordinal()) {
            if (data.ends().isEmpty()) {
                // 爆発したので、その人の一番古い弾を消す
                for (var it = ROCKETS.iterator(); it.hasNext(); ) {
                    if (it.next().shooter == data.shooter()) {
                        it.remove();
                        break;
                    }
                }
                return;
            }
            Rocket rocket = new Rocket();
            rocket.shooter = data.shooter();
            rocket.to = new Vec3(data.ends().get(0));
            rocket.start = mc.level.getGameTime();
            ROCKETS.add(rocket);
        } else {
            SHOTS.add(new Shot(data, mc.level.getGameTime()));
        }
        GunFx.shot(data);
    }

    static void register() {
        NeoForge.EVENT_BUS.addListener((RenderLevelStageEvent event) -> {
            if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_PARTICLES) {
                draw(event);
                rockets(event);
            }
        });
    }

    /**
     * 一人称で手に持った銃の、銃口の位置(目から見て右, 上, 奥はマイナス)。
     * 手の位置(0.56, -0.52, -0.72) + 表示の位置/16 + 0.55 * モデルの銃口。tools/blade_nf.py を変えたら直す
     */
    static Vec3 firstPerson(Blade gun) {
        return switch (gun) {
            case RIFLE -> new Vec3(0.435, -0.33, -1.75);
            case SHOTGUN -> new Vec3(0.435, -0.313, -1.465);
            case SNIPER -> new Vec3(0.435, -0.337, -1.99);
            case MG -> new Vec3(0.435, -0.394, -1.58);
            case ROCKET -> new Vec3(0.529, -0.414, -1.46);
            default -> new Vec3(0.466, -0.333, -1.054);
        };
    }

    static Vec3 muzzle(RenderLevelStageEvent event, Entity shooter, Blade gun, boolean left, float partial) {
        Minecraft mc = Minecraft.getInstance();
        Camera camera = event.getCamera();
        if (shooter == mc.player && mc.getCameraEntity() == shooter && mc.options.getCameraType().isFirstPerson()) {
            Vec3 look = new Vec3(camera.getLookVector());
            Vec3 up = new Vec3(camera.getUpVector());
            Vec3 right = new Vec3(camera.getLeftVector()).scale(-1);
            // 覗いている間は銃を描かないので、目の少し下から出す
            if (GunClient.aiming()) return camera.getPosition().add(look.scale(1.5)).add(up.scale(-0.12));
            Vec3 at = firstPerson(gun);
            // 手は視野70度で描かれるので、今の視野に合わせて横と縦を広げる
            double wide = 1.0 / event.getProjectionMatrix().m11() / Math.tan(Math.toRadians(35));
            return camera.getPosition().add(right.scale((left ? -at.x : at.x) * wide))
                    .add(up.scale(at.y * wide)).add(look.scale(-at.z));
        }
        // 三人称と他の人: 構えた腕の先
        Vec3 look = shooter.getViewVector(partial);
        float yaw = shooter.getViewYRot(partial) * ((float) Math.PI / 180F);
        Vec3 right = new Vec3(-Math.cos(yaw), 0, -Math.sin(yaw));
        // 腕の向き(mixin/HumanoidModelMixin)に合わせた、右からのずれ・高さ・前への長さ
        double side = switch (gun) {
            case DUAL -> left ? 0.04 : -0.04;
            case GUN, ROCKET -> 0.31;
            default -> 0.16;
        };
        double height = switch (gun) {
            case RIFLE, SHOTGUN -> 1.22;
            case SNIPER, MG -> 1.21;
            case ROCKET -> 1.48;
            case DUAL -> left ? 1.23 : 1.36;
            default -> 1.43;
        };
        double length = switch (gun) {
            case RIFLE -> 1.7;
            case SHOTGUN -> 1.5;
            case SNIPER -> 1.88;
            case MG -> 1.6;
            case ROCKET -> 1.31;
            default -> 0.9;
        };
        if (shooter instanceof LivingEntity living && living.isCrouching()) height -= 0.27;
        return shooter.getPosition(partial).add(0, height, 0).add(right.scale(side)).add(look.scale(length));
    }

    private static void draw(RenderLevelStageEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || SHOTS.isEmpty()) return;
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        long now = mc.level.getGameTime();
        SHOTS.removeIf(s -> now - s.start > 4 || now < s.start);
        Vec3 camera = event.getCamera().getPosition();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        PoseStack poses = event.getPoseStack();
        ItemStack blood = new ItemStack(BloodRegistry.EDGE.get());
        for (Shot shot : SHOTS) {
            Entity shooter = mc.level.getEntity(shot.data.shooter());
            if (shooter == null) continue;
            Blade gun = Blade.values()[shot.data.gun()];
            Vec3 from = muzzle(event, shooter, gun, shot.data.left(), partial);
            float age = now - shot.start + partial;
            double head = Math.min(1, (age + 0.6) / 2.0);
            double tail = Math.max(0, (age - 1) / 3.0);
            double width = switch (gun) {
                case RIFLE -> 0.11;
                case SHOTGUN -> 0.04;
                case DUAL -> 0.055;
                case SNIPER -> 0.15;
                case MG -> 0.045;
                default -> 0.07;
            };
            Vec3 first = null;
            for (Vector3f v : shot.data.ends()) {
                Vec3 way = new Vec3(v).subtract(from);
                if (first == null) first = way.normalize();
                seg(poses, buffers, blood, from.add(way.scale(Math.min(tail, head - 0.05))).subtract(camera),
                        from.add(way.scale(head)).subtract(camera), width);
            }
            if (age < 1.5F && first != null && !(shooter == mc.player && GunClient.aiming())) {
                flash(poses, buffers, blood, from.subtract(camera), first, gun == Blade.SHOTGUN ? 0.14 : 0.09);
            }
        }
        buffers.endBatch();
    }

    /** 銃口から放射状に出る短い光の筋 */
    private static void flash(PoseStack poses, MultiBufferSource buffers, ItemStack blood, Vec3 at, Vec3 forward,
                              double size) {
        Vec3 a = forward.cross(new Vec3(0, 1, 0));
        if (a.lengthSqr() < 0.001) a = new Vec3(1, 0, 0);
        a = a.normalize();
        Vec3 b = a.cross(forward).normalize();
        for (int i = 0; i < 5; i++) {
            double angle = i * Math.PI * 0.4 + 0.5;
            Vec3 out = a.scale(Math.cos(angle)).add(b.scale(Math.sin(angle)));
            seg(poses, buffers, blood, at, at.add(out.scale(size * (i % 2 == 0 ? 1 : 0.6))).add(forward.scale(size * 0.5)),
                    size * 0.2);
        }
        seg(poses, buffers, blood, at, at.add(forward.scale(size * 1.6)), size * 0.3);
    }

    /** aからbまで(カメラから見た位置)の血の筋 */
    static void seg(PoseStack poses, MultiBufferSource buffers, ItemStack blood, Vec3 a, Vec3 b, double width) {
        Minecraft mc = Minecraft.getInstance();
        Vec3 d = b.subtract(a);
        double length = d.length();
        if (length < 0.001) return;
        Vec3 mid = a.add(d.scale(0.5));
        poses.pushPose();
        poses.translate(mid.x, mid.y, mid.z);
        poses.mulPose(new Quaternionf().rotationTo(new Vector3f(0, 0, 1),
                new Vector3f((float) d.x, (float) d.y, (float) d.z).normalize()));
        // 筋の形(blood_tube.obj)は長さ1.24あるので、その分を割って端が銃口より後ろへ出ないようにする
        poses.scale((float) width, (float) width, (float) (length / 1.24));
        mc.getItemRenderer().renderStatic(blood, ItemDisplayContext.NONE, 0xF000F0, OverlayTexture.NO_OVERLAY,
                poses, buffers, mc.level, 0);
        poses.popPose();
    }
}
