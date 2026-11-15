package com.seggellion.britannia_mod.appliance;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ApplianceCharcoalTest {
    @Test void loadingPausingAndRelightingNeverAwardResidue() {
        var fuel=new ApplianceFuel();var ash=new ApplianceCharcoal();fuel.addTinder();
        ash.tickFuel(fuel,true);assertEquals(0,ash.pending());fuel.ignite();
        for(int i=0;i<30;i++){ash.tickFuel(fuel,true);fuel.extinguish();fuel.ignite();}
        assertEquals(0,ash.pending());assertEquals(2370,fuel.currentFuelTicks());
        ash.tickFuel(fuel,false);assertEquals(0,ash.pending());assertFalse(fuel.ignited());
    }
    @Test void eachFullyBurnedUnitAwardsExactlyOneIncludingRollover() {
        var fuel=new ApplianceFuel();var ash=new ApplianceCharcoal();fuel.addTinder();fuel.addTinder();fuel.ignite();
        for(int i=0;i<2399;i++)ash.tickFuel(fuel,true);assertEquals(0,ash.pending());
        ash.tickFuel(fuel,true);assertEquals(1,ash.pending());assertEquals(2400,fuel.currentFuelTicks());
        for(int i=0;i<2400;i++)ash.tickFuel(fuel,true);assertEquals(2,ash.pending());assertFalse(fuel.hasWood());
    }
    @Test void fullStoragePreservesFinalPaidTickUntilCollection() {
        var fuel=ApplianceFuel.restore(0,1,true);var ash=new ApplianceCharcoal(64);
        assertFalse(ash.tickFuel(fuel,true));assertEquals(1,fuel.currentFuelTicks());assertFalse(fuel.ignited());
        assertTrue(ash.claim(n->n==64));fuel.ignite();assertTrue(ash.tickFuel(fuel,true));assertEquals(1,ash.pending());
    }
    @Test void refusedOrReentrantDeliveryPreservesExactlyOneClaim() {
        var ash=new ApplianceCharcoal(5);assertFalse(ash.claim(n->false));assertEquals(5,ash.pending());
        assertTrue(ash.claim(n->{assertEquals(5,n);assertFalse(ash.claim(ignored->true));return true;}));
        assertEquals(0,ash.pending());assertFalse(ash.claim(n->true));
    }
    @Test void restartPreservesPendingAndCurrentBoundary() {
        var fuel=ApplianceFuel.restore(0,1,true);var ash=new ApplianceCharcoal(3);
        var saved=fuel.snapshot();fuel=ApplianceFuel.restore(saved);ash=new ApplianceCharcoal(ash.pending());
        ash.tickFuel(fuel,true);assertEquals(4,ash.pending());ash.tickFuel(fuel,true);assertEquals(4,ash.pending());
    }
    @Test void malformedSavedClaimsAreRejected() {
        assertThrows(IllegalArgumentException.class,()->new ApplianceCharcoal(-1));
        assertThrows(IllegalArgumentException.class,()->new ApplianceCharcoal(65));
    }
}
