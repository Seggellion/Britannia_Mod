package com.seggellion.britannia_mod.quest.delivery;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import org.junit.jupiter.api.Test;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import static org.junit.jupiter.api.Assertions.*;
import com.seggellion.britannia_mod.quest.handin.QuestV2TestWorld;
import org.junit.jupiter.api.io.TempDir;
import java.net.URI;
import java.nio.file.Path;
import com.seggellion.britannia_mod.server.auth.ServerAuthRegistry;
import com.seggellion.britannia_mod.server.auth.ServerCredentials;

class QuestV2DeliveryDiscoveryTest {
    @TempDir Path directory;
    @Test void replacementRetainsDiscoveryRejectsOldResponseAndRetriesWithCooldown() throws Exception {
        var world = new QuestV2TestWorld(directory);
        var old = world.player;
        var held = new CompletableFuture<QuestRewardDeliveryClient.PendingResult>();
        AtomicLong now = new AtomicLong(100_000); AtomicInteger calls = new AtomicInteger();
        try {
            QuestRewardDeliveryService.installClock(now::get);
            QuestRewardDeliveryReconciler.installPendingFetcher((server, owner) -> {
                int n = calls.incrementAndGet();
                return n == 1 ? held : CompletableFuture.completedFuture(n == 2
                        ? new QuestRewardDeliveryClient.Failure("replacement_failed")
                        : new QuestRewardDeliveryClient.PendingFetched(new QuestRewardDeliveryParser.PendingListing(owner, List.of())));
            });
            var discovery = QuestRewardDeliveryReconciler.discoverPending(old);
            world.makePlayer(new net.minecraft.nbt.CompoundTag());
            held.complete(new QuestRewardDeliveryClient.PendingFetched(new QuestRewardDeliveryParser.PendingListing(world.owner, List.of())));
            world.drain();
            assertFalse(discovery.isDone(), "respawn must retain discovery, without applying the old response");
            QuestRewardDeliveryReconciler.tick(world.server); world.drain(); assertEquals(1, calls.get());
            now.addAndGet(30_000); QuestRewardDeliveryReconciler.tick(world.server); world.drain();
            assertEquals(2, calls.get()); assertFalse(discovery.isDone());
            QuestRewardDeliveryReconciler.tick(world.server); world.drain(); assertEquals(2, calls.get());
            now.addAndGet(30_000); QuestRewardDeliveryReconciler.tick(world.server); world.drain();
            assertEquals(3, calls.get()); assertTrue(discovery.join());
        } finally {
            QuestRewardDeliveryReconciler.clear(world.server); QuestRewardDeliveryReconciler.resetPendingFetcher(); QuestRewardDeliveryService.resetClock();
        }
    }

    @Test void oldLoginFetchCannotCompleteNewSessionDiscoveryEvenWithSamePlayerObject() throws Exception {
        var world = new QuestV2TestWorld(directory);
        var old = new CompletableFuture<QuestRewardDeliveryClient.PendingResult>();
        var fresh = new CompletableFuture<QuestRewardDeliveryClient.PendingResult>();
        var replies = new ArrayDeque<>(List.of(old, fresh));
        AtomicLong now = new AtomicLong(100_000);
        try {
            QuestRewardDeliveryService.installClock(now::get);
            QuestRewardDeliveryReconciler.installPendingFetcher((server, owner) -> replies.remove());
            var first = QuestRewardDeliveryReconciler.discoverPending(world.player);
            QuestRewardDeliveryReconciler.forgetPlayer(world.server, world.owner);
            var second = QuestRewardDeliveryReconciler.discoverPending(world.player);
            old.complete(new QuestRewardDeliveryClient.PendingFetched(new QuestRewardDeliveryParser.PendingListing(world.owner, List.of())));
            world.drain();
            assertTrue(first.isDone()); assertFalse(first.join(), "logout must drop old in-flight work");
            assertFalse(second.isDone(), "old login response completed new discovery");
            now.addAndGet(30_000); QuestRewardDeliveryReconciler.tick(world.server); world.drain();
            fresh.complete(new QuestRewardDeliveryClient.PendingFetched(new QuestRewardDeliveryParser.PendingListing(world.owner, List.of())));
            world.drain(); assertTrue(second.join());
        } finally {
            QuestRewardDeliveryReconciler.clear(world.server); QuestRewardDeliveryReconciler.resetPendingFetcher(); QuestRewardDeliveryService.resetClock();
        }
    }

