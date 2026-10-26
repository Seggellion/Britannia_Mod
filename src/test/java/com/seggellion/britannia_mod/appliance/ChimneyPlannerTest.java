package com.seggellion.britannia_mod.appliance;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class ChimneyPlannerTest {
    private static ChimneyPlanner.Result roofPlan(int start, int top, Set<Integer> roofs) {
        return ChimneyPlanner.plan(start, top, y -> roofs.contains(y)
                ? ChimneyPlanner.CellType.SUPPORTED : ChimneyPlanner.CellType.AIR);
    }

    @Test
    void tallHallAndTwoStoryFloorCannotCauseIndoorTermination() {
        var result = roofPlan(68, 320, Set.of(72, 100));
        assertTrue(result.success());
        assertEquals(102, result.capY(), "air between the intermediate floor and tall roof is indoors");
        assertEquals(100, result.highestObstructionY().orElseThrow());
        assertEquals(68, result.shaftY().getFirst());
        assertEquals(102, result.shaftY().getLast());
        assertEquals(35, result.shaftY().size());
        assertEquals(252, result.inspectedPositions(), "sky proof continues to exclusive world top");
    }

    @Test
    void higherSupportedOverhangDeterminesCapDespiteAnEarlierTenAirRun() {
        var result = roofPlan(64, 320, Set.of(70, 92));
        assertTrue(result.success());
        assertEquals(94, result.capY());
    }

    @Test
    void openOutdoorInstallationHasTwoCellsIncludingCap() {
        var result = roofPlan(64, 320, Set.of());
        assertTrue(result.success());
        assertEquals(List.of(64, 65), result.shaftY());
        assertTrue(result.highestObstructionY().isEmpty());
    }

    @Test
    void blockedGlassLeavesFluidsOrUnknownRoofNeverCountAsAir() {
        var result = ChimneyPlanner.plan(64, 320,
                y -> y == 90 ? ChimneyPlanner.CellType.BLOCKED : ChimneyPlanner.CellType.AIR);
        assertFalse(result.success());
        assertEquals(ChimneyPlanner.Failure.BLOCKED, result.failure());
        assertEquals(90, result.failureY());
        assertTrue(result.shaftY().isEmpty());
    }

    @Test
    void unloadedProbeStopsImmediatelyWithoutReadingUnknownWorld() {
        List<Integer> reads = new ArrayList<>();
        var result = ChimneyPlanner.plan(64, 320, y -> {
            reads.add(y);
            return y == 70 ? ChimneyPlanner.CellType.UNLOADED : ChimneyPlanner.CellType.AIR;
        });
        assertEquals(ChimneyPlanner.Failure.CHUNK_UNLOADED, result.failure());
        assertEquals(70, reads.getLast());
        assertEquals(7, result.inspectedPositions());
    }

    @Test
    void exactlyTenAirPositionsAboveCapFitButNineDoNot() {
        // Last obstruction 70 -> cap 72 -> required air 73..82 inclusive.
        assertTrue(roofPlan(64, 83, Set.of(70)).success());
        var tooShort = roofPlan(64, 82, Set.of(70));
        assertEquals(ChimneyPlanner.Failure.INSUFFICIENT_HEADROOM, tooShort.failure());
    }

    @Test
    void sixtyFourGeneratedCellsIncludeCapAndSixtyFiveAreRefused() {
        var exactly = roofPlan(64, 320, Set.of(125));
        assertTrue(exactly.success());
        assertEquals(64, exactly.shaftY().size());
        var tooTall = roofPlan(64, 320, Set.of(126));
        assertEquals(ChimneyPlanner.Failure.HEIGHT_LIMIT, tooTall.failure());
        assertTrue(tooTall.shaftY().isEmpty());
    }

    @Test
    void skyProofCannotExceed512ReadsEvenInCustomTallDimensions() {
        AtomicInteger calls = new AtomicInteger();
        var exactly = ChimneyPlanner.plan(-64, 448, y -> {
            calls.incrementAndGet();
            return ChimneyPlanner.CellType.AIR;
        });
        assertTrue(exactly.success());
        assertEquals(512, exactly.inspectedPositions());
        assertEquals(512, calls.get());

        calls.set(0);
        var unprovable = ChimneyPlanner.plan(-64, 449, y -> {
            calls.incrementAndGet();
            return ChimneyPlanner.CellType.AIR;
        });
        assertEquals(ChimneyPlanner.Failure.SKY_SCAN_LIMIT, unprovable.failure());
        assertEquals(0, calls.get(), "reject an impossible proof before unnecessary world reads");
    }

    @Test
    void noProbeAtExclusiveBuildTopOrBelowRoute() {
        var result = ChimneyPlanner.plan(64, 100, y -> {
            assertTrue(y >= 64 && y < 100);
            return ChimneyPlanner.CellType.AIR;
        });
        assertTrue(result.success());
        assertEquals(36, result.inspectedPositions());
    }

    @Test
    void negativeRoofHeightIsAnObstructionRatherThanAnAbsentSentinel() {
        var result = roofPlan(-20, 100, Set.of(-1));
        assertTrue(result.success());
        assertEquals(1, result.capY());
        assertEquals(-1, result.highestObstructionY().orElseThrow());
    }

    @Test
    void malformedWorldBoundsAndIntegerExtremesAreSafelyRejected() {
        assertEquals(ChimneyPlanner.Failure.INVALID_BOUNDS,
                roofPlan(100, 100, Set.of()).failure());
        assertEquals(ChimneyPlanner.Failure.INVALID_BOUNDS,
                roofPlan(101, 100, Set.of()).failure());
        assertEquals(ChimneyPlanner.Failure.SKY_SCAN_LIMIT,
                roofPlan(Integer.MIN_VALUE, Integer.MAX_VALUE, Set.of()).failure());
        assertEquals(ChimneyPlanner.Failure.INSUFFICIENT_HEADROOM,
                roofPlan(Integer.MAX_VALUE - 5, Integer.MAX_VALUE, Set.of()).failure());
    }

    @Test
    void returnedPlanCannotBeMutatedAfterValidation() {
        var result = roofPlan(64, 100, Set.of());
        assertThrows(UnsupportedOperationException.class, () -> result.shaftY().add(90));
    }
}
