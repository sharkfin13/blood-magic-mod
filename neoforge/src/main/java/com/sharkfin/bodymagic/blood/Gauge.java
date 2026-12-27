package com.sharkfin.bodymagic.blood;

import com.sharkfin.bodymagic.Net;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** 血ゲージ。血の武器を作ると減り、時間がたつと回復する */
public final class Gauge {
    public static final int MAX = 100;
    /** 何ティックで1回復するか(20 = 1秒) */
    private static final int REGEN_TICKS = 20;

    static int get(ServerPlayer p) {
        var d = Mastery.data(p);
        return d.contains("gauge") ? d.getInt("gauge") : MAX;
    }

    private static void set(ServerPlayer p, int value) {
        Mastery.data(p).putInt("gauge", Math.max(0, Math.min(MAX, value)));
        send(p);
    }

    static void spend(ServerPlayer p, int amount) {
        set(p, get(p) - amount);
    }

    private static void send(ServerPlayer p) {
        PacketDistributor.sendToPlayer(p, new Net.Blood(get(p)));
    }

    public static void register() {
        NeoForge.EVENT_BUS.addListener((PlayerTickEvent.Post event) -> {
            if (!(event.getEntity() instanceof ServerPlayer p) || p.tickCount % REGEN_TICKS != 0 || !p.isAlive()) return;
            int value = get(p);
            if (value < MAX) set(p, value + 1);
            else send(p);
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent event) -> {
            if (event.getEntity() instanceof ServerPlayer p) send(p);
        });
        // 死んで生き返ったら満タン
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerRespawnEvent event) -> {
            if (event.getEntity() instanceof ServerPlayer p && !event.isEndConquered()) set(p, MAX);
        });
    }
}