    @Test void respawnReissuesListingAndAppliesReplacementRewardExactlyOnce() throws Exception {
        var world = new QuestV2TestWorld(directory); var oldPlayer = world.player;
        AtomicLong now = new AtomicLong(100_000); AtomicInteger calls = new AtomicInteger();
        var held = new CompletableFuture<QuestRewardDeliveryClient.PendingResult>();
        UUID id = UUID.randomUUID();
        var reward = new QuestRewardDelivery(id, 0, "", "v2:" + UUID.randomUUID() + ":" + UUID.randomUUID() + ":reward",
                List.of(new QuestRewardDeliveryItem("minecraft:emerald", 1, false)), "pending", "2026-10-18T00:00:00Z");
        try {
            QuestRewardDeliveryService.installClock(now::get);
            QuestRewardDeliveryService.installPlayerSaver(ignored -> { try { world.saveDeliveryPlayer(); } catch (Exception e) { throw new RuntimeException(e); } });
            QuestRewardDeliveryService.installAcknowledger((server, request) -> CompletableFuture.completedFuture(new QuestRewardDeliveryClient.Acknowledged(
                    new QuestRewardDeliveryProtocol.AcknowledgementResponse(1, request.deliveryUuid(), "applied", "applied", false))));
            QuestRewardDeliveryReconciler.installPendingFetcher((server, owner) -> calls.incrementAndGet() == 1 ? held
                    : CompletableFuture.completedFuture(new QuestRewardDeliveryClient.PendingFetched(new QuestRewardDeliveryParser.PendingListing(owner, List.of(reward)))));
            var discovery = QuestRewardDeliveryReconciler.discoverPending(oldPlayer);
            world.makePlayer(new net.minecraft.nbt.CompoundTag());
            held.complete(new QuestRewardDeliveryClient.PendingFetched(new QuestRewardDeliveryParser.PendingListing(world.owner, List.of(reward))));
            world.drain();
            assertEquals(0, world.player.getInventory().countItem(net.minecraft.world.item.Items.EMERALD));
            assertTrue(QuestRewardDeliveryLedger.find(world.server, id).isEmpty(), "old response applied to replacement");
            now.addAndGet(30_000); QuestRewardDeliveryReconciler.tick(world.server); world.drain();
            assertEquals(2, calls.get()); assertTrue(discovery.join());
            assertEquals(0, oldPlayer.getInventory().countItem(net.minecraft.world.item.Items.EMERALD));
            assertEquals(1, world.player.getInventory().countItem(net.minecraft.world.item.Items.EMERALD));
            now.addAndGet(30_000); QuestRewardDeliveryReconciler.discoverPending(world.player); world.drain();
            assertEquals(1, world.player.getInventory().countItem(net.minecraft.world.item.Items.EMERALD));
        } finally {
            QuestRewardDeliveryReconciler.clear(world.server); QuestRewardDeliveryReconciler.resetPendingFetcher();
            QuestRewardDeliveryService.resetAcknowledger(); QuestRewardDeliveryService.resetPlayerSaver(); QuestRewardDeliveryService.resetClock();
        }
    }

