package com.sharkfin.bodymagic.blood;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** 自作の音。音そのものは tools/sound_nf.py がビルドの時に作る */
public final class BloodSounds {
    private static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(Registries.SOUND_EVENT, "bodymagic");

    public static final DeferredHolder<SoundEvent, SoundEvent> GUN_PISTOL = add("gun_pistol");
    public static final DeferredHolder<SoundEvent, SoundEvent> GUN_DUAL = add("gun_dual");
    public static final DeferredHolder<SoundEvent, SoundEvent> GUN_RIFLE = add("gun_rifle");
    public static final DeferredHolder<SoundEvent, SoundEvent> GUN_SHOTGUN = add("gun_shotgun");
    public static final DeferredHolder<SoundEvent, SoundEvent> GUN_SNIPER = add("gun_sniper");
    public static final DeferredHolder<SoundEvent, SoundEvent> GUN_MG = add("gun_mg");
    public static final DeferredHolder<SoundEvent, SoundEvent> GUN_ROCKET = add("gun_rocket");
    public static final DeferredHolder<SoundEvent, SoundEvent> ROCKET_EXPLODE = add("rocket_explode");
    public static final DeferredHolder<SoundEvent, SoundEvent> PULL_BACK = add("pull_back");
    public static final DeferredHolder<SoundEvent, SoundEvent> PULL_FORWARD = add("pull_forward");
    public static final DeferredHolder<SoundEvent, SoundEvent> ROCKET_LOAD = add("rocket_load");
    public static final DeferredHolder<SoundEvent, SoundEvent> BITE = add("bite");
    public static final DeferredHolder<SoundEvent, SoundEvent> HEARTBEAT = add("heartbeat");
    public static final DeferredHolder<SoundEvent, SoundEvent> FORGE_FLOW = add("forge_flow");
    public static final DeferredHolder<SoundEvent, SoundEvent> FORGE_GATHER = add("forge_gather");
    public static final DeferredHolder<SoundEvent, SoundEvent> FORGE_ERUPT = add("forge_erupt");
    public static final DeferredHolder<SoundEvent, SoundEvent> FORGE_HARDEN = add("forge_harden");
    public static final DeferredHolder<SoundEvent, SoundEvent> GUN_BREAK = add("gun_break");
    public static final DeferredHolder<SoundEvent, SoundEvent> HEADSHOT = add("headshot");

    private static DeferredHolder<SoundEvent, SoundEvent> add(String name) {
        return SOUNDS.register(name, () -> SoundEvent.createVariableRangeEvent(
                ResourceLocation.fromNamespaceAndPath("bodymagic", name)));
    }

    public static void register(IEventBus bus) {
        SOUNDS.register(bus);
    }
}
