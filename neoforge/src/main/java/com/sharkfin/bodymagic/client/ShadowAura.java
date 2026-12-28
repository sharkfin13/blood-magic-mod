package com.sharkfin.bodymagic.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.sharkfin.bodymagic.Magic;
import com.sharkfin.bodymagic.Net;
import com.sharkfin.bodymagic.shadow.ShadowCloneEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;

/** 分身の右クリックと、纏った影の見た目 */
final class ShadowAura {
    static void register() {
        NeoForge.EVENT_BUS.addListener((InputEvent.InteractionKeyMappingTriggered event) -> {
            if (!event.isUseItem()) return;
            Entity clone = aimed(Minecraft.getInstance());
            if (clone == null) return;
            PacketDistributor.sendToServer(new Net.Power(2, clone.getId()));
            event.setSwingHand(false);
            event.setCanceled(true);
        });
        NeoForge.EVENT_BUS.addListener((RenderLevelStageEvent event) -> {
            if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_PARTICLES) draw(event);
        });
    }

    /** 狙っている分身。動き回るので、当たりは大きめにする */
    static Entity aimed(Minecraft mc) {
        if (mc.level == null || mc.player == null || BodyMagicClient.magic != Magic.SHADOW) return null;
        Vec3 eye = mc.player.getEyePosition();
        Vec3 end = eye.add(mc.player.getLookAngle().scale(10));
        var wall = mc.level.clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, mc.player));
        if (wall.getType() != HitResult.Type.MISS) end = wall.getLocation();
        for (Entity e : mc.level.entitiesForRendering()) {
            if (e instanceof ShadowCloneEntity && e.getBoundingBox().inflate(0.8).clip(eye, end).isPresent()) return e;
        }
        return null;
    }

    /** 体のまわりを、黒い帯がらせんを描いて昇る */
    private static void draw(RenderLevelStageEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || BodyMagicClient.AURAS.isEmpty()) return;
        long now = System.currentTimeMillis();
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 camera = event.getCamera().getPosition();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        VertexConsumer out = buffers.getBuffer(RenderType.debugQuads());
        PoseStack poses = event.getPoseStack();
        for (var entry : BodyMagicClient.AURAS.entrySet()) {
            Entity e = mc.level.getEntity(entry.getKey());
            if (e == null || entry.getValue() < now || BodyMagicClient.hidden(e.getId())) continue;
            // 自分の視点では、目の前をふさがないように腰より下だけ出す
            boolean own = e == mc.player && mc.options.getCameraType().isFirstPerson();
            double top = own ? 0.9 : e.getBbHeight() * 0.92;
            Vec3 at = e.getPosition(partial).subtract(camera);
            poses.pushPose();
            poses.translate(at.x, at.y, at.z);
            double time = (now % 100000) / 1000.0;
            for (int ribbon = 0; ribbon < 4; ribbon++) {
                double start = (time * 0.7 + ribbon * 0.25) % 1.0;
                ribbon(out, poses.last(), time * 4 + ribbon * Math.PI / 2, start, top);
            }
            poses.popPose();
        }
        buffers.endBatch(RenderType.debugQuads());
    }

    private static void ribbon(VertexConsumer out, PoseStack.Pose pose, double angle, double start, double top) {
        int n = 18;
        for (int i = 0; i < n; i++) {
            float[] a = point(angle, start, i / (double) n, top);
            float[] b = point(angle, start, (i + 1) / (double) n, top);
            // 黒い帯と、上のふちの紫
            quad(out, pose, a, b, 0, a[3], b[3], 8, 5, 14, 215);
            quad(out, pose, a, b, 1, 0.018F, 0.018F, 160, 110, 240, 235);
        }
    }

    /** x, y, z, その場所の帯の幅 */
    private static float[] point(double angle, double start, double k, double top) {
        double h = (start + k * 0.55) % 1.0;
        double turn = angle - k * 4.2;
        double radius = 0.46 + 0.07 * Math.sin(k * 9 + angle);
        float width = (float) (0.15 * Math.sin(Math.PI * k) * Math.sin(Math.PI * h));
        return new float[]{(float) (Math.cos(turn) * radius), (float) (h * top + 0.04), (float) (Math.sin(turn) * radius), width};
    }

    private static void quad(VertexConsumer out, PoseStack.Pose pose, float[] a, float[] b, int edge,
                             float wa, float wb, int red, int green, int blue, int alpha) {
        // 帯の上下が入れ替わる所(高さが一周する所)はつながない
        if (Math.abs(a[1] - b[1]) > 0.5F) return;
        float ya = edge == 0 ? a[1] : a[1] + a[3];
        float yb = edge == 0 ? b[1] : b[1] + b[3];
        if (edge == 1 && a[3] < 0.01F && b[3] < 0.01F) return;
        out.addVertex(pose, a[0], ya, a[2]).setColor(red, green, blue, alpha);
        out.addVertex(pose, b[0], yb, b[2]).setColor(red, green, blue, alpha);
        out.addVertex(pose, b[0], yb + wb, b[2]).setColor(red, green, blue, alpha);
        out.addVertex(pose, a[0], ya + wa, a[2]).setColor(red, green, blue, alpha);
    }
}
