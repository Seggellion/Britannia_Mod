package com.seggellion.britannia_mod.appliance;

import java.util.Objects;

/**
 * The small staged-execution seam for an already validated appliance placement plan.
 *
 * <p>The live adapter owns cells, snapshots, claims, identity, drop suppression and conditional
 * restoration. This class only orders their operations. Successful return is permission for the
 * caller's commit step; this class never consumes a deed or announces economic success.
 */
public final class AppliancePlacementTransaction {
    private AppliancePlacementTransaction() {}

    public interface Boundary {
        /** A false return may still have changed this cell; rollback must inspect actual ownership. */
        boolean stage(int cellIndex) throws Exception;

        /** Check root creation, assign identity and verify initialization immediately after its write. */
        boolean initializeRoot() throws Exception;

        /** Verify all planned cells, controller identity and any adapter-owned authority preconditions. */
        boolean verifyAll() throws Exception;

        /** The one outer placement-event boundary, after tentative writes and before commit. */
        boolean vetoed() throws Exception;

        /** Notify affected neighbors; the final verification catches callback changes. */
        boolean notifyNeighbors() throws Exception;

        /** Restore only cells still owned by this pending installation; preserve unrelated edits. */
        boolean rollback() throws Exception;
    }

    public enum FailureStage {
        NONE,
        STAGE_CELL,
        INITIALIZE_ROOT,
        VERIFY_STAGED,
        OUTER_VETO,
        VERIFY_AFTER_VETO,
        NOTIFY_NEIGHBORS,
        VERIFY_FINAL
    }

    /**
     * Exceptions retain their original objects and causes, including a separate rollback exception.
     * A boolean refusal has no failureException. On success rollbackComplete is vacuously true and
     * rollbackAttempted is false: no rollback operation has run.
     */
    public record Result(
            FailureStage failureStage,
            int failedCell,
            boolean rollbackComplete,
            Exception failureException,
            Exception rollbackException) {
        public Result {
            Objects.requireNonNull(failureStage, "failureStage");
        }

        public boolean success() {
            return failureStage == FailureStage.NONE;
        }

        public boolean rollbackAttempted() {
            return !success();
        }
    }

    public static Result execute(int cellCount, int rootIndex, Boundary boundary) {
        Objects.requireNonNull(boundary, "boundary");
        if (cellCount <= 0 || rootIndex < 0 || rootIndex >= cellCount) {
            throw new IllegalArgumentException("Placement needs cells and one in-range root index");
        }

        FailureStage stage = FailureStage.STAGE_CELL;
        int cell = -1;
        try {
            for (int index = 0; index < cellCount; index++) {
                stage = FailureStage.STAGE_CELL;
                cell = index;
                if (!boundary.stage(index)) return fail(boundary, stage, cell, null);
                if (index == rootIndex) {
                    stage = FailureStage.INITIALIZE_ROOT;
                    if (!boundary.initializeRoot()) return fail(boundary, stage, cell, null);
                }
            }

            cell = -1;
            stage = FailureStage.VERIFY_STAGED;
            if (!boundary.verifyAll()) return fail(boundary, stage, cell, null);
            stage = FailureStage.OUTER_VETO;
            if (boundary.vetoed()) return fail(boundary, stage, cell, null);
            stage = FailureStage.VERIFY_AFTER_VETO;
            if (!boundary.verifyAll()) return fail(boundary, stage, cell, null);
            stage = FailureStage.NOTIFY_NEIGHBORS;
            if (!boundary.notifyNeighbors()) return fail(boundary, stage, cell, null);
            stage = FailureStage.VERIFY_FINAL;
            if (!boundary.verifyAll()) return fail(boundary, stage, cell, null);
            return new Result(FailureStage.NONE, -1, true, null, null);
        } catch (Exception exception) {
            return fail(boundary, stage, cell, exception);
        }
    }

    private static Result fail(
            Boundary boundary, FailureStage stage, int cell, Exception failureException) {
        try {
            return new Result(stage, cell, boundary.rollback(), failureException, null);
        } catch (Exception rollbackException) {
            return new Result(stage, cell, false, failureException, rollbackException);
        }
    }
}
