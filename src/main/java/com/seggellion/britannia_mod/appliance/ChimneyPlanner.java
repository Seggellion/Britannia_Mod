package com.seggellion.britannia_mod.appliance;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.OptionalInt;
import java.util.function.IntFunction;

/**
 * Pure vertical route planning. The adapter classifies world cells without mutating or loading chunks.
 * A clear indoor run is never an outlet: the whole remaining in-bounds column must be inspected.
 */
public final class ChimneyPlanner {
    public static final int MAX_COLUMN_READS = 512;
    public static final int MAX_CHIMNEY_CELLS = 64;
    public static final int OUTLET_HEADROOM = 10;

    private ChimneyPlanner() {
    }

    /** SUPPORTED means an explicitly approved, authorized dry floor/roof penetration. */
    public enum CellType {
        AIR,
        SUPPORTED,
        BLOCKED,
        UNLOADED
    }

    public enum Failure {
        NONE,
        INVALID_BOUNDS,
        SKY_SCAN_LIMIT,
        BLOCKED,
        CHUNK_UNLOADED,
        HEIGHT_LIMIT,
        INSUFFICIENT_HEADROOM
    }

    /**
     * {@code shaftY} contains every generated cell, including the cap as its last entry.
     * {@code capY} is meaningful only on success; {@code failureY} identifies the actionable failure.
     * The optional highest obstruction distinguishes open ground from a roof at a negative Y.
     */
    public record Result(
            Failure failure,
            int capY,
            List<Integer> shaftY,
            int inspectedPositions,
            int failureY,
            OptionalInt highestObstructionY) {
        public Result {
            Objects.requireNonNull(failure, "failure");
            shaftY = List.copyOf(shaftY);
            Objects.requireNonNull(highestObstructionY, "highestObstructionY");
        }

        public boolean success() {
            return failure == Failure.NONE;
        }
    }

    /**
     * The cap is at highest obstruction + 2, or startY + 1 for an unobstructed outdoor installation.
     * World maximum is exclusive. No cell at that maximum or beyond is probed or counted as air.
     */
    public static Result plan(
            int startY, int maxBuildHeightExclusive, IntFunction<CellType> probe) {
        Objects.requireNonNull(probe, "probe");
        long columnHeight = (long) maxBuildHeightExclusive - startY;
        if (columnHeight <= 0) {
            return failure(Failure.INVALID_BOUNDS, startY, 0, OptionalInt.empty());
        }
        // Without reading past this bound there is no proof of sky in a taller dimension.
        if (columnHeight > MAX_COLUMN_READS) {
            return failure(Failure.SKY_SCAN_LIMIT, startY, 0, OptionalInt.empty());
        }

        OptionalInt highest = OptionalInt.empty();
        int reads = 0;
        for (int y = startY; y < maxBuildHeightExclusive; y++) {
            CellType cell = probe.apply(y);
            reads++;
            if (cell == CellType.UNLOADED) {
                return failure(Failure.CHUNK_UNLOADED, y, reads, highest);
            }
            if (cell == null || cell == CellType.BLOCKED) {
                return failure(Failure.BLOCKED, y, reads, highest);
            }
            if (cell == CellType.SUPPORTED) {
                highest = OptionalInt.of(y);
            }
        }

        long cap = highest.isPresent()
                ? Math.max((long) startY + 1, (long) highest.getAsInt() + 2)
                : (long) startY + 1;
        long generatedCells = cap - startY + 1;
        if (generatedCells > MAX_CHIMNEY_CELLS) {
            return failure(Failure.HEIGHT_LIMIT,
                    highest.orElse(startY), reads, highest);
        }
        if (cap + OUTLET_HEADROOM >= maxBuildHeightExclusive) {
            return failure(Failure.INSUFFICIENT_HEADROOM,
                    highest.orElse(startY), reads, highest);
        }

        List<Integer> generated = new ArrayList<>((int) generatedCells);
        for (long y = startY; y <= cap; y++) {
            generated.add((int) y);
        }
        return new Result(Failure.NONE, (int) cap, generated, reads, -1, highest);
    }

    private static Result failure(
            Failure failure, int y, int reads, OptionalInt highest) {
        return new Result(failure, 0, List.of(), reads, y, highest);
    }
}
