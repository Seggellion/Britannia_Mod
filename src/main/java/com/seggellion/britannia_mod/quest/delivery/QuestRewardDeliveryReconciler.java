package com.seggellion.britannia_mod.quest.delivery;

import com.mojang.logging.LogUtils;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import org.slf4j.Logger;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import com.seggellion.britannia_mod.quest.v2.QuestV2Feature;

/**
 * When the delivery sequence runs (protocol section 1.8, step 6 and the failure model):
 *
 * <ul>
 *   <li><b>Login</b>: the bootstrap's {@code pending_reward_deliveries} are applied after the
 *       journal is installed, then the player's open ledger rows are swept.</li>
 *   <li><b>Journal refresh</b>: the v2 pending listing is fetched on demand (rate-limited per
 *       player, skipped for the rest of the boot once the endpoint answered 404), applied, and
 *       the open rows are swept.</li>
 *   <li><b>Periodic</b>: once a second the online players with open rows are visited. A
 *       {@code queued} row retries its insertion when the main inventory changed or every
 *       30 s; a {@code pending_local} row is re-applied; an outstanding acknowledgement is
 *       retried on {@link QuestRewardDeliveryBackoff}'s schedule.</li>
 * </ul>
 *
 * <p>Everything is keyed on ONLINE players. A row for an offline player waits for their next
 * login, which is where the bootstrap re-lists whatever Rails still holds as pending.
 */
public final class QuestRewardDeliveryReconciler {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final int TICK_INTERVAL = 20;
    private static final long PENDING_FETCH_MIN_INTERVAL_MILLIS = 30_000L;

    @FunctionalInterface
    public interface PendingFetcher {
        CompletableFuture<QuestRewardDeliveryClient.PendingResult> fetch(MinecraftServer server, UUID playerUuid);
    }

    private static final QuestRewardDeliveryClient CLIENT = new QuestRewardDeliveryClient();
    private static final PendingFetcher DEFAULT_PENDING_FETCHER = (server, playerUuid) ->
        QuestV2Feature.legacyRetired(server)
            ? CLIENT.fetchPendingV2(server, playerUuid) : CLIENT.fetchPending(server, playerUuid);
    private static volatile PendingFetcher pendingFetcher = DEFAULT_PENDING_FETCHER;

    private static final Map<MinecraftServer, State> STATES = new ConcurrentHashMap<>();

    private QuestRewardDeliveryReconciler() {}

    /** Per-server, server-thread-only bookkeeping. */
    private static final class State {
        final Map<UUID, Integer> inventoryFingerprints = new HashMap<>();
        final Map<UUID, Long> lastQueuedRetryAt = new HashMap<>();
        final Map<UUID, Long> lastPendingFetchAt = new HashMap<>();
        final Set<UUID> pendingFetchInFlight = new HashSet<>();
        final Map<UUID, Long> sessions = new HashMap<>();
        final Map<UUID, java.util.List<CompletableFuture<Boolean>>> inFlightDiscovery = new HashMap<>();
        final Map<UUID, java.util.List<CompletableFuture<Boolean>>> discovery = new HashMap<>();
        boolean pendingEndpointUnsupported;
    }

    /** Login: apply what the bootstrap listed, then sweep the ledger. Runs after the journal is installed. */
    public static void onLogin(ServerPlayer player, List<QuestRewardDelivery> bootstrapPending) {
        if (player == null || QuestV2Feature.legacyRetired(player.server)) return;
        Set<UUID> handled = new HashSet<>();
        if (bootstrapPending != null) {
            for (QuestRewardDelivery delivery : bootstrapPending) {
                QuestRewardDeliveryService.apply(player, delivery, QuestRewardDeliveryService.Source.BOOTSTRAP);
                handled.add(delivery.deliveryUuid());
            }
        }
        // The rows Rails just listed have had their immediate attempt; sweeping them again in the
        // same trigger would post a second acknowledgement straight past the backoff.
        sweep(player, handled, false);
        remindIfQueued(player);
    }

