package com.sharkfin.bodymagic.blood;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.sharkfin.bodymagic.Net;
import net.neoforged.neoforge.network.PacketDistributor;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.Commands;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.ArrayList;
import java.util.List;

/** 血魔法の熟練度(当てた回数・倒した数・使った血)と、型ごとの追加ダメージ */
public final class Mastery {
    /** ノコギリの出血、チェーンソーの削り */
    private static final class Wound {
        final LivingEntity victim;
        final ServerPlayer attacker;
        final int interval;
        int left;

        Wound(LivingEntity victim, ServerPlayer attacker, int interval, int left) {
            this.victim = victim;
            this.attacker = attacker;
            this.interval = interval;
            this.left = left;
        }
    }

    private static final List<Wound> WOUNDS = new ArrayList<>();

    static CompoundTag data(ServerPlayer p) {
        CompoundTag all = p.getPersistentData();
        // この中に入れると、死んでも残る
        CompoundTag kept = all.getCompound(Player.PERSISTED_NBT_TAG);
        all.put(Player.PERSISTED_NBT_TAG, kept);
        CompoundTag mine = kept.getCompound("bodymagic");
        kept.put("bodymagic", mine);
        return mine;
    }

    static boolean unlocked(ServerPlayer p, Blade b) {
        if (b.isGun()) return Lineage.kind(p) == 2;
        // クリエイティブでは全部の型を作れる
        if (p.isCreative()) return true;
        CompoundTag d = data(p);
        return d.getInt("hits") >= b.hits && d.getInt("kills") >= b.kills && d.getInt("blood") >= b.blood;
    }

    /** 次に作る型 */
    static Blade selected(ServerPlayer p) {
        if (Lineage.kind(p) == 2) {
            int guns = Blade.values().length - Blade.GUN.ordinal();
            return Blade.values()[Blade.GUN.ordinal() + Math.floorMod(data(p).getInt("gun"), guns)];
        }
        Blade b = Blade.values()[Math.floorMod(data(p).getInt("selected"), Blade.values().length)];
        return unlocked(p, b) ? b : Blade.SWORD;
    }

    /** 解放済みの刃を順番に切り替える */
    public static void cycle(ServerPlayer p) {
        if (Lineage.kind(p) == 2) {
            data(p).putInt("gun", data(p).getInt("gun") + 1);
            Blade gun = selected(p);
            p.displayClientMessage(Component.literal("次に作る銃: " + gun.label + "(血" + gun.cost + ")")
                    .withStyle(style -> style.withColor(0xFF6070)), true);
            sync(p);
            return;
        }
        int i = selected(p).ordinal();
        do {
            i = (i + 1) % Blade.values().length;
        } while (!unlocked(p, Blade.values()[i]));
        choose(p, i);
    }

    /** 次に作る刃を選ぶ。解放していない刃は選べない */
    public static void choose(ServerPlayer p, int index) {
        if (index < 0 || index >= Blade.values().length) return;
        Blade blade = Blade.values()[index];
        if (blade.isGun() || !unlocked(p, blade)) return;
        data(p).putInt("selected", index);
        p.displayClientMessage(Component.literal("次に作る刃: " + blade.label + "(血" + blade.cost + ")")
                .withStyle(style -> style.withColor(0xFF6070)), true);
        sync(p);
    }

    /** 画面に出す血の状態を送る */
    private static void sync(ServerPlayer p) {
        int mask = 0;
        for (Blade b : Blade.values()) {
            if (unlocked(p, b)) mask |= 1 << b.ordinal();
        }
        CompoundTag d = data(p);
        Lineage.sync(p);
        PacketDistributor.sendToPlayer(p, new Net.Arsenal(selected(p).ordinal(), mask,
                d.getInt("hits"), d.getInt("kills"), d.getInt("blood")));
    }