    @Test void refundBehindFullPageWaitsForDelayedAcknowledgementsAndNextListing() throws Exception {
        var world = new QuestV2TestWorld(directory);
        AtomicLong now = new AtomicLong(100_000);
        var pending = new ArrayList<QuestRewardDelivery>();
        for (int i = 0; i < 51; i++) pending.add(new QuestRewardDelivery(UUID.randomUUID(), 0, "",
                "v2:" + UUID.randomUUID() + ":" + UUID.randomUUID() + ":" + (i == 50 ? "handin_refund:" + UUID.randomUUID() : "reward"),
                List.of(new QuestRewardDeliveryItem("minecraft:wheat", 1, false)), "pending", "2026-10-18T00:00:00Z"));
        UUID refund = pending.getLast().deliveryUuid();
        var acknowledgements = new LinkedHashMap<UUID, CompletableFuture<QuestRewardDeliveryClient.AcknowledgeResult>>();
        try {
            QuestRewardDeliveryService.installClock(now::get);
            QuestRewardDeliveryService.installPlayerSaver(ignored -> {
                try { world.saveDeliveryPlayer(); } catch (Exception e) { throw new RuntimeException(e); }
            });
            QuestRewardDeliveryService.installAcknowledger((server, request) ->
                    acknowledgements.computeIfAbsent(request.deliveryUuid(), ignored -> new CompletableFuture<>()));
            QuestRewardDeliveryReconciler.installPendingFetcher((server, owner) -> CompletableFuture.completedFuture(
                    new QuestRewardDeliveryClient.PendingFetched(new QuestRewardDeliveryParser.PendingListing(owner,
                            List.copyOf(pending.subList(0, Math.min(50, pending.size())))))));
            var discovery = QuestRewardDeliveryReconciler.discoverPending(world.player); world.drain();
            assertEquals(50, acknowledgements.size());
            assertFalse(discovery.isDone(), "a full page cannot settle a later hand-in refund");
            assertTrue(QuestRewardDeliveryLedger.find(world.server, refund).isEmpty());
            now.addAndGet(30_000); QuestRewardDeliveryReconciler.tick(world.server); world.drain();
            assertFalse(discovery.isDone(), "repeated full listing while acknowledgements wait is still incomplete");
            for (var ack : List.copyOf(acknowledgements.entrySet())) {
                pending.removeIf(delivery -> delivery.deliveryUuid().equals(ack.getKey()));
                ack.getValue().complete(new QuestRewardDeliveryClient.Acknowledged(
                        new QuestRewardDeliveryProtocol.AcknowledgementResponse(1, ack.getKey(), "applied", "applied", false)));
            }
            world.drain();
            now.addAndGet(30_000); QuestRewardDeliveryReconciler.tick(world.server); world.drain();
            assertTrue(discovery.join(), "discovery must drain without another login or journal refresh");
            assertTrue(QuestRewardDeliveryLedger.find(world.server, refund).isPresent());
            assertTrue(com.seggellion.britannia_mod.player.PlayerDataStore.deliveryProofIsOnDisk(world.player, refund));
            assertEquals(51, world.player.getInventory().countItem(net.minecraft.world.item.Items.WHEAT), "no duplicate application of the oldest page");
        } finally {
            QuestRewardDeliveryReconciler.clear(world.server); QuestRewardDeliveryReconciler.resetPendingFetcher();
            QuestRewardDeliveryService.resetAcknowledger(); QuestRewardDeliveryService.resetPlayerSaver(); QuestRewardDeliveryService.resetClock();
        }
    }

    @Test void newerWorkWaitsForNewListingAndFailedDiscoveryRetriesEvenWithoutLocalRows() throws Exception {
        var world = new QuestV2TestWorld(directory);
        var server = world.server; var player = world.player; UUID owner = world.owner;
        AtomicLong now = new AtomicLong(100_000); AtomicInteger calls = new AtomicInteger();
        Queue<CompletableFuture<QuestRewardDeliveryClient.PendingResult>> replies = new ArrayDeque<>();
        var oldListing = new CompletableFuture<QuestRewardDeliveryClient.PendingResult>(); replies.add(oldListing);
        replies.add(CompletableFuture.completedFuture(new QuestRewardDeliveryClient.Failure("connection_reset")));
        replies.add(CompletableFuture.completedFuture(new QuestRewardDeliveryClient.PendingFetched(new QuestRewardDeliveryParser.PendingListing(owner, List.of()))));
        try {
            QuestRewardDeliveryService.installClock(now::get);
            QuestRewardDeliveryReconciler.installPendingFetcher((minecraft, id) -> { calls.incrementAndGet(); return replies.remove(); });
            var first = QuestRewardDeliveryReconciler.discoverPending(player);
            var refund = QuestRewardDeliveryReconciler.discoverPending(player);
            oldListing.complete(new QuestRewardDeliveryClient.PendingFetched(new QuestRewardDeliveryParser.PendingListing(owner, List.of())));
            world.drain();
            assertTrue(first.join()); assertFalse(refund.isDone(), "older snapshot cannot settle a newer refund");
            QuestRewardDeliveryReconciler.tick(server); world.drain(); assertEquals(1, calls.get(), "cooldown remains in force");
            now.addAndGet(30_000); QuestRewardDeliveryReconciler.tick(server); world.drain();
            assertEquals(2, calls.get()); assertFalse(refund.isDone(), "failed fetch retains discovery work");
            now.addAndGet(30_000); QuestRewardDeliveryReconciler.tick(server); world.drain();
            assertEquals(3, calls.get()); assertTrue(refund.join());
        } finally {
            QuestRewardDeliveryReconciler.clear(server); QuestRewardDeliveryReconciler.resetPendingFetcher(); QuestRewardDeliveryService.resetClock();
        }
    }

