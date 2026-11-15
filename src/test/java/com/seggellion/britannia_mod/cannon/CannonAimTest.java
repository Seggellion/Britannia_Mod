package com.seggellion.britannia_mod.cannon;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class CannonAimTest {
    @Test void approvedLimitsAndSingleAxisStepsAreStrict(){
        assertEquals(new CannonAim(1,0),CannonAim.NEUTRAL.step(1,0));assertEquals(new CannonAim(8,30),new CannonAim(8,29).step(0,1));
        for(int[] bad:new int[][]{{-9,0},{9,0},{0,-1},{0,31}})assertThrows(IllegalArgumentException.class,()->new CannonAim(bad[0],bad[1]));
        for(int[] bad:new int[][]{{0,0},{1,1},{2,0},{Integer.MIN_VALUE,0}})assertThrows(IllegalArgumentException.class,()->CannonAim.NEUTRAL.step(bad[0],bad[1]));
    }
}
