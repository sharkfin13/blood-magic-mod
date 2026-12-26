package com.sharkfin.bodymagic.blood;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** コンボで振った時に空中を走る血の軌跡 */
public final class Slash {
    private static final List<Slash> ACTIVE = new ArrayList<>();
    /** 振りかぶってから軌跡が出るまでと、消えるまで(tick) */
    private static final int BEGIN = 2, END = 9;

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
        // 先端が走り、後ろが追いかけて消える
        double head = Math.min(1, (age - BEGIN + 1) / 3.0);
        double tail = Math.max(0, (age - BEGIN - 2) / 5.0);
        double fade = 1 - Math.max(0, age - 6) / 4.0;
        int n = 16, lines = whip ? 2 : 4;
        Item[] tones = {BloodItems.CLOT, BloodItems.FLUID, BloodItems.FLUID, BloodItems.EDGE};
        Vec3[] last = new Vec3[lines];
        shapes.begin();
        for (int i = 0; i <= n; i++) {
            double k = tail + (head - tail) * i / n;
            double taper = Math.sin(Math.PI * (i / (double) n * 0.9 + 0.05));
            double wave = whip ? Math.sin(k * 16 - age * 2.2) * 0.22 : 0;
            for (int j = 0; j < lines; j++) {
                double r = radius * (1 - (lines - 1 - j) * 0.075 * taper);
                Vec3 at;
                if (step == 2) { // 振り下ろし: 頭の上から足元へ
                    double a = Math.toRadians(115 - 165 * k);
                    at = center.add(forward.scale(Math.cos(a) * r)).add(up.scale(Math.sin(a) * r))
                            .add(right.scale(0.25 + wave));
                } else { // 横振り: 1段目は右から左、2段目は左から右
                    double side = step == 0 ? 1 : -1;
                    double a = Math.toRadians(side * (95 - 190 * k));
                    at = center.add(forward.scale(Math.cos(a) * r)).add(right.scale(Math.sin(a) * r))
                            .add(up.scale(side * Math.sin(a) * 0.45 + wave));
                }
                Item tone = j == lines - 1 ? BloodItems.EDGE : tones[j];
                double width = (j == lines - 1 ? 0.06 : 0.12) * (whip ? 0.9 : 1) * taper * fade;
                // 少し長めに重ねて、点線に見えないようにする
                if (last[j] != null) shapes.seg(level, last[j], at.add(at.subtract(last[j]).scale(0.3)), width, tone);
                last[j] = at;
            }
        }
        // 振り下ろしの着地点に血が散る
        if (step == 2) {
            Vec3 flat = new Vec3(forward.x, 0, forward.z).normalize();
            Vec3 spot = player.position().add(flat.scale(radius * 0.8)).add(0, 0.02, 0);
            if (age >= BEGIN + 2) {
                shapes.splat(level, spot, 1.5 * fade, 0.7);
                shapes.splat(level, spot.add(flat.scale(0.6)).add(0, 0.002, 0), 0.8 * fade, 2.4);
            }
        }
        shapes.end();
        return true;
    }
}
