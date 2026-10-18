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