    /** Journal refresh: ask Rails what it still holds, then sweep the ledger. */
    public static void onJournalRefreshed(ServerPlayer player) {
        if (player == null || QuestV2Feature.legacyRetired(player.server)) return;
        fetchPendingAndApply(player);
        sweep(player, Set.of(), false);
    }

    /** V2 progress must discover deliveries even when an earlier listing is in flight or cooling down.
     * Requests made during a fetch belong to the NEXT listing, never to its older snapshot.
     * The hand-in caller keeps its durable row open until this future succeeds; login recovers it.
     */
    public static CompletableFuture<Boolean> discoverPending(ServerPlayer player) {
        if (player == null || player.server == null) {
            return CompletableFuture.completedFuture(false);
        }
        CompletableFuture<Boolean> completion = new CompletableFuture<>();
        state(player.server).discovery.computeIfAbsent(player.getUUID(), ignored -> new java.util.ArrayList<>()).add(completion);
        fetchPendingAndApply(player);
        return completion;
    }

    /**
     * A pass over the player's open rows outside the protocol's own triggers: owed items are
     * inserted at once, but an acknowledgement that has already failed waits out its backoff.
     * Only login and a journal refresh (section 1.8, step 6) attempt regardless of the schedule.
     */
    public static void reconcileNow(ServerPlayer player) {
        if (player == null || QuestV2Feature.legacyRetired(player.server)) return;
        sweep(player, Set.of(), true);
    }

