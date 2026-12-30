package com.sharkfin.bodymagic;

import com.sharkfin.bodymagic.blood.BloodSounds;
import com.sharkfin.bodymagic.blood.Lineage;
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

/** 能力の魔法(血か影)。ワールドに初めて入った時に1つだけ決まる。Vキーはその魔法の技になる */
public final class Magic {
    public static final int BLOOD = 0, SHADOW = 1;

    public static int get(ServerPlayer p) {
        return p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).getInt("bodymagic_magic");
    }

    public static void toggle(ServerPlayer p) {
        if (!p.isAlive() || p.isSpectator()) return;
        int next = get(p) == BLOOD ? SHADOW : BLOOD;
        // 死んでも残る場所に覚えておく
        CompoundTag kept = p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        kept.putInt("bodymagic_magic", next);
        p.getPersistentData().put(Player.PERSISTED_NBT_TAG, kept);
        // 影を伸ばしたまま血に切り替えると呼び戻せなくなるので、ここで戻す
        if (next == BLOOD) ShadowArt.recall(p);
        p.displayClientMessage(Component.literal(next == SHADOW ? "影魔法に切り替えた" : "血魔法に切り替えた")
                .withStyle(style -> style.withColor(next == SHADOW ? 0xB490F0 : 0xFF6070)), true);
        p.level().playSound(null, p.getX(), p.getY(), p.getZ(),
                next == SHADOW ? BloodSounds.SHADOW_CHANGE.get() : BloodSounds.BLOOD_SWITCH.get(), SoundSource.PLAYERS, 1, 1.0F);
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

    /** 生まれ持った能力を1つだけ決める。血と影は半々で、その中の型も同じ確率 */
    private static void born(ServerPlayer p) {
        boolean shadow = p.getRandom().nextBoolean();
        if (shadow != (get(p) == SHADOW)) toggle(p);
        String name;
        if (shadow) {
            int style = p.getRandom().nextInt(ShadowStyle.values().length);
            ShadowArt.chooseStyle(p, style);
            ShadowStyle own = ShadowStyle.of(style);
            name = "影魔法・" + own.side() + "(" + own.label + ")";
        } else {
            int kind = p.getRandom().nextInt(4);
            Lineage.choose(p, kind);
            name = new String[]{"血魔法・硬血(刃)", "血魔法・変血(温度)", "血魔法・硬血(銃)", "血魔法・変血(爆)"}[kind];
        }
        CompoundTag kept = p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        kept.putBoolean("bodymagic_born", true);
        p.getPersistentData().put(Player.PERSISTED_NBT_TAG, kept);
        p.sendSystemMessage(Component.literal("あなたの生まれ持った能力: " + name)
                .withStyle(style -> style.withColor(shadow ? 0xB490F0 : 0xFF6070)));
    }
}
