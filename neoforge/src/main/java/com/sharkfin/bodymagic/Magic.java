package com.sharkfin.bodymagic;

import com.sharkfin.bodymagic.blood.BloodSounds;
import com.sharkfin.bodymagic.blood.Lineage;
import com.sharkfin.bodymagic.hair.HairArt;
import com.sharkfin.bodymagic.shadow.ShadowArt;
import com.sharkfin.bodymagic.shadow.ShadowStyle;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** 能力の魔法(血・影・髪)。ワールドに初めて入った時に1つだけ決まる。Vキーはその魔法の技になる */
public final class Magic {
    public static final int BLOOD = 0, SHADOW = 1, HAIR = 2;

    public static int get(ServerPlayer p) {
        return p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).getInt("bodymagic_magic");
    }

    public static void set(ServerPlayer p, int next) {
        if (!p.isAlive() || p.isSpectator() || next < BLOOD || next > HAIR || next == get(p)) return;
        // 死んでも残る場所に覚えておく
        CompoundTag kept = p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        kept.putInt("bodymagic_magic", next);
        p.getPersistentData().put(Player.PERSISTED_NBT_TAG, kept);
        // 出したまま切り替えると呼び戻せなくなるので、ここで戻す
        if (next != SHADOW) ShadowArt.recall(p);
        if (next != HAIR) HairArt.recall(p);
        String name = next == SHADOW ? "影魔法に切り替えた" : next == HAIR ? "髪魔法に切り替えた" : "血魔法に切り替えた";
        int color = next == SHADOW ? 0xB490F0 : next == HAIR ? 0xD8A860 : 0xFF6070;
        p.displayClientMessage(Component.literal(name).withStyle(style -> style.withColor(color)), true);
        p.level().playSound(null, p.getX(), p.getY(), p.getZ(),
                next == SHADOW ? BloodSounds.SHADOW_CHANGE.get() : next == HAIR ? BloodSounds.HAIR_SWITCH.get()
                        : BloodSounds.BLOOD_SWITCH.get(), SoundSource.PLAYERS, 1, 1.0F);
        sync(p);
    }

    private static void sync(ServerPlayer p) {
        PacketDistributor.sendToPlayer(p, new Net.Current(get(p)));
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

    /** 生まれ持った能力を1つだけ決める。血・影・髪は同じ確率で、その中の型も同じ確率 */
    private static void born(ServerPlayer p) {
        int magic = p.getRandom().nextInt(3);
        set(p, magic);
        String name;
        if (magic == SHADOW) {
            int style = p.getRandom().nextInt(ShadowStyle.values().length);
            ShadowArt.chooseStyle(p, style);
            ShadowStyle own = ShadowStyle.of(style);
            name = "影魔法・" + own.side() + "(" + own.label + ")";
        } else if (magic == HAIR) {
            name = "髪魔法";
        } else {
            int kind = p.getRandom().nextInt(4);
            Lineage.choose(p, kind);
            name = new String[]{"血魔法・硬血(刃)", "血魔法・変血(温度)", "血魔法・硬血(銃)", "血魔法・変血(爆)"}[kind];
        }
        CompoundTag kept = p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        kept.putBoolean("bodymagic_born", true);
        p.getPersistentData().put(Player.PERSISTED_NBT_TAG, kept);
        int color = magic == SHADOW ? 0xB490F0 : magic == HAIR ? 0xD8A860 : 0xFF6070;
        p.sendSystemMessage(Component.literal("あなたの生まれ持った能力: " + name).withStyle(style -> style.withColor(color)));
    }
}
