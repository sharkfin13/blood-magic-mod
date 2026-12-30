package com.sharkfin.bodymagic.shadow;

import com.sharkfin.bodymagic.blood.BloodSounds;
import com.sharkfin.bodymagic.BodyMagic;
import com.sharkfin.bodymagic.Net;
import com.sharkfin.bodymagic.blood.Blade;
import net.minecraft.network.chat.Component;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.List;

/** 影の中に武器や道具をしまう。中身はプレイヤーに保存され、死んでも残る */
public final class ShadowStore {
    private static final int SIZE = 3;
    private static final String KEY = "shadow_store";

    public static void register() {
        NeoForge.EVENT_BUS.addListener((PlayerTickEvent.Post event) -> {
            // 入り直した時や生き返った時にも表示がそろうように、時々送る
            if (event.getEntity() instanceof ServerPlayer p && p.tickCount % 40 == 1) {
                sync(p, load(p));
                PacketDistributor.sendToPlayer(p, new Net.Style(style(p)));
            }
        });
    }

    /** Cキー: 内影の共通技。物を持っていればしまい、素手なら取り出す。しゃがんでいるか満杯なら持ち替える */
    public static void use(ServerPlayer p) {
        if (!p.isAlive() || p.isSpectator()) return;
        ItemStack held = p.getMainHandItem();
        List<ItemStack> items = load(p);
        boolean inner = ShadowStyle.of(style(p)).inner;
        // しまえるのは内影だけ。前にしまった物は、外影でも取り出せる
        if (!inner && (!held.isEmpty() || items.isEmpty())) {
            say(p, "影にしまえるのは内影だけ");
            return;
        }
        if (held.isEmpty()) {
            if (items.isEmpty()) {
                say(p, "影の中には何もない");
                return;
            }
            p.setItemInHand(InteractionHand.MAIN_HAND, items.removeFirst());
        } else if (held.getMaxStackSize() != 1 || held.is(BodyMagic.STONE.get()) || Blade.of(held) != null) {
            say(p, "しまえるのは武器や道具だけ");
            return;
        } else {
            boolean swap = items.size() >= SIZE || p.isShiftKeyDown() && !items.isEmpty();
            items.add(held.copy());
            p.setItemInHand(InteractionHand.MAIN_HAND, swap ? items.removeFirst() : ItemStack.EMPTY);
        }
        save(p, items);
        sync(p, items);
        ShadowShards.burst(p.serverLevel(), p.position().add(0, 0.9, 0), 12);
        p.serverLevel().playSound(null, p.getX(), p.getY(), p.getZ(), BloodSounds.SHADOW_STORE.get(), SoundSource.PLAYERS, 1.2F, 1.0F);
    }

    static int style(ServerPlayer p) {
        return data(p).getInt("shadow_style");
    }

    static void style(ServerPlayer p, int value) {
        data(p).putInt("shadow_style", value);
    }

    private static CompoundTag data(ServerPlayer p) {
        CompoundTag persisted = p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        p.getPersistentData().put(Player.PERSISTED_NBT_TAG, persisted);
        CompoundTag own = persisted.getCompound(BodyMagic.ID);
        persisted.put(BodyMagic.ID, own);
        return own;
    }

    private static List<ItemStack> load(ServerPlayer p) {
        List<ItemStack> items = new ArrayList<>();
        for (Tag tag : data(p).getList(KEY, Tag.TAG_COMPOUND)) {
            ItemStack.parse(p.registryAccess(), tag).ifPresent(items::add);
        }
        return items;
    }

    private static void save(ServerPlayer p, List<ItemStack> items) {
        ListTag list = new ListTag();
        for (ItemStack stack : items) list.add(stack.save(p.registryAccess()));
        data(p).put(KEY, list);
    }

    private static void sync(ServerPlayer p, List<ItemStack> items) {
        PacketDistributor.sendToPlayer(p, new Net.Stored(items));
    }

    private static void say(ServerPlayer p, String text) {
        p.displayClientMessage(Component.literal(text).withStyle(style -> style.withColor(0xB490F0)), true);
    }
}
