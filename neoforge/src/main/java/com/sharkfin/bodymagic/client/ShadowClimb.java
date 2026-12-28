package com.sharkfin.bodymagic.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

/** 影潜りの間、壁や天井も進めるようにする。動きは本人の側で決まる */
final class ShadowClimb {
    private static final double UP = 0.25;
    private static final double ROOF = 0.26;
    private static boolean climbing;

    static void register() {
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Pre event) -> tick());
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        // 潜っている人が走っても、土ぼこりが出ないようにする
        for (Player other : mc.level.players()) {
            if (other instanceof RemotePlayer && BodyMagicClient.hidden(other.getId())) other.setSprinting(false);
        }
        LocalPlayer p = mc.player;
        if (!BodyMagicClient.hidden(p.getId()) || p.getAbilities().flying || p.isPassenger() || p.isInWater()) {
            climbing = false;
            return;
        }
        AABB box = p.getBoundingBox();
        boolean wall = !mc.level.noCollision(p, box.inflate(0.06, -0.05, 0.06));
        boolean roof = !mc.level.noCollision(p, new AABB(box.minX, box.maxY, box.minZ, box.maxX, box.maxY + 0.1, box.maxZ));
        float forward = p.input.forwardImpulse;
        float left = p.input.leftImpulse;
        boolean moving = forward != 0 || left != 0;
        boolean down = p.getXRot() > 35;
        Vec3 v = p.getDeltaMovement();
        if (p.input.shiftKeyDown) {
            // しゃがむと面から離れる。壁はずるずる下りる
            if (wall && !p.onGround()) p.setDeltaMovement(v.x, -0.15, v.z);
            climbing = false;
        } else if (roof && !p.onGround()) {
            double yaw = Math.toRadians(p.getYRot());
            Vec3 go = new Vec3(-Math.sin(yaw) * forward + Math.cos(yaw) * left, 0,
                    Math.cos(yaw) * forward + Math.sin(yaw) * left);
            if (go.lengthSqr() > 1) go = go.normalize();
            go = go.scale(ROOF);
            // 天井の角で下を向いて前に進むと、壁を下りる
            p.setDeltaMovement(go.x, wall && down && forward > 0 ? -UP : 0.08, go.z);
            climbing = true;
        } else if (wall && (moving || !p.onGround())) {
            if (moving && !(p.onGround() && down)) p.setDeltaMovement(v.x, down ? -UP : UP, v.z);
            else if (!p.onGround()) p.setDeltaMovement(0, 0, 0);
            climbing = !p.onGround() || moving;
        } else {
            // 壁の上まで来たら、ひょいと乗り越える
            if (climbing && forward > 0 && !down) p.setDeltaMovement(v.x, 0.32, v.z);
            climbing = false;
        }
    }
}