    /** The periodic pass; called from {@code ServerTickEvent.Post}. */
    public static void tick(MinecraftServer server) {
        if (server == null || server.getTickCount() % TICK_INTERVAL != 0) return;
        State state = state(server);
        long now = QuestRewardDeliveryService.now();
        boolean v2Path = QuestV2Feature.legacyRetired(server);

        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            UUID playerUuid = player.getUUID();
            if (state.discovery.containsKey(playerUuid)) fetchPendingAndApply(player);
            List<QuestRewardDeliveryLedgerEntry> open = v2Path
                ? QuestV2RewardDeliveryLedger.openEntriesFor(server, playerUuid)
                : QuestRewardDeliveryLedger.openEntriesFor(server, playerUuid);
            if (open.isEmpty()) {
                state.inventoryFingerprints.remove(playerUuid);
                state.lastQueuedRetryAt.remove(playerUuid);
                continue;
            }

            boolean anyQueued = open.stream().anyMatch(entry -> entry.localState() == QuestRewardDeliveryLocalState.QUEUED);
            boolean queuedDue = false;
            if (anyQueued) {
                int fingerprint = inventoryFingerprint(player);
                Integer previous = state.inventoryFingerprints.put(playerUuid, fingerprint);
                boolean changed = previous != null && previous != fingerprint;
                long lastRetry = state.lastQueuedRetryAt.getOrDefault(playerUuid, 0L);
                queuedDue = changed || now - lastRetry >= QuestRewardDeliveryBackoff.QUEUED_RETRY_MILLIS;
                if (queuedDue) state.lastQueuedRetryAt.put(playerUuid, now);
            }

            for (QuestRewardDeliveryLedgerEntry entry : open) {
                switch (entry.localState()) {
                    case QUEUED -> {
                        if (queuedDue) reconcile(player, entry, true, v2Path);
                        else if (entry.acknowledgementOutstanding()
                            && QuestRewardDeliveryService.acknowledgementDue(entry.deliveryUuid(), now)) {
                            acknowledge(server, entry.deliveryUuid(), true, v2Path);
                        }
                    }
                    case PENDING_LOCAL, APPLIED -> reconcile(player, entry, true, v2Path);
                    case ACKNOWLEDGED -> { }
                }
            }
            if (anyQueued) {
                // The insertion may have changed the inventory; do not read that back as a player edit.
                state.inventoryFingerprints.put(playerUuid, inventoryFingerprint(player));
            }
        }
    }

    /**
     * A delivery was just queued against this inventory: take the baseline the "on inventory
     * change" retry compares against now, so the first change after queueing -- not the second --
     * is the one that triggers it.
     */
    public static void noteQueued(ServerPlayer player) {
        if (player == null || player.server == null || QuestV2Feature.legacyRetired(player.server)) return;
        noteQueued(player, false);
    }

    static void noteV2Queued(ServerPlayer player) {
        if (player == null || player.server == null) return;
        noteQueued(player, true);
    }

    private static void noteQueued(ServerPlayer player, boolean v2Path) {
        if (v2Path != QuestV2Feature.legacyRetired(player.server)) return;
        State state = state(player.server);
        state.inventoryFingerprints.put(player.getUUID(), inventoryFingerprint(player));
        state.lastQueuedRetryAt.put(player.getUUID(), QuestRewardDeliveryService.now());
    }

    public static void forgetPlayer(MinecraftServer server, UUID playerUuid) {
        if (server == null || playerUuid == null) return;
        State state = STATES.get(server);
        if (state == null) return;
        state.sessions.merge(playerUuid, 1L, Long::sum);
        state.pendingFetchInFlight.remove(playerUuid);
        var inFlight = state.inFlightDiscovery.remove(playerUuid);
        if (inFlight != null) inFlight.forEach(done -> done.complete(false));
        state.inventoryFingerprints.remove(playerUuid);
        state.lastQueuedRetryAt.remove(playerUuid);
        state.lastPendingFetchAt.remove(playerUuid);
        var waiting = state.discovery.remove(playerUuid);
        if (waiting != null) waiting.forEach(done -> done.complete(false));
    }

    public static void clear(MinecraftServer server) {
        if (server != null) STATES.remove(server);
    }

    public static boolean pendingEndpointUnsupported(MinecraftServer server) {
        State state = server == null ? null : STATES.get(server);
        return state != null && state.pendingEndpointUnsupported;
    }

    /**
     * @param alreadyVisited deliveries this same trigger has already put through the apply
     *                       sequence, so one trigger never produces two Rails calls for one row
     * @param respectSchedule whether an outstanding acknowledgement must wait for its backoff
     */
    private static void sweep(ServerPlayer player, Set<UUID> alreadyVisited, boolean respectSchedule) {
        sweep(player, alreadyVisited, respectSchedule, false);
    }

    private static void sweep(ServerPlayer player, Set<UUID> alreadyVisited, boolean respectSchedule,
                              boolean v2Path) {
        MinecraftServer server = player.server;
        if (server == null) return;
        List<QuestRewardDeliveryLedgerEntry> open = v2Path
            ? QuestV2RewardDeliveryLedger.openEntriesFor(server, player.getUUID())
            : QuestRewardDeliveryLedger.openEntriesFor(server, player.getUUID());
        for (QuestRewardDeliveryLedgerEntry entry : open) {
            if (alreadyVisited.contains(entry.deliveryUuid())) continue;
            reconcile(player, entry, respectSchedule, v2Path);
        }
    }

    private static void remindIfQueued(ServerPlayer player) {
        MinecraftServer server = player.server;
        if (server == null) return;
        boolean queued = QuestRewardDeliveryLedger.openEntriesFor(server, player.getUUID()).stream()
            .anyMatch(entry -> entry.localState() == QuestRewardDeliveryLocalState.QUEUED);
        if (queued) QuestRewardDeliveryNotices.queued(player);
    }

    private static void fetchPendingAndApply(ServerPlayer player) {
        MinecraftServer server = player.server;
        if (server == null) return;
        State state = state(server);
        UUID playerUuid = player.getUUID();
        if (state.pendingEndpointUnsupported && !state.discovery.containsKey(playerUuid)) return;
        long now = QuestRewardDeliveryService.now();
        if (now - state.lastPendingFetchAt.getOrDefault(playerUuid, Long.MIN_VALUE / 2) < PENDING_FETCH_MIN_INTERVAL_MILLIS) return;
        if (!state.pendingFetchInFlight.add(playerUuid)) return;
        state.lastPendingFetchAt.put(playerUuid, now);
        var waiting = state.discovery.remove(playerUuid);
        if (waiting != null) state.inFlightDiscovery.put(playerUuid, waiting);
        long session = state.sessions.getOrDefault(playerUuid, 0L);
        UUID epoch = loginEpoch(server, playerUuid);

        CompletableFuture<QuestRewardDeliveryClient.PendingResult> future;
        try {
            future = pendingFetcher.fetch(server, playerUuid);
        } catch (RuntimeException failure) {
            future = CompletableFuture.failedFuture(failure);
        }
        if (future == null) future = CompletableFuture.completedFuture(new QuestRewardDeliveryClient.Failure("no_response"));
        future.whenComplete((result, failure) -> server.execute(() -> {
            if (STATES.get(server) != state || session != state.sessions.getOrDefault(playerUuid, 0L)
                    || !java.util.Objects.equals(epoch, loginEpoch(server, playerUuid))) {
                if (STATES.get(server) == state && session == state.sessions.getOrDefault(playerUuid, 0L)) {
                    state.pendingFetchInFlight.remove(playerUuid);
                    state.inFlightDiscovery.remove(playerUuid);
                }
                if (waiting != null) waiting.forEach(done -> done.complete(false));
                return;
            }
            state.inFlightDiscovery.remove(playerUuid);
            boolean fetched = completePendingFetch(server, player, result, failure);
            if (waiting != null) {
                if (fetched) waiting.forEach(done -> done.complete(true));
                else if (server.getPlayerList().getPlayer(playerUuid) == null) waiting.forEach(done -> done.complete(false));
                // A replacement entity in this login epoch needs its own listing. The rejected
                // old response never applies, but the existing tick/cooldown retains the work.
                else state.discovery.computeIfAbsent(playerUuid, ignored -> new java.util.ArrayList<>()).addAll(waiting);
            }
        }));
    }

    private static UUID loginEpoch(MinecraftServer server, UUID player) {
        var loader = com.seggellion.britannia_mod.quest.v2.QuestV2Runtime.find(server);
        return loader == null ? null : loader.loginEpoch(player);
    }

    private static boolean completePendingFetch(MinecraftServer server, ServerPlayer player,
                                             QuestRewardDeliveryClient.PendingResult result, Throwable failure) {
        State state = state(server);
        UUID playerUuid = player.getUUID();
        boolean v2Path = QuestV2Feature.legacyRetired(server);
        state.pendingFetchInFlight.remove(playerUuid);
        if (server.getPlayerList().getPlayer(playerUuid) != player) return false;

        QuestRewardDeliveryClient.PendingResult outcome = failure == null && result != null
            ? result : new QuestRewardDeliveryClient.Failure("transport_error");
        switch (outcome) {
            case QuestRewardDeliveryClient.PendingFetched fetched -> {
                if (!fetched.listing().playerUuid().equals(playerUuid)) {
                    LOGGER.warn("event=quest_delivery_rejected source=pending_listing reason=player_mismatch player_uuid={}",
                        playerUuid);
                    return false;
                }
                Set<UUID> listed = new HashSet<>();
                boolean allRecorded = true;
                int legacyRows = 0;
                UUID firstLegacyDelivery = null;
                for (QuestRewardDelivery delivery : fetched.listing().deliveries()) {
                    if (v2Path && !isV2Delivery(delivery)) {
                        allRecorded = false;
                        legacyRows++;
                        if (firstLegacyDelivery == null && delivery != null) {
                            firstLegacyDelivery = delivery.deliveryUuid();
                        }
                        continue;
                    }
                    var applied = v2Path
                        ? QuestRewardDeliveryService.applyV2(player, delivery, QuestRewardDeliveryService.Source.PENDING_LISTING)
                        : QuestRewardDeliveryService.apply(player, delivery, QuestRewardDeliveryService.Source.PENDING_LISTING);
                    if (applied == QuestRewardDeliveryService.ApplyOutcome.REJECTED
                            || (applied == QuestRewardDeliveryService.ApplyOutcome.UNAVAILABLE
                            && find(server, delivery.deliveryUuid(), v2Path).isEmpty())) allRecorded = false;
                    listed.add(delivery.deliveryUuid());
                }
                if (legacyRows > 0) {
                    LOGGER.warn("event=quest_delivery_retirement_mismatch source=pending_listing "
                            + "reason=legacy_delivery_listed player_uuid={} legacy_delivery_count={} "
                            + "first_delivery_uuid={} detail=rails_shard_not_retired",
                        playerUuid, legacyRows, firstLegacyDelivery);
                }
                // The refresh's own sweep already gave every open row its immediate attempt.
                sweep(player, listed, true, v2Path);
                // D-0110 caps the oldest-first listing at 50. A full page says nothing
                // about a later reward/refund. Keep discovery queued while acknowledgements
                // drain this page, then fetch again on the existing cooldown.
                return allRecorded && fetched.listing().deliveries().size() < 50;
            }
            case QuestRewardDeliveryClient.EndpointUnsupported unsupported -> {
                if (!state.pendingEndpointUnsupported) {
                    state.pendingEndpointUnsupported = true;
                    LOGGER.warn("event=quest_delivery_endpoint_unsupported endpoint=quest_reward_deliveries_pending "
                        + "detail=rails_without_v2_reward_deliveries; on-demand reconciliation is suspended until the next server start");
                }
            }
            case QuestRewardDeliveryClient.Failure transientFailure -> LOGGER.warn(
                "event=quest_delivery_pending_fetch_failed player_uuid={} error={}", playerUuid, transientFailure.safeCode());
        }
        return false;
    }

    /** A cheap digest of the main inventory: slot, item, count. Components are irrelevant to "did it change". */
    static int inventoryFingerprint(ServerPlayer player) {
        int hash = 17;
        List<ItemStack> slots = player.getInventory().items;
        for (int index = 0; index < slots.size(); index++) {
            ItemStack stack = slots.get(index);
            hash = hash * 31 + index;
            if (stack.isEmpty()) continue;
            hash = hash * 31 + BuiltInRegistries.ITEM.getKey(stack.getItem()).hashCode();
            hash = hash * 31 + stack.getCount();
        }
        return hash;
    }

    private static State state(MinecraftServer server) {
        return STATES.computeIfAbsent(server, ignored -> new State());
    }

    static boolean isV2Delivery(QuestRewardDelivery delivery) {
        // D-0110's stable discriminator is the pair of null quest identifiers in the pending
        // payload. The parser normalizes those nulls to 0/empty; transition_key remains opaque.
        return delivery != null && delivery.questId() == 0L && delivery.questStateId().isEmpty();
    }

    private static java.util.Optional<QuestRewardDeliveryLedgerEntry> find(
            MinecraftServer server, UUID deliveryUuid, boolean v2Path) {
        return v2Path
            ? QuestV2RewardDeliveryLedger.find(server, deliveryUuid)
            : QuestRewardDeliveryLedger.find(server, deliveryUuid);
    }

    private static void reconcile(ServerPlayer player, QuestRewardDeliveryLedgerEntry entry,
                                  boolean respectSchedule, boolean v2Path) {
        if (v2Path) QuestRewardDeliveryService.reconcileV2(player, entry, respectSchedule);
        else QuestRewardDeliveryService.reconcile(player, entry, respectSchedule);
    }

    private static void acknowledge(MinecraftServer server, UUID deliveryUuid,
                                    boolean respectSchedule, boolean v2Path) {
        if (v2Path) QuestRewardDeliveryService.acknowledgeV2(server, deliveryUuid, respectSchedule);
        else QuestRewardDeliveryService.acknowledge(server, deliveryUuid, respectSchedule);
    }

    // --- test seams -------------------------------------------------------------------------

    public static void installPendingFetcher(PendingFetcher replacement) {
        pendingFetcher = replacement == null ? DEFAULT_PENDING_FETCHER : replacement;
    }

    public static void resetPendingFetcher() {
        pendingFetcher = DEFAULT_PENDING_FETCHER;
    }

    /** Test-only: lets a journal refresh fetch again without waiting out the per-player interval. */
    public static void clearPendingFetchIntervalForTesting(MinecraftServer server, UUID playerUuid) {
        State state = server == null ? null : STATES.get(server);
        if (state != null && playerUuid != null) state.lastPendingFetchAt.remove(playerUuid);
    }
}
