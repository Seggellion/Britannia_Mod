package com.seggellion.britannia_mod.appliance;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ApplianceHeatTest {
    private static final double EPSILON = 1e-12;

    private static void burn(ApplianceFuel fuel, int ticks) {
        for (int tick = 0; tick < ticks; tick++) {
            assertTrue(fuel.tick(true), "requested active tick ran out of authoritative fuel");
        }
    }

    @Test
    void coldQueuedWoodHasEffectiveFuelButNoFireHeatOrSmoke() {
        var fuel = ApplianceFuel.restore(9, 3_000, false);
        var state = ApplianceHeat.state(fuel);
        assertEquals(9.5, state.effectiveUnits(), EPSILON);
        assertTrue(fuel.hasWood());
        assertEquals(0, state.targetIntensity());
        assertEquals(0, state.fireLevel());
        assertEquals(0, ApplianceHeat.heatOutput01(fuel));
        for (ApplianceKind kind : ApplianceKind.values()) {
            assertEquals(0, ApplianceHeat.smoke(state.fireLevel(), kind).particlesPerSecond());
        }
    }

    @Test
    void oneTinderRemainsAnActiveEmberAt5999TicksAndClearsExactlyAt6000() {
        var fuel = new ApplianceFuel();
        assertTrue(fuel.addTinder());
        assertTrue(fuel.ignite());
        assertEquals(1, ApplianceHeat.fireLevel(fuel));
        burn(fuel, 5_999);
        var last = ApplianceHeat.state(fuel);
        assertEquals(1.0 / 6_000, last.effectiveUnits(), EPSILON);
        assertEquals(1, last.fireLevel());
        assertTrue(last.targetIntensity() > 0 && last.heatOutput01() > 0);
        assertTrue(ApplianceHeat.smoothVisual(0, last.targetIntensity(), fuel.ignited()) > 0);
        assertTrue(ApplianceHeat.smoke(last.fireLevel(), ApplianceKind.FIREPLACE).particlesPerSecond() > 0);
        burn(fuel, 1);
        var exhausted = ApplianceHeat.state(fuel);
        assertEquals(0, exhausted.effectiveUnits());
        assertEquals(0, exhausted.targetIntensity());
        assertEquals(0, exhausted.fireLevel());
        assertEquals(0, exhausted.heatOutput01());
        assertFalse(fuel.hasWood());
        assertEquals(0, ApplianceHeat.smoothVisual(10, exhausted.targetIntensity(), fuel.ignited()));
        assertEquals(0, ApplianceHeat.smoke(exhausted.fireLevel(), ApplianceKind.FIREPLACE).particlesPerSecond());
    }

    @Test
    void movingTheNextQueuedUnitIntoCurrentHasOnlyOneTicksFractionalDecay() {
        var fuel = ApplianceFuel.restore(1, 1, true);
        var before = ApplianceHeat.state(fuel);
        assertEquals(2, before.fireLevel());
        burn(fuel, 1);
        var after = ApplianceHeat.state(fuel);
        assertTrue(fuel.ignited());
        assertEquals(0, fuel.queuedTinder());
        assertEquals(6_000, fuel.currentFuelTicks());
        assertEquals(1, after.fireLevel());
        assertEquals(1.0 / 6_000, before.targetIntensity() - after.targetIntensity(), EPSILON);
        assertEquals(after.targetIntensity(), ApplianceHeat.smoothVisual(
                before.targetIntensity(), after.targetIntensity(), true), EPSILON);
    }

    @Test
    void decayAndFeedingUseTheRemainingFractionRatherThanWholeItemCount() {
        var fuel = ApplianceFuel.restore(4, 6_000, true);
        assertEquals(5, ApplianceHeat.state(fuel).targetIntensity());
        burn(fuel, 3_000);
        var beforeFeed = ApplianceHeat.state(fuel);
        assertEquals(4.5, beforeFeed.effectiveUnits(), EPSILON);
        assertEquals(5, beforeFeed.fireLevel());
        assertEquals(.45, beforeFeed.heatOutput01(), EPSILON);
        assertTrue(fuel.addTinder());
        var afterFeed = ApplianceHeat.state(fuel);
        assertEquals(5.5, afterFeed.targetIntensity(), EPSILON);
        assertEquals(6, afterFeed.fireLevel());
        assertEquals(.55, afterFeed.heatOutput01(), EPSILON);
        assertEquals(3_000, fuel.currentFuelTicks(), "stoking cannot reset the active unit");
        assertEquals(.04, ApplianceHeat.smoothVisual(beforeFeed.targetIntensity(),
                afterFeed.targetIntensity(), true) - beforeFeed.targetIntensity(), EPSILON);
    }

    @Test
    void feedingOnTheLastTickStokesWithoutResettingPartialTime() {
        var fuel = ApplianceFuel.restore(0, 1, true);
        assertEquals(1, ApplianceHeat.fireLevel(fuel));
        assertTrue(fuel.addTinder());
        assertEquals(2, ApplianceHeat.fireLevel(fuel));
        assertEquals(1, fuel.currentFuelTicks());
        burn(fuel, 1);
        assertEquals(1, ApplianceHeat.state(fuel).targetIntensity());
        assertEquals(6_000, fuel.currentFuelTicks());
        burn(fuel, 6_000);
        assertEquals(0, ApplianceHeat.fireLevel(fuel));
    }

    @Test
    void fullReserveHoldsTenUntilTheActualRemainingFuelFallsBelowTen() {
        var fuel = ApplianceFuel.restore(63, 6_000, true);
        var full = fuel.snapshot();
        assertFalse(fuel.addTinder());
        assertEquals(full, fuel.snapshot());
        assertEquals(64, ApplianceHeat.state(fuel).effectiveUnits());
        assertEquals(10, ApplianceHeat.state(fuel).targetIntensity());
        assertEquals(1, ApplianceHeat.heatOutput01(fuel));
        burn(fuel, 54 * 6_000);
        assertEquals(10, ApplianceHeat.state(fuel).effectiveUnits());
        assertEquals(10, ApplianceHeat.state(fuel).targetIntensity());
        burn(fuel, 1);
        var descending = ApplianceHeat.state(fuel);
        assertEquals(10, descending.fireLevel());
        assertEquals(10 - 1.0 / 6_000, descending.targetIntensity(), EPSILON);
        assertTrue(descending.heatOutput01() < 1);
        assertTrue(fuel.addTinder());
        assertEquals(10, ApplianceHeat.state(fuel).targetIntensity());
        assertEquals(1, ApplianceHeat.heatOutput01(fuel));
    }

    @Test
    void pausedPartialAndReloadedFuelNeverGainHeatOrTimeUntilExplicitIgnition() {
        var original = ApplianceFuel.restore(2, 1_237, true);
        var before = ApplianceHeat.state(original);
        var activeReload = ApplianceFuel.restore(original.snapshot());
        assertEquals(before, ApplianceHeat.state(activeReload));
        original.extinguish();
        var saved = original.snapshot();
        var reloaded = ApplianceFuel.restore(saved);
        for (int tick = 0; tick < 10_000; tick++) assertFalse(reloaded.tick(true));
        assertEquals(saved, reloaded.snapshot());
        assertEquals(before.effectiveUnits(), ApplianceHeat.state(reloaded).effectiveUnits(), EPSILON);
        assertEquals(0, ApplianceHeat.heatOutput01(reloaded));
        assertEquals(0, ApplianceHeat.fireLevel(reloaded));
        assertTrue(reloaded.ignite());
        assertEquals(before, ApplianceHeat.state(reloaded));
        assertEquals(1_237, reloaded.currentFuelTicks());
    }

    @Test
    void invalidFluePauseAndPostExhaustionFeedingDoNotAutomaticallyRelight() {
        var fuel = ApplianceFuel.restore(0, 1, true);
        assertFalse(fuel.tick(false));
        assertEquals(1, fuel.currentFuelTicks());
        assertEquals(0, ApplianceHeat.fireLevel(fuel));
        assertTrue(fuel.ignite());
        burn(fuel, 1);
        assertTrue(fuel.addTinder());
        assertTrue(fuel.hasWood());
        assertFalse(fuel.ignited());
        assertEquals(1, ApplianceHeat.state(fuel).effectiveUnits());
        assertEquals(0, ApplianceHeat.heatOutput01(fuel));
        assertTrue(fuel.ignite());
        assertEquals(1, ApplianceHeat.fireLevel(fuel));
        assertEquals(6_000, fuel.currentFuelTicks());
    }

    @Test
    void everyQueryIsReadOnlyEvenForFullActiveAndColdPartialStates() {
        for (var fuel : new ApplianceFuel[]{ApplianceFuel.restore(63, 6_000, true),
                ApplianceFuel.restore(4, 27, false), new ApplianceFuel()}) {
            var before = fuel.snapshot();
            for (int query = 0; query < 1_000; query++) {
                var state = ApplianceHeat.state(fuel);
                ApplianceHeat.state(before);
                ApplianceHeat.fireLevel(fuel);
                ApplianceHeat.heatOutput01(fuel);
                ApplianceHeat.smoke(state.fireLevel(), ApplianceKind.OVEN);
            }
            assertEquals(before, fuel.snapshot(), "heat/smoke queries must never spend, queue or ignite fuel");
        }
    }

    @Test
    void smoothingApproachesStokingAndDecayWithoutOvershootOrTierPops() {
        double intensity = 0;
        for (int tick = 0; tick < 300; tick++) {
            double next = ApplianceHeat.smoothVisual(intensity, 10, true);
            assertTrue(next > 0 && next >= intensity && next <= 10);
            assertTrue(next - intensity <= .04 + EPSILON);
            intensity = next;
        }
        assertEquals(10, intensity, EPSILON);
        for (int tick = 0; tick < 300; tick++) {
            double next = ApplianceHeat.smoothVisual(intensity, 1.0 / 6_000, true);
            assertTrue(next > 0 && next <= intensity);
            assertTrue(intensity - next <= .04 + EPSILON);
            intensity = next;
        }
        assertEquals(1.0 / 6_000, intensity, EPSILON);
    }

    @Test
    void coldAndExactExhaustionClearInterpolationImmediately() {
        for (double previous : new double[]{0, .01, 1, 5, 10, Double.NaN}) {
            assertEquals(0, ApplianceHeat.smoothVisual(previous, 0, false));
        }
        assertTrue(ApplianceHeat.smoothVisual(0, 0, true) > 0,
                "an active ember cannot be extinguished by rounded interpolation input");
        assertEquals(10, ApplianceHeat.smoothVisual(99, 99, true));
        assertEquals(.04, ApplianceHeat.smoothVisual(-5, 1, true), EPSILON);
        assertThrows(IllegalArgumentException.class, () -> ApplianceHeat.smoothVisual(Double.NaN, 1, true));
        assertThrows(IllegalArgumentException.class, () -> ApplianceHeat.smoothVisual(1, Double.POSITIVE_INFINITY, true));
    }

    @Test
    void smokeProgressionHasBoundedMonotonicRateSizeRiseAndControlledVariation() {
        var previous = ApplianceHeat.smoke(0, ApplianceKind.FIREPLACE);
        assertEquals(0, previous.particlesPerSecond());
        for (int level = 1; level <= 10; level++) {
            var profile = ApplianceHeat.smoke(level, ApplianceKind.FIREPLACE);
            assertTrue(profile.particlesPerSecond() > previous.particlesPerSecond());
            assertTrue(profile.particleScale() >= previous.particleScale());
            assertTrue(profile.riseVelocity() >= previous.riseVelocity());
            assertTrue(profile.horizontalSpread() >= previous.horizontalSpread());
            assertTrue(profile.velocityVariation() >= previous.velocityVariation());
            assertTrue(profile.particlesPerSecond() <= 10 && profile.particleScale() <= 1.4
                    && profile.riseVelocity() <= .052 && profile.horizontalSpread() <= .14
                    && profile.velocityVariation() <= .25);
            previous = profile;
        }
        assertEquals(.4, ApplianceHeat.smoke(1, ApplianceKind.FIREPLACE).particlesPerSecond());
        assertEquals(4, ApplianceHeat.smoke(5, ApplianceKind.FIREPLACE).particlesPerSecond());
        assertEquals(10, ApplianceHeat.smoke(10, ApplianceKind.FIREPLACE).particlesPerSecond());
    }

    @Test
    void ovenPlumeHasThreeQuarterRateAndNeverExceedsItsMaximumForReserveOrBadLevel() {
        for (int level = 0; level <= 10; level++) {
            var fireplace = ApplianceHeat.smoke(level, ApplianceKind.FIREPLACE);
            var oven = ApplianceHeat.smoke(level, ApplianceKind.OVEN);
            assertEquals(fireplace.particlesPerSecond() * .75, oven.particlesPerSecond(), EPSILON);
            assertEquals(fireplace.particleScale(), oven.particleScale());
            assertEquals(fireplace.riseVelocity(), oven.riseVelocity());
        }
        assertEquals(0, ApplianceHeat.smoke(-1, ApplianceKind.OVEN).particlesPerSecond());
        assertEquals(7.5, ApplianceHeat.smoke(Integer.MAX_VALUE, ApplianceKind.OVEN).particlesPerSecond());
        assertEquals(ApplianceHeat.smoke(10, ApplianceKind.OVEN),
                ApplianceHeat.smoke(ApplianceHeat.fireLevel(ApplianceFuel.restore(63, 6_000, true)), ApplianceKind.OVEN));
    }
}
