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

    /** 0: 硬血・刃、1: 変血・温度、2: 硬血・銃、3: 変血・爆 */
    public static int kind(ServerPlayer p) {
        return (changing(p) ? 1 : 0) + (Mastery.data(p).getBoolean("second") ? 2 : 0);
    }

    static boolean cold(ServerPlayer p) {
        return Mastery.data(p).getBoolean("cold");
    }

    public static void sync(ServerPlayer p) {
        PacketDistributor.sendToPlayer(p, new Net.Kind(kind(p), cold(p) ? 1 : 0));
    }

    private static void say(ServerPlayer p, String text) {
        p.displayClientMessage(Component.literal(text).withStyle(style -> style.withColor(0xFF6070)), true);
    }

    /** 能力を切り替える(切り替えの画面と、生まれた時)。番号は kind と同じ */
    public static void choose(ServerPlayer p, int next) {
        if (next < 0 || next > 3 || next == kind(p) || BloodForge.busy(p)) return;
        // 武器を持ったまま変わると戻せないので、先に崩す
        var inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            if (Blade.of(inv.getItem(i)) != null) {
                BloodForge.toggle(p);
                break;
            }
        }
        Mastery.data(p).putBoolean("changing", next % 2 == 1);
        Mastery.data(p).putBoolean("second", next >= 2);
        say(p, new String[]{"硬血・刃に切り替えた", "変血・温度に切り替えた", "硬血・銃に切り替えた", "変血・爆に切り替えた"}[next]);
        p.level().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.HONEY_BLOCK_SLIDE, SoundSource.PLAYERS, 1, 0.6F);
        sync(p);
    }

    public static void flip(ServerPlayer p) {
        chooseCold(p, !cold(p));
    }

    /** 変血の熱と冷を切り替える */
    public static void chooseCold(ServerPlayer p, boolean next) {
        if (next == cold(p)) return;
        Mastery.data(p).putBoolean("cold", next);
        say(p, next ? "温度: 冷(固めて鈍らせる)" : "温度: 熱(沸かしてやけどさせる)");
        p.level().playSound(null, p.getX(), p.getY(), p.getZ(),
                next ? SoundEvents.PLAYER_HURT_FREEZE : SoundEvents.LAVA_POP, SoundSource.PLAYERS, 1, 1);
        sync(p);
    }
}
