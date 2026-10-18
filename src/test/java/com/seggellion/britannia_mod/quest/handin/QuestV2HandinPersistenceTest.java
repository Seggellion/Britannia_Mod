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

    static final class Rig implements AutoCloseable {
        final Path directory; final UUID owner;
        final QuestV2TestWorld world;
        final MinecraftServer server;
        final Queue<Runnable> callbacks;
        final List<byte[]> results = new CopyOnWriteArrayList<>();
        final HttpServer rails; QuestHandinLedgerStore store;
        ServerPlayer player; UUID handin; volatile String outcome = "pending", refusal, malformedRefusal;
        volatile int inquiries; long now = 100_000; int listingCalls;
        final Queue<CompletableFuture<com.seggellion.britannia_mod.quest.delivery.QuestRewardDeliveryClient.PendingResult>> listings = new ArrayDeque<>();
        Rig(Path directory) throws Exception {
            this.directory = Files.createTempDirectory(directory, "rig-");
            world = new QuestV2TestWorld(this.directory); owner = world.owner;
            server = world.server; player = world.player; callbacks = world.callbacks;
            store = QuestHandinLedger.store(server);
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
            handin = row.handinUuid(); QuestHandinLedger.record(server, row); return row;
        }
        QuestHandinLedgerEntry row() { return store.find(handin).orElseThrow(); }
        void savePlayer() throws Exception { world.savePlayer(); }
        void restart() throws Exception {
            QuestV2Handins.logout(player); callbacks.clear();
            QuestItemHandinService.afterInventoryMutationForTesting = () -> {};
            QuestV2Handins.afterRemovalForTesting = () -> {};
            world.reloadStorage(); store = QuestHandinLedger.store(server);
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
            QuestRewardDeliveryReconciler.resetPendingFetcher(); com.seggellion.britannia_mod.quest.delivery.QuestRewardDeliveryService.resetClock();
        }
    }
}
