package com.seggellion.britannia_mod.appliance;
import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;
class ApplianceHeatTest {
    private static final double EPSILON=1e-12;
    @Test void fullTwentyMinutesAndHalfTenMinutesReachTenAndFive() {
        var full=ApplianceFuel.restore(3,6000,true);assertEquals(10,ApplianceHeat.state(full).targetIntensity());assertEquals(10,ApplianceHeat.fireLevel(full));
        assertEquals(1,ApplianceHeat.heatOutput01(full));
        var half=ApplianceFuel.restore(1,6000,true);assertEquals(5,ApplianceHeat.fireLevel(half));assertEquals(.5,ApplianceHeat.heatOutput01(half));
        assertEquals(3,ApplianceHeat.fireLevel(ApplianceFuel.restore(0,6000,true)));
    }
    @Test void coldWoodAndPendingClaimsProduceNoFireHeatOrSmoke() {
        var fuel=ApplianceFuel.migrateLegacy(63,3000,false);var state=ApplianceHeat.state(fuel);
        assertEquals(3.5,state.effectiveUnits());assertEquals(60,fuel.pendingTinder());
        assertEquals(0,state.targetIntensity());assertEquals(0,state.fireLevel());assertEquals(0,state.heatOutput01());
        for(var kind:ApplianceKind.values())assertEquals(0,ApplianceHeat.smoke(state.fireLevel(),kind).particlesPerSecond());
    }
    @Test void exactFinalTickRemainsLiveEmbersThenClearsWithoutAfterburn() {
        var fuel=ApplianceFuel.restore(0,1,true);var state=ApplianceHeat.state(fuel);
        assertEquals(1,state.fireLevel());assertEquals(ApplianceHeat.MIN_ACTIVE_INTENSITY,state.targetIntensity(),EPSILON);
        assertTrue(state.heatOutput01()>0);assertTrue(ApplianceHeat.smoothVisual(0,state.targetIntensity(),true)>0);
        fuel.tick(true);assertEquals(0,ApplianceHeat.fireLevel(fuel));assertEquals(0,ApplianceHeat.heatOutput01(fuel));
        assertEquals(0,ApplianceHeat.smoothVisual(10,0,false));
    }
    @Test void feedingAndRollingUnitBoundaryUseExactTimeWithoutLevelCounterOrReset() {
        var fuel=ApplianceFuel.restore(1,1,true);double before=ApplianceHeat.state(fuel).targetIntensity();
        fuel.tick(true);double after=ApplianceHeat.state(fuel).targetIntensity();assertEquals(10.0/24000,before-after,EPSILON);
        assertEquals(6000,fuel.currentFuelTicks());assertEquals(2.5,after);
        assertTrue(fuel.addTinder());assertEquals(5,ApplianceHeat.state(fuel).targetIntensity());assertEquals(6000,fuel.currentFuelTicks());
        fuel.tick(true);double decayed=ApplianceHeat.state(fuel).targetIntensity();
        assertEquals(5,ApplianceHeat.fireLevel(fuel));assertTrue(decayed<5);
        assertEquals(.04,ApplianceHeat.smoothVisual(after,decayed,true)-after,EPSILON);
    }
    @Test void pauseReloadAndInvalidFlueDoNotReplenishOrSpendFuel() {
        var fuel=ApplianceFuel.restore(2,1237,true);var initial=fuel.snapshot();
        var loaded=ApplianceFuel.restore(initial);assertEquals(ApplianceHeat.state(fuel),ApplianceHeat.state(loaded));
        assertFalse(loaded.tick(false));assertEquals(1237,loaded.currentFuelTicks());
        for(int n=0;n<10000;n++)assertFalse(loaded.tick(true));assertEquals(0,ApplianceHeat.heatOutput01(loaded));
        assertTrue(loaded.ignite());assertEquals(initial,loaded.snapshot());
    }
    @Test void readOnlyQueriesCannotSpendOrClaimPendingLegacyFuel() {
        var fuel=ApplianceFuel.migrateLegacy(63,27,true);var before=fuel.snapshot();
        for(int n=0;n<1000;n++){ApplianceHeat.state(fuel);ApplianceHeat.heatOutput01(fuel);ApplianceHeat.fireLevel(fuel);}
        assertEquals(before,fuel.snapshot());assertEquals(60,fuel.pendingTinder());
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
            double next = ApplianceHeat.smoothVisual(intensity, ApplianceHeat.MIN_ACTIVE_INTENSITY, true);
            assertTrue(next > 0 && next <= intensity);
            assertTrue(intensity - next <= .04 + EPSILON);
            intensity = next;
        }
        assertEquals(ApplianceHeat.MIN_ACTIVE_INTENSITY, intensity, EPSILON);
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
                ApplianceHeat.smoke(ApplianceHeat.fireLevel(ApplianceFuel.restore(3, 6_000, true)), ApplianceKind.OVEN));
    }
}
