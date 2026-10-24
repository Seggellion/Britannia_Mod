package com.seggellion.britannia_mod.bowlpreparation;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BowlEmptyingContractTest {
    @Test
    void onlyTheThreeExactAllowlistedItemIdentitiesAreSupported() {
        Object dirt = new Object();
        Object fertileDirt = new Object();
        Object water = new Object();
        assertTrue(BowlEmptyingService.isAllowlistedIdentity(dirt, dirt, fertileDirt, water));
        assertTrue(BowlEmptyingService.isAllowlistedIdentity(
                fertileDirt, dirt, fertileDirt, water));
        assertTrue(BowlEmptyingService.isAllowlistedIdentity(water, dirt, fertileDirt, water));
        assertFalse(BowlEmptyingService.isAllowlistedIdentity(
                new Object(), dirt, fertileDirt, water));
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
        assertTrue(FilledPreparationBowlItem.matchesStartingState(first, first, 3, 3));
        assertFalse(FilledPreparationBowlItem.matchesStartingState(first, first, 3, 2));
    }

    @Test
    void rejectedFastClickReleasedBetweenTicksDoesNotBlockTheNextFreshPress() {
        boolean rejectedPress = true;

        boolean releaseRejectedPress = BowlEmptyingPressClient.shouldReleaseRejectedPress(
                false, rejectedPress);
        if (releaseRejectedPress) {
            rejectedPress = false;
        }
        boolean nextFreshPressMayStart = !rejectedPress;

        assertTrue(releaseRejectedPress,
                "a rejected click must be released when the key is already up");
        assertTrue(nextFreshPressMayStart,
                "the immediately following fresh press must not inherit the rejection");
    }
}
