package com.seggellion.britannia_mod.appliance;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

class AppliancePlacementTransactionTest {
    @Test
    void rootIndexOneInitializesBeforeLaterPartsAndSuccessLeavesCommitOutsideExecutor() {
        var world = new World(4, 1);
        var result = execute(world);
        assertTrue(result.success());
        assertFalse(result.rollbackAttempted());
        assertEquals(List.of("stage:0", "stage:1", "initialize", "stage:2", "stage:3",
                "verify:1", "outer-veto", "verify:2", "neighbors", "verify:3"), world.operations);
        assertEquals(0, world.rollbacks);
        assertEquals(1, world.heldDeeds, "successful staging is not economic commit");
        assertEquals(0, world.drops);
        for (int i = 0; i < world.cells.length; i++) assertEquals("installed:" + i, world.cells[i]);
    }

    @Test
    void everyRefusedOrThrownWriteRollsBackEvenWhenThatWriteAlreadyChangedTheCell() {
        for (int failedCell = 0; failedCell < 5; failedCell++) {
            for (boolean thrown : new boolean[]{false, true}) {
                var world = new World(5, 1);
                world.failedWrite = failedCell;
                world.writeException = thrown ? new IOException("write " + failedCell) : null;
                var result = execute(world);
                assertEquals(AppliancePlacementTransaction.FailureStage.STAGE_CELL, result.failureStage());
                assertEquals(failedCell, result.failedCell());
                assertSame(world.writeException, result.failureException());
                assertCleanRollback(world, result);
                assertFalse(world.operations.contains("stage:" + (failedCell + 1)),
                        "a refused write must stop the remaining placement prefix");
            }
        }
    }

    @Test
    void missingRootEntityAndRefusedOrThrownInitializationRestorePrefixWithoutARootUuid() {
        for (int fault = 0; fault < 3; fault++) {
            var world = new World(5, 1);
            world.rootExists = fault != 0;
            world.initializationAllowed = fault != 1;
            world.initializationException = fault == 2 ? new IOException("root initialization") : null;
            var result = execute(world);
            assertEquals(AppliancePlacementTransaction.FailureStage.INITIALIZE_ROOT, result.failureStage());
            assertEquals(1, result.failedCell());
            assertFalse(world.initialized, "failed creation/assignment must not have a committed identity");
            assertEquals(List.of("stage:0", "stage:1", "initialize", "rollback"), world.operations);
            assertSame(world.initializationException, result.failureException());
            assertCleanRollback(world, result);
        }
    }

    @Test
    void everyAllCellVerificationGateCanRefuseOrThrowAndRetainsItsFailureStage() {
        var stages = List.of(AppliancePlacementTransaction.FailureStage.VERIFY_STAGED,
                AppliancePlacementTransaction.FailureStage.VERIFY_AFTER_VETO,
                AppliancePlacementTransaction.FailureStage.VERIFY_FINAL);
        for (int call = 1; call <= 3; call++) {
            for (boolean thrown : new boolean[]{false, true}) {
                var world = new World(4, 1);
                world.failedVerification = call;
                world.verificationException = thrown ? new IOException("verification " + call) : null;
                var result = execute(world);
                assertEquals(stages.get(call - 1), result.failureStage());
                assertEquals(-1, result.failedCell());
                assertSame(world.verificationException, result.failureException());
                assertEquals(call, world.verifications);
                assertCleanRollback(world, result);
            }
        }
    }

    @Test
    void actualOuterVetoAndNeighborRefusalDoNotAnnounceEconomicSuccess() {
        var veto = new World(4, 1);
        veto.veto = true;
        var vetoResult = execute(veto);
        assertEquals(AppliancePlacementTransaction.FailureStage.OUTER_VETO, vetoResult.failureStage());
        assertEquals(1, veto.verifications, "a veto stops before post-event verification/notifications");
        assertFalse(veto.operations.contains("neighbors"));
        assertCleanRollback(veto, vetoResult);

        var neighbors = new World(4, 1);
        neighbors.neighborsAllowed = false;
        var neighborResult = execute(neighbors);
        assertEquals(AppliancePlacementTransaction.FailureStage.NOTIFY_NEIGHBORS, neighborResult.failureStage());
        assertEquals(2, neighbors.verifications);
        assertCleanRollback(neighbors, neighborResult);
    }

