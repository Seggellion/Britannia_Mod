package com.seggellion.britannia_mod.baking;

import static org.junit.jupiter.api.Assertions.*;
import net.minecraft.nbt.*;
import org.junit.jupiter.api.Test;

class FlourBagStateTest {
    @Test void openingFullBagDoesNotConsumeFlourAndRemainsExplicitThroughRoundTrips(){
        for(var grain:Grain.values()){
            var closed=BakingState.bag(grain,20);var open=BakingState.openedBag(grain,20);
            assertFalse(closed.opened());assertTrue(open.opened());assertEquals(20,open.portions());
            assertEquals(open,BakingState.decode(open.encode()).orElseThrow());
            assertEquals(open,open.withHeat(0));assertNotEquals(closed,open);
        }
    }
    @Test void oldPartialBagsBecomeOpenWithoutChangingTheirExactCounter(){
        for(var grain:Grain.values())for(int portions=1;portions<=20;portions++){
            var old=BakingState.bag(grain,portions).encode();old.remove("Opened");
            var read=BakingState.decode(old).orElseThrow();assertEquals(portions,read.portions());
            assertEquals(portions<20,read.opened());assertEquals(grain,read.grain());
        }
    }
    @Test void explicitStateWinsAndMalformedOpeningNeverFallsBackToFull(){
        var full=BakingState.openedBag(Grain.RYE,20).encode();
        assertTrue(BakingState.decode(full).orElseThrow().opened());
        full.putString("Opened","false");assertTrue(BakingState.decode(full).isEmpty());
        for(byte invalid:new byte[]{-1,2,127}){
            full=BakingState.openedBag(Grain.RYE,20).encode();full.putByte("Opened",invalid);
            assertTrue(BakingState.decode(full).isEmpty());
        }
        var partial=BakingState.openedBag(Grain.RYE,19).encode();partial.putBoolean("Opened",false);
        assertTrue(BakingState.decode(partial).isEmpty());
        full=BakingState.openedBag(Grain.RYE,20).encode();full.putInt("Schema",2);
        assertTrue(BakingState.decode(full).isEmpty());
    }
}