    static void add(ServerPlayer p, String key, int amount) {
        List<Blade> locked = new ArrayList<>();
        for (Blade b : Blade.values()) {
            if (!unlocked(p, b)) locked.add(b);
        }
        data(p).putInt(key, data(p).getInt(key) + amount);
        for (Blade b : locked) {
            if (unlocked(p, b)) {
                p.sendSystemMessage(Component.literal(b.label + "が作れるようになった!(しゃがみ+Vで選ぶ)")
                        .withStyle(ChatFormatting.RED));
                p.level().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 1, 0.7F);
            }
        }
    }

    public static void register() {
        NeoForge.EVENT_BUS.addListener((LivingDamageEvent.Post event) -> {
            var source = event.getSource();
            // 自分で直接斬った時だけ数える(出血などは数えない)
            if (!(source.getEntity() instanceof ServerPlayer p) || source.getDirectEntity() != p
                    || !source.is(DamageTypes.PLAYER_ATTACK) || event.getEntity() == p || event.getNewDamage() <= 0) {
                return;
            }
            Blade blade = Blade.of(p.getMainHandItem());
            if (blade == null) return;
            add(p, "hits", 1);
            Arts.mark(p, event.getEntity());
            if (blade == Blade.SAW) wound(event.getEntity(), p, 20, 100);
            if (blade == Blade.CHAINSAW) wound(event.getEntity(), p, 4, 12);
        });
        NeoForge.EVENT_BUS.addListener((LivingDeathEvent event) -> {
            if (event.getSource().getEntity() instanceof ServerPlayer p && event.getEntity() != p
                    && Blade.of(p.getMainHandItem()) != null) {
                add(p, "kills", 1);
            }
        });
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) -> bleed());
        // 画面の技の表示と手引きに使う
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) -> {
            if (event.getServer().getTickCount() % 10 != 0) return;
            event.getServer().getPlayerList().getPlayers().forEach(Mastery::sync);
        });
        NeoForge.EVENT_BUS.addListener((ServerStoppingEvent event) -> WOUNDS.clear());
        // 確認用: /bloodmagic mastery <当て> <倒し> <血> (チート有効の時だけ)
        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent event) -> event.getDispatcher().register(
                Commands.literal("bloodmagic").requires(s -> s.hasPermission(2))
                        .then(Commands.literal("gauge").then(Commands.argument("value", IntegerArgumentType.integer(0, Gauge.MAX))
                                .executes(c -> {
                                    Gauge.set(c.getSource().getPlayerOrException(), IntegerArgumentType.getInteger(c, "value"));
                                    return 1;
                                })))
                        .then(Commands.literal("mastery")
                        .then(Commands.argument("hits", IntegerArgumentType.integer(0))
                                .then(Commands.argument("kills", IntegerArgumentType.integer(0))
                                        .then(Commands.argument("blood", IntegerArgumentType.integer(0)).executes(c -> {
                                            CompoundTag d = data(c.getSource().getPlayerOrException());
                                            for (String key : new String[]{"hits", "kills", "blood"}) {
                                                d.putInt(key, IntegerArgumentType.getInteger(c, key));
                                            }
                                            return 1;
                                        })))))));
    }

    private static void wound(LivingEntity victim, ServerPlayer attacker, int interval, int length) {
        // 同じ相手には重ねがけしないで、時間を延ばし直す
        WOUNDS.removeIf(w -> w.victim == victim && w.interval == interval);
        WOUNDS.add(new Wound(victim, attacker, interval, length));
    }

    private static void bleed() {
        for (Wound w : new ArrayList<>(WOUNDS)) {
            if (!w.victim.isAlive() || w.victim.isRemoved() || --w.left < 0) {
                WOUNDS.remove(w);
                continue;
            }
            if (w.left % w.interval != 0) continue;
            // 次の攻撃が無敵時間で消えないように、前の値へ戻す
            int invulnerable = w.victim.invulnerableTime;
            w.victim.invulnerableTime = 0;
            w.victim.hurt(w.victim.damageSources().indirectMagic(w.victim, w.attacker), 1.0F);
            w.victim.invulnerableTime = invulnerable;
            if (w.victim.level() instanceof net.minecraft.server.level.ServerLevel level) {
                level.sendParticles(BloodRegistry.DROP.get(), w.victim.getX(), w.victim.getY(0.6), w.victim.getZ(),
                        6, 0.2, 0.25, 0.2, 0);
            }
        }
    }
}