    @Test
    void callbackExceptionsKeepOriginalCauseRatherThanBecomingGenericRefusals() {
        for (boolean outer : new boolean[]{true, false}) {
            var world = new World(4, 1);
            Exception failure = new IOException(outer ? "event listener failed" : "neighbor failed");
            if (outer) world.vetoException = failure;
            else world.neighborException = failure;
            var result = execute(world);
            assertEquals(outer ? AppliancePlacementTransaction.FailureStage.OUTER_VETO
                    : AppliancePlacementTransaction.FailureStage.NOTIFY_NEIGHBORS, result.failureStage());
            assertSame(failure, result.failureException());
            assertNull(result.rollbackException());
            assertCleanRollback(world, result);
        }
    }

    @Test
    void unrelatedEventReplacementSurvivesAndIncompleteRollbackIsExplicit() {
        var world = new World(4, 1);
        world.foreignReplacementDuringVeto = 3;
        var result = execute(world);
        assertEquals(AppliancePlacementTransaction.FailureStage.VERIFY_AFTER_VETO, result.failureStage());
        assertFalse(result.rollbackComplete(), "an unrelated replacement is not restored to a false success");
        assertEquals(1, world.rollbacks);
        assertEquals("unrelated-edit", world.cells[3]);
        for (int i = 0; i < 3; i++) assertEquals("original:" + i, world.cells[i]);
        assertFalse(world.operations.contains("neighbors"));
        assertEquals(1, world.heldDeeds);
        assertEquals(0, world.drops);
    }

    @Test
    void rollbackFalseAndRollbackExceptionRemainDistinctAndNeverLosePlacementException() {
        for (boolean thrown : new boolean[]{false, true}) {
            var world = new World(4, 1);
            world.failedWrite = 2;
            world.writeException = new IOException("staged write failure");
            world.rollbackAllowed = false;
            world.rollbackException = thrown ? new IOException("recovery failure") : null;
            var result = execute(world);
            assertEquals(AppliancePlacementTransaction.FailureStage.STAGE_CELL, result.failureStage());
            assertSame(world.writeException, result.failureException());
            assertSame(world.rollbackException, result.rollbackException());
            assertFalse(result.rollbackComplete());
            assertEquals(1, world.rollbacks);
            assertEquals(1, world.heldDeeds);
            assertEquals(0, world.drops);
        }
    }

    @Test
    void firstLastAndSingleCellRootsAllInitializeAtTheirOwnWriteBoundary() {
        for (int root : new int[]{0, 2, 4}) {
            var world = new World(5, root);
            assertTrue(execute(world).success());
            int write = world.operations.indexOf("stage:" + root);
            assertEquals("initialize", world.operations.get(write + 1));
        }
        var single = new World(1, 0);
        assertTrue(execute(single).success());
        assertEquals(List.of("stage:0", "initialize", "verify:1", "outer-veto", "verify:2",
                "neighbors", "verify:3"), single.operations);
    }

    @Test
    void invalidPlansRejectBeforeAnyBoundaryMutationOrRollback() {
        var world = new World(4, 1);
        assertThrows(IllegalArgumentException.class,
                () -> AppliancePlacementTransaction.execute(0, 0, world));
        assertThrows(IllegalArgumentException.class,
                () -> AppliancePlacementTransaction.execute(4, -1, world));
        assertThrows(IllegalArgumentException.class,
                () -> AppliancePlacementTransaction.execute(4, 4, world));
        assertThrows(NullPointerException.class,
                () -> AppliancePlacementTransaction.execute(4, 1, null));
        assertTrue(world.operations.isEmpty());
        assertEquals(0, world.rollbacks);
        assertEquals(1, world.heldDeeds);
    }

