package com.seggellion.britannia_mod.client.appliance;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.seggellion.britannia_mod.appliance.ApplianceHeat;
import com.seggellion.britannia_mod.appliance.ApplianceKind;
import org.junit.jupiter.api.Test;

class ApplianceFireVisualTest {
    private static final double EPSILON = 1e-10;

    @Test
    void fireplaceFiveRetainsBenchmarkWhileTenExpandsWithinItsLintel() {
        var five = ApplianceFireShape.volume(ApplianceKind.FIREPLACE, 3, 5);
        var ten = ApplianceFireShape.volume(ApplianceKind.FIREPLACE, 3, 10);
        assertEquals(.75, five.width());
        assertEquals(.65, five.depth());
        assertEquals(1.1, five.height());
        assertEquals(1.8, ten.width());
        assertEquals(1.3, ten.depth());
        assertEquals(1.25, ten.height());
        assertTrue(ten.baseY() + ten.height() < 1.625);
        assertEquals(five, ApplianceFireShape.volume(ApplianceKind.FIREPLACE, 2, 5));
    }

    @Test
    void revisedOvenUsesItsFullWidthAndLegacyOvenKeepsItsRecordedNarrowVolume() {
        var revised = ApplianceFireShape.volume(ApplianceKind.OVEN, 3, 10);
        var legacy = ApplianceFireShape.volume(ApplianceKind.OVEN, 2, 10);
        assertEquals(1.8, revised.width());
        assertTrue(revised.baseY() >= .375 && revised.baseY() + revised.height() < 1.875);
        assertTrue(legacy.width() < 1);
        assertTrue(legacy.baseY() >= 1 && legacy.baseY() + legacy.height() < 1.84);
        assertTrue(revised.height() > legacy.height());
        assertTrue(ApplianceFireShape.volume(ApplianceKind.OVEN, 3, 5).height()
                < ApplianceFireShape.volume(ApplianceKind.FIREPLACE, 3, 5).height());
    }

    @Test
    void everyAnimatedShellVertexStaysInsideItsActualFireboxAtEveryBand() {
        for (ApplianceKind kind : ApplianceKind.values()) for (int version : new int[]{2, 3, 4, 5, 6, 7}) {
            var envelope = ApplianceFireShape.envelope(kind, version);
            for (double intensity : new double[]{1.0 / com.seggellion.britannia_mod.appliance.ApplianceFuel.TICKS_PER_TINDER, .25, 1, 2, 4, 5, 7, 9, 10}) {
                var volume = ApplianceFireShape.volume(kind, version, intensity);
                for (int tick = 0; tick < 256; tick += 7) for (int tongue = 0; tongue < ApplianceFireShape.TONGUES; tongue++) {
                    for (int ring = 0; ring < ApplianceFireShape.RINGS; ring++) for (int side = 0; side < ApplianceFireShape.SIDES; side++) {
                        var point = ApplianceFireShape.tonguePoint(volume, tongue, ring, side, tick + .37, 1.93);
                        assertTrue(point.x() > envelope.minX() && point.x() < envelope.maxX(), "tongue entered side masonry");
                        assertTrue(point.z() > envelope.frontZ() && point.z() < envelope.rearZ(), "tongue crossed front/rear bounds");
                        assertTrue(point.y() > envelope.floorY() && point.y() < envelope.ceilingY(), "tongue crossed floor/lintel/content support");
                        assertTrue(Math.abs(point.x() - .5) <= volume.width() / 2 + EPSILON);
                        assertTrue(Math.abs(point.z() - volume.centerZ()) <= volume.depth() / 2 + EPSILON);
                    }
                }
            }
        }
    }

    @Test
    void emberBandIsRestrainedAndCurvedTonguesVarySmoothlyWithoutTierPops() {
        var ember = ApplianceFireShape.volume(ApplianceKind.FIREPLACE, 3, 1);
        assertTrue(ember.height() <= .12);
        var five = ApplianceFireShape.volume(ApplianceKind.FIREPLACE, 3, 5);
        var after = ApplianceFireShape.volume(ApplianceKind.FIREPLACE, 3, 5.00001);
        assertTrue(Math.abs(after.width() - five.width()) < .0001);
        var a = ApplianceFireShape.tonguePoint(five, 0, 3, 2, 11, .71);
        var b = ApplianceFireShape.tonguePoint(five, 0, 3, 2, 11.01, .71);
        assertTrue(Math.abs(a.x() - b.x()) < .01 && Math.abs(a.z() - b.z()) < .01);
        assertNotEquals(a, ApplianceFireShape.tonguePoint(five, 0, 3, 2, 25, .71));
        assertEquals(a, ApplianceFireShape.tonguePoint(five, 0, 3, 2, 11, .71));
    }

