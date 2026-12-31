package com.sharkfin.bodymagic.art;

import com.sharkfin.bodymagic.Net;
import com.sharkfin.bodymagic.blood.BloodBlade;
import com.sharkfin.bodymagic.blood.BloodRegistry;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** 血の武器と髪の刀が当たった時の演出: 斬り筋の光、飛び散る線、画面の揺れ。3回続けて当てると大きくなる */
public final class HitFx {
    private static final Meter.Effects EFFECTS = new Meter.Effects();
    private static final Map<UUID, int[]> COMBO = new HashMap<>(); // 最後に当てた時刻と、続けた回数

    private static void hit(LivingDamageEvent.Post event) {
        if (event.getSource().getEntity() instanceof ServerPlayer who) {
            System.out.println("[hitfx] type=" + event.getSource().type().msgId() + " direct="
                    + (event.getSource().getDirectEntity() == who) + " dmg=" + event.getNewDamage() + " held="
                    + who.getMainHandItem().getItem() + " time=" + who.level().getGameTime());
        }
        if (!(event.getSource().getEntity() instanceof ServerPlayer p) || event.getSource().getDirectEntity() != p
                || !event.getSource().is(DamageTypes.PLAYER_ATTACK) || event.getNewDamage() <= 0) return;
        ItemStack held = p.getMainHandItem();
        Item color;
        if (held.getItem() instanceof BloodBlade) color = BloodRegistry.EDGE.get();
        else if (held.is(BloodRegistry.HAIR_BLADE.get())) color = BloodRegistry.HAIR_LIGHT.get();
        else return;
        ServerLevel level = p.serverLevel();
        int now = (int) level.getGameTime();
        int[] combo = COMBO.computeIfAbsent(p.getUUID(), id -> new int[]{-100, 0});
        if (combo[0] == now) return; // 1回の振りで何体当たっても1回
        combo[1] = now - combo[0] <= 30 ? combo[1] + 1 : 1;
        combo[0] = now;
        boolean strong = combo[1] % 3 == 0;
        LivingEntity t = event.getEntity();

        Vec3 look = p.getLookAngle();
        Vec3 right = look.cross(new Vec3(0, 1, 0)).normalize();
        Vec3 up = right.cross(look).normalize();
        Vec3 center = t.position().add(0, t.getBbHeight() * 0.62, 0).subtract(look.scale(0.45));
        double tilt = (combo[1] % 2 == 0 ? 0.6 : -0.6) + (p.getRandom().nextDouble() - 0.5) * 0.4;
        streak(level, center, right, up, tilt, strong ? 1.7 : 1.05, strong ? 0.13 : 0.08, color);
        if (strong) streak(level, center, right, up, -tilt, 1.7, 0.13, color);

        // 斬り筋と垂直に飛ぶ線
        Vec3 along = right.scale(Math.cos(tilt)).add(up.scale(Math.sin(tilt)));
        Vec3 side = right.scale(-Math.sin(tilt)).add(up.scale(Math.cos(tilt)));
        int count = strong ? 14 : 7;
        Vec3[] from = new Vec3[count];
        Vec3[] way = new Vec3[count];
        for (int i = 0; i < count; i++) {
            from[i] = center.add(along.scale((p.getRandom().nextDouble() - 0.5) * 0.9));
            way[i] = side.scale((i % 2 == 0 ? 1 : -1) * (0.16 + p.getRandom().nextDouble() * 0.16))
                    .add(look.scale(p.getRandom().nextDouble() * 0.12));
        }
        EFFECTS.add(7, (shapes, age) -> {
            for (int i = 0; i < count; i++) {
                Vec3 head = from[i].add(way[i].scale(age)).add(0, -0.015 * age * age, 0);
                shapes.seg(level, head.subtract(way[i].scale(1.1)), head, 0.045 * (1 - age / 8.0), color);
            }
        });
        if (strong) {
            Vec3 ground = t.position().add(0, 0.08, 0);
            EFFECTS.add(8, (shapes, age) -> Meter.ring(shapes, level, ground, new Vec3(0, 1, 0), 0.4 + age * 0.32,
                    0.09 * (1 - age / 9.0), color));
            Meter.sound(level, center, SoundEvents.PLAYER_ATTACK_CRIT, 1.2F, 0.7F);
        }
        PacketDistributor.sendToPlayer(p, new Net.Shake(strong ? 10 : 4));
    }

    /** 中ほどが太く、両端が細い一本の斬り筋。一瞬で伸びて細くなって消える */
    private static void streak(ServerLevel level, Vec3 center, Vec3 right, Vec3 up, double tilt, double half,
                               double width, Item color) {
        Vec3 along = right.scale(Math.cos(tilt)).add(up.scale(Math.sin(tilt)));
        EFFECTS.add(6, (shapes, age) -> {
            double reach = half * Math.min(1, age / 2.0);
            double w = width * Math.min(1, (7 - age) / 4.0);
            Vec3 a = center.subtract(along.scale(reach));
            Vec3 b = center.add(along.scale(reach));
            shapes.seg(level, a, a.lerp(b, 0.25), w * 0.35, color);
            shapes.seg(level, a.lerp(b, 0.25), a.lerp(b, 0.75), w, color);
            shapes.seg(level, a.lerp(b, 0.75), b, w * 0.35, color);
        });
    }

    public static void register() {
        NeoForge.EVENT_BUS.addListener(HitFx::hit);
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) -> EFFECTS.tick());
        NeoForge.EVENT_BUS.addListener((ServerStoppingEvent event) -> {
            EFFECTS.clear();
            COMBO.clear();
        });
    }
}
