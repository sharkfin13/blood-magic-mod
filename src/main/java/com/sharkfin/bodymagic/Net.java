package com.sharkfin.bodymagic;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public final class Net {
    /** クライアント→サーバー。kind: 0=操作 1=型を選ぶ */
    public record Action(int kind, int value) implements CustomPacketPayload {
        public static final Type<Action> TYPE = new Type<>(BodyMagic.id("action"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Action> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Action::kind, ByteBufCodecs.VAR_INT, Action::value, Action::new);

        @Override
        public Type<Action> type() {
            return TYPE;
        }
    }

    /** サーバー→クライアント。画面に出すゲージ */
    public record State(int blood, int style) implements CustomPacketPayload {
        public static final Type<State> TYPE = new Type<>(BodyMagic.id("state"));
        public static final StreamCodec<RegistryFriendlyByteBuf, State> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, State::blood, ByteBufCodecs.VAR_INT, State::style, State::new);

        @Override
        public Type<State> type() {
            return TYPE;
        }
    }

    static void register() {
        PayloadTypeRegistry.playC2S().register(Action.TYPE, Action.CODEC);
        PayloadTypeRegistry.playS2C().register(State.TYPE, State.CODEC);
    }
}
