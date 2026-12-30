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
    public static final DeferredHolder<SoundEvent, SoundEvent> BLADE_BITE = add("blade_bite");
    public static final DeferredHolder<SoundEvent, SoundEvent> BLADE_FLOW = add("blade_flow");
    public static final DeferredHolder<SoundEvent, SoundEvent> BLADE_GATHER = add("blade_gather");
    public static final DeferredHolder<SoundEvent, SoundEvent> BLADE_ERUPT = add("blade_erupt");
    public static final DeferredHolder<SoundEvent, SoundEvent> BLADE_HARDEN = add("blade_harden");
    public static final DeferredHolder<SoundEvent, SoundEvent> BLADE_FINISH = add("blade_finish");
    public static final DeferredHolder<SoundEvent, SoundEvent> BLADE_BREAK = add("blade_break");
    public static final DeferredHolder<SoundEvent, SoundEvent> BLOOD_HIT = add("blood_hit");
    public static final DeferredHolder<SoundEvent, SoundEvent> BLOOD_BURST = add("blood_burst");
    public static final DeferredHolder<SoundEvent, SoundEvent> BLOOD_SPLASH = add("blood_splash");
    public static final DeferredHolder<SoundEvent, SoundEvent> BLOOD_SHOOT = add("blood_shoot");
    public static final DeferredHolder<SoundEvent, SoundEvent> BLOOD_PLACE = add("blood_place");
    public static final DeferredHolder<SoundEvent, SoundEvent> BLOOD_EXPLODE = add("blood_explode");
    public static final DeferredHolder<SoundEvent, SoundEvent> BLOOD_SWITCH = add("blood_switch");
    public static final DeferredHolder<SoundEvent, SoundEvent> BOTTLE_FILL = add("bottle_fill");
    public static final DeferredHolder<SoundEvent, SoundEvent> HEAT_SHOOT = add("heat_shoot");
    public static final DeferredHolder<SoundEvent, SoundEvent> COLD_SHOOT = add("cold_shoot");
    public static final DeferredHolder<SoundEvent, SoundEvent> BOIL = add("boil");
    public static final DeferredHolder<SoundEvent, SoundEvent> FROST_SHATTER = add("frost_shatter");
    public static final DeferredHolder<SoundEvent, SoundEvent> SWITCH_COLD = add("switch_cold");
    public static final DeferredHolder<SoundEvent, SoundEvent> SWITCH_HEAT = add("switch_heat");
    public static final DeferredHolder<SoundEvent, SoundEvent> SHADOW_RISE = add("shadow_rise");
    public static final DeferredHolder<SoundEvent, SoundEvent> SHADOW_STAB = add("shadow_stab");
    public static final DeferredHolder<SoundEvent, SoundEvent> SHADOW_GROWL = add("shadow_growl");
    public static final DeferredHolder<SoundEvent, SoundEvent> SHADOW_BITE = add("shadow_bite");
    public static final DeferredHolder<SoundEvent, SoundEvent> SHADOW_SWALLOW = add("shadow_swallow");
    public static final DeferredHolder<SoundEvent, SoundEvent> SHADOW_HIT = add("shadow_hit");
    public static final DeferredHolder<SoundEvent, SoundEvent> SHADOW_SMASH = add("shadow_smash");
    public static final DeferredHolder<SoundEvent, SoundEvent> SHADOW_STEP = add("shadow_step");
    public static final DeferredHolder<SoundEvent, SoundEvent> SHADOW_SWING = add("shadow_swing");
    public static final DeferredHolder<SoundEvent, SoundEvent> SHADOW_BREAK = add("shadow_break");
    public static final DeferredHolder<SoundEvent, SoundEvent> SHADOW_BIND = add("shadow_bind");
    public static final DeferredHolder<SoundEvent, SoundEvent> SHADOW_BLOOM = add("shadow_bloom");
    public static final DeferredHolder<SoundEvent, SoundEvent> SHADOW_CHANGE = add("shadow_change");
    public static final DeferredHolder<SoundEvent, SoundEvent> SHADOW_STORE = add("shadow_store");
    public static final DeferredHolder<SoundEvent, SoundEvent> HAIR_BIND = add("hair_bind");
    public static final DeferredHolder<SoundEvent, SoundEvent> HAIR_WHIP = add("hair_whip");
    public static final DeferredHolder<SoundEvent, SoundEvent> HAIR_NEEDLE = add("hair_needle");
    public static final DeferredHolder<SoundEvent, SoundEvent> HAIR_HIT = add("hair_hit");
    public static final DeferredHolder<SoundEvent, SoundEvent> HAIR_SHIELD = add("hair_shield");
    public static final DeferredHolder<SoundEvent, SoundEvent> HAIR_BLOCK = add("hair_block");
    public static final DeferredHolder<SoundEvent, SoundEvent> HAIR_SNAP = add("hair_snap");
    public static final DeferredHolder<SoundEvent, SoundEvent> HAIR_SWITCH = add("hair_switch");
    public static final DeferredHolder<SoundEvent, SoundEvent> VOICE_CLAP = add("voice_clap");
    public static final DeferredHolder<SoundEvent, SoundEvent> VOICE_SNAP = add("voice_snap");
    public static final DeferredHolder<SoundEvent, SoundEvent> VOICE_ECHO = add("voice_echo");
    public static final DeferredHolder<SoundEvent, SoundEvent> VOICE_SHOUT = add("voice_shout");

    private static DeferredHolder<SoundEvent, SoundEvent> add(String name) {
        return SOUNDS.register(name, () -> SoundEvent.createVariableRangeEvent(
                ResourceLocation.fromNamespaceAndPath("bodymagic", name)));
    }

    public static void register(IEventBus bus) {
        SOUNDS.register(bus);
    }
}