    @Test void fullLegacyPageAheadOfV2KeepsRetiredDiscoveryUnsettled() throws Exception {
        var world = new QuestV2TestWorld(directory);
        AtomicLong now = new AtomicLong(100_000L);
        AtomicInteger calls = new AtomicInteger();
        var pending = new ArrayList<QuestRewardDelivery>();
        for (int index = 0; index < 50; index++) {
            pending.add(new QuestRewardDelivery(UUID.randomUUID(), 232L, "legacy-" + index,
                    "legacy:reward:" + index,
                    List.of(new QuestRewardDeliveryItem("minecraft:coal", 1, false)),
                    "pending", "2026-12-16T00:00:00Z"));
        }
        QuestRewardDelivery v2BehindLegacy = v2Delivery(UUID.randomUUID(),
                "v2:opaque:future_reward_kind", "minecraft:emerald", 1);
        pending.add(v2BehindLegacy);
        try {
            ServerAuthRegistry.installForGameTesting(world.server, ServerCredentials.forGameTesting(
                    URI.create("http://127.0.0.1:1"), UUID.randomUUID(), "retired-full-page-test",
                    false, Set.of(), true));
            QuestRewardDeliveryService.installClock(now::get);
            QuestRewardDeliveryReconciler.installPendingFetcher((server, owner) -> {
                calls.incrementAndGet();
                return CompletableFuture.completedFuture(new QuestRewardDeliveryClient.PendingFetched(
                        new QuestRewardDeliveryParser.PendingListing(owner, List.copyOf(pending.subList(0, 50)))));
            });

            CompletableFuture<Boolean> discovery = QuestRewardDeliveryReconciler.discoverPending(world.player);
            world.drain();
            assertFalse(discovery.isDone(), "a retired listing containing legacy rows is a configuration mismatch");
            assertEquals(0, world.player.getInventory().countItem(net.minecraft.world.item.Items.EMERALD));
            assertTrue(QuestV2RewardDeliveryLedger.find(world.server, v2BehindLegacy.deliveryUuid()).isEmpty());

            now.addAndGet(30_000L);
            QuestRewardDeliveryReconciler.tick(world.server);
            world.drain();
            assertEquals(2, calls.get(), "discovery must remain queued instead of reporting success");
            assertFalse(discovery.isDone(), "the repeated legacy page must never settle a cancelled hand-in");
        } finally {
            QuestRewardDeliveryReconciler.clear(world.server);
            QuestRewardDeliveryReconciler.resetPendingFetcher();
            QuestRewardDeliveryService.resetClock();
            QuestV2RewardDeliveryLedger.store(world.server).removeForTesting(v2BehindLegacy.deliveryUuid());
            QuestRewardDeliveryService.forgetScheduleForTesting(v2BehindLegacy.deliveryUuid());
            ServerAuthRegistry.clear(world.server);
        }
    }