    @Test
    void lateJoinInitializesAtCurrentFuelInsteadOfAColdVisualRamp() {
        var active = new ApplianceFireVisualState(90, 2.3, true);
        active.update(90, 2.3, true);
        assertEquals(2.3, active.intensity(0), EPSILON);
        assertEquals(2.3, active.intensity(1), EPSILON);
        assertEquals(3, active.woodUnits(.5f), EPSILON);
        var cold = new ApplianceFireVisualState(90, 2.3, false);
        assertEquals(0, cold.intensity(1));
        assertEquals(3, cold.woodUnits(1), EPSILON);
    }

    @Test
    void repeatedRenderFramesCannotAdvanceSmoothingMoreThanOncePerClientTick() {
        var visual = new ApplianceFireVisualState(10, 2, true);
        for (int frame = 0; frame < 200; frame++) visual.update(10, 3.6, true);
        assertEquals(2, visual.intensity(1));
        visual.update(11, 3.6, true);
        assertEquals(2.04, visual.intensity(1), EPSILON);
        for (int frame = 0; frame < 200; frame++) visual.update(11, 3.6, true);
        assertEquals(2.04, visual.intensity(1), EPSILON);
        visual.update(12, .8, true);
        assertEquals(2, visual.intensity(1), EPSILON);
    }

    @Test
    void extinctionClearsAllGlowImmediatelyWhileColdFuelKeepsOnlyWood() {
        var visual = new ApplianceFireVisualState(10, 10, true);
        visual.update(10, 10, false);
        assertEquals(0, visual.intensity(0));
        assertEquals(0, visual.intensity(1));
        assertEquals(10, visual.woodUnits(1));
        visual.update(10, 0, false);
        assertEquals(0, visual.woodUnits(0));
        assertEquals(0, visual.woodUnits(1));
    }

    @Test
    void anAlreadySeenColdApplianceRampsOnActualIgnitionAndNeverExtinguishesAnActiveEmber() {
        var visual = new ApplianceFireVisualState(10, 6, false);
        visual.update(10, 6, true);
        assertEquals(.04, visual.intensity(1), EPSILON);
        assertTrue(visual.intensity(0) > 0);
        visual.update(11, 1.0 / com.seggellion.britannia_mod.appliance.ApplianceFuel.TICKS_PER_TINDER, true);
        assertEquals(ApplianceHeat.MIN_ACTIVE_INTENSITY, visual.intensity(1), EPSILON);
        visual.update(11, 0, true);
        assertEquals(0, visual.intensity(0));
        assertEquals(0, visual.woodUnits(1));
    }

    @Test
    void acceptedStokingSnapsEvenWithinTheSameTickWhileFlamesRemainContinuous() {
        var visual = new ApplianceFireVisualState(10, 2.4, true, 3);
        visual.update(10, 3.4, true, 4);
        for(float partial:new float[]{0,.1f,.5f,1}) assertEquals(4,visual.woodUnits(partial));
        assertEquals(2.4,visual.intensity(1),EPSILON);
        visual.update(10, 4.4, true, 5);
        assertEquals(5,visual.woodUnits(0));
        visual.update(11, 4.4, true, 5);
        assertEquals(2.44,visual.intensity(1),EPSILON);
        visual.update(11, 4.3, true, 5); // no accepted addition and no false growth
        assertEquals(5,visual.woodUnits(.5f));
        visual.update(1, 1.1, false, 2); // reload/time discontinuity
        assertEquals(2,visual.woodUnits(0));assertEquals(0,visual.intensity(1));
        var late=new ApplianceFireVisualState(900,9.1,true,10);
        assertEquals(10,late.woodUnits(0));assertEquals(9.1,late.intensity(0));
        late.update(901,9.1,true,10);assertEquals(10,late.woodUnits(1));
    }

    @Test
    void offscreenElapsedTicksRemainBoundedAndBadVisualInputCannotProduceInvalidMeshes() {
        var visual = new ApplianceFireVisualState(10, .4, true);
        visual.update(60, 10, true);
        assertEquals(2.4, visual.intensity(1), EPSILON);
        visual.update(310, 10, true);
        assertEquals(10, visual.intensity(1));
        visual.update(311, Double.NaN, true);
        assertEquals(0, visual.intensity(1));
        assertEquals(0, visual.woodUnits(1));
    }
}
