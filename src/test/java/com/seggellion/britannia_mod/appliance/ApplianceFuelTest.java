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
        assertEquals(2_400, fuel.currentFuelTicks());
        assertEquals(ApplianceFuel.Visual.LIT, fuel.visual());
        assertFalse(fuel.ignite(), "repeat ignition cannot damage tool or replenish time");
        assertEquals(2_400, fuel.currentFuelTicks());
    }

    @Test
    void oneUnitLastsExactly2400ActiveTicks() {
        var fuel = new ApplianceFuel();
        fuel.addTinder();
        fuel.ignite();
        burn(fuel, 2_399);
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
    void twoUnitsRun4800TicksWithoutAnUnlitBoundaryFrame() {
        var fuel = new ApplianceFuel();
        fuel.addTinder();
        fuel.addTinder();
        fuel.ignite();
        burn(fuel, 2_400);
        assertTrue(fuel.ignited());
        assertEquals(2_400, fuel.currentFuelTicks());
        assertEquals(0, fuel.queuedTinder());
        burn(fuel, 2_399);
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
        burn(fuel, 2_399);
        assertTrue(fuel.addTinder());
        assertEquals(1, fuel.currentFuelTicks());
        assertEquals(1, fuel.queuedTinder());
        burn(fuel, 1);
        assertTrue(fuel.ignited());
        assertEquals(2_400, fuel.currentFuelTicks());
        burn(fuel, 2_400);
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
        assertEquals(55, fuel.currentFuelTicks());
        assertEquals(1, fuel.queuedTinder());
    }

    @Test
    void invalidFlueExtinguishesWithoutConsumingAnyFuelTick() {
        var fuel = ApplianceFuel.restore(2, 1_321, true);
        assertFalse(fuel.tick(false));
        assertFalse(fuel.ignited());
        assertEquals(1_321, fuel.currentFuelTicks());
        assertEquals(2, fuel.queuedTinder());
        assertTrue(fuel.ignite());
        assertEquals(1_321, fuel.currentFuelTicks());
    }

    @Test
    void activeAndQueuedTimeCannotExceedTwentyMinutes() {
        var fuel = new ApplianceFuel();
        for (int i = 0; i < 10; i++) {
            assertTrue(fuel.addTinder());
        }
        var full = fuel.snapshot();
        assertFalse(fuel.addTinder());
        assertEquals(full, fuel.snapshot());
        fuel.ignite();
        burn(fuel, 1);
        assertEquals(10, fuel.units());
        assertEquals(9, fuel.queuedTinder());
        assertFalse(fuel.addTinder(), "a partial active unit still occupies capacity");
        burn(fuel, 2_399);
        assertEquals(9, fuel.units());
        assertTrue(fuel.addTinder());
        assertEquals(10, fuel.units());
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
        var fuel = ApplianceFuel.restore(3, 2_400, true);
        fuel.extinguish();
        assertEquals(3, fuel.queuedTinder());
        assertEquals(4, fuel.units());
        assertEquals(2_400, fuel.currentFuelTicks(), "ignited current cannot turn into refundable new kindling");
    }

    @Test
    void malformedPersistenceIsRejectedRatherThanClampedOrReplenished() {
        assertThrows(IllegalArgumentException.class, () -> ApplianceFuel.restore(-1, 0, false));
        assertThrows(IllegalArgumentException.class, () -> ApplianceFuel.restore(65, 0, false));
        assertThrows(IllegalArgumentException.class, () -> ApplianceFuel.restore(0, -1, false));
        assertThrows(IllegalArgumentException.class, () -> ApplianceFuel.restore(0, 2_401, false));
        assertThrows(IllegalArgumentException.class, () -> ApplianceFuel.restore(64, 1, false));
        assertThrows(IllegalArgumentException.class, () -> ApplianceFuel.restore(1, 0, true));
        assertThrows(IllegalArgumentException.class, () -> ApplianceFuel.restore(0, 0, true));
    }

    @Test void exactWholeItemAdmissionAndFinalTickFeeding() {
        var tooFull=ApplianceFuel.restore(9,1,true);
        assertEquals(21601,tooFull.remainingActiveTicks());var before=tooFull.snapshot();
        assertFalse(tooFull.addTinder());assertEquals(before,tooFull.snapshot());
        burn(tooFull,1);assertEquals(21600,tooFull.remainingActiveTicks());
        assertTrue(tooFull.addTinder());assertEquals(24000,tooFull.remainingActiveTicks());
        assertEquals(2400,tooFull.currentFuelTicks());
        var partial=ApplianceFuel.restore(4,123,true);long time=partial.remainingActiveTicks();
        assertTrue(partial.addTinder());assertEquals(time+2400,partial.remainingActiveTicks());
        assertEquals(123,partial.currentFuelTicks());
    }
    @Test void freshOneFiveTenAndExactFullLoadDecay() {
        assertEquals(2400,ApplianceFuel.TICKS_PER_TINDER);assertEquals(24000,ApplianceFuel.MAX_ACTIVE_TICKS);
        assertEquals(10,ApplianceFuel.MAX_UNITS);
        for(int units:new int[]{1,5,10}) {
            var fuel=new ApplianceFuel();for(int n=0;n<units;n++)assertTrue(fuel.addTinder());
            assertEquals(units*2400,fuel.remainingActiveTicks());assertEquals(0,ApplianceHeat.fireLevel(fuel));
            assertTrue(fuel.ignite());assertEquals(units,ApplianceHeat.fireLevel(fuel));
        }
        var full=ApplianceFuel.restore(9,2400,true);burn(full,2399);assertEquals(10,ApplianceHeat.fireLevel(full));
        burn(full,1);assertEquals(9,ApplianceHeat.fireLevel(full));burn(full,21600);
        assertFalse(full.hasWood());assertEquals(0,ApplianceHeat.fireLevel(full));
    }
    @Test void allLegacyQueueAndPartialBoundariesPreservePhysicalItemsAndFraction() {
        for(int c:new int[]{0,1,27,1200,2399,2400,3000,4321,5999,6000})for(int q=0;q<=64-(c>0?1:0);q++) {
            var fuel=ApplianceFuel.migrateLegacy(q,c,c>0);
            assertEquals((c*2400L+5999)/6000,fuel.currentFuelTicks());
            assertEquals(c>0,fuel.ignited());assertTrue(fuel.remainingActiveTicks()<=24000);
            assertEquals(q,fuel.queuedTinder()+fuel.pendingTinder());
            var reloaded=ApplianceFuel.restore(fuel.snapshot());assertEquals(fuel.snapshot(),reloaded.snapshot());
            int pending=fuel.pendingTinder();int[] delivered={0};
            assertFalse(reloaded.claimPending(n->false));assertEquals(pending,reloaded.pendingTinder());
            assertEquals(pending>0,reloaded.claimPending(n->{delivered[0]+=n;assertFalse(reloaded.claimPending(k->true));return true;}));
            assertEquals(pending,delivered[0]);assertEquals(0,reloaded.pendingTinder());
            assertFalse(ApplianceFuel.restore(reloaded.snapshot()).claimPending(n->true));
        }
    }
    @Test void identifiedPolishMigrationKeepsQueueAndSixtyAlreadyOwedItems() {
        for(int c:new int[]{1,1200,2400,3000,6000}) {
            var fuel=ApplianceFuel.migratePolish(3,c,false,60);
            assertEquals(3,fuel.queuedTinder());assertEquals((c*2400L+5999)/6000,fuel.currentFuelTicks());
            assertEquals(60,fuel.pendingTinder());assertFalse(fuel.ignited());
            var again=ApplianceFuel.restore(fuel.snapshot());assertEquals(fuel.snapshot(),again.snapshot());
        }
        assertEquals(1200,ApplianceFuel.migratePolish(1,3000,true,0).currentFuelTicks());
        assertEquals(480,ApplianceFuel.migratePolish(1,1200,true,0).currentFuelTicks());
        assertEquals(1200,ApplianceFuel.restore(1,1200,true).currentFuelTicks());
        assertThrows(IllegalArgumentException.class,()->ApplianceFuel.migratePolish(4,1,true,0));
    }
    @Test void migrationCurrentUnitIsNeverAWholeRefundOrActiveReserve() {
        var fuel=ApplianceFuel.migrateLegacy(63,4321,true);
        assertEquals(9,fuel.queuedTinder());assertEquals(54,fuel.pendingTinder());
        assertEquals(23329,fuel.remainingActiveTicks());burn(fuel,23329);
        assertFalse(fuel.hasWood());assertFalse(fuel.ignited());assertEquals(54,fuel.pendingTinder());
        assertFalse(fuel.tick(true));assertFalse(fuel.ignite());
        assertTrue(fuel.claimPending(n->n==54));assertEquals(0,fuel.pendingTinder());
    }
    @Test void overflowCorruptionAndDeliveryFailureCannotGrantFuel() {
        assertEquals((long)Integer.MAX_VALUE*2400,ApplianceFuel.remainingTicks(Integer.MAX_VALUE,0));
        assertThrows(IllegalArgumentException.class,()->ApplianceFuel.restore(Integer.MAX_VALUE,0,false));
        assertThrows(IllegalArgumentException.class,()->ApplianceFuel.migrateLegacy(Integer.MAX_VALUE,0,false));
        assertThrows(IllegalArgumentException.class,()->ApplianceFuel.restore(new ApplianceFuel.Snapshot(0,0,false,61)));
        var fuel=ApplianceFuel.migrateLegacy(64,0,false);
        assertThrows(IllegalStateException.class,()->fuel.claimPending(n->{throw new IllegalStateException("blocked");}));
        assertEquals(54,fuel.pendingTinder());assertEquals(24000,fuel.remainingActiveTicks());
    }
}