    @Test void retiredDiscoveryUsesNullIdentifiersAndTreatsTransitionKeysAsOpaque() throws Exception {
        var world = new QuestV2TestWorld(directory);
        UUID legacyId = UUID.randomUUID();
        UUID opaqueId = UUID.randomUUID();
        UUID futureKindId = UUID.randomUUID();
        var legacy = new QuestRewardDelivery(legacyId, 232L, "legacy-state", "legacy:reward",
                List.of(new QuestRewardDeliveryItem("minecraft:coal", 1, false)),
                "pending", "2026-12-16T00:00:00Z");
        var opaqueSuffix = v2Delivery(opaqueId, "v2:unfamiliar:opaque:suffix:with:extra:fields",
                "minecraft:emerald", 1);
        var futureRewardKind = v2Delivery(futureKindId,
                "v2:" + UUID.randomUUID() + ":" + UUID.randomUUID() + ":future_reward_kind",
                "minecraft:wheat", 2);
        AtomicInteger legacyAccesses = new AtomicInteger();
        try {
            ServerAuthRegistry.installForGameTesting(world.server, ServerCredentials.forGameTesting(
                    URI.create("http://127.0.0.1:1"), UUID.randomUUID(), "retired-delivery-test",
                    false, Set.of(), true));
            assertEquals(QuestRewardDeliveryLedgerStore.RecordOutcome.CREATED,
                    QuestRewardDeliveryLedger.record(world.server,
                            QuestRewardDeliveryLedgerEntry.pendingLocal(legacy, world.owner, 1L)));
            QuestRewardDeliveryLedgerStore.installLegacyAccessObserverForTesting(legacyAccesses::incrementAndGet);
            QuestRewardDeliveryService.installPlayerSaver(ignored -> {
                try { world.saveDeliveryPlayer(); } catch (Exception failure) { throw new RuntimeException(failure); }
            });
            QuestRewardDeliveryService.installAcknowledger((server, request) ->
                    CompletableFuture.completedFuture(new QuestRewardDeliveryClient.Acknowledged(
                            new QuestRewardDeliveryProtocol.AcknowledgementResponse(
                                    1, request.deliveryUuid(), "acknowledged", request.outcome().wireName(), false))));
            QuestRewardDeliveryReconciler.installPendingFetcher((server, owner) ->
                    CompletableFuture.completedFuture(new QuestRewardDeliveryClient.PendingFetched(
                            new QuestRewardDeliveryParser.PendingListing(
                                    owner, List.of(legacy, opaqueSuffix, futureRewardKind)))));

            CompletableFuture<Boolean> discovery = QuestRewardDeliveryReconciler.discoverPending(world.player);
            world.drain();

            assertFalse(discovery.isDone(), "legacy row in a retired listing must surface as not settled");
            assertFalse(QuestRewardDeliveryReconciler.isV2Delivery(legacy));
            assertTrue(QuestRewardDeliveryReconciler.isV2Delivery(opaqueSuffix));
            assertTrue(QuestRewardDeliveryReconciler.isV2Delivery(futureRewardKind));
            assertEquals(1, world.player.getInventory().countItem(net.minecraft.world.item.Items.EMERALD));
            assertEquals(2, world.player.getInventory().countItem(net.minecraft.world.item.Items.WHEAT));
            assertEquals(0, world.player.getInventory().countItem(net.minecraft.world.item.Items.COAL));
            assertTrue(QuestV2RewardDeliveryLedger.find(world.server, opaqueId).isPresent());
            assertTrue(QuestV2RewardDeliveryLedger.find(world.server, futureKindId).isPresent());
            assertEquals(0, legacyAccesses.get(), "retired V2 discovery opened the legacy delivery ledger");
        } finally {
            QuestRewardDeliveryLedgerStore.resetLegacyAccessObserverForTesting();
            QuestRewardDeliveryReconciler.clear(world.server);
            QuestRewardDeliveryReconciler.resetPendingFetcher();
            QuestRewardDeliveryService.resetAcknowledger();
            QuestRewardDeliveryService.resetPlayerSaver();
            QuestRewardDeliveryLedger.store(world.server).removeForTesting(legacyId);
            QuestV2RewardDeliveryLedger.store(world.server).removeForTesting(opaqueId);
            QuestV2RewardDeliveryLedger.store(world.server).removeForTesting(futureKindId);
            for (UUID id : List.of(legacyId, opaqueId, futureKindId)) {
                QuestRewardDeliveryService.forgetScheduleForTesting(id);
            }
            ServerAuthRegistry.clear(world.server);
        }
    }

    private static QuestRewardDelivery v2Delivery(UUID id, String transitionKey, String itemId, int count) {
        var json = new com.google.gson.JsonObject();
        json.addProperty("delivery_uuid", id.toString());
        json.add("quest_id", com.google.gson.JsonNull.INSTANCE);
        json.add("quest_state_id", com.google.gson.JsonNull.INSTANCE);
        json.addProperty("transition_key", transitionKey);
        var item = new com.google.gson.JsonObject();
        item.addProperty("id", itemId);
        item.addProperty("count", count);
        item.addProperty("temporary", false);
        var items = new com.google.gson.JsonArray();
        items.add(item);
        json.add("items", items);
        json.addProperty("state", "pending");
        json.addProperty("created_at", "2026-12-16T00:00:00Z");
        return QuestRewardDeliveryParser.parseDelivery(json, false);
    }
}
