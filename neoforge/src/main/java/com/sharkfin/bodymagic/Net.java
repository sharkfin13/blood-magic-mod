package com.sharkfin.bodymagic;

import com.sharkfin.bodymagic.blood.BloodForge;
import com.sharkfin.bodymagic.client.ForgeAnim;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

public final class Net {
    /** クライアント→サーバー。血の武器を作る/戻す */
    public record Weapon(int unused) implements CustomPacketPayload {
        public static final Type<Weapon> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(BodyMagic.ID, "weapon"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Weapon> CODEC =
                StreamCodec.composite(ByteBufCodecs.VAR_INT, Weapon::unused, Weapon::new);

        @Override
        public Type<Weapon> type() {
            return TYPE;
        }
    }

    /** サーバー→クライアント。手を噛んで武器を作り始めた人 */
    public record Forging(int entityId) implements CustomPacketPayload {
        public static final Type<Forging> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(BodyMagic.ID, "forging"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Forging> CODEC =
                StreamCodec.composite(ByteBufCodecs.VAR_INT, Forging::entityId, Forging::new);

        @Override
        public Type<Forging> type() {
            return TYPE;
        }
    }

    static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1");
        registrar.playToServer(Weapon.TYPE, Weapon.CODEC, (payload, context) -> {
            if (context.player() instanceof ServerPlayer p) BloodForge.toggle(p);
        });
        registrar.playToClient(Forging.TYPE, Forging.CODEC, (payload, context) -> ForgeAnim.start(payload.entityId()));
    }
}
