package com.sharkfin.bodymagic;

import com.sharkfin.bodymagic.art.EyeArt;
import com.sharkfin.bodymagic.art.WaterArt;
import com.sharkfin.bodymagic.blood.BloodSounds;
import com.sharkfin.bodymagic.blood.Lineage;
import com.sharkfin.bodymagic.hair.HairArt;
import com.sharkfin.bodymagic.shadow.ShadowArt;
import com.sharkfin.bodymagic.shadow.ShadowStyle;
import com.sharkfin.bodymagic.voice.VoiceArt;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** 能力の魔法(血・影・髪・音・目・水)。ワールドに初めて入った時に1つだけ決まる。Vキーはその魔法の技になる */
public final class Magic {
    public static final int BLOOD = 0, SHADOW = 1, HAIR = 2, VOICE = 3, EYE = 4, WATER = 5;
    private static final String[] NAMES = {"血魔法", "影魔法", "髪魔法", "音魔法", "目魔法", "水魔法"};
    private static final int[] COLORS = {0xFF6070, 0xB490F0, 0xD8A860, 0x60E0D0, 0xE8C040, 0x60A8FF};

    public static int get(ServerPlayer p) {
        return p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).getInt("bodymagic_magic");
    }

    /** 髪や音の型。魔法ごとに別に覚える */
    public static int type(ServerPlayer p, int magic) {
        return p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).getInt("bodymagic_type" + magic);
    }

    /** 今の魔法の型を変える。出している物はいったん戻す */
    public static void setType(ServerPlayer p, int next) {
        int magic = get(p);
        Moves.Type[] types = Moves.of(magic);
        if (!p.isAlive() || p.isSpectator() || types == null || next < 0 || next >= types.length || next == type(p, magic)) return;
        if (magic == HAIR) HairArt.recall(p);
        if (magic == VOICE) VoiceArt.recall(p);
        if (magic == EYE) EyeArt.recall(p);
        if (magic == WATER) WaterArt.recall(p);
        CompoundTag kept = p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        kept.putInt("bodymagic_type" + magic, next);
        p.getPersistentData().put(Player.PERSISTED_NBT_TAG, kept);
        p.displayClientMessage(Component.literal(types[next].name() + "に切り替えた")
                .withStyle(style -> style.withColor(COLORS[magic])), true);
        sync(p);
    }

    public static void set(ServerPlayer p, int next) {
        if (!p.isAlive() || p.isSpectator() || next < BLOOD || next > WATER || next == get(p)) return;
        // 死んでも残る場所に覚えておく
        CompoundTag kept = p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        kept.putInt("bodymagic_magic", next);
        p.getPersistentData().put(Player.PERSISTED_NBT_TAG, kept);
        // 出したまま切り替えると呼び戻せなくなるので、ここで戻す
        if (next != SHADOW) ShadowArt.recall(p);
        if (next != HAIR) HairArt.recall(p);
        if (next != VOICE) VoiceArt.recall(p);
        if (next != EYE) EyeArt.recall(p);
        if (next != WATER) WaterArt.recall(p);
        p.displayClientMessage(Component.literal(NAMES[next] + "に切り替えた")
                .withStyle(style -> style.withColor(COLORS[next])), true);
        p.level().playSound(null, p.getX(), p.getY(), p.getZ(),
                next == SHADOW ? BloodSounds.SHADOW_CHANGE.get() : next == HAIR ? BloodSounds.HAIR_SWITCH.get()
                        : next >= VOICE ? BloodSounds.VOICE_SNAP.get() : BloodSounds.BLOOD_SWITCH.get(),
                SoundSource.PLAYERS, 1, 1.0F);
        sync(p);
    }

    private static void sync(ServerPlayer p) {
        PacketDistributor.sendToPlayer(p, new Net.Current(get(p), type(p, get(p))));
    }

    static void register() {
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent event) -> {
            if (!(event.getEntity() instanceof ServerPlayer p)) return;
            sync(p);
            p.sendSystemMessage(Component.literal("体の魔法: Hキーで手引きを開けます").withStyle(style -> style.withColor(0xB490F0)));
            CompoundTag kept = p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
            if (!kept.getBoolean("bodymagic_born")) born(p);
        });
    }

    /** 生まれ持った能力を1つだけ決める。どの魔法も同じ確率で、その中の型も同じ確率 */
    private static void born(ServerPlayer p) {
        int magic = p.getRandom().nextInt(6);
        set(p, magic);
        String name;
        if (magic == SHADOW) {
            int style = p.getRandom().nextInt(ShadowStyle.values().length);
            ShadowArt.chooseStyle(p, style);
            ShadowStyle own = ShadowStyle.of(style);
            name = "影魔法・" + own.side() + "(" + own.label + ")";
        } else if (magic >= HAIR) {
            Moves.Type[] types = Moves.of(magic);
            int type = p.getRandom().nextInt(types.length);
            setType(p, type);
            name = NAMES[magic] + "・" + types[type].name();
        } else {
            int kind = p.getRandom().nextInt(4);
            Lineage.choose(p, kind);
            name = new String[]{"血魔法・硬血(刃)", "血魔法・変血(温度)", "血魔法・硬血(銃)", "血魔法・変血(爆)"}[kind];
        }
        CompoundTag kept = p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        kept.putBoolean("bodymagic_born", true);
        p.getPersistentData().put(Player.PERSISTED_NBT_TAG, kept);
        p.sendSystemMessage(Component.literal("あなたの生まれ持った能力: " + name).withStyle(style -> style.withColor(COLORS[magic])));
    }
}
