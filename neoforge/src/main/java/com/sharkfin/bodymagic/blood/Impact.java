package com.sharkfin.bodymagic.blood;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.ArrayList;
import java.util.List;

/** 血の武器で斬った所から、血のトゲが突き抜けて血しぶきが飛ぶ */
public final class Impact {
    private static final int LIFE = 7;

    private static final class Burst {
        final BloodShapes shapes = new BloodShapes();
        final ServerLevel level;
        final Vec3 center;
        final Vec3 side;
        final Vec3 forward;
        int age;

        Burst(ServerLevel level, Vec3 center, Vec3 forward) {
            this.level = level;
            this.center = center;
            this.forward = forward;
            this.side = new Vec3(-forward.z, 0, forward.x);
        }

        /** 斬った向こう側へ、扇のように突き出す */
        void draw() {
            double grow = Math.min(1, age / 2.0);
            double fade = Math.max(0, (age - 3.0) / (LIFE - 3.0));
            shapes.begin();
            for (int i = 0; i < 7; i++) {
                double a = (i - 3) * 0.55;
                double up = ((i * 5) % 7 - 3) * 0.2;
                Vec3 out = forward.scale(Math.cos(a)).add(side.scale(Math.sin(a))).add(0, up, 0).normalize();
                double length = (1.4 + 0.9 * ((i * 3) % 4) / 3.0) * grow;
                Vec3 root = center.add(out.scale(fade * 0.9));
                for (int j = 0; j < 3; j++) {
                    shapes.seg(level, root.add(out.scale(length * j / 3)), root.add(out.scale(length * (j + 1) / 3)),
                            (0.24 - 0.09 * j) * (1 - fade),
                            BloodRegistry.tone(j == 2 ? BloodMotion.EDGE : i % 2 == 0 ? BloodMotion.DARK : BloodMotion.RED));
                }
            }
            shapes.end();
        }
    }

    private static final List<Burst> BURSTS = new ArrayList<>();

    private static void hit(ServerPlayer p, LivingEntity target) {
        ServerLevel level = p.serverLevel();
        // 銃で当てた時はとげも血しぶきも出さず、音だけ
        if (Blade.of(p.getMainHandItem()).isGun()) {
            sound(level, target.position().add(0, target.getBbHeight() * 0.6, 0));
            return;
        }
        // 連続で当たる技でも、増えすぎないようにする
        if (BURSTS.size() >= 6) return;
        Vec3 center = target.position().add(0, target.getBbHeight() * 0.6, 0);
        Vec3 flat = target.position().subtract(p.position()).multiply(1, 0, 1);
        Vec3 forward = flat.lengthSqr() < 0.001 ? p.getLookAngle() : flat.normalize();
        Burst burst = new Burst(level, center, forward);
        burst.draw();
        BURSTS.add(burst);
        level.sendParticles(BloodRegistry.DROP.get(), center.x, center.y, center.z, 24, 0.25, 0.3, 0.25, 0);
        sound(level, center);
    }

    private static void sound(ServerLevel level, Vec3 center) {
        level.playSound(null, center.x, center.y, center.z, SoundEvents.PLAYER_ATTACK_CRIT, SoundSource.PLAYERS, 0.8F, 0.6F);
        level.playSound(null, center.x, center.y, center.z, SoundEvents.SLIME_BLOCK_BREAK, SoundSource.PLAYERS, 0.9F, 0.6F);
    }

    public static void register() {
        NeoForge.EVENT_BUS.addListener((LivingDamageEvent.Post event) -> {
            if (event.getSource().getEntity() instanceof ServerPlayer p && event.getEntity() != p
                    && event.getNewDamage() > 0 && Blade.of(p.getMainHandItem()) != null) {
                hit(p, event.getEntity());
            }
        });
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) -> BURSTS.removeIf(b -> {
            if (++b.age >= LIFE) {
                b.shapes.clear();
                return true;
            }
            b.draw();
            return false;
        }));
        NeoForge.EVENT_BUS.addListener((ServerStoppingEvent event) -> {
            BURSTS.forEach(b -> b.shapes.clear());
            BURSTS.clear();
        });
    }
}
