package com.sharkfin.bodymagic.blood;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;


/** 血の武器で斬った所から、血しぶきが飛ぶ */
public final class Impact {
    private static void hit(ServerPlayer p, LivingEntity target) {
        ServerLevel level = p.serverLevel();
        Vec3 center = target.position().add(0, target.getBbHeight() * 0.6, 0);
        // 銃で当てた時は血しぶきも出さず、音だけ
        if (!Blade.of(p.getMainHandItem()).isGun()) {
            level.sendParticles(BloodRegistry.DROP.get(), center.x, center.y, center.z, 24, 0.25, 0.3, 0.25, 0);
        }
        level.playSound(null, center.x, center.y, center.z, BloodSounds.BLOOD_HIT.get(), SoundSource.PLAYERS, 0.8F, 1.0F);
    }

    public static void register() {
        NeoForge.EVENT_BUS.addListener((LivingDamageEvent.Post event) -> {
            if (event.getSource().getEntity() instanceof ServerPlayer p && event.getEntity() != p
                    && event.getNewDamage() > 0 && Blade.of(p.getMainHandItem()) != null) {
                hit(p, event.getEntity());
            }
        });
    }
}
