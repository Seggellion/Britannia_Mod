package com.seggellion.britannia_mod.bowlpreparation;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BowlEmptyingContractTest {
    @Test
    void onlyTheThreeFilledContentsRolesAreSupported() {
        assertTrue(FilledPreparationBowlItem.supportsContents(
                FilledPreparationBowlItem.Contents.DIRT));
        assertTrue(FilledPreparationBowlItem.supportsContents(
                FilledPreparationBowlItem.Contents.FERTILE_DIRT));
        assertTrue(FilledPreparationBowlItem.supportsContents(
                FilledPreparationBowlItem.Contents.WATER));
        assertFalse(FilledPreparationBowlItem.supportsContents(
                FilledPreparationBowlItem.Contents.EMPTY));
        assertEquals(4, FilledPreparationBowlItem.Contents.values().length,
                "a new contents role must make an explicit emptying decision");
    }

    @Test
    void emptyingDurationIsExactlyThreeSeconds() {
        assertEquals(60, FilledPreparationBowlItem.EMPTYING_TICKS);
    }

    @Test
    void progressCannotTransferEvenToAnEquivalentStack() {
        Object first = new Object();
        assertTrue(FilledPreparationBowlItem.sameStackInstance(first, first));
        assertFalse(FilledPreparationBowlItem.sameStackInstance(first, new Object()));
    }
}
