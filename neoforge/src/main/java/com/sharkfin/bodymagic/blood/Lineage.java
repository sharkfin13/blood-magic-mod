package com.sharkfin.bodymagic.blood;

import com.sharkfin.bodymagic.Net;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.neoforged.neoforge.network.PacketDistributor;

/** 血の系統。硬血(固めて武器にする)と、変血(性質を変える)のどちらか片方を使う */
public final class Lineage {
    public static boolean changing(ServerPlayer p) {
        return Mastery.data(p).getBoolean("changing");
    }

    static boolean cold(ServerPlayer p) {
        return Mastery.data(p).getBoolean("cold");
    }

    public static void sync(ServerPlayer p) {
        PacketDistributor.sendToPlayer(p, new Net.Kind(changing(p) ? 1 : 0, cold(p) ? 1 : 0));
    }

    private static void say(ServerPlayer p, String text) {
        p.displayClientMessage(Component.literal(text).withStyle(style -> style.withColor(0xFF6070)), true);
    }

    /** しゃがみながらBで系統を切り替える。Bだけなら、硬血は刃、変血は熱と冷を切り替える */
    public static void select(ServerPlayer p) {
        if (!p.isAlive() || p.isSpectator()) return;
        if (p.isShiftKeyDown()) {
            if (BloodForge.busy(p)) return;
            // 武器を持ったまま変血になると戻せないので、先に崩す
            var inv = p.getInventory();
            for (int i = 0; i < inv.getContainerSize(); i++) {
                if (Blade.of(inv.getItem(i)) != null) {
                    BloodForge.toggle(p);
                    break;
                }
            }
            boolean next = !changing(p);
            Mastery.data(p).putBoolean("changing", next);
            say(p, next ? "変血に切り替えた(血の性質を変える)" : "硬血に切り替えた(血を固める)");
            p.level().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.HONEY_BLOCK_SLIDE, SoundSource.PLAYERS, 1, 0.6F);
        } else if (changing(p)) {
            boolean next = !cold(p);
            Mastery.data(p).putBoolean("cold", next);
            say(p, next ? "温度: 冷(固めて鈍らせる)" : "温度: 熱(沸かしてやけどさせる)");
            p.level().playSound(null, p.getX(), p.getY(), p.getZ(),
                    next ? SoundEvents.PLAYER_HURT_FREEZE : SoundEvents.LAVA_POP, SoundSource.PLAYERS, 1, 1);
        } else {
            Mastery.cycle(p);
        }
        sync(p);
    }
}
