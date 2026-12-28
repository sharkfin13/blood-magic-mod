package com.sharkfin.bodymagic.blood;

import com.sharkfin.bodymagic.BodyMagic;
import com.sharkfin.bodymagic.Net;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** 血ゲージ。血の武器を作ると減り、時間がたつと回復する */
public final class Gauge {
    public static final int MAX = 100;
    /** 何ティックで1回復するか(20 = 1秒) */
    private static final int REGEN_TICKS = 20;

    /** これより少ないと貧血 */
    public static final int ANEMIA = 20;
    private static final ResourceLocation ANEMIA_ATTACK =
            ResourceLocation.fromNamespaceAndPath(BodyMagic.ID, "anemia");

    /** 貧血の間は、歩くのと武器を振るのが遅くなる */
    private static void anemia(ServerPlayer p) {
        boolean weak = !p.isCreative() && !p.isSpectator() && get(p) < ANEMIA;
        var speed = p.getAttribute(Attributes.ATTACK_SPEED);
        if (weak) {
            p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 30, 1, false, false, true));
            if (!speed.hasModifier(ANEMIA_ATTACK)) {
                speed.addTransientModifier(new AttributeModifier(ANEMIA_ATTACK, -0.3,
                        AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
                p.displayClientMessage(Component.literal("貧血で体が重い…").withStyle(style -> style.withColor(0xFF6070)), true);
            }
        } else {
            speed.removeModifier(ANEMIA_ATTACK);
        }
    }

    static int get(ServerPlayer p) {
        var d = Mastery.data(p);
        return d.contains("gauge") ? d.getInt("gauge") : MAX;
    }

    static void set(ServerPlayer p, int value) {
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
            if (!(event.getEntity() instanceof ServerPlayer p) || !p.isAlive()) return;
            if (p.tickCount % 10 == 0) anemia(p);
            if (p.tickCount % REGEN_TICKS != 0) return;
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
