package com.seggellion.britannia_mod.quest.handin;

import com.google.gson.*;
import com.seggellion.britannia_mod.bank.transfer.BankTransferPlayerDurability;
import com.seggellion.britannia_mod.player.PlayerDataStore;
import com.seggellion.britannia_mod.quest.delivery.QuestRewardDeliveryReconciler;
import com.seggellion.britannia_mod.quest.v2.*;
import com.sun.net.httpserver.HttpServer;
import net.minecraft.SharedConstants;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.*;
import net.minecraft.server.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.net.*;
import java.net.http.*;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;

/** The unit/loopback alternative to the two-process GameTest: throw at the actual mutation
 * boundaries, discard the player and ledger objects, reload BOTH from NBT files, run service recovery. */
class QuestV2HandinPersistenceTest {
    @TempDir Path directory;
    @BeforeAll static void bootstrap() { SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); }
    static final class Crash extends Error {}

    @Test void v2LedgerUsesItsOwnSavedDataIdentityWithoutOpeningLegacy() throws Exception {
        java.util.concurrent.atomic.AtomicInteger legacyAccesses = new java.util.concurrent.atomic.AtomicInteger();
        QuestHandinLedgerStore.installLegacyAccessObserverForTesting(legacyAccesses::incrementAndGet);
        try (Rig rig = new Rig(directory)) {
            rig.prepared();
            assertEquals(0, legacyAccesses.get());
            assertTrue(Files.isRegularFile(rig.directory.resolve("data")
                    .resolve(QuestHandinLedgerStore.V2_DATA_NAME + ".dat")));
            assertFalse(Files.exists(rig.directory.resolve("data")
                    .resolve(QuestHandinLedgerStore.DATA_NAME + ".dat")));
        } finally {
            QuestHandinLedgerStore.resetLegacyAccessObserverForTesting();
        }
    }

    @Test void retiredRecoveryReapsFullMatchedMarkerSetWithoutOpeningLegacy() throws Exception {
        java.util.concurrent.atomic.AtomicInteger legacyAccesses = new java.util.concurrent.atomic.AtomicInteger();
        QuestHandinLedgerStore.installLegacyAccessObserverForTesting(legacyAccesses::incrementAndGet);
        try (Rig rig = new Rig(directory, true)) {
            List<QuestHandinRemoval> proof = List.of(QuestHandinRemoval.literal(0, "minecraft:wheat", 3));
            for (int i = 0; i < PlayerDataStore.MAX_HANDIN_REMOVAL_MARKERS; i++) {
                var prepared = rig.prepared();
                var settled = QuestV2HandinLedger.transition(rig.server, rig.handin,
                        row -> row.withRemovalIntent(proof, 2)
                                .withMatchedSettlement(QuestHandinLocalState.CONSUMED, 3)).orElseThrow();
                assertTrue(PlayerDataStore.markHandinRemoved(rig.player,
                        new PlayerDataStore.HandinRemovalMarker(rig.handin, prepared.requestUuid(), 2, settled.proof())));
            }
            assertEquals(PlayerDataStore.MAX_HANDIN_REMOVAL_MARKERS,
                    PlayerDataStore.handinRemovals(rig.player).size());
            var next = new PlayerDataStore.HandinRemovalMarker(
                    UUID.randomUUID(), UUID.randomUUID(), 4, proof);
            assertFalse(PlayerDataStore.markHandinRemoved(rig.player, next), "the boundary must refuse marker 65");

            QuestV2Handins.recover(rig.player);

            assertTrue(PlayerDataStore.handinRemovals(rig.player).isEmpty());
            assertTrue(PlayerDataStore.markHandinRemoved(rig.player, next),
                    "retired V2 recovery must free capacity for the next hand-in");
            assertEquals(0, legacyAccesses.get(), "V2 marker reaping must not open the legacy ledger");
        } finally {
            QuestHandinLedgerStore.resetLegacyAccessObserverForTesting();
        }
    }

    @Test void crashBetweenInventoryMutationAndProofRestoresSavedInventoryAndRepairsIntent() throws Exception {
        try (Rig rig = new Rig(directory)) {
            rig.player.getInventory().add(new ItemStack(Items.WHEAT, 3)); rig.savePlayer();
            var row = rig.prepared();
            QuestItemHandinService.afterInventoryMutationForTesting = () -> { throw new Crash(); };
            assertThrows(Crash.class, () -> QuestV2Handins.remove(rig.player, row));
            assertEquals(0, rig.player.getInventory().countItem(Items.WHEAT));
            assertFalse(PlayerDataStore.handinRemovalRecorded(rig.player, row.handinUuid()));
            rig.restart();
            assertEquals(3, rig.player.getInventory().countItem(Items.WHEAT));
            assertEquals(QuestHandinLocalState.REMOVAL_INTENT, rig.row().localState());
            QuestV2Handins.recover(rig.player); rig.until(QuestHandinLocalState.PREPARED);
            assertEquals(0, rig.results.size());
            QuestV2Handins.remove(rig.player, rig.row()); rig.until(QuestHandinLocalState.CONSUMED);
            assertEquals(row.handinUuid(), rig.row().handinUuid());
            assertEquals(0, rig.player.getInventory().countItem(Items.WHEAT));
            assertEquals(1, rig.results.size());
        }
    }

    @Test void restartAfterRemovedBeforeResultReusesDurableEvidenceWithoutSecondRemoval() throws Exception {
        try (Rig rig = new Rig(directory)) {
            rig.player.getInventory().add(new ItemStack(Items.WHEAT, 6)); rig.savePlayer();
            var row = rig.prepared();
            QuestV2Handins.afterRemovalForTesting = () -> { throw new Crash(); };
            assertThrows(Crash.class, () -> QuestV2Handins.remove(rig.player, row));
            assertEquals(0, rig.results.size());
            var evidence = QuestV2HandinProtocol.result(rig.row());
            rig.restart();
            assertEquals(3, rig.player.getInventory().countItem(Items.WHEAT));
            assertEquals(QuestHandinLocalState.REMOVED_LOCAL, rig.row().localState());
            assertEquals(row.v2().required(), PlayerDataStore.handinRemoval(rig.player, row.handinUuid()).orElseThrow().proof());
            QuestV2Handins.recover(rig.player); rig.until(QuestHandinLocalState.CONSUMED);
            assertEquals(3, rig.player.getInventory().countItem(Items.WHEAT), "no second inventory removal");
            assertArrayEquals(evidence, rig.results.getFirst());
        }
    }

    @Test void semanticRefusalContinuesInquiryButNeverResendsPendingOrCancelled() throws Exception {
        for (String reason : List.of("conflict", "evidence_rejected")) {
            try (Rig rig = new Rig(directory)) {
                rig.player.getInventory().add(new ItemStack(Items.WHEAT, 3)); rig.savePlayer(); rig.prepared();
                rig.refusal = reason;
                QuestV2Handins.remove(rig.player, rig.row()); rig.until(QuestHandinLocalState.STRANDED);
                for (String outcome : List.of("pending", "cancelled", "pending")) {
                    rig.outcome = outcome; int before = rig.inquiries;
                    QuestV2Handins.logout(rig.player); QuestV2Handins.recover(rig.player);
                    rig.pump(() -> rig.inquiries > before && rig.inquiryFinished());
                    assertEquals(QuestHandinLocalState.STRANDED, rig.row().localState());
                    assertEquals(1, rig.results.size());
                }
                rig.outcome = "consumed";
                QuestV2Handins.logout(rig.player); QuestV2Handins.recover(rig.player); rig.until(QuestHandinLocalState.CONSUMED);
                assertTrue(PlayerDataStore.handinRemovalRecorded(rig.player, rig.row().handinUuid()));
            }
        }
    }

    @Test void malformedRefusalNeverStrandsAndPendingInquiryResendsSavedEvidence() throws Exception {
        for (String mutation : List.of("request", "run", "revision", "fields", "status")) {
            try (Rig rig = new Rig(directory)) {
                rig.player.getInventory().add(new ItemStack(Items.WHEAT, 3)); rig.savePlayer(); rig.prepared();
                rig.refusal = "conflict"; rig.malformedRefusal = mutation;
                QuestV2Handins.remove(rig.player, rig.row());
                rig.pump(() -> rig.row().lastError().equals("result_unreadable"));
                assertEquals(QuestHandinLocalState.CONFIRMING, rig.row().localState(), mutation);
                assertTrue(PlayerDataStore.handinRemovalRecorded(rig.player, rig.handin));
                rig.refusal = null; rig.malformedRefusal = null;
                QuestV2Handins.logout(rig.player); QuestV2Handins.recover(rig.player);
                rig.until(QuestHandinLocalState.CONSUMED);
                assertEquals(2, rig.results.size(), mutation);
                assertArrayEquals(rig.results.getFirst(), rig.results.getLast());
                assertEquals(0, rig.player.getInventory().countItem(Items.WHEAT));
            }
        }
    }

    @Test void consumedHandinStaysRecoverableUntilNewerDeliveryListingSucceeds() throws Exception {
        try (Rig rig = new Rig(directory)) {
            var delayed = new CompletableFuture<com.seggellion.britannia_mod.quest.delivery.QuestRewardDeliveryClient.PendingResult>();
            rig.listings.add(CompletableFuture.completedFuture(new com.seggellion.britannia_mod.quest.delivery.QuestRewardDeliveryClient.Failure("listing_failed")));
            rig.listings.add(delayed);
            rig.player.getInventory().add(new ItemStack(Items.WHEAT, 3)); rig.savePlayer(); rig.prepared();
            QuestV2Handins.remove(rig.player, rig.row());
            rig.pump(() -> rig.listingCalls >= 2);
            assertEquals(QuestHandinLocalState.CONFIRMING, rig.row().localState(), "listing failure must not settle hand-in");
            var saved = QuestHandinLedgerStore.load(rig.store.save(new CompoundTag(), null), null);
            assertTrue(saved.find(rig.handin).orElseThrow().open(), "restart must retain discovery through open hand-in");
            delayed.complete(new com.seggellion.britannia_mod.quest.delivery.QuestRewardDeliveryClient.PendingFetched(
                    new com.seggellion.britannia_mod.quest.delivery.QuestRewardDeliveryParser.PendingListing(rig.owner, List.of())));
            rig.until(QuestHandinLocalState.CONSUMED);
        }
    }

    static void settle(Rig rig, QuestHandinLedgerEntry expected, QuestV2HandinRecovery.Action action) throws Exception {
        var method = QuestV2Handins.class.getDeclaredMethod("settle", ServerPlayer.class, QuestHandinLedgerEntry.class, QuestV2HandinRecovery.Action.class);
        method.setAccessible(true); method.invoke(null, rig.player, expected, action);
    }

    @Test void delayedAbandonmentCannotOverwriteRemovalAndRestartResendsSameEvidence() throws Exception {
        try (Rig rig = new Rig(directory)) {
            var expected = rig.prepared();
            var held = new CompletableFuture<com.seggellion.britannia_mod.quest.delivery.QuestRewardDeliveryClient.PendingResult>();
            rig.listings.add(held);
            settle(rig, expected, QuestV2HandinRecovery.Action.ABANDONED);
            rig.player.getInventory().add(new ItemStack(Items.WHEAT, 6)); rig.savePlayer();
            QuestV2Handins.afterRemovalForTesting = () -> { throw new Crash(); };
            assertThrows(Crash.class, () -> QuestV2Handins.remove(rig.player, expected));
            var removed = rig.row(); var evidence = QuestV2HandinProtocol.result(removed);
            held.complete(new com.seggellion.britannia_mod.quest.delivery.QuestRewardDeliveryClient.PendingFetched(
                    new com.seggellion.britannia_mod.quest.delivery.QuestRewardDeliveryParser.PendingListing(rig.owner, List.of())));
            rig.world.drain(); rig.now += 30_000; QuestRewardDeliveryReconciler.tick(rig.server); rig.world.drain();
            assertEquals(removed.localState(), rig.row().localState());
            var reap = QuestItemHandinReconciler.class.getDeclaredMethod("reapSettledMarkers", ServerPlayer.class, QuestHandinLedgerStore.class);
            reap.setAccessible(true); reap.invoke(null, rig.player, rig.store);
            assertTrue(PlayerDataStore.handinRemovalRecorded(rig.player, rig.handin));
            rig.restart();
            QuestV2Handins.recover(rig.player); rig.until(QuestHandinLocalState.CONSUMED);
            assertArrayEquals(evidence, rig.results.getFirst()); assertEquals(1, rig.results.size());
            assertEquals(3, rig.player.getInventory().countItem(Items.WHEAT));
        }
    }

    @Test void everySettlementRejectsStaleStateAndSameStateNewGeneration() throws Exception {
        for (var action : List.of(QuestV2HandinRecovery.Action.CONSUMED, QuestV2HandinRecovery.Action.REFUNDED,
                QuestV2HandinRecovery.Action.ABANDONED, QuestV2HandinRecovery.Action.PREPARED, QuestV2HandinRecovery.Action.STRANDED)) {
            for (boolean sameState : List.of(false, true)) try (Rig rig = new Rig(directory)) {
                var expected = rig.prepared();
                QuestV2HandinLedger.transition(rig.server, rig.handin, r -> r.withRemovalIntent(r.v2().required(), 2));
                if (sameState) QuestV2HandinLedger.transition(rig.server, rig.handin, QuestHandinLedgerEntry::withPrepared);
                var newer = rig.row(); settle(rig, expected, action);
                for (int i = 0; i < 3; i++) { rig.world.drain(); rig.now += 30_000; QuestRewardDeliveryReconciler.tick(rig.server); }
                rig.world.drain(); assertEquals(newer, rig.row(), action + " sameState=" + sameState);
            }
        }
    }

    @Test void abandonmentRefusesProofOrMarkerAndReaperKeepsIt() throws Exception {
        for (boolean marker : List.of(false, true)) try (Rig rig = new Rig(directory)) {
            var row = rig.prepared();
            if (marker) PlayerDataStore.markHandinRemoved(rig.player, new PlayerDataStore.HandinRemovalMarker(rig.handin, row.requestUuid(), 2, row.v2().required()));
            else QuestV2HandinLedger.transition(rig.server, rig.handin, r -> r.withRemovalIntent(r.v2().required(), 2));
            var expected = rig.row(); settle(rig, expected, QuestV2HandinRecovery.Action.ABANDONED);
            for (int i = 0; i < 3; i++) { rig.world.drain(); rig.now += 30_000; QuestRewardDeliveryReconciler.tick(rig.server); }
            rig.world.drain(); assertEquals(expected.localState(), rig.row().localState());
            assertEquals(expected.proof(), rig.row().proof());
            if (marker) assertTrue(PlayerDataStore.handinRemovalRecorded(rig.player, rig.handin));
        }
    }

    @Test void heldReconcileCannotRepairOrResetANewerRemoval() throws Exception {
        for (String outcome : List.of("pending", "unknown", "consumed", "cancelled_refunded"))
            for (boolean sameState : List.of(false, true)) try (Rig rig = new Rig(directory)) {
            var old = rig.prepared();
            if (sameState) {
                old = QuestV2HandinLedger.transition(rig.server, rig.handin, r -> r.withRemovalIntent(r.v2().required(), 2).withRemovedLocally(3)).orElseThrow();
                PlayerDataStore.markHandinRemoved(rig.player, new PlayerDataStore.HandinRemovalMarker(rig.handin, old.requestUuid(), 3, old.proof()));
            }
            var held = new CompletableFuture<QuestV2Client.Response>();
            QuestItemHandinClient.installV2ClientForTesting(new QuestV2Client((server, endpoint, query, body) -> held));
            QuestV2Handins.recover(rig.player);
            QuestV2HandinLedger.transition(rig.server, rig.handin, r -> r.withRemovalIntent(r.v2().required(), 2).withRemovedLocally(3));
            PlayerDataStore.markHandinRemoved(rig.player, new PlayerDataStore.HandinRemovalMarker(rig.handin, old.requestUuid(), 3, old.v2().required()));
            var newer = rig.row();
            var answer = QuestV2HandinLoopbackTest.reconcileFixture(QuestV2HandinRecovery.Outcome.valueOf(outcome.toUpperCase(Locale.ROOT)), old);
            held.complete(new QuestV2Client.Response(200, answer.toString().getBytes(StandardCharsets.UTF_8), null));
            for (int i = 0; i < 3; i++) { rig.world.drain(); rig.now += 30_000; QuestRewardDeliveryReconciler.tick(rig.server); }
            rig.world.drain(); assertEquals(newer, rig.row(), outcome);
            assertTrue(PlayerDataStore.handinRemovalRecorded(rig.player, rig.handin));
        }
    }

    @Test void malformedReconcileKeepsProofAndRetriesWithoutSecondRemoval() throws Exception {
        for (String mutation : List.of("required", "refund", "reason", "extra", "reason_value", "handin", "items", "count", "order", "index")) try (Rig rig = new Rig(directory)) {
            rig.player.getInventory().add(new ItemStack(Items.WHEAT, 3)); rig.savePlayer(); rig.prepared();
            QuestV2Handins.afterRemovalForTesting = () -> { throw new Crash(); };
            assertThrows(Crash.class, () -> QuestV2Handins.remove(rig.player, rig.row()));
            QuestV2Handins.afterRemovalForTesting = () -> {};
            rig.malformedReconcile = mutation; rig.outcome = "cancelled_refunded";
            QuestV2Handins.recover(rig.player); rig.pump(() -> rig.inquiries > 0 && rig.inquiryFinished());
            assertEquals(QuestHandinLocalState.REMOVED_LOCAL, rig.row().localState(), mutation);
            assertEquals(rig.row().v2().required(), rig.row().proof());
            assertTrue(PlayerDataStore.handinRemovalRecorded(rig.player, rig.handin));
            assertEquals(0, rig.results.size());
            rig.malformedReconcile = null; rig.outcome = "pending";
            QuestV2Handins.logout(rig.player); QuestV2Handins.recover(rig.player); rig.until(QuestHandinLocalState.CONSUMED);
            assertEquals(1, rig.results.size()); assertEquals(0, rig.player.getInventory().countItem(Items.WHEAT));
        }
    }

    @Test void settlementDiscoveryCompletesThroughReplacementPlayerOnly() throws Exception {
        try (Rig rig = new Rig(directory)) {
            rig.prepared();
            var held = new CompletableFuture<com.seggellion.britannia_mod.quest.delivery.QuestRewardDeliveryClient.PendingResult>();
            rig.listings.add(held);
            settle(rig, rig.row(), QuestV2HandinRecovery.Action.CONSUMED);
            rig.savePlayer(); rig.world.restorePlayer(); rig.player = rig.world.player;
            held.complete(new com.seggellion.britannia_mod.quest.delivery.QuestRewardDeliveryClient.PendingFetched(
                    new com.seggellion.britannia_mod.quest.delivery.QuestRewardDeliveryParser.PendingListing(rig.owner, List.of())));
            rig.until(QuestHandinLocalState.CONSUMED);
            assertTrue(rig.listingCalls >= 2);
        }
    }

    @Test void matchingTransitionsApplyAndGenerationSurvivesDiskWithSafeOldRowDefault() throws Exception {
        for (var action : List.of(QuestV2HandinRecovery.Action.CONSUMED, QuestV2HandinRecovery.Action.REFUNDED,
                QuestV2HandinRecovery.Action.ABANDONED, QuestV2HandinRecovery.Action.PREPARED, QuestV2HandinRecovery.Action.STRANDED)) {
            try (Rig rig = new Rig(directory)) {
                var row = rig.prepared(); long before = row.generation();
                settle(rig, row, action); rig.until(QuestHandinLocalState.valueOf(action.name()));
                rig.world.drain();
                assertTrue(rig.row().generation() > before, action.toString());
                assertEquals(rig.row(), QuestHandinLedgerEntry.fromNbt(rig.row().toNbt()));
                var old = row.toNbt(); old.remove("Generation"); old.remove("SettledGeneration");
                assertEquals(0, QuestHandinLedgerEntry.fromNbt(old).generation());
            }
        }
    }

    @Test void markerReaperRequiresMatchedConsumedOrRefundedSettlement() throws Exception {
        var reap = QuestItemHandinReconciler.class.getDeclaredMethod("reapSettledMarkers", ServerPlayer.class, QuestHandinLedgerStore.class);
        reap.setAccessible(true);
        for (var state : QuestHandinLocalState.values()) try (Rig rig = new Rig(directory)) {
            var row = rig.prepared();
            QuestV2HandinLedger.transition(rig.server, rig.handin, r -> r.withRemovalIntent(r.v2().required(), 2).withSettled(state, 3));
            PlayerDataStore.markHandinRemoved(rig.player, new PlayerDataStore.HandinRemovalMarker(rig.handin, row.requestUuid(), 2, row.v2().required()));
            reap.invoke(null, rig.player, rig.store);
            assertTrue(PlayerDataStore.handinRemovalRecorded(rig.player, rig.handin), state.toString());
            if (state == QuestHandinLocalState.CONSUMED || state == QuestHandinLocalState.REFUNDED) {
                settle(rig, rig.row(), QuestV2HandinRecovery.Action.valueOf(state.name()));
                for (int i = 0; i < 3; i++) { rig.world.drain(); rig.now += 30_000; QuestRewardDeliveryReconciler.tick(rig.server); }
                rig.world.drain(); reap.invoke(null, rig.player, rig.store);
                assertFalse(PlayerDataStore.handinRemovalRecorded(rig.player, rig.handin), "matched " + state);
            }
        }
    }

    static final class Rig implements AutoCloseable {
        final Path directory; final UUID owner;
        final QuestV2TestWorld world;
        final MinecraftServer server;
        final Queue<Runnable> callbacks;
        final List<byte[]> results = new CopyOnWriteArrayList<>();
        final HttpServer rails; QuestHandinLedgerStore store;
        ServerPlayer player; UUID handin; volatile String outcome = "pending", refusal, malformedRefusal, malformedReconcile;
        volatile int inquiries; long now = 100_000; int listingCalls;
        final Queue<CompletableFuture<com.seggellion.britannia_mod.quest.delivery.QuestRewardDeliveryClient.PendingResult>> listings = new ArrayDeque<>();
        Rig(Path directory) throws Exception { this(directory, false); }
        Rig(Path directory, boolean retired) throws Exception {
            this.directory = Files.createTempDirectory(directory, "rig-");
            world = new QuestV2TestWorld(this.directory); owner = world.owner;
            server = world.server; player = world.player; callbacks = world.callbacks;
            if (retired) {
                com.seggellion.britannia_mod.server.auth.ServerAuthRegistry.installForGameTesting(server,
                        com.seggellion.britannia_mod.server.auth.ServerCredentials.forGameTesting(
                                URI.create("http://127.0.0.1"), null, "Retired Test Shard", true, Set.of(), true));
            }
            store = QuestV2HandinLedger.store(server);
            Path loaderDirectory = Files.createDirectory(this.directory.resolve("v2"));
            Files.createDirectory(loaderDirectory.resolve("modes"));
            Files.writeString(loaderDirectory.resolve("modes/players.log"), owner.toString() + "\n");
            var loader = new QuestV2Loader(loaderDirectory, new QuestV2Client((minecraft, endpoint, query, body) ->
                    CompletableFuture.completedFuture(new QuestV2Client.Response(503, new byte[0], null))), new QuestV2Loader.ClientSink() {
                public void journal(UUID player, byte[] projection) {}
                public boolean terminalNotice(UUID player, byte[] notice) { return true; }
                public void message(UUID player, String message) {}
            });
            assertTrue(loader.gameplayEnabled(owner), "test player must have durable v2 mode");
            QuestV2Runtime.installForGameTesting(server, loader);
            com.seggellion.britannia_mod.quest.delivery.QuestRewardDeliveryService.installClock(() -> now);
            QuestRewardDeliveryReconciler.installPendingFetcher((minecraft, id) -> {
                listingCalls++;
                if (!listings.isEmpty()) return listings.remove();
                return CompletableFuture.completedFuture(new com.seggellion.britannia_mod.quest.delivery.QuestRewardDeliveryClient.PendingFetched(
                        new com.seggellion.britannia_mod.quest.delivery.QuestRewardDeliveryParser.PendingListing(id, List.of())));
            });
            BankTransferPlayerDurability.useSaveDelegateForTesting(ignored -> {
                try { savePlayer(); } catch (Exception failure) { throw new RuntimeException(failure); }
            });
            rails = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            rails.createContext("/", exchange -> {
                byte[] bytes = exchange.getRequestBody().readAllBytes();
                var request = JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8)).getAsJsonObject();
                JsonObject answer; int status = 200;
                try {
                    if (exchange.getRequestURI().getPath().endsWith("/reconcile")) {
                        inquiries++;
                        answer = QuestV2HandinLoopbackTest.reconcileFixture(QuestV2HandinRecovery.Outcome.valueOf(outcome.toUpperCase(Locale.ROOT)), row());
                    } else {
                        results.add(bytes);
                        if (refusal != null) {
                            status = refusal.equals("conflict") ? 409 : 422;
                            answer = QuestV2HandinLoopbackTest.fixture("result_" + refusal);
                        } else {
                            outcome = "consumed"; answer = QuestV2HandinLoopbackTest.fixture("result_consumed");
                        }
                        if (refusal == null) {
                            answer.addProperty("run_public_id", row().v2().run().toString());
                            answer.addProperty("objective_public_id", row().v2().objective().toString());
                            answer.add("handin_uuid", request.get("handin_uuid"));
                        } else if (answer.has("run_public_id")) answer.addProperty("run_public_id", row().v2().run().toString());
                    }
                    if (exchange.getRequestURI().getPath().endsWith("/reconcile") && malformedReconcile != null) {
                        var entry = answer.getAsJsonArray("handins").get(0).getAsJsonObject();
                        switch (malformedReconcile) {
                            case "required" -> { entry.addProperty("outcome", "consumed"); entry.remove("refund_delivery_uuid"); entry.remove("cancelled_reason"); entry.remove("required_items"); }
                            case "refund" -> entry.remove("refund_delivery_uuid");
                            case "reason" -> entry.remove("cancelled_reason");
                            case "extra" -> entry.addProperty("extra", true);
                            case "reason_value" -> entry.addProperty("cancelled_reason", "invented");
                            case "handin" -> entry.addProperty("handin_uuid", UUID.randomUUID().toString());
                            case "items" -> entry.getAsJsonArray("required_items").get(0).getAsJsonObject().addProperty("count", 99);
                            case "count" -> answer.getAsJsonArray("handins").add(entry.deepCopy());
                            case "order" -> { var wrong = entry.deepCopy(); wrong.addProperty("handin_uuid", UUID.randomUUID().toString()); var entries = new JsonArray(); entries.add(wrong); entries.add(entry); answer.add("handins", entries); }
                            case "index" -> entry.getAsJsonArray("removed_items").get(0).getAsJsonObject().addProperty("requirement_index", 1);
                        }
                    }
                    answer.add("request_uuid", request.get("request_uuid"));
                    if (refusal != null && malformedRefusal != null) {
                        switch (malformedRefusal) {
                            case "request" -> answer.addProperty("request_uuid", UUID.randomUUID().toString());
                            case "run" -> answer.addProperty("run_public_id", UUID.randomUUID().toString());
                            case "revision" -> answer.addProperty("run_revision", -1);
                            case "fields" -> answer.addProperty("unexpected", true);
                            case "status" -> status = 200;
                        }
                    }
                    byte[] reply = answer.toString().getBytes(StandardCharsets.UTF_8);
                    exchange.sendResponseHeaders(status, reply.length); exchange.getResponseBody().write(reply); exchange.close();
                } catch (Exception failure) { exchange.close(); throw new RuntimeException(failure); }
            }); rails.start();
            var http = HttpClient.newHttpClient();
            QuestItemHandinClient.installV2ClientForTesting(new QuestV2Client((minecraft, endpoint, query, body) -> {
                var url = com.seggellion.britannia_mod.server.http.RailsApiUrlResolver.fromConfiguredBase("http://127.0.0.1:" + rails.getAddress().getPort()).resolve(endpoint);
                return http.sendAsync(HttpRequest.newBuilder(url).POST(HttpRequest.BodyPublishers.ofByteArray(body)).build(), HttpResponse.BodyHandlers.ofByteArray())
                        .thenApply(answer -> new QuestV2Client.Response(answer.statusCode(), answer.body(), null));
            }));
        }
        QuestHandinLedgerEntry prepared() {
            var row = QuestHandinLedgerEntry.preparedV2(owner, new QuestHandinLedgerEntry.V2Binding(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                    List.of(QuestHandinRemoval.literal(0, "minecraft:wheat", 3))), 1);
            handin = row.handinUuid(); QuestV2HandinLedger.record(server, row); return row;
        }
        QuestHandinLedgerEntry row() { return store.find(handin).orElseThrow(); }
        void savePlayer() throws Exception { world.savePlayer(); }
        void restart() throws Exception {
            QuestV2Handins.logout(player); callbacks.clear();
            QuestItemHandinService.afterInventoryMutationForTesting = () -> {};
            QuestV2Handins.afterRemovalForTesting = () -> {};
            world.reloadStorage(); store = QuestV2HandinLedger.store(server);
            world.restorePlayer(); player = world.player;
        }
        boolean inquiryFinished() {
            if (!QuestItemHandinReconciler.reserve(server, handin)) return false;
            QuestItemHandinReconciler.release(server, handin); return true;
        }
        void until(QuestHandinLocalState expected) throws Exception { pump(() -> row().localState() == expected); }
        void pump(java.util.function.BooleanSupplier done) throws Exception {
            long until = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
            while (System.nanoTime() < until) {
                now += 30_000; QuestRewardDeliveryReconciler.tick(server);
                world.drain();
                if (done.getAsBoolean()) return;
                Thread.sleep(5);
            }
            fail("recovery timeout: " + row());
        }
        public void close() {
            QuestV2Handins.logout(player); QuestItemHandinReconciler.release(server, handin);
            QuestItemHandinService.afterInventoryMutationForTesting = () -> {}; QuestV2Handins.afterRemovalForTesting = () -> {};
            BankTransferPlayerDurability.resetSaveDelegateForTesting(); QuestItemHandinClient.installV2ClientForTesting(null);
            rails.stop(0); QuestV2Runtime.remove(server); QuestRewardDeliveryReconciler.clear(server);
            com.seggellion.britannia_mod.server.auth.ServerAuthRegistry.clear(server);
            QuestRewardDeliveryReconciler.resetPendingFetcher(); com.seggellion.britannia_mod.quest.delivery.QuestRewardDeliveryService.resetClock();
        }
    }
}
