package com.sharkfin.bodymagic.client;

import com.sharkfin.bodymagic.blood.BloodParticles;
import net.fabricmc.fabric.api.client.particle.v1.ParticleFactoryRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;

/** 水滴の形の粒 */
final class DropParticle extends SingleQuadParticle {
    private DropParticle(ClientLevel level, double x, double y, double z, TextureAtlasSprite sprite, boolean falls) {
        super(level, x, y, z, sprite);
        xd = 0;
        yd = 0;
        zd = 0;
        gravity = falls ? 0.6F : 0;
        lifetime = falls ? 16 + random.nextInt(10) : 6 + random.nextInt(4);
        quadSize = falls ? 0.055F : 0.04F;
    }

    @Override
    protected Layer getLayer() {
        return Layer.OPAQUE;
    }

    private static boolean blocksView(double x, double y, double z) {
        return FirstPersonBlood.active()
                && Minecraft.getInstance().player.getEyePosition().distanceToSqr(x, y, z) < 1.4 * 1.4;
    }

    static void register() {
        ParticleFactoryRegistry.getInstance().register(BloodParticles.DROP, sprites ->
                (type, level, x, y, z, xd, yd, zd, random) -> blocksView(x, y, z) ? null : new DropParticle(level, x, y, z, sprites.get(random), true));
        ParticleFactoryRegistry.getInstance().register(BloodParticles.BEAD, sprites ->
                (type, level, x, y, z, xd, yd, zd, random) -> blocksView(x, y, z) ? null : new DropParticle(level, x, y, z, sprites.get(random), false));
    }
}
