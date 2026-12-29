package com.sharkfin.bodymagic.shadow;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

/** 影分身の姿。動かすのはサーバー側の ShadowClone で、ここは見た目だけ */
public class ShadowCloneEntity extends Entity implements GeoEntity {
    /** 動きの種類。順番は ShadowClone の定数と同じ */
    private static final String[] MOVES = {"rise", "ready", "run", "leap", "backflip", "cartwheel", "over", "kick", "strike"};
    /** 下位8ビットが動き、その上が通し番号(同じ動きを続けて出すため) */
    private static final EntityDataAccessor<Integer> ACTION =
            SynchedEntityData.defineId(ShadowCloneEntity.class, EntityDataSerializers.INT);

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    private int played = -1;
    private int steps;
    private double toX;
    private double toY;
    private double toZ;
    private float toYaw;

    public ShadowCloneEntity(EntityType<? extends ShadowCloneEntity> type, Level level) {
        super(type, level);
        noPhysics = true;
    }

    void play(int move) {
        entityData.set(ACTION, ((entityData.get(ACTION) >> 8) + 1 << 8) | move);
    }

    @Override
    public void lerpTo(double x, double y, double z, float yaw, float pitch, int count) {
        toX = x;
        toY = y;
        toZ = z;
        toYaw = yaw;
        steps = 2;
    }

    @Override
    public double lerpTargetX() {
        return steps > 0 ? toX : getX();
    }

    @Override
    public double lerpTargetY() {
        return steps > 0 ? toY : getY();
    }

    @Override
    public double lerpTargetZ() {
        return steps > 0 ? toZ : getZ();
    }

    /** 位置だけ届いた時に、回っている途中の向きで目標を上書きしないようにする */
    @Override
    public float lerpTargetYRot() {
        return steps > 0 ? toYaw : getYRot();
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) {
            // 届いた位置へなめらかに寄せる
            if (steps > 0) {
                setPos(getX() + (toX - getX()) / steps, getY() + (toY - getY()) / steps,
                        getZ() + (toZ - getZ()) / steps);
                setYRot(getYRot() + Mth.wrapDegrees(toYaw - getYRot()) / steps);
                steps--;
            }
        } else if (tickCount > 400) {
            discard();
        }
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "main", 2, state -> {
            int action = entityData.get(ACTION);
            if (action != played) {
                state.getController().forceAnimationReset();
                played = action;
            }
            return state.setAndContinue(RawAnimation.begin().thenPlay(MOVES[action & 0xFF]));
        }));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(ACTION, 0);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
    }
}
