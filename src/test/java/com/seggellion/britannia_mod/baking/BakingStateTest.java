package com.seggellion.britannia_mod.baking;

import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BakingStateTest {
    @Test void everyGrainAndPortionRoundTripsWithoutNormalizingInvalidCounts() {
        for (Grain grain : Grain.values()) for (int count=1; count<=20; count++) {
            var state = BakingState.bag(grain, count);
            assertEquals(state, BakingState.decode(state.encode()).orElseThrow());
        }
        for (int invalid : new int[]{-1,0,21,Integer.MAX_VALUE}) {
            var data=BakingState.bag(Grain.WHEAT,20).encode(); data.putInt("Portions", invalid);
            assertTrue(BakingState.decode(data).isEmpty());
        }
    }

    @Test void unknownOrWrongTypedDataNeverBecomesAFullBag() {
        for (String field : new String[]{"Schema","Kind","Grain","Portions","RestUntil","HeatedTicks"}) {
            var tag=BakingState.bag(Grain.OATS,19).encode(); tag.remove(field);
            assertTrue(BakingState.decode(tag).isEmpty(),field);
            tag=BakingState.bag(Grain.OATS,19).encode(); tag.putString(field,"unknown");
            assertTrue(BakingState.decode(tag).isEmpty(),field);
        }
        var future=BakingState.bag(Grain.OATS,19).encode(); future.putInt("Schema",2);
        assertTrue(BakingState.decode(future).isEmpty());
        var wrong=BakingState.bag(Grain.OATS,19).encode(); wrong.putString("Grain","rice");
        assertTrue(BakingState.decode(wrong).isEmpty());
        assertTrue(BakingState.decode(new CompoundTag()).isEmpty());
    }

    @Test void restDeadlineSurvivesMovesAndUsesTheExactRunningClockBoundary() {
        for (var kind : new BakingState.Kind[]{BakingState.Kind.DOUGH,BakingState.Kind.BARLEY_BOWL}) {
            var paid=BakingState.resting(kind,Grain.BARLEY,1000);
            assertFalse(paid.ready(6999)); assertTrue(paid.ready(7000));
            var restored=BakingState.decode(paid.encode()).orElseThrow();
            assertEquals(7000,restored.restUntil());
            assertFalse(restored.ready(1000)); assertTrue(restored.ready(9000));
        }
        assertThrows(ArithmeticException.class,()->BakingState.resting(BakingState.Kind.DOUGH,Grain.WHEAT,Long.MAX_VALUE));
    }

    @Test void exposureHasEightStatesAndOnlyThreeEdibleStages() {
        for(int stage=0;stage<=7;stage++) {
            var loaf=new BakingState(BakingState.Kind.LOAF,Grain.WHEAT,1,0,stage*600);
            assertEquals(stage,loaf.breadStage());
            assertEquals(stage>=3 && stage<=5,loaf.edible());
            assertEquals(loaf,BakingState.decode(loaf.encode()).orElseThrow());
            if(stage>0) assertEquals(stage-1,loaf.withHeat(stage*600-1).breadStage());
        }
        assertThrows(IllegalArgumentException.class,()->new BakingState(BakingState.Kind.LOAF,Grain.WHEAT,1,0,4201));
        assertThrows(IllegalArgumentException.class,()->new BakingState(BakingState.Kind.BARLEY_BOWL,Grain.BARLEY,1,6000,1201));
        assertThrows(IllegalArgumentException.class,()->new BakingState(BakingState.Kind.BARLEY_BOWL,Grain.OATS,1,6000,0));
        assertThrows(IllegalArgumentException.class,()->new BakingState(BakingState.Kind.DOUGH,Grain.WHEAT,2,6000,0));
        assertThrows(IllegalArgumentException.class,()->new BakingState(BakingState.Kind.DOUGH,Grain.WHEAT,1,0,0));
    }
}
