package com.sharkfin.bodymagic.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;

/** 水滴の形の粒 */
final class DropParticle extends TextureSheetParticle {
    private DropParticle(ClientLevel level, double x, double y, double z, SpriteSet sprites) {
        super(level, x, y, z);
        pickSprite(sprites);
        xd = 0;
        yd = 0;
        zd = 0;
        gravity = 0.6F;
        lifetime = 16 + random.nextInt(10);
        quadSize = 0.055F;
    }

    @Override
    public ParticleRenderType getRenderType() {
        return ParticleRenderType.PARTICLE_SHEET_OPAQUE;
    }

    static DropParticle create(ClientLevel level, double x, double y, double z, SpriteSet sprites) {
        // 一人称で作っている間は、顔の前の粒は出さない
        if (Minecraft.getInstance().options.getCameraType().isFirstPerson()
                && ForgeAnim.time(Minecraft.getInstance().player.getId()) >= 0 && Minecraft.getInstance().player.getEyePosition().distanceToSqr(x, y, z) < 0.5 * 0.5) {
            return null;
        }
        return new DropParticle(level, x, y, z, sprites);
    }
}
