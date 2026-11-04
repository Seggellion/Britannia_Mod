package com.seggellion.britannia_mod.mill;

import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.PlayState;
import software.bernie.geckolib.animation.RawAnimation;

/** Late trackers use the saved work phase instead of starting a fresh local loop. */
final class MillWorkController extends AnimationController<MillBlockEntity> {
    private static final RawAnimation WORK=RawAnimation.begin().thenLoop("animation.grain_mill.work");
    private final MillBlockEntity mill;
    MillWorkController(MillBlockEntity mill) {
        super(mill,"mill_work",0,state->mill.visibleBusy()?state.setAndContinue(WORK):PlayState.STOP);
        this.mill=mill;
    }
    @Override protected double adjustTick(double clientAge) {
        // The base call consumes GeckoLib's reset/transition flags and loads its queued animation.
        // Replacing that lifecycle with an absolute phase leaves a newly-started controller stalled.
        double transition=super.adjustTick(clientAge);
        return getAnimationState()==State.RUNNING?mill.visualWorkTicks():transition;
    }
}
