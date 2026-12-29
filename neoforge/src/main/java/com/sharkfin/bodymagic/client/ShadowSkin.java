package com.sharkfin.bodymagic.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.sharkfin.bodymagic.BodyMagic;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.resources.ResourceLocation;
import org.lwjgl.opengl.GL11;

import java.util.HashMap;
import java.util.Map;

/**
 * 影を纏っている間は、頭より下を影の黒にしたスキンに差し替える。
 * 絵を差し替えるので、エピックファイトの描画でも一人称の腕でも同じように黒くなる
 */
public final class ShadowSkin {
    private static final Map<ResourceLocation, ResourceLocation> DARK = new HashMap<>();

    public static PlayerSkin apply(AbstractClientPlayer player, PlayerSkin skin) {
        Long until = BodyMagicClient.AURAS.get(player.getId());
        if (until == null || until < System.currentTimeMillis()) return skin;
        ResourceLocation dark = DARK.get(skin.texture());
        if (dark == null) {
            if (!RenderSystem.isOnRenderThread()) return skin;
            dark = darken(skin.texture());
            DARK.put(skin.texture(), dark);
        }
        return new PlayerSkin(dark, skin.textureUrl(), skin.capeTexture(), skin.elytraTexture(), skin.model(), skin.secure());
    }

    private static ResourceLocation darken(ResourceLocation original) {
        var textures = Minecraft.getInstance().getTextureManager();
        textures.getTexture(original).bind();
        int width = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_WIDTH);
        int height = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_HEIGHT);
        if (width <= 0 || height <= 0) return original;
        NativeImage image = new NativeImage(width, height, false);
        image.downloadTexture(0, false);
        // 上の4分の1は頭と帽子。そこより下を、元の模様がうっすら残る黒紫にする
        for (int y = height / 4; y < height; y++) {
            for (int x = 0; x < width; x++) {
                int color = image.getPixelRGBA(x, y);
                int a = color >>> 24;
                if (a == 0) continue;
                int b = color >> 16 & 255;
                int g = color >> 8 & 255;
                int r = color & 255;
                int light = (r * 3 + g * 6 + b) / 10;
                image.setPixelRGBA(x, y, a << 24 | (12 + light / 12) << 16 | (4 + light / 22) << 8 | (7 + light / 18));
            }
        }
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath(BodyMagic.ID, "shadow_skin/" + DARK.size());
        textures.register(id, new DynamicTexture(image));
        return id;
    }
}
