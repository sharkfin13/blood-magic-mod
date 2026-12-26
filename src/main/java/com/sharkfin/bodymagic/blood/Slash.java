package com.sharkfin.bodymagic.blood;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/** コンボで振った時に空中を走る血の軌跡 */
public final class Slash {
    private static final List<Slash> ACTIVE = new ArrayList<>();
    /** 振りかぶってから軌跡が出るまでと、消えるまで(tick) */
    private static final int BEGIN = 1;
    /** 1tickごとに見せるコマ。振り切った形を長めに残す */
    private static final int[] TIMELINE = {0, 1, 2, 2, 2, 2, 3, 3, 4, 4};
    private static final int END = BEGIN + TIMELINE.length - 1;

    private final BloodShapes shapes = new BloodShapes();
    private final ServerPlayer player;
    private final int step;
    private final boolean whip;
    private int age;

    private Slash(ServerPlayer player, int step, boolean whip) {
        this.player = player;
        this.step = step;
        this.whip = whip;
    }

    static void start(ServerPlayer p, int step, boolean whip) {
        ACTIVE.add(new Slash(p, step, whip));
    }

    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(server -> ACTIVE.removeIf(s -> !s.tick()));
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            ACTIVE.forEach(s -> s.shapes.clear());
            ACTIVE.clear();
        });
    }

    private static Vector3f vector(Vec3 v) {
        return new Vector3f((float) v.x, (float) v.y, (float) v.z);
    }

    private boolean tick() {
        age++;
        if (age > END || player.isRemoved() || !player.isAlive()) {
            shapes.clear();
            return false;
        }
        if (age < BEGIN) return true;
        ServerLevel level = player.level();
        if (age == BEGIN) {
            level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.PLAYER_ATTACK_SWEEP,
                    SoundSource.PLAYERS, 0.8F, step == 2 ? 0.7F : 1.1F + step * 0.2F);
        }
        double yaw = Math.toRadians(player.getYRot());
        Vec3 forward = player.getLookAngle();
        Vec3 right = new Vec3(-Math.cos(yaw), 0, -Math.sin(yaw));
        Vec3 up = right.cross(forward).normalize();
        Vec3 center = player.getEyePosition().add(up.scale(-0.45));
        double radius = whip ? 2.9 : 1.9;
        // 絵の「右」をどの向きにするか。振り始めはいつも絵の右側
        Vec3 side;
        if (step == 2) { // 振り下ろし: 縦に立てる
            side = up;
            center = center.add(right.scale(0.25));
        } else { // 横振り: 少し斜め。2段目は左右が逆
            side = right.scale(step == 0 ? 1 : -1).scale(Math.cos(0.55)).add(up.scale(Math.sin(0.55)));
        }
        shapes.begin();
        Vec3 normal = side.cross(forward).normalize();
        Quaternionf turn = new Matrix3f(vector(side.scale(-1)), vector(normal), vector(forward))
                .getNormalizedRotation(new Quaternionf());
        // 絵の半径0.86が、ちょうどradiusになる大きさ
        shapes.sheet(level, center, (whip ? BloodItems.LASH : BloodItems.SLASH)[TIMELINE[age - BEGIN]], turn,
                radius / (0.86 * 1.5));
        // 振り下ろしの着地点に血が散る
        if (step == 2) {
            Vec3 flat = new Vec3(forward.x, 0, forward.z).normalize();
            Vec3 spot = player.position().add(flat.scale(radius * 0.8)).add(0, 0.02, 0);
            if (age >= BEGIN + 2) {
                shapes.splat(level, spot, 1.5, 0.7);
                shapes.splat(level, spot.add(flat.scale(0.6)).add(0, 0.002, 0), 0.8, 2.4);
            }
        }
        shapes.end();
        return true;
    }
}
