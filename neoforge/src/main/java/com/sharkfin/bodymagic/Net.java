package com.sharkfin.bodymagic;

import com.sharkfin.bodymagic.art.EyeArt;
import com.sharkfin.bodymagic.art.WaterArt;
import com.sharkfin.bodymagic.blood.Arts;
import com.sharkfin.bodymagic.blood.Blast;
import com.sharkfin.bodymagic.blood.Gun;
import com.sharkfin.bodymagic.blood.BloodForge;
import com.sharkfin.bodymagic.blood.Lineage;
import com.sharkfin.bodymagic.blood.Mastery;
import com.sharkfin.bodymagic.blood.Thermal;
import com.sharkfin.bodymagic.client.BodyMagicClient;
import com.sharkfin.bodymagic.client.ForgeAnim;
import com.sharkfin.bodymagic.client.GunTracer;
import com.sharkfin.bodymagic.hair.HairArt;
import com.sharkfin.bodymagic.shadow.ShadowArt;
import com.sharkfin.bodymagic.shadow.ShadowStore;
import com.sharkfin.bodymagic.voice.VoiceArt;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import org.joml.Vector3f;

import java.util.List;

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

    /** サーバー→クライアント。撃たれた弾の行き先 */
    public record Shot(int shooter, int gun, boolean left, boolean broke, List<Vector3f> ends) implements CustomPacketPayload {
        public static final Type<Shot> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(BodyMagic.ID, "shot"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Shot> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Shot::shooter, ByteBufCodecs.VAR_INT, Shot::gun, ByteBufCodecs.BOOL, Shot::left,
                ByteBufCodecs.BOOL, Shot::broke,
                ByteBufCodecs.VECTOR3F.apply(ByteBufCodecs.list()), Shot::ends, Shot::new);

        @Override
        public Type<Shot> type() {
            return TYPE;
        }
    }

    /** クライアント→サーバー。血の銃を撃つ */
    public record Fire(int unused) implements CustomPacketPayload {
        public static final Type<Fire> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(BodyMagic.ID, "fire"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Fire> CODEC =
                StreamCodec.composite(ByteBufCodecs.VAR_INT, Fire::unused, Fire::new);

        @Override
        public Type<Fire> type() {
            return TYPE;
        }
    }

    /** クライアント→サーバー。切り替えの画面で選んだ物 */
    public record Choose(int what, int value) implements CustomPacketPayload {
        public static final int MAGIC = 0, LINEAGE = 1, BLADE = 2, COLD = 3, STYLE = 4, KIND = 5;
        public static final Type<Choose> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(BodyMagic.ID, "choose"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Choose> CODEC =
                StreamCodec.composite(ByteBufCodecs.VAR_INT, Choose::what, ByteBufCodecs.VAR_INT, Choose::value, Choose::new);

        @Override
        public Type<Choose> type() {
            return TYPE;
        }
    }

    /** サーバー→クライアント。能力を選ぶ画面を開く */
    public record OpenMenu(int unused) implements CustomPacketPayload {
        public static final Type<OpenMenu> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(BodyMagic.ID, "open_menu"));
        public static final StreamCodec<RegistryFriendlyByteBuf, OpenMenu> CODEC =
                StreamCodec.composite(ByteBufCodecs.VAR_INT, OpenMenu::unused, OpenMenu::new);

        @Override
        public Type<OpenMenu> type() {
            return TYPE;
        }
    }

    /** サーバー→クライアント。手を噛んで武器を作り始めた人 */
    public record Forging(int entityId, int blade) implements CustomPacketPayload {
        public static final Type<Forging> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(BodyMagic.ID, "forging"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Forging> CODEC =
                StreamCodec.composite(ByteBufCodecs.VAR_INT, Forging::entityId,
                        ByteBufCodecs.VAR_INT, Forging::blade, Forging::new);

        @Override
        public Type<Forging> type() {
            return TYPE;
        }
    }

    /** サーバー→クライアント。自分の血ゲージの量 */
    public record Blood(int value) implements CustomPacketPayload {
        public static final Type<Blood> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(BodyMagic.ID, "blood"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Blood> CODEC =
                StreamCodec.composite(ByteBufCodecs.VAR_INT, Blood::value, Blood::new);

        @Override
        public Type<Blood> type() {
            return TYPE;
        }
    }

    /** サーバー→クライアント。自分が今使っている魔法 */
    public record Current(int magic, int form) implements CustomPacketPayload {
        public static final Type<Current> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(BodyMagic.ID, "current"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Current> CODEC =
                StreamCodec.composite(ByteBufCodecs.VAR_INT, Current::magic, ByteBufCodecs.VAR_INT, Current::form, Current::new);

        @Override
        public Type<Current> type() {
            return TYPE;
        }
    }

    /** サーバー→クライアント。自分の影の持ち分(使える分と、ちぎれた分) */
    public record ShadowGauge(int free, int torn, int light, int held, int cooldown, int bindLeft) implements CustomPacketPayload {
        public static final Type<ShadowGauge> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(BodyMagic.ID, "shadow_gauge"));
        public static final StreamCodec<RegistryFriendlyByteBuf, ShadowGauge> CODEC =
                StreamCodec.composite(ByteBufCodecs.VAR_INT, ShadowGauge::free,
                        ByteBufCodecs.VAR_INT, ShadowGauge::torn, ByteBufCodecs.VAR_INT, ShadowGauge::light,
                        ByteBufCodecs.VAR_INT, ShadowGauge::held, ByteBufCodecs.VAR_INT, ShadowGauge::cooldown,
                        ByteBufCodecs.VAR_INT, ShadowGauge::bindLeft, ShadowGauge::new);

        @Override
        public Type<ShadowGauge> type() {
            return TYPE;
        }
    }

    /** サーバー→クライアント。影に潜って見えなくなる人と、その時間 */
    public record Dive(int entityId, int ticks) implements CustomPacketPayload {
        public static final Type<Dive> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(BodyMagic.ID, "dive"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Dive> CODEC =
                StreamCodec.composite(ByteBufCodecs.VAR_INT, Dive::entityId,
                        ByteBufCodecs.VAR_INT, Dive::ticks, Dive::new);

        @Override
        public Type<Dive> type() {
            return TYPE;
        }
    }

    /** サーバー→クライアント。選んでいる刃と、解放の進み具合 */
    public record Arsenal(int selected, int unlocked, int hits, int kills, int blood) implements CustomPacketPayload {
        public static final Type<Arsenal> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(BodyMagic.ID, "arsenal"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Arsenal> CODEC =
                StreamCodec.composite(ByteBufCodecs.VAR_INT, Arsenal::selected,
                        ByteBufCodecs.VAR_INT, Arsenal::unlocked, ByteBufCodecs.VAR_INT, Arsenal::hits,
                        ByteBufCodecs.VAR_INT, Arsenal::kills, ByteBufCodecs.VAR_INT, Arsenal::blood, Arsenal::new);

        @Override
        public Type<Arsenal> type() {
            return TYPE;
        }
    }

    /** クライアント→サーバー。技(血: 罠/起爆、影: 分身/潜り) */
    public record Art(int id) implements CustomPacketPayload {
        public static final Type<Art> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(BodyMagic.ID, "art"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Art> CODEC =
                StreamCodec.composite(ByteBufCodecs.VAR_INT, Art::id, Art::new);

        @Override
        public Type<Art> type() {
            return TYPE;
        }
    }

    /** クライアント→サーバー。影の力(0: しまう/取り出す、1: 影の槍、2: 分身を纏う) */
    public record Power(int id, int arg) implements CustomPacketPayload {
        public static final Type<Power> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(BodyMagic.ID, "power"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Power> CODEC =
                StreamCodec.composite(ByteBufCodecs.VAR_INT, Power::id, ByteBufCodecs.VAR_INT, Power::arg, Power::new);

        @Override
        public Type<Power> type() {
            return TYPE;
        }
    }

    /** サーバー→クライアント。影を纏っている人と、残り時間 */
    public record Aura(int entityId, int ticks) implements CustomPacketPayload {
        public static final Type<Aura> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(BodyMagic.ID, "aura"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Aura> CODEC =
                StreamCodec.composite(ByteBufCodecs.VAR_INT, Aura::entityId, ByteBufCodecs.VAR_INT, Aura::ticks, Aura::new);

        @Override
        public Type<Aura> type() {
            return TYPE;
        }
    }

    /** サーバー→クライアント。影にしまっている物 */
    public record Stored(List<ItemStack> items) implements CustomPacketPayload {
        public static final Type<Stored> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(BodyMagic.ID, "stored"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Stored> CODEC =
                StreamCodec.composite(ItemStack.OPTIONAL_LIST_STREAM_CODEC, Stored::items, Stored::new);

        @Override
        public Type<Stored> type() {
            return TYPE;
        }
    }

    /** サーバー→クライアント。自分の影の型 */
    public record Style(int style) implements CustomPacketPayload {
        public static final Type<Style> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(BodyMagic.ID, "style"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Style> CODEC =
                StreamCodec.composite(ByteBufCodecs.VAR_INT, Style::style, Style::new);

        @Override
        public Type<Style> type() {
            return TYPE;
        }
    }

    /** サーバー→クライアント。血の能力(0: 刃、1: 温度、2: 銃、3: 爆)と温度(0: 熱、1: 冷) */
    public record Kind(int lineage, int cold) implements CustomPacketPayload {
        public static final Type<Kind> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(BodyMagic.ID, "kind"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Kind> CODEC =
                StreamCodec.composite(ByteBufCodecs.VAR_INT, Kind::lineage, ByteBufCodecs.VAR_INT, Kind::cold, Kind::new);

        @Override
        public Type<Kind> type() {
            return TYPE;
        }
    }

    /** サーバー→クライアント。自分の髪の量と、出している物(1: 縛り、2: 盾) */
    public record Hair(int value, int flags) implements CustomPacketPayload {
        public static final Type<Hair> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(BodyMagic.ID, "hair"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Hair> CODEC =
                StreamCodec.composite(ByteBufCodecs.VAR_INT, Hair::value, ByteBufCodecs.VAR_INT, Hair::flags, Hair::new);

        @Override
        public Type<Hair> type() {
            return TYPE;
        }
    }

    /** サーバー→クライアント。自分の喉の残りと状態(1: 声がかれた、2: 手がしびれた) */
    public record Voice(int value, int flags) implements CustomPacketPayload {
        public static final Type<Voice> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(BodyMagic.ID, "voice"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Voice> CODEC =
                StreamCodec.composite(ByteBufCodecs.VAR_INT, Voice::value, ByteBufCodecs.VAR_INT, Voice::flags, Voice::new);

        @Override
        public Type<Voice> type() {
            return TYPE;
        }
    }

    /** サーバー→クライアント。目や水のゲージの残りと状態 */
    public record Meter(int value, int flags) implements CustomPacketPayload {
        public static final Type<Meter> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(BodyMagic.ID, "meter"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Meter> CODEC =
                StreamCodec.composite(ByteBufCodecs.VAR_INT, Meter::value, ByteBufCodecs.VAR_INT, Meter::flags, Meter::new);

        @Override
        public Type<Meter> type() {
            return TYPE;
        }
    }

    /** サーバー→クライアント。当てた時に画面を揺らす */
    public record Shake(int power) implements CustomPacketPayload {
        public static final Type<Shake> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(BodyMagic.ID, "shake"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Shake> CODEC =
                StreamCodec.composite(ByteBufCodecs.VAR_INT, Shake::power, Shake::new);

        @Override
        public Type<Shake> type() {
            return TYPE;
        }
    }

    static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1");
        registrar.playToServer(Weapon.TYPE, Weapon.CODEC, (payload, context) -> {
            if (!(context.player() instanceof ServerPlayer p)) return;
            if (Magic.get(p) == Magic.SHADOW) ShadowArt.use(p);
            else if (Magic.get(p) == Magic.HAIR) HairArt.act(p, p.isShiftKeyDown() ? 1 : 0);
            else if (Magic.get(p) == Magic.VOICE) VoiceArt.act(p, p.isShiftKeyDown() ? 1 : 0);
            else if (Magic.get(p) == Magic.EYE) EyeArt.act(p, p.isShiftKeyDown() ? 1 : 0);
            else if (Magic.get(p) == Magic.WATER) WaterArt.act(p, p.isShiftKeyDown() ? 1 : 0);
            // しゃがみながら: 能力の中で、次に作る刃や熱と冷を選ぶ
            else if (p.isShiftKeyDown()) {
                if (!p.isAlive() || p.isSpectator()) return;
                if (Lineage.kind(p) == 1) Lineage.flip(p);
                else Mastery.cycle(p);
            } else if (Lineage.kind(p) == 1) Thermal.shoot(p);
            else if (Lineage.kind(p) == 3) Blast.shoot(p);
            else BloodForge.toggle(p);
        });
        registrar.playToServer(Fire.TYPE, Fire.CODEC, (payload, context) -> {
            if (context.player() instanceof ServerPlayer p && Magic.get(p) == Magic.BLOOD) Gun.fire(p);
        });
        registrar.playToServer(Choose.TYPE, Choose.CODEC, (payload, context) -> {
            // 能力の書き換えはクリエイティブだけ
            if (!(context.player() instanceof ServerPlayer p) || !p.isAlive() || !p.isCreative()) return;
            int value = payload.value();
            switch (payload.what()) {
                case Choose.MAGIC -> {
                    Magic.set(p, value);
                }
                case Choose.LINEAGE -> Lineage.choose(p, value);
                case Choose.BLADE -> Mastery.choose(p, value);
                case Choose.COLD -> Lineage.chooseCold(p, value == 1);
                case Choose.STYLE -> ShadowArt.chooseStyle(p, value);
                case Choose.KIND -> Magic.setType(p, value);
                default -> {
                }
            }
        });
        registrar.playToServer(Art.TYPE, Art.CODEC, (payload, context) -> {
            if (!(context.player() instanceof ServerPlayer p)) return;
            // 影の技はVだけ
            if (Magic.get(p) == Magic.SHADOW) return;
            if (Magic.get(p) == Magic.VOICE) {
                VoiceArt.act(p, 2 + payload.id());
                return;
            }
            if (Magic.get(p) == Magic.EYE) {
                EyeArt.act(p, 2 + payload.id());
                return;
            }
            if (Magic.get(p) == Magic.WATER) {
                WaterArt.act(p, 2 + payload.id());
                return;
            }
            if (Magic.get(p) == Magic.HAIR) {
                HairArt.act(p, 2 + payload.id());
                return;
            }
            if (Lineage.kind(p) == 3) {
                if (payload.id() == 0) Blast.pool(p);
                else Blast.detonate(p);
            } else if (Lineage.kind(p) == 1) {
                if (payload.id() == 0) Thermal.pool(p);
                else Thermal.flip(p);
            } else if (payload.id() == 1) Arts.detonate(p);
        });
        registrar.playToServer(Power.TYPE, Power.CODEC, (payload, context) -> {
            if (!(context.player() instanceof ServerPlayer p) || Magic.get(p) != Magic.SHADOW) return;
            if (payload.id() == 0) ShadowStore.use(p);
            else if (payload.id() == 1) ShadowArt.spear(p);
        });
        registrar.playToClient(Hair.TYPE, Hair.CODEC,
                (payload, context) -> BodyMagicClient.hair(payload.value(), payload.flags()));
        registrar.playToClient(Voice.TYPE, Voice.CODEC,
                (payload, context) -> BodyMagicClient.voice(payload.value(), payload.flags()));
        registrar.playToClient(Shot.TYPE, Shot.CODEC, (payload, context) -> GunTracer.add(payload));
        registrar.playToClient(OpenMenu.TYPE, OpenMenu.CODEC, (payload, context) -> BodyMagicClient.openMenu());
        registrar.playToClient(Kind.TYPE, Kind.CODEC,
                (payload, context) -> BodyMagicClient.kind(payload.lineage(), payload.cold()));
        registrar.playToClient(Aura.TYPE, Aura.CODEC,
                (payload, context) -> BodyMagicClient.aura(payload.entityId(), payload.ticks()));
        registrar.playToClient(Stored.TYPE, Stored.CODEC, (payload, context) -> BodyMagicClient.stored(payload.items()));
        registrar.playToClient(Style.TYPE, Style.CODEC, (payload, context) -> BodyMagicClient.style(payload.style()));
        registrar.playToClient(Shake.TYPE, Shake.CODEC, (payload, context) -> BodyMagicClient.shake(payload.power()));
        registrar.playToClient(Meter.TYPE, Meter.CODEC,
                (payload, context) -> BodyMagicClient.meter(payload.value(), payload.flags()));
        registrar.playToClient(Current.TYPE, Current.CODEC, (payload, context) -> BodyMagicClient.magic(payload.magic(), payload.form()));
        registrar.playToClient(ShadowGauge.TYPE, ShadowGauge.CODEC,
                (payload, context) -> BodyMagicClient.shadow(payload));
        registrar.playToClient(Dive.TYPE, Dive.CODEC,
                (payload, context) -> BodyMagicClient.dive(payload.entityId(), payload.ticks()));
        registrar.playToClient(Arsenal.TYPE, Arsenal.CODEC, (payload, context) -> BodyMagicClient.arsenal(payload));
        registrar.playToClient(Forging.TYPE, Forging.CODEC, (payload, context) -> ForgeAnim.start(payload.entityId(), payload.blade()));
        registrar.playToClient(Blood.TYPE, Blood.CODEC, (payload, context) -> BodyMagicClient.blood(payload.value()));
    }
}
