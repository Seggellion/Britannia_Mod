package com.seggellion.britannia_mod.bowlpreparation;

import net.minecraft.world.InteractionResult;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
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
    void everyUseClickNeedsAReleaseMarkerRegardlessOfItemIdentity() {
        assertTrue(BowlEmptyingPressRelease.useClickNeedsReleaseMarker(true));
        assertFalse(BowlEmptyingPressRelease.useClickNeedsReleaseMarker(false));
    }

    @Test
    void aPressIsReservedFromHoldStartUntilRelease() {
        assertFalse(BowlEmptyingInteractionGuard.reserved(false, false));
        assertTrue(BowlEmptyingInteractionGuard.reserved(true, false));
        assertTrue(BowlEmptyingInteractionGuard.reserved(false, true));
        assertTrue(BowlEmptyingInteractionGuard.reserved(true, true));
    }

    @Test
    void reservedPreDispatchResultsDoNotTriggerBlockOrEntitySuccessPaths() {
        assertEquals(InteractionResult.PASS,
                BowlEmptyingInteractionGuard.reservedResult(
                        BowlEmptyingInteractionGuard.InteractionKind.BLOCK));
        assertEquals(InteractionResult.CONSUME,
                BowlEmptyingInteractionGuard.reservedResult(
                        BowlEmptyingInteractionGuard.InteractionKind.ITEM));
        assertEquals(InteractionResult.PASS,
                BowlEmptyingInteractionGuard.reservedResult(
                        BowlEmptyingInteractionGuard.InteractionKind.ENTITY));
        assertNull(BowlEmptyingInteractionGuard.preDispatchResult(
                false, BowlEmptyingInteractionGuard.InteractionKind.BLOCK));
    }

}
