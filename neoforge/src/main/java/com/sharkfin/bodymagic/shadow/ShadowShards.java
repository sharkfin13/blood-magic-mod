package com.sharkfin.bodymagic.shadow;

import com.sharkfin.bodymagic.blood.BloodShapes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** 影がちぎれた時などに飛び散る、細い影の切れ端 */
final class ShadowShards {
    private static final int LIFE = 12;

    private static final class Burst {
        final BloodShapes shapes = new BloodShapes();
        final ServerLevel level;
        final Vec3 centre;
        final int count;
        int age;

        Burst(ServerLevel level, Vec3 centre, int count) {
            this.level = level;
            this.centre = centre;
            this.count = count;
        }

        void draw() {
            double t = age / (double) LIFE;
            shapes.begin();
            for (int i = 0; i < count; i++) {
                double a = i * 2.4;
                double out = (0.25 + (i % 4) * 0.22) * (0.4 + 1.6 * t);
                double up = (0.3 + (i % 5) * 0.22) * Math.sin(Math.PI * Math.min(1, t * 1.1));
                Vec3 dir = new Vec3(Math.cos(a), 0, Math.sin(a));
                Vec3 at = centre.add(dir.scale(out)).add(0, up, 0);
                Vec3 tail = at.subtract(dir.scale(0.22 * (1 - t))).subtract(0, 0.08 * (1 - t), 0);
                shapes.seg(level, tail, at, 0.06 * (1 - t),
                        i % 4 == 0 ? ShadowRegistry.RIM.get() : ShadowRegistry.DARK.get());
            }
            shapes.end();
        }
    }

    private static final List<Burst> BURSTS = new ArrayList<>();

    static void burst(ServerLevel level, Vec3 centre, int count) {
        Burst burst = new Burst(level, centre, count);
        burst.draw();
        BURSTS.add(burst);
    }

    static void tick() {
        BURSTS.removeIf(b -> {
            if (++b.age >= LIFE) {
                b.shapes.clear();
                return true;
            }
            b.draw();
            return false;
        });
    }

    static void clearAll() {
        BURSTS.forEach(b -> b.shapes.clear());
        BURSTS.clear();
    }
}
