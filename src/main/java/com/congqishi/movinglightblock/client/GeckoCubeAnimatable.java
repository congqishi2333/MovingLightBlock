package com.congqishi.movinglightblock.client;

import software.bernie.geckolib.animatable.GeoAnimatable;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animatable.instance.SingletonAnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.animation.PlayState;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.animation.AnimatableManager.ControllerRegistrar;

/** A tiny client-only animatable used to drive a GeckoLib model on top of our entity. */
public final class GeckoCubeAnimatable implements GeoAnimatable {
    private final String modelId;
    private final RawAnimation idleAnimation;
    private final AnimatableInstanceCache cache = new SingletonAnimatableInstanceCache(this);
    private long ticks;

    public GeckoCubeAnimatable(String modelId) {
        this.modelId = modelId;
        // Custom folders use Lux Companion's animation naming convention.
        this.idleAnimation = RawAnimation.begin()
                .thenLoop("animation.luxcompanion." + modelId + ".idle");
    }

    public void tick() {
        ticks++;
    }

    public String modelId() {
        return modelId;
    }

    @Override
    public void registerControllers(ControllerRegistrar registrar) {
        registrar.add(new AnimationController<>(this, "idle", 5, this::idle));
    }

    private PlayState idle(AnimationState<GeckoCubeAnimatable> state) {
        state.getController().setAnimation(idleAnimation);
        return PlayState.CONTINUE;
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }

    @Override
    public double getTick(Object instance) {
        return ticks;
    }
}
