package com.sharkfin.bodymagic.client;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.client.renderer.LightTexture;

/** 爆血の爆発。8枚の絵を順にめくる1枚の大きな板で、常にこちらを向く */
final class BurstParticle extends TextureSheetParticle {
    private final SpriteSet sprites;
    private final float full;

    BurstParticle(ClientLevel level, double x, double y, double z, double size, SpriteSet sprites) {
        super(level, x, y, z);
        this.sprites = sprites;
        full = (float) size;
        xd = 0;
        yd = 0;
        zd = 0;
        gravity = 0;
        hasPhysics = false;
        lifetime = 12;
        quadSize = full * 0.5F;
        setSpriteFromAge(sprites);
    }

    @Override
    public void tick() {
        xo = x;
        yo = y;
        zo = z;
        if (age++ >= lifetime) {
            remove();
            return;
        }
        // 最初に一気に広がって、あとはゆっくり
        float k = Math.min(1, age / (float) lifetime);
        quadSize = full * (0.5F + 0.6F * (1 - (1 - k) * (1 - k) * (1 - k)));
        setSpriteFromAge(sprites);
    }

    @Override
    public int getLightColor(float partialTick) {
        return LightTexture.FULL_BRIGHT;
    }

    @Override
    public ParticleRenderType getRenderType() {
        return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
    }
}
