package com.seggellion.britannia_mod.appliance;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ApplianceFuelTest {
    private static void burn(ApplianceFuel fuel, int ticks) {
        for (int i = 0; i < ticks; i++) {
            assertTrue(fuel.tick(true), "each requested active tick should consume available fuel");
        }
    }

    @Test
    void emptyFuelCannotIgniteOrLeavePermanentWood() {
        var fuel = new ApplianceFuel();
        assertEquals(ApplianceFuel.Visual.EMPTY, fuel.visual());
        assertFalse(fuel.ignite());
        assertFalse(fuel.tick(true));
        assertFalse(fuel.hasWood());
    }

    @Test
    void tinderIsVisibleBeforeIgnitionAndOnlySuccessfulFirstIgnitionConsumesQueuedUnit() {
        var fuel = new ApplianceFuel();
        assertTrue(fuel.addTinder());
        assertEquals(ApplianceFuel.Visual.LOADED, fuel.visual());
        assertEquals(1, fuel.queuedTinder());
        assertTrue(fuel.ignite());
        assertEquals(0, fuel.queuedTinder());
        assertEquals(6_000, fuel.currentFuelTicks());
        assertEquals(ApplianceFuel.Visual.LIT, fuel.visual());
        assertFalse(fuel.ignite(), "repeat ignition cannot damage tool or replenish time");
        assertEquals(6_000, fuel.currentFuelTicks());
    }

    @Test
    void oneUnitLastsExactly6000ActiveTicks() {
        var fuel = new ApplianceFuel();
        fuel.addTinder();
        fuel.ignite();
        burn(fuel, 5_999);
        assertTrue(fuel.ignited());
        assertEquals(1, fuel.currentFuelTicks());
        assertTrue(fuel.hasWood());
        burn(fuel, 1);
        assertFalse(fuel.ignited());
        assertEquals(0, fuel.currentFuelTicks());
        assertFalse(fuel.hasWood());
        assertEquals(ApplianceFuel.Visual.EMPTY, fuel.visual());
        assertFalse(fuel.tick(true));
    }

    @Test
    void twoUnitsRun12000TicksWithoutAnUnlitBoundaryFrame() {
        var fuel = new ApplianceFuel();
        fuel.addTinder();
        fuel.addTinder();
        fuel.ignite();
        burn(fuel, 6_000);
        assertTrue(fuel.ignited());
        assertEquals(6_000, fuel.currentFuelTicks());
        assertEquals(0, fuel.queuedTinder());
        burn(fuel, 5_999);
        assertTrue(fuel.ignited());
        burn(fuel, 1);
        assertFalse(fuel.ignited());
        assertFalse(fuel.hasWood());
    }

    @Test
    void feedingOnLastTickAddsFullTimeWithoutResettingThePartialUnit() {
        var fuel = new ApplianceFuel();
        fuel.addTinder();
        fuel.ignite();
        burn(fuel, 5_999);
        assertTrue(fuel.addTinder());
        assertEquals(1, fuel.currentFuelTicks());
        assertEquals(1, fuel.queuedTinder());
        burn(fuel, 1);
        assertTrue(fuel.ignited());
        assertEquals(6_000, fuel.currentFuelTicks());
        burn(fuel, 6_000);
        assertEquals(ApplianceFuel.Visual.EMPTY, fuel.visual());
    }

    @Test
    void extinguishingAndRelightingPreservePartialFuelAndQueue() {
        var fuel = new ApplianceFuel();
        fuel.addTinder();
        fuel.addTinder();
        fuel.ignite();
        burn(fuel, 2_345);
        fuel.extinguish();
        var paused = fuel.snapshot();
        for (int i = 0; i < 10_000; i++) {
            assertFalse(fuel.tick(true));
        }
        assertEquals(paused, fuel.snapshot());
        assertEquals(ApplianceFuel.Visual.LOADED, fuel.visual());
        assertTrue(fuel.ignite());
        assertEquals(3_655, fuel.currentFuelTicks());
        assertEquals(1, fuel.queuedTinder());
    }

    @Test
    void invalidFlueExtinguishesWithoutConsumingAnyFuelTick() {
        var fuel = ApplianceFuel.restore(2, 4_321, true);
        assertFalse(fuel.tick(false));
        assertFalse(fuel.ignited());
        assertEquals(4_321, fuel.currentFuelTicks());
        assertEquals(2, fuel.queuedTinder());
        assertTrue(fuel.ignite());
        assertEquals(4_321, fuel.currentFuelTicks());
    }

    @Test
    void activeAndQueuedTimeCannotExceedTwentyMinutes() {
        var fuel = new ApplianceFuel();
        for (int i = 0; i < 4; i++) {
            assertTrue(fuel.addTinder());
        }
        var full = fuel.snapshot();
        assertFalse(fuel.addTinder());
        assertEquals(full, fuel.snapshot());
        fuel.ignite();
        burn(fuel, 1);
        assertEquals(4, fuel.units());
        assertEquals(3, fuel.queuedTinder());
        assertFalse(fuel.addTinder(), "a partial active unit still occupies capacity");
        burn(fuel, 5_999);
        assertEquals(3, fuel.units());
        assertTrue(fuel.addTinder());
        assertEquals(4, fuel.units());
    }

    @Test
    void snapshotRoundtripCannotAddOfflineTimeOrResetCurrentUnit() {
        var original = ApplianceFuel.restore(2, 1_234, true);
        var saved = original.snapshot();
        var reloaded = ApplianceFuel.restore(saved);
        assertEquals(saved, reloaded.snapshot());
        burn(reloaded, 1_233);
        assertEquals(1, reloaded.currentFuelTicks());
        assertEquals(2, reloaded.queuedTinder());
        assertEquals(1_234, original.currentFuelTicks(), "snapshot restoration is independent");
    }

    @Test
    void teardownRefundIsQueueOnlyIncludingWhenCurrentWasExtinguished() {
        var fuel = ApplianceFuel.restore(3, 6_000, true);
        fuel.extinguish();
        assertEquals(3, fuel.queuedTinder());
        assertEquals(4, fuel.units());
        assertEquals(6_000, fuel.currentFuelTicks(), "ignited current cannot turn into refundable new tinder");
    }

    @Test
    void malformedPersistenceIsRejectedRatherThanClampedOrReplenished() {
        assertThrows(IllegalArgumentException.class, () -> ApplianceFuel.restore(-1, 0, false));
        assertThrows(IllegalArgumentException.class, () -> ApplianceFuel.restore(65, 0, false));
        assertThrows(IllegalArgumentException.class, () -> ApplianceFuel.restore(0, -1, false));
        assertThrows(IllegalArgumentException.class, () -> ApplianceFuel.restore(0, 6_001, false));
        assertThrows(IllegalArgumentException.class, () -> ApplianceFuel.restore(64, 1, false));
        assertThrows(IllegalArgumentException.class, () -> ApplianceFuel.restore(1, 0, true));
        assertThrows(IllegalArgumentException.class, () -> ApplianceFuel.restore(0, 0, true));
    }

    @Test void partialRoomRejectsWholeTinderWithoutChangingAnything() {
        var fuel=ApplianceFuel.restore(3,5999,true);
        assertEquals(23999,fuel.remainingActiveTicks());var before=fuel.snapshot();
        assertFalse(fuel.addTinder());assertEquals(before,fuel.snapshot());
        burn(fuel,5999);assertEquals(18000,fuel.remainingActiveTicks());
        assertTrue(fuel.addTinder());assertEquals(24000,fuel.remainingActiveTicks());
        burn(fuel,24000);assertEquals(0,fuel.remainingActiveTicks());assertFalse(fuel.ignite());
    }
    @Test void allLegacyQueueAndPartialBoundariesMigrateWithoutLostOrHiddenFuel() {
        for(int c:new int[]{0,1,27,3000,5999,6000})for(int q=0;q<=64-(c>0?1:0);q++) {
            var fuel=ApplianceFuel.migrateLegacy(q,c,c>0);
            assertEquals(c,fuel.currentFuelTicks());
            assertEquals(c>0,fuel.ignited());
            assertTrue(fuel.remainingActiveTicks()<=24000);
            assertEquals(ApplianceFuel.remainingTicks(q,c),fuel.remainingActiveTicks()+6000L*fuel.pendingTinder());
            var reloaded=ApplianceFuel.restore(fuel.snapshot());assertEquals(fuel.snapshot(),reloaded.snapshot());
            int pending=fuel.pendingTinder();int[] delivered={0};
            assertFalse(reloaded.claimPending(n->false));assertEquals(pending,reloaded.pendingTinder());
            assertEquals(pending>0,reloaded.claimPending(n->{delivered[0]+=n;assertFalse(reloaded.claimPending(k->true));return true;}));
            assertEquals(pending,delivered[0]);assertEquals(0,reloaded.pendingTinder());
            assertFalse(ApplianceFuel.restore(reloaded.snapshot()).claimPending(n->true));
        }
    }
    @Test void migrationCurrentUnitIsNeverAWholeRefundOrActiveReserve() {
        var fuel=ApplianceFuel.migrateLegacy(63,4321,true);
        assertEquals(3,fuel.queuedTinder());assertEquals(60,fuel.pendingTinder());
        assertEquals(22321,fuel.remainingActiveTicks());burn(fuel,22321);
        assertFalse(fuel.hasWood());assertFalse(fuel.ignited());assertEquals(60,fuel.pendingTinder());
        assertFalse(fuel.tick(true));assertFalse(fuel.ignite());
        assertTrue(fuel.claimPending(n->n==60));assertEquals(0,fuel.pendingTinder());
    }
    @Test void overflowAndMalformedCurrentSchemaCannotBecomeMigratedFuel() {
        assertEquals(12_884_901_882_000L,ApplianceFuel.remainingTicks(Integer.MAX_VALUE,0));
        assertThrows(IllegalArgumentException.class,()->ApplianceFuel.restore(Integer.MAX_VALUE,0,false));
        assertThrows(IllegalArgumentException.class,()->ApplianceFuel.migrateLegacy(Integer.MAX_VALUE,0,false));
        assertThrows(IllegalArgumentException.class,()->ApplianceFuel.restore(new ApplianceFuel.Snapshot(0,0,false,61)));
        var fuel=ApplianceFuel.migrateLegacy(64,0,false);
        assertThrows(IllegalStateException.class,()->fuel.claimPending(n->{throw new IllegalStateException("blocked");}));
        assertEquals(60,fuel.pendingTinder());assertEquals(24000,fuel.remainingActiveTicks());
    }
}