    private static AppliancePlacementTransaction.Result execute(World world) {
        return AppliancePlacementTransaction.execute(world.cells.length, world.rootIndex, world);
    }

    private static void assertCleanRollback(World world, AppliancePlacementTransaction.Result result) {
        assertFalse(result.success());
        assertTrue(result.rollbackAttempted());
        assertTrue(result.rollbackComplete());
        assertNull(result.rollbackException());
        assertEquals(1, world.rollbacks);
        for (int i = 0; i < world.cells.length; i++) assertEquals("original:" + i, world.cells[i]);
        assertEquals(1, world.heldDeeds);
        assertEquals(0, world.drops);
    }

    /** A minimal world adapter: ownership exists at each write, even before a root BE/UUID exists. */
    private static final class World implements AppliancePlacementTransaction.Boundary {
        final String[] cells;
        final int rootIndex;
        final boolean[] owned;
        final List<String> operations = new ArrayList<>();
        int heldDeeds = 1;
        int drops;
        int rollbacks;
        int verifications;
        boolean initialized;
        boolean rootExists = true;
        boolean initializationAllowed = true;
        boolean neighborsAllowed = true;
        boolean rollbackAllowed = true;
        boolean veto;
        int failedWrite = -1;
        int failedVerification = -1;
        int foreignReplacementDuringVeto = -1;
        Exception writeException;
        Exception initializationException;
        Exception verificationException;
        Exception vetoException;
        Exception neighborException;
        Exception rollbackException;

        World(int count, int rootIndex) {
            this.rootIndex = rootIndex;
            cells = new String[count];
            owned = new boolean[count];
            for (int i = 0; i < count; i++) cells[i] = "original:" + i;
        }

        @Override
        public boolean stage(int index) throws Exception {
            operations.add("stage:" + index);
            cells[index] = "installed:" + index;
            owned[index] = true;
            if (index == failedWrite) {
                if (writeException != null) throw writeException;
                return false;
            }
            return true;
        }

        @Override
        public boolean initializeRoot() throws Exception {
            operations.add("initialize");
            assertTrue(owned[rootIndex], "root identity cannot be assigned before its cell write");
            if (initializationException != null) throw initializationException;
            if (!rootExists || !initializationAllowed) return false;
            initialized = true;
            return true;
        }

        @Override
        public boolean verifyAll() throws Exception {
            verifications++;
            operations.add("verify:" + verifications);
            if (verifications == failedVerification) {
                if (verificationException != null) throw verificationException;
                return false;
            }
            if (!initialized) return false;
            for (int i = 0; i < cells.length; i++) {
                if (!owned[i] || !cells[i].equals("installed:" + i)) return false;
            }
            return true;
        }

        @Override
        public boolean vetoed() throws Exception {
            operations.add("outer-veto");
            if (vetoException != null) throw vetoException;
            if (foreignReplacementDuringVeto >= 0) {
                cells[foreignReplacementDuringVeto] = "unrelated-edit";
                owned[foreignReplacementDuringVeto] = false;
            }
            return veto;
        }

        @Override
        public boolean notifyNeighbors() throws Exception {
            operations.add("neighbors");
            if (neighborException != null) throw neighborException;
            return neighborsAllowed;
        }

        @Override
        public boolean rollback() throws Exception {
            operations.add("rollback");
            rollbacks++;
            for (int i = cells.length - 1; i >= 0; i--) {
                if (owned[i] && cells[i].equals("installed:" + i)) {
                    cells[i] = "original:" + i;
                    owned[i] = false;
                    if (i == rootIndex) initialized = false;
                }
            }
            if (rollbackException != null) throw rollbackException;
            return rollbackAllowed && Arrays.stream(cells).noneMatch("unrelated-edit"::equals);
        }
    }
}
