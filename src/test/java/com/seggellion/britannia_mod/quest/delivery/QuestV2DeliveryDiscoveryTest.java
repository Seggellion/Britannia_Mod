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
import java.nio.file.Path;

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
}
