package com.seggellion.britannia_mod.quest.v2;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import com.seggellion.britannia_mod.network.payload.ClientboundQuestV2Payload;
import com.seggellion.britannia_mod.skill.SkillKeys;
import net.minecraft.server.MinecraftServer;
import org.slf4j.Logger;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Clock;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.function.BooleanSupplier;

/** Coordinates durable writes, atomic journal paging, requirements reads, and client redaction. */
public final class QuestV2Loader {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final int MAX_JOURNAL_PAGES = 64;
    /** Wait for Rails' asynchronous skill-signal sweep before reading the journal again. */
    public static final long SKILL_GAIN_REFRESH_DELAY_MILLIS = 2_000L;
    /** Total journal reads allowed for one persisted gain/objective pair. */
    public static final int SKILL_GAIN_REFRESH_MAX_ATTEMPTS = 3;
    private static final String HELD_MESSAGE =
            "A quest request could not be confirmed and is waiting for review.";
    public interface ClientSink {
        default void v2Mode(UUID playerUuid) {}
        default void mode(UUID playerUuid, boolean suspended) { if (!suspended) v2Mode(playerUuid); }
        default void hello(UUID playerUuid, int protocol) {}
        default void offers(UUID playerUuid, UUID token, int count) {}
        default void offers(UUID playerUuid, UUID token, List<Offer> offers) {
            offers(playerUuid, token, offers.size());
        }
        void journal(UUID playerUuid, byte[] allowlistedProjection);
        /** Returns true only when the client has acknowledged applying this notice. */
        boolean terminalNotice(UUID playerUuid, byte[] fiveFieldNotice);
        void message(UUID playerUuid, String message);
    }

    @FunctionalInterface
    public interface QueueRemovalLogger {
        void removed(QuestV2QueueStore.Pending pending, int status, String reason);
    }

    @FunctionalInterface
    interface AcceptanceDropLogger {
        void dropped(UUID playerUuid, QuestV2QueueStore.Pending pending, String cause);
    }

    public record Offer(UUID questDefinitionPublicId, UUID questVersionPublicId,
                        UUID questPublicationPublicId, String questTitle, String questSummary) {
        public Offer {
            Objects.requireNonNull(questDefinitionPublicId, "questDefinitionPublicId");
            Objects.requireNonNull(questVersionPublicId, "questVersionPublicId");
            Objects.requireNonNull(questPublicationPublicId, "questPublicationPublicId");
            if ((questTitle == null) != (questSummary == null)) throw new IllegalArgumentException("offer text mismatch");
            bounded(questTitle, QuestV2Models.MAX_FREE_TEXT_BYTES, "offer title");
            bounded(questSummary, QuestV2Models.MAX_SUMMARY_BYTES, "offer summary");
        }
    }

    private final QuestV2Client client;
    private final QuestV2QueueStore queue;
    private final QuestV2FollowupStore followups;
    private final QuestV2NoticeStore notices;
    private final QuestV2ModeStore modes;
    private final QuestV2RowanAcceptanceStore rowanAcceptances;
    private final QuestV2KillOutbox killOutbox;
    private final QuestV2Kills kills;
    private final QuestV2EscortStore escortStore;
    private final QuestV2Escorts escorts;
    private final ClientSink sink;
    private final QueueRemovalLogger removalLogger;
    private final AcceptanceDropLogger acceptanceDropLogger;
    private final Clock clock;
    private final boolean sessionBound;
    private final Set<UUID> listedPlayers;
    private final boolean allPlayersV2;
    private final QuestV2Feature.ServerState serverState;
    private final Map<UUID, JournalSnapshot> journals = new HashMap<>();
    private final Map<UUID, Map<UUID, QuestV2Models.Requirements>> requirements = new HashMap<>();
    private final Map<UUID, Set<UUID>> rowanObservedRuns = new HashMap<>();
    private final Map<UUID, List<Offer>> offers = new HashMap<>();
    private final Map<UUID, Long> offerGenerations = new HashMap<>();
    private final Map<UUID, Long> successfulOfferGenerations = new HashMap<>();
    private final Map<UUID, LoginSession> loginSessions = new HashMap<>();
    private final Map<UUID, OfferSession> offerSessions = new HashMap<>();
    private final Map<NoticeKey, UUID> relayedNotices = new HashMap<>();
    private final Set<UUID> inFlight = ConcurrentHashMap.newKeySet();
    private final Set<UUID> dispatchBlocked = ConcurrentHashMap.newKeySet();
    private final Map<UUID, LocalRecovery> localRecoveries = new ConcurrentHashMap<>();
    private final Map<UUID, RefreshAttempt> journalRefreshInFlight = new HashMap<>();
    private final Map<UUID, RefreshRequest> journalRefreshRequested = new HashMap<>();
    private final Map<UUID, Long> journalRefreshDue = new HashMap<>();
    private final Map<UUID, Long> skillGainRefreshDue = new HashMap<>();
    private final Map<UUID, Map<SkillObjectiveKey, SkillGainRefresh>> skillGainRefreshes = new HashMap<>();
    private final Map<UUID, Map<UUID, Long>> requirementRefreshDue = new HashMap<>();
    private final Set<RequirementKey> requirementReadsInFlight = ConcurrentHashMap.newKeySet();
    private final Set<RequirementKey> requirementReadRequested = new HashSet<>();

    private record RequirementKey(UUID playerUuid, UUID runPublicId) {}
    private record NoticeKey(UUID playerUuid, UUID runPublicId) {}
    private record SkillObjectiveKey(UUID runPublicId, UUID objectivePublicId) {}
    private record SkillGainRefresh(UUID epoch, int attempts, long nextAttemptMillis) {}
    private record SkillRefreshCompletion(boolean attempted, Long nextAttemptMillis) {}
    private record JournalSnapshot(UUID epoch, List<QuestV2Models.Projection> projections) {}
    private record AcceptedRowanProjection(QuestV2Models.Projection projection,
                                           QuestV2RowanAcceptanceStore.Pending acceptance) {}
    private record RefreshRequest(boolean general, boolean ordinaryRecovery, boolean skillGain) {
        private static final RefreshRequest GENERAL = new RefreshRequest(true, false, false);

        private RefreshRequest merge(RefreshRequest other) {
            if (other == null) return this;
            return new RefreshRequest(general || other.general,
                    ordinaryRecovery || other.ordinaryRecovery, skillGain || other.skillGain);
        }

        private boolean scheduled() {
            return ordinaryRecovery || skillGain;
        }
    }
    private record RefreshAttempt(UUID epoch, long startedAtMillis, RefreshRequest request) {}
    private enum RecoveryKind { RETRY_SCHEDULE, TERMINAL, HOLD }
    private record LocalRecovery(RecoveryKind kind, QuestV2QueueStore.Pending pending,
                                 long retryFailureAt, int responseStatus,
                                 QuestV2Protocol.TerminalAnswer answer, UUID originEpoch) {}
    private enum Compatibility { WAITING, COMPATIBLE, INCOMPATIBLE }
    private static final class LoginSession {
        private final UUID epoch = UUID.randomUUID();
        private Compatibility compatibility;
        private final long helloDeadline;
        private LoginSession(Compatibility compatibility, long helloDeadline) {
            this.compatibility = compatibility; this.helloDeadline = helloDeadline;
        }
    }
    private static final class OfferSession {
        private final UUID token;
        private final UUID giverPublicId;
        private final QuestV2QueueStore.RowanGiver rowanGiver;
        private final BooleanSupplier giverValid;
        private final List<Offer> offers;
        private final UUID epoch;
        private final long generation;
        private final long expiresAt;
        private final Map<Integer, QuestV2QueueStore.Pending> retainedAcceptances = new HashMap<>();

        private OfferSession(UUID token, UUID giverPublicId, QuestV2QueueStore.RowanGiver rowanGiver,
                             BooleanSupplier giverValid, List<Offer> offers, UUID epoch,
                             long generation, long expiresAt) {
            this.token = token;
            this.giverPublicId = giverPublicId;
            this.rowanGiver = rowanGiver;
            this.giverValid = giverValid;
            this.offers = offers;
            this.epoch = epoch;
            this.generation = generation;
            this.expiresAt = expiresAt;
        }
    }

    public QuestV2Loader(Path durableDirectory, QuestV2Client client, ClientSink sink) throws IOException {
        this(durableDirectory, client, sink, Clock.systemUTC(), QuestV2Loader::logRemoval);
    }

    public QuestV2Loader(Path durableDirectory, QuestV2Client client, ClientSink sink,
                         QueueRemovalLogger removalLogger) throws IOException {
        this(durableDirectory, client, sink, Clock.systemUTC(), removalLogger);
    }

    /** GameTest seam that retains the production cohort, state, epoch and compatibility gates. */
    public static QuestV2Loader forGameTesting(Path durableDirectory, QuestV2Client client, ClientSink sink,
                                               QueueRemovalLogger removalLogger, Set<UUID> listedPlayers,
                                               QuestV2Feature.ServerState serverState) throws IOException {
        return new QuestV2Loader(durableDirectory, client, sink, Clock.systemUTC(), removalLogger,
                listedPlayers, serverState);
    }

    /** GameTest seam for the production legacy-retired cohort. */
    public static QuestV2Loader forGameTesting(Path durableDirectory, QuestV2Client client, ClientSink sink,
                                               QueueRemovalLogger removalLogger, Set<UUID> listedPlayers,
                                               QuestV2Feature.ServerState serverState,
                                               boolean allPlayersV2) throws IOException {
        return forGameTesting(durableDirectory, client, sink, removalLogger, listedPlayers,
                serverState, allPlayersV2, Clock.systemUTC());
    }

    /** GameTest seam with a controllable clock for durable retry boundaries. */
    public static QuestV2Loader forGameTesting(Path durableDirectory, QuestV2Client client, ClientSink sink,
                                               QueueRemovalLogger removalLogger, Set<UUID> listedPlayers,
                                               QuestV2Feature.ServerState serverState,
                                               boolean allPlayersV2, Clock clock) throws IOException {
        return new QuestV2Loader(durableDirectory, client, sink, clock, removalLogger,
                true, listedPlayers, serverState, allPlayersV2, null, null,
                QuestV2Loader::logDroppedAcceptance, QuestV2DurablePaths.realOperations());
    }

    QuestV2Loader(Path durableDirectory, QuestV2Client client, ClientSink sink, Clock clock) throws IOException {
        this(durableDirectory, client, sink, clock, QuestV2Loader::logRemoval);
    }

    private QuestV2Loader(Path durableDirectory, QuestV2Client client, ClientSink sink, Clock clock,
                          QueueRemovalLogger removalLogger) throws IOException {
        this(durableDirectory, client, sink, clock, removalLogger, false, Set.of(),
                QuestV2Feature.ServerState.ENABLED, false, null, null, QuestV2Loader::logDroppedAcceptance,
                QuestV2DurablePaths.realOperations());
    }

    QuestV2Loader(Path durableDirectory, QuestV2Client client, ClientSink sink, Clock clock,
                  QueueRemovalLogger removalLogger, Set<UUID> listedPlayers,
                  QuestV2Feature.ServerState serverState) throws IOException {
        this(durableDirectory, client, sink, clock, removalLogger, true, listedPlayers, serverState);
    }

    QuestV2Loader(Path durableDirectory, QuestV2Client client, ClientSink sink, Clock clock,
                  QueueRemovalLogger removalLogger, Set<UUID> listedPlayers,
                  QuestV2Feature.ServerState serverState, QuestV2AtomicFile.Operations modeOperations,
                  QuestV2AtomicFile.Operations noticeOperations) throws IOException {
        this(durableDirectory, client, sink, clock, removalLogger, true, listedPlayers, serverState,
                false, modeOperations, noticeOperations, QuestV2Loader::logDroppedAcceptance,
                QuestV2DurablePaths.realOperations());
    }

    QuestV2Loader(Path durableDirectory, QuestV2Client client, ClientSink sink, Clock clock,
                  QueueRemovalLogger removalLogger, Set<UUID> listedPlayers,
                  QuestV2Feature.ServerState serverState, AcceptanceDropLogger acceptanceDropLogger) throws IOException {
        this(durableDirectory, client, sink, clock, removalLogger, true, listedPlayers, serverState,
                false, null, null, acceptanceDropLogger, QuestV2DurablePaths.realOperations());
    }

    private QuestV2Loader(Path durableDirectory, QuestV2Client client, ClientSink sink, Clock clock,
                          QueueRemovalLogger removalLogger, boolean sessionBound, Set<UUID> listedPlayers,
                          QuestV2Feature.ServerState serverState) throws IOException {
        this(durableDirectory, client, sink, clock, removalLogger, sessionBound, listedPlayers, serverState,
                false, null, null, QuestV2Loader::logDroppedAcceptance, QuestV2DurablePaths.realOperations());
    }

    QuestV2Loader(Path durableDirectory, QuestV2Client client, ClientSink sink, Clock clock,
                  QueueRemovalLogger removalLogger, Set<UUID> listedPlayers,
                  QuestV2Feature.ServerState serverState,
                  QuestV2DurablePaths.Operations pathOperations) throws IOException {
        this(durableDirectory, client, sink, clock, removalLogger, true, listedPlayers, serverState,
                false, null, null, QuestV2Loader::logDroppedAcceptance, pathOperations);
    }

    QuestV2Loader(Path durableDirectory, QuestV2Client client, ClientSink sink, Clock clock,
                  QueueRemovalLogger removalLogger, Set<UUID> listedPlayers,
                  QuestV2Feature.ServerState serverState, boolean allPlayersV2,
                  QuestV2DurablePaths.Operations pathOperations) throws IOException {
        this(durableDirectory, client, sink, clock, removalLogger, true, listedPlayers, serverState,
                allPlayersV2, null, null, QuestV2Loader::logDroppedAcceptance, pathOperations);
    }

    private QuestV2Loader(Path durableDirectory, QuestV2Client client, ClientSink sink, Clock clock,
                          QueueRemovalLogger removalLogger, boolean sessionBound, Set<UUID> listedPlayers,
                          QuestV2Feature.ServerState serverState, boolean allPlayersV2,
                          QuestV2AtomicFile.Operations modeOperations,
                          QuestV2AtomicFile.Operations noticeOperations,
                           AcceptanceDropLogger acceptanceDropLogger,
                           QuestV2DurablePaths.Operations pathOperations) throws IOException {
        this.client = Objects.requireNonNull(client); this.sink = Objects.requireNonNull(sink);
        this.clock = Objects.requireNonNull(clock); this.removalLogger = Objects.requireNonNull(removalLogger);
        this.acceptanceDropLogger = Objects.requireNonNull(acceptanceDropLogger);
        this.sessionBound = sessionBound; this.listedPlayers = Set.copyOf(listedPlayers);
        this.allPlayersV2 = allPlayersV2;
        this.serverState = Objects.requireNonNull(serverState);
        boolean writable = !sessionBound || serverState == QuestV2Feature.ServerState.ENABLED;
        this.queue = new QuestV2QueueStore(durableDirectory.resolve("queue"), writable, pathOperations);
        this.followups = new QuestV2FollowupStore(durableDirectory.resolve("followups"), writable, pathOperations);
        this.notices = new QuestV2NoticeStore(durableDirectory.resolve("notices"), writable,
                noticeOperations, pathOperations);
        this.modes = new QuestV2ModeStore(durableDirectory.resolve("modes"), writable,
                modeOperations, pathOperations);
        this.rowanAcceptances = new QuestV2RowanAcceptanceStore(
                durableDirectory.resolve("rowan-acceptances"), writable, pathOperations);
        this.killOutbox = new QuestV2KillOutbox(durableDirectory.resolve("kills"), writable, pathOperations);
        this.kills = new QuestV2Kills(killOutbox, this.client, this.clock, new QuestV2Kills.Host() {
            @Override public void answered(MinecraftServer server, UUID playerUuid, UUID runPublicId)
                    throws IOException {
                gameplayAnswered(server, playerUuid, runPublicId);
            }
            @Override public void message(UUID playerUuid, String message) {
                QuestV2Loader.this.sink.message(playerUuid, message);
            }
            @Override public Executor executor(MinecraftServer server) { return completionExecutor(server); }
        });
        this.escortStore = new QuestV2EscortStore(durableDirectory.resolve("escorts"), writable, pathOperations);
        this.escorts = new QuestV2Escorts(escortStore, this.client, this.clock, new QuestV2Escorts.Host() {
            @Override public void answered(MinecraftServer server, UUID playerUuid, UUID runPublicId)
                    throws IOException {
                gameplayAnswered(server, playerUuid, runPublicId);
            }
            @Override public void message(UUID playerUuid, String message) {
                QuestV2Loader.this.sink.message(playerUuid, message);
            }
            @Override public Executor executor(MinecraftServer server) { return completionExecutor(server); }
        });
    }

    public synchronized List<QuestV2Models.Projection> journal(UUID playerUuid) {
        JournalSnapshot snapshot = journals.get(playerUuid);
        if (snapshot == null || sessionBound && !Objects.equals(snapshot.epoch(), compatibleEpoch(playerUuid))) {
            return null;
        }
        return List.copyOf(snapshot.projections());
    }

    synchronized QuestV2Models.Requirements requirements(UUID playerUuid, UUID runPublicId) {
        return requirements.getOrDefault(playerUuid, Map.of()).get(runPublicId);
    }

    /** Requirements are shard-only, and are usable only in the current compatible session. */
    public synchronized List<QuestV2Models.Requirements> activeRequirements(UUID playerUuid) {
        if (!gameplayEnabled(playerUuid) || journal(playerUuid) == null) return List.of();
        Set<UUID> open = journal(playerUuid).stream().map(QuestV2Models.Projection::runPublicId)
                .collect(java.util.stream.Collectors.toSet());
        return requirements.getOrDefault(playerUuid, Map.of()).values().stream()
                .filter(r -> open.contains(r.runPublicId()) && r.status().equals("active")).toList();
    }

    /**
     * Schedules a delayed journal read after Rails accepted a skill gain, but only when the
     * currently installed, session-bound requirements contain an open objective that the new
     * value can satisfy. The caller captures {@code expectedEpoch} before the HTTP write so a
     * response from an old connection can never schedule work in a replacement connection.
     */
    public synchronized boolean skillGainPersisted(UUID playerUuid, String skillName, float newValue,
                                                    UUID expectedEpoch) {
        UUID currentEpoch = compatibleEpoch(playerUuid);
        if (!Float.isFinite(newValue) || newValue < 0.0f
                || !gameplayEnabled(playerUuid) || !Objects.equals(currentEpoch, expectedEpoch)) {
            return false;
        }
        String canonicalSkill = SkillKeys.canonical(skillName);
        Map<SkillObjectiveKey, SkillGainRefresh> targets = null;
        long due = clock.millis() + SKILL_GAIN_REFRESH_DELAY_MILLIS;
        for (QuestV2Models.Requirements run : activeRequirements(playerUuid)) {
            for (QuestV2Models.Requirement objective : run.objectives()) {
                if (objective.complete() || !objective.objectiveType().equals("skill_attainment")
                        || !objective.comparator().equals("at_least")
                        || !SkillKeys.canonical(objective.referenceKey()).equals(canonicalSkill)
                        || newValue < objective.quantity()) {
                    continue;
                }
                if (targets == null) {
                    targets = skillGainRefreshes.computeIfAbsent(playerUuid, ignored -> new HashMap<>());
                }
                SkillObjectiveKey key = new SkillObjectiveKey(run.runPublicId(), objective.publicId());
                targets.put(key, new SkillGainRefresh(currentEpoch, 0, due));
            }
        }
        if (targets == null) return false;
        skillGainRefreshDue.put(playerUuid, targets.values().stream()
                .mapToLong(SkillGainRefresh::nextAttemptMillis).min().orElseThrow());
        return true;
    }

    /** Test seam: number of skill objectives still consuming their bounded refresh budget. */
    synchronized int pendingSkillGainRefreshes(UUID playerUuid) {
        return skillGainRefreshes.getOrDefault(playerUuid, Map.of()).size();
    }

    /** Test seam: the ordinary UNKNOWN recovery deadline, independent of skill refreshes. */
    synchronized Long pendingJournalRecoveryAt(UUID playerUuid) {
        return journalRefreshDue.get(playerUuid);
    }

    public synchronized boolean gameplayEnabled(UUID playerUuid) {
        return serverState == QuestV2Feature.ServerState.ENABLED && isV2Player(playerUuid)
                && (!sessionBound || compatibleEpoch(playerUuid) != null);
    }

    /** Persist the follow-up before retiring an observation or a hand-in answer. */
    public void gameplayAnswered(MinecraftServer server, UUID playerUuid, UUID runPublicId) throws IOException {
        followups.add(playerUuid, runPublicId);
        discoverDeliveries(server, playerUuid);
        // Keep the last observed activations until the read replaces them. Actions during
        // a slow/failed refresh still enter the durable outbox with their original activation;
        // Rails answers stale if that activation has since closed.
        readRequirements(server, playerUuid, runPublicId).thenAcceptAsync(ok -> {
            if (ok) refresh(server, playerUuid);
        }, completionExecutor(server));
    }

    /**
     * A final, server-attributed death. Matched only against the requirements installed before it.
     * Returns true when a durable kill observation was recorded.
     */
    public boolean playerKilled(MinecraftServer server, UUID playerUuid, UUID victimUuid, String entityTypeId) {
        return kills.capture(server, playerUuid, activeRequirements(playerUuid), victimUuid, entityTypeId)
                == QuestV2Kills.Capture.RECORDED;
    }

    /** Number of kill observations still awaiting a terminal Rails answer. */
    public int pendingKills(UUID playerUuid) { return killOutbox.forPlayer(playerUuid).size(); }

    public int pendingEscortFacts(UUID playerUuid) { return escorts.pending(playerUuid); }

    QuestV2Escorts escortsForGameTesting() { return escorts; }

    QuestV2EscortStore escortStoreForGameTesting() { return escortStore; }

    public boolean escortFollows(com.seggellion.britannia_mod.entity.QuestGiverEntity entity) {
        return serverState == QuestV2Feature.ServerState.ENABLED && escorts.follows(entity);
    }

    public void escortTick(com.seggellion.britannia_mod.entity.QuestGiverEntity entity) {
        if (serverState == QuestV2Feature.ServerState.ENABLED && entity != null && entity.getServer() != null) {
            escorts.tick(entity.getServer(), entity);
        }
    }

    public void escortDied(MinecraftServer server,
                           com.seggellion.britannia_mod.entity.QuestGiverEntity entity) {
        if (serverState == QuestV2Feature.ServerState.ENABLED && entity != null) escorts.died(server, entity);
    }

    public void escortJoined(MinecraftServer server,
                             com.seggellion.britannia_mod.entity.QuestGiverEntity entity) {
        if (serverState == QuestV2Feature.ServerState.ENABLED && entity != null) escorts.joined(server, entity);
    }

    /** Includes offline owners; the store itself supplies the bounded player set. */
    public void maintainEscorts(MinecraftServer server) {
        if (serverState == QuestV2Feature.ServerState.ENABLED) escorts.maintain(server);
    }

    /** ServerStoppedEvent runs only after Minecraft has finished the clean world save. */
    public void escortWorldSaved() { escorts.worldSaved(); }

    public QuestV2QueueStore queue() { return queue; }

    public boolean isV2Player(UUID playerUuid) { return allPlayersV2 || modes.contains(playerUuid); }

    Set<UUID> durablePlayers() {
        Set<UUID> players = new HashSet<>(modes.players());
        players.addAll(queue.players());
        players.addAll(followups.players());
        players.addAll(notices.players());
        players.addAll(rowanAcceptances.players());
        players.addAll(killOutbox.players());
        players.addAll(escorts.players());
        return Set.copyOf(players);
    }

    public QuestV2Feature.Cohort cohort(UUID playerUuid) {
        if (allPlayersV2) return QuestV2Feature.Cohort.RETIRED;
        if (listedPlayers.contains(playerUuid)) return QuestV2Feature.Cohort.LISTED;
        return durablePlayers().contains(playerUuid) ? QuestV2Feature.Cohort.RETAINED : QuestV2Feature.Cohort.LEGACY;
    }

    public synchronized boolean hasLoginSession(UUID playerUuid) { return loginSessions.containsKey(playerUuid); }

    public boolean hasPendingRequests(UUID playerUuid) {
        return queue.hasPending(playerUuid) || followups.hasPending(playerUuid)
                || rowanAcceptances.hasPending(playerUuid) || killOutbox.hasPending(playerUuid)
                || escorts.hasPending(playerUuid);
    }

    /** Announces the durable cohort before any fallible refresh, then resumes all durable work. */
    public void login(MinecraftServer server, UUID playerUuid) {
        if (sessionBound) {
            LOGGER.warn("Quest v2 legacy login entry rejected player={} reason=session_bound_runtime", playerUuid);
            return;
        }
        retryDue(server, playerUuid);
        if (!isV2Player(playerUuid)) return;
        sink.v2Mode(playerUuid);
        retryRequirements(server, playerUuid);
        refresh(server, playerUuid);
    }

    /** Production login entry: a new epoch must complete the explicit v2 handshake. */
    public void login(MinecraftServer server, UUID playerUuid, boolean hasAllChannels) {
        if (!sessionBound || cohort(playerUuid) == QuestV2Feature.Cohort.LEGACY) return;
        logout(playerUuid);
        LoginSession session = new LoginSession(hasAllChannels ? Compatibility.WAITING : Compatibility.INCOMPATIBLE,
                clock.millis() + 10_000L);
        synchronized (this) { loginSessions.put(playerUuid, session); }
        if (!hasAllChannels) {
            sink.message(playerUuid, "Your client must be updated for quests.");
            return;
        }
        sink.hello(playerUuid, com.seggellion.britannia_mod.network.payload.QuestV2HelloPayload.PROTOCOL);
    }

    public void confirmHello(MinecraftServer server, UUID playerUuid, int protocol) {
        LoginSession session;
        synchronized (this) { session = loginSessions.get(playerUuid); }
        if (session == null || session.compatibility != Compatibility.WAITING) return;
        if (protocol != com.seggellion.britannia_mod.network.payload.QuestV2HelloPayload.PROTOCOL
                || clock.millis() > session.helloDeadline) {
            incompatible(playerUuid, session);
            return;
        }
        synchronized (this) {
            if (loginSessions.get(playerUuid) != session) return;
            session.compatibility = Compatibility.COMPATIBLE;
        }
        boolean suspended = serverState != QuestV2Feature.ServerState.ENABLED;
        sink.mode(playerUuid, suspended);
        if (suspended) {
            sink.message(playerUuid, "V2 quests are suspended on this server.");
            return;
        }
        kills.login(playerUuid);
        escorts.login(playerUuid);
        retryDue(server, playerUuid);
        retryRequirements(server, playerUuid);
        refresh(server, playerUuid);
        if (server != null) {
            net.minecraft.server.level.ServerPlayer player = server.getPlayerList().getPlayer(playerUuid);
            if (player != null) com.seggellion.britannia_mod.quest.handin.QuestV2Handins.recover(player);
        }
    }

    public void checkHelloTimeout(UUID playerUuid) {
        LoginSession session;
        synchronized (this) { session = loginSessions.get(playerUuid); }
        if (session != null && session.compatibility == Compatibility.WAITING
                && clock.millis() > session.helloDeadline) incompatible(playerUuid, session);
    }

    private void incompatible(UUID playerUuid, LoginSession expected) {
        synchronized (this) {
            if (loginSessions.get(playerUuid) != expected) return;
            expected.compatibility = Compatibility.INCOMPATIBLE;
            offerGenerations.merge(playerUuid, 1L, Long::sum);
            offers.remove(playerUuid); dropOfferSession(playerUuid, "incompatible client");
        }
        sink.message(playerUuid, "Your client must be updated for quests.");
    }

    /** Production giver entry. Returns true whenever the player belongs to the v2 cohort. */
    public boolean interact(MinecraftServer server, UUID playerUuid, UUID giverPublicId, BooleanSupplier giverValid) {
        return interact(server, playerUuid, giverPublicId, null, giverValid);
    }

    /** Production giver entry retaining the entity that originated a successful acceptance. */
    public boolean interact(MinecraftServer server, UUID playerUuid, UUID giverPublicId,
                            UUID giverEntityUuid, BooleanSupplier giverValid) {
        QuestV2QueueStore.RowanGiver rowanGiver = rowanGiver(server, giverEntityUuid);
        QuestV2Feature.Cohort cohort = cohort(playerUuid);
        if (cohort == QuestV2Feature.Cohort.LEGACY) return false;
        if (cohort == QuestV2Feature.Cohort.RETAINED) {
            sink.message(playerUuid, "No new quests are available here."); return true;
        }
        UUID epoch = compatibleEpoch(playerUuid);
        if (serverState != QuestV2Feature.ServerState.ENABLED || epoch == null) {
            sink.message(playerUuid, "Quests are unavailable right now."); return true;
        }
        if (giverPublicId == null) {
            synchronized (this) {
                offerGenerations.merge(playerUuid, 1L, Long::sum);
                offers.remove(playerUuid);
                successfulOfferGenerations.remove(playerUuid);
                dropOfferSession(playerUuid, "giver has no public id");
            }
            sink.offers(playerUuid, UUID.randomUUID(), List.of());
            sink.message(playerUuid, "No new quests are available here."); return true;
        }
        final long generation;
        synchronized (this) { generation = offerGenerations.getOrDefault(playerUuid, 0L) + 1L; }
        offers(server, playerUuid, giverPublicId).whenCompleteAsync((result, failure) -> {
            if (failure != null) {
                if (sessionApplies(playerUuid, epoch)) sink.message(playerUuid, "Quest offers are unavailable right now.");
                return;
            }
            if (!sessionApplies(playerUuid, epoch)) return;
            synchronized (this) {
                if (offerGenerations.getOrDefault(playerUuid, 0L) != generation
                        || successfulOfferGenerations.getOrDefault(playerUuid, 0L) != generation) return;
                if (result == null) result = List.of();
                UUID token = UUID.randomUUID();
                offerSessions.put(playerUuid, new OfferSession(token, giverPublicId, rowanGiver,
                        giverValid, List.copyOf(result), epoch, generation, clock.millis() + 300_000L));
                sink.offers(playerUuid, token, result);
            }
        }, completionExecutor(server));
        return true;
    }

    public synchronized boolean accept(MinecraftServer server, UUID playerUuid, UUID token, int index) throws IOException {
        if (server != null && !com.seggellion.britannia_mod.quest.authority.QuestAuthorityAttestationService
                .admissionsAllowed(server)) {
            sink.message(playerUuid, "Quests are temporarily unavailable while server content is verified.");
            return false;
        }
        OfferSession session;
        QuestV2QueueStore.Pending pending;
        synchronized (this) {
            session = offerSessions.get(playerUuid);
            if (session == null || !session.token.equals(token) || index < 0 || index >= session.offers.size()) {
                sink.message(playerUuid, "That quest offer is no longer available."); return false;
            }
            if (clock.millis() > session.expiresAt || !sessionApplies(playerUuid, session.epoch)
                    || !session.giverValid.getAsBoolean()) {
                offerSessions.remove(playerUuid);
                dropRetainedAcceptances(playerUuid, session, "offer session became invalid");
                sink.message(playerUuid, "That quest offer is no longer available."); return false;
            }
            QuestV2QueueStore.Pending retained = session.retainedAcceptances.get(index);
            if (retained == null) {
                dropRetainedAcceptances(playerUuid, session, "a different offer was selected");
                boolean rowanStage = com.seggellion.britannia_mod.quest.RowanQuestlineHooks
                        .stageKeyFromV2Title(session.offers.get(index).questTitle()) != null;
                if (rowanStage && session.rowanGiver == null) {
                    offerSessions.remove(playerUuid);
                    sink.message(playerUuid, "That quest offer is no longer available.");
                    return false;
                }
                QuestV2QueueStore.RowanGiver rowanGiver = rowanStage ? session.rowanGiver : null;
                retained = acceptancePending(playerUuid,
                        session.offers.get(index).questDefinitionPublicId(), rowanGiver);
                session.retainedAcceptances.put(index, retained);
            }
            pending = retained;
        }
        try {
            if (!queue.enqueue(pending)) {
                sink.message(playerUuid, "The quest request queue is full; try again later.");
                reoffer(session, playerUuid);
                return false;
            }
        } catch (IOException failure) {
            sink.message(playerUuid, "The quest acceptance could not be saved; try again.");
            reoffer(session, playerUuid);
            throw failure;
        }
        boolean consumed = consumeOfferSession(playerUuid, session);
        session.retainedAcceptances.clear();
        if (consumed) sink.offers(playerUuid, token, List.of());
        send(server, pending, session.epoch);
        return true;
    }

    public CompletableFuture<List<Offer>> offers(MinecraftServer server, UUID playerUuid, UUID giverPublicId) {
        final long generation;
        synchronized (this) {
            generation = offerGenerations.merge(playerUuid, 1L, Long::sum);
            offers.remove(playerUuid);
            dropOfferSession(playerUuid, "a new interaction replaced the offer session");
            successfulOfferGenerations.remove(playerUuid);
        }
        return client.offers(server, giverPublicId).thenApplyAsync(response -> {
            synchronized (this) {
                if (offerGenerations.getOrDefault(playerUuid, 0L) != generation) return List.of();
            }
            if (response.status() != 200) {
                if (sessionBound) sink.message(playerUuid, "Quest offers are unavailable right now.");
                return List.of();
            }
            List<Offer> result = new ArrayList<>();
            try {
                JsonObject root = QuestV2Protocol.parseEnvelope(response.body());
                if (!root.keySet().equals(Set.of("contract_version", "offers"))) {
                    throw new IllegalArgumentException("offers field set");
                }
                JsonArray array = root.getAsJsonArray("offers");
                if (array == null || array.size() > 25) throw new IllegalArgumentException("offer count");
                for (JsonElement value : array) {
                    JsonObject item = value.getAsJsonObject();
                    if (!item.keySet().equals(Set.of("quest_definition_public_id", "quest_version_public_id",
                            "quest_publication_public_id", "quest_title", "quest_summary"))) {
                        throw new IllegalArgumentException("offer field set");
                    }
                    result.add(new Offer(QuestV2Protocol.uuid(item, "quest_definition_public_id"),
                            QuestV2Protocol.uuid(item, "quest_version_public_id"),
                            QuestV2Protocol.uuid(item, "quest_publication_public_id"),
                            nullable(item, "quest_title"), nullable(item, "quest_summary")));
                }
            } catch (RuntimeException malformed) {
                LOGGER.warn("Quest v2 offers rejected player={} reason=malformed_response", playerUuid);
                if (sessionBound) sink.message(playerUuid, "Quest offers are unavailable right now.");
                return List.of();
            }
            List<Offer> installed = List.copyOf(result);
            synchronized (this) {
                if (offerGenerations.getOrDefault(playerUuid, 0L) != generation) return List.of();
                offers.put(playerUuid, installed);
                successfulOfferGenerations.put(playerUuid, generation);
            }
            return installed;
        }, completionExecutor(server));
    }

    /** Invalidates every offer read and session belonging to the old connection. */
    public synchronized void logout(UUID playerUuid) {
        loginSessions.remove(playerUuid);
        journals.remove(playerUuid);
        requirements.remove(playerUuid);
        rowanObservedRuns.remove(playerUuid);
        journalRefreshInFlight.remove(playerUuid);
        journalRefreshRequested.remove(playerUuid);
        skillGainRefreshes.remove(playerUuid);
        skillGainRefreshDue.remove(playerUuid);
        offerGenerations.merge(playerUuid, 1L, Long::sum);
        offers.remove(playerUuid);
        successfulOfferGenerations.remove(playerUuid);
        dropOfferSession(playerUuid, "logout");
        relayedNotices.keySet().removeIf(key -> key.playerUuid.equals(playerUuid));
    }

    public boolean accept(MinecraftServer server, UUID playerUuid, UUID questDefinitionPublicId) throws IOException {
        if (server != null && !com.seggellion.britannia_mod.quest.authority.QuestAuthorityAttestationService
                .admissionsAllowed(server)) {
            sink.message(playerUuid, "Quests are temporarily unavailable while server content is verified.");
            return false;
        }
        if (sessionBound) {
            LOGGER.warn("Quest v2 definition acceptance rejected player={} reason=session_bound_runtime", playerUuid);
            sink.message(playerUuid, "That quest offer is no longer available.");
            return false;
        }
        synchronized (this) {
            if (offers.getOrDefault(playerUuid, List.of()).stream()
                    .noneMatch(offer -> offer.questDefinitionPublicId().equals(questDefinitionPublicId))) {
                sink.message(playerUuid, "That quest is not available from this shard.");
                return false;
            }
        }
        UUID epoch = currentEpoch(playerUuid);
        QuestV2QueueStore.Pending pending = enqueueAcceptance(playerUuid, questDefinitionPublicId);
        if (pending == null) return false;
        send(server, pending, epoch);
        return true;
    }

    private QuestV2QueueStore.Pending enqueueAcceptance(UUID playerUuid, UUID questDefinitionPublicId) throws IOException {
        if (!queue.canEnqueue(playerUuid)) {
            sink.message(playerUuid, "The quest request queue is full; try again later.");
            return null;
        }
        QuestV2QueueStore.Pending pending = acceptancePending(playerUuid, questDefinitionPublicId);
        if (!queue.enqueue(pending)) { sink.message(playerUuid, "The quest request queue is full; try again later."); return null; }
        return pending;
    }

    private QuestV2QueueStore.Pending acceptancePending(UUID playerUuid, UUID questDefinitionPublicId) {
        return acceptancePending(playerUuid, questDefinitionPublicId, null);
    }

    private QuestV2QueueStore.Pending acceptancePending(UUID playerUuid, UUID questDefinitionPublicId,
                                                         QuestV2QueueStore.RowanGiver rowanGiver) {
        UUID identity = UUID.randomUUID();
        JsonObject body = new JsonObject(); body.addProperty("contract_version", 2);
        body.addProperty("player_uuid", playerUuid.toString());
        body.addProperty("quest_definition_public_id", questDefinitionPublicId.toString());
        body.addProperty("acceptance_replay_identity", identity.toString());
        QuestV2QueueStore.Pending pending = pending(playerUuid, QuestV2QueueStore.Kind.ACCEPTANCE, identity, body);
        return rowanGiver == null ? pending : new QuestV2QueueStore.Pending(
                pending.localId(), pending.playerUuid(), pending.kind(), pending.replayIdentity(), pending.body(),
                pending.attempts(), pending.nextAttemptEpochMillis(), rowanGiver);
    }

    /** Returns false without enqueueing when the key is absent or locked in the installed journal. */
    public boolean choose(MinecraftServer server, UUID playerUuid, UUID runPublicId, String choiceKey) throws IOException {
        if (sessionBound && (serverState != QuestV2Feature.ServerState.ENABLED
                || compatibleEpoch(playerUuid) == null || cohort(playerUuid) == QuestV2Feature.Cohort.LEGACY)) {
            sink.message(playerUuid, "Quest choices are unavailable right now.");
            return false;
        }
        QuestV2Models.Projection run;
        synchronized (this) {
            JournalSnapshot snapshot = journals.get(playerUuid);
            UUID epoch = compatibleEpoch(playerUuid);
            List<QuestV2Models.Projection> current = snapshot != null
                    && (!sessionBound || epoch != null && epoch.equals(snapshot.epoch()))
                    ? snapshot.projections() : List.of();
            run = current.stream()
                    .filter(value -> value.runPublicId().equals(runPublicId)).findFirst().orElse(null);
        }
        if (run == null || run.unlockedChoice(choiceKey) == null) {
            sink.message(playerUuid, "That choice is locked or no longer available.");
            return false;
        }
        UUID identity = UUID.randomUUID();
        JsonObject body = new JsonObject(); body.addProperty("contract_version", 2);
        body.addProperty("run_public_id", runPublicId.toString());
        body.addProperty("command_replay_identity", identity.toString());
        body.addProperty("request_uuid", UUID.randomUUID().toString());
        body.addProperty("expected_revision", run.revision());
        JsonObject command = new JsonObject(); command.addProperty("kind", "choose"); command.addProperty("choice_key", choiceKey);
        body.add("command", command);
        QuestV2QueueStore.Pending pending = pending(playerUuid, QuestV2QueueStore.Kind.COMMAND, identity, body);
        if (!queue.enqueue(pending)) { sink.message(playerUuid, "The quest request queue is full; try again later."); return false; }
        UUID epoch = currentEpoch(playerUuid);
        send(server, pending, epoch);
        return true;
    }

    /** Enqueues an abandon only when the installed journal still matches the revision the player confirmed. */
    public boolean abandon(MinecraftServer server, UUID playerUuid, UUID runPublicId,
                           long expectedRevision) throws IOException {
        if (sessionBound && (serverState != QuestV2Feature.ServerState.ENABLED
                || compatibleEpoch(playerUuid) == null || cohort(playerUuid) == QuestV2Feature.Cohort.LEGACY)) {
            sink.message(playerUuid, "Quest abandonment is unavailable right now.");
            return false;
        }
        QuestV2Models.Projection run = installedRun(playerUuid, runPublicId);
        if (run == null) {
            sink.message(playerUuid, "That quest is no longer active.");
            return false;
        }
        if (run.revision() != expectedRevision) {
            sink.message(playerUuid, "The quest changed; review it and confirm Abandon again.");
            refresh(server, playerUuid);
            return false;
        }
        UUID identity = UUID.randomUUID();
        JsonObject body = new JsonObject(); body.addProperty("contract_version", 2);
        body.addProperty("run_public_id", runPublicId.toString());
        body.addProperty("command_replay_identity", identity.toString());
        body.addProperty("request_uuid", UUID.randomUUID().toString());
        body.addProperty("expected_revision", expectedRevision);
        JsonObject command = new JsonObject(); command.addProperty("kind", "abandon");
        body.add("command", command);
        QuestV2QueueStore.Pending pending = pending(playerUuid, QuestV2QueueStore.Kind.COMMAND, identity, body);
        if (!queue.enqueue(pending)) {
            sink.message(playerUuid, "The quest request queue is full; try again later.");
            return false;
        }
        send(server, pending, currentEpoch(playerUuid));
        return true;
    }

    private synchronized QuestV2Models.Projection installedRun(UUID playerUuid, UUID runPublicId) {
        JournalSnapshot snapshot = journals.get(playerUuid);
        UUID epoch = compatibleEpoch(playerUuid);
        if (snapshot == null || sessionBound && (epoch == null || !epoch.equals(snapshot.epoch()))) return null;
        return snapshot.projections().stream()
                .filter(value -> value.runPublicId().equals(runPublicId)).findFirst().orElse(null);
    }

    public void retryDue(MinecraftServer server, UUID playerUuid) {
        if (sessionBound && serverState != QuestV2Feature.ServerState.ENABLED) return;
        UUID epoch = currentEpoch(playerUuid);
        for (QuestV2QueueStore.Pending pending : queue.due(playerUuid, clock.millis())) {
            if (dispatchBlocked.contains(pending.localId())) continue;
            send(server, pending, epoch);
        }
        kills.drain(server, playerUuid);
        escorts.drain(server, playerUuid);
    }

    /** Runs from the server tick: durable writes and failed/UNKNOWN journal reads both make progress. */
    public void maintain(MinecraftServer server, UUID playerUuid) {
        checkHelloTimeout(playerUuid);
        retryLocalSaves(server, playerUuid);
        if (sessionBound && serverState != QuestV2Feature.ServerState.ENABLED) return;
        retryDue(server, playerUuid);
        if (sessionBound && compatibleEpoch(playerUuid) == null) return;
        retryRequirements(server, playerUuid);
        RefreshRequest request;
        synchronized (this) {
            long now = clock.millis();
            Long ordinaryDue = journalRefreshDue.get(playerUuid);
            Long skillDue = skillGainRefreshDue.get(playerUuid);
            request = new RefreshRequest(false, ordinaryDue != null && ordinaryDue <= now,
                    skillDue != null && skillDue <= now);
        }
        if (request.scheduled()) refresh(server, playerUuid, request);
    }

    public CompletableFuture<Boolean> refresh(MinecraftServer server, UUID playerUuid) {
        return refresh(server, playerUuid, RefreshRequest.GENERAL);
    }

    private CompletableFuture<Boolean> refresh(MinecraftServer server, UUID playerUuid, RefreshRequest request) {
        UUID epoch = compatibleEpoch(playerUuid);
        if (sessionBound && (serverState != QuestV2Feature.ServerState.ENABLED || epoch == null)) {
            return CompletableFuture.completedFuture(false);
        }
        discoverDeliveries(server, playerUuid);
        if (hasUncommittedSuccessfulTerminal(playerUuid)) {
            scheduleJournalRetry(playerUuid);
            if (request.skillGain()) scheduleBlockedSkillRefresh(playerUuid);
            return CompletableFuture.completedFuture(false);
        }
        RefreshAttempt refreshAttempt;
        synchronized (this) {
            RefreshAttempt active = journalRefreshInFlight.get(playerUuid);
            if (active != null && Objects.equals(active.epoch(), epoch)) {
                journalRefreshRequested.merge(playerUuid, request, RefreshRequest::merge);
                consumeScheduledRequest(playerUuid, request);
                return CompletableFuture.completedFuture(false);
            }
            RefreshRequest combined = request.merge(journalRefreshRequested.remove(playerUuid));
            refreshAttempt = new RefreshAttempt(epoch, clock.millis(), combined);
            journalRefreshInFlight.put(playerUuid, refreshAttempt);
            consumeScheduledRequest(playerUuid, combined);
        }
        List<QuestV2Models.Projection> assembled = new ArrayList<>();
        CompletableFuture<Boolean> attempt = readPage(server, playerUuid, null, assembled, epoch,
                new HashSet<>(), 0).thenComposeAsync(complete -> {
            if (!complete || !sessionApplies(playerUuid, epoch)) return CompletableFuture.completedFuture(false);
            return readAllRequirements(server, playerUuid, assembled, epoch).thenComposeAsync(requirementsRead -> {
                if (!requirementsRead || !sessionApplies(playerUuid, epoch)
                        || hasUncommittedSuccessfulTerminal(playerUuid)) {
                    scheduleJournalRetry(playerUuid);
                    return CompletableFuture.completedFuture(false);
                }
                List<QuestV2Models.Projection> visible = withoutTerminalRuns(playerUuid, assembled);
                byte[] clientJournal = QuestV2Protocol.clientJournal(visible);
                if (!fitsClientFraming(clientJournal)) {
                    LOGGER.warn("Quest v2 journal rejected player={} reason=response_too_large", playerUuid);
                    return CompletableFuture.completedFuture(false);
                }
                boolean awaitingRowanAcceptance = visible.stream().anyMatch(projection ->
                        rowanAcceptances.find(playerUuid, projection.runPublicId()) == null
                                && queue.hasPendingRowanAcceptance(
                                        playerUuid, projection.questDefinitionPublicId()));
                if (awaitingRowanAcceptance) {
                    scheduleJournalRetry(playerUuid);
                    return CompletableFuture.completedFuture(false);
                }
                if (hasUncommittedSuccessfulTerminal(playerUuid)) {
                    scheduleJournalRetry(playerUuid);
                    return CompletableFuture.completedFuture(false);
                }
                try {
                    if (!assembled.isEmpty()) {
                        modes.activate(playerUuid);
                        sink.v2Mode(playerUuid);
                    }
                } catch (IOException durableFailure) {
                    return CompletableFuture.failedFuture(durableFailure);
                }
                if (hasUncommittedSuccessfulTerminal(playerUuid)) {
                    scheduleJournalRetry(playerUuid);
                    return CompletableFuture.completedFuture(false);
                }
                List<AcceptedRowanProjection> acceptedRowan = new ArrayList<>();
                List<QuestV2Models.Projection> refreshedRowan = new ArrayList<>();
                synchronized (this) {
                    if (!sessionApplies(playerUuid, epoch)) return CompletableFuture.completedFuture(false);
                    if (sessionBound || modes.contains(playerUuid)) {
                        Set<UUID> observed = rowanObservedRuns.computeIfAbsent(playerUuid,
                                ignored -> new HashSet<>());
                        Set<UUID> visibleRuns = visible.stream().map(QuestV2Models.Projection::runPublicId)
                                .collect(java.util.stream.Collectors.toSet());
                        observed.retainAll(visibleRuns);
                        for (QuestV2Models.Projection projection : visible) {
                            if (com.seggellion.britannia_mod.quest.RowanQuestlineHooks
                                    .stageKeyFromV2Projection(projection) == null) continue;
                            observed.add(projection.runPublicId());
                            QuestV2RowanAcceptanceStore.Pending acceptance =
                                    rowanAcceptances.find(playerUuid, projection.runPublicId());
                            if (acceptance != null) {
                                acceptedRowan.add(new AcceptedRowanProjection(projection, acceptance));
                            } else {
                                refreshedRowan.add(projection);
                            }
                        }
                        sink.journal(playerUuid, clientJournal);
                        journals.put(playerUuid, new JournalSnapshot(epoch, visible));
                        com.seggellion.britannia_mod.quest.handin.QuestV2Handins.requirementsChanged(server, playerUuid);
                    }
                }
                net.minecraft.server.level.ServerPlayer player = server == null
                        ? null : server.getPlayerList().getPlayer(playerUuid);
                if (player != null) {
                    try {
                        for (AcceptedRowanProjection accepted : acceptedRowan) {
                            QuestV2QueueStore.RowanGiver giver = accepted.acceptance().giver();
                            if (!com.seggellion.britannia_mod.quest.RowanQuestlineHooks.onV2StageAccepted(
                                    player, accepted.projection(), giver.dimension(), giver.x(), giver.y(), giver.z())) {
                                scheduleJournalRetry(playerUuid);
                                return CompletableFuture.completedFuture(false);
                            }
                            rowanAcceptances.complete(playerUuid, accepted.projection().runPublicId());
                        }
                    } catch (IOException durableFailure) {
                        return CompletableFuture.failedFuture(durableFailure);
                    }
                    refreshedRowan.forEach(projection -> com.seggellion.britannia_mod.quest.RowanQuestlineHooks
                            .onV2StageRefreshed(player, projection));
                } else if (!acceptedRowan.isEmpty()) {
                    scheduleJournalRetry(playerUuid);
                    return CompletableFuture.completedFuture(false);
                }
                return CompletableFuture.completedFuture(true);
            }, completionExecutor(server));
        }, completionExecutor(server));
        return attempt.whenCompleteAsync((complete, failure) -> {
            RefreshRequest refreshAgain;
            synchronized (this) {
                if (journalRefreshInFlight.get(playerUuid) != refreshAttempt) return;
                journalRefreshInFlight.remove(playerUuid);
                refreshAgain = journalRefreshRequested.remove(playerUuid);
                boolean succeeded = failure == null && Boolean.TRUE.equals(complete);
                if (refreshAttempt.request().general() || refreshAttempt.request().ordinaryRecovery()) {
                    if (succeeded) journalRefreshDue.remove(playerUuid);
                    else journalRefreshDue.put(playerUuid, clock.millis() + 10_000L);
                }
                if (refreshAttempt.request().skillGain()) {
                    SkillRefreshCompletion skill = completeSkillGainRefresh(playerUuid, refreshAttempt, succeeded);
                    if (skill.nextAttemptMillis() == null) skillGainRefreshDue.remove(playerUuid);
                    else skillGainRefreshDue.put(playerUuid, skill.nextAttemptMillis());
                }
            }
            if (refreshAgain != null) refresh(server, playerUuid, refreshAgain);
        }, completionExecutor(server));
    }

    /** Caller holds this. Consumes only the schedules represented by this attempt/request. */
    private void consumeScheduledRequest(UUID playerUuid, RefreshRequest request) {
        if (request.ordinaryRecovery()) journalRefreshDue.remove(playerUuid);
        if (request.skillGain()) skillGainRefreshDue.remove(playerUuid);
    }

    private synchronized void scheduleBlockedSkillRefresh(UUID playerUuid) {
        if (skillGainRefreshes.containsKey(playerUuid)) {
            skillGainRefreshDue.put(playerUuid, clock.millis() + SKILL_GAIN_REFRESH_DELAY_MILLIS);
        }
    }

    /** Updates only targets whose delay had elapsed when this refresh began. Caller holds this. */
    private SkillRefreshCompletion completeSkillGainRefresh(UUID playerUuid, RefreshAttempt attempt,
                                                             boolean refreshSucceeded) {
        Map<SkillObjectiveKey, SkillGainRefresh> targets = skillGainRefreshes.get(playerUuid);
        if (targets == null || targets.isEmpty()) return new SkillRefreshCompletion(false, null);
        if (!sessionApplies(playerUuid, attempt.epoch())) {
            skillGainRefreshes.remove(playerUuid);
            return new SkillRefreshCompletion(false, null);
        }

        boolean attempted = false;
        int exhausted = 0;
        var iterator = targets.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<SkillObjectiveKey, SkillGainRefresh> entry = iterator.next();
            SkillGainRefresh target = entry.getValue();
            if (!Objects.equals(target.epoch(), attempt.epoch())) {
                iterator.remove();
                continue;
            }
            // A different gameplay path may have refreshed the same objective before this
            // delayed attempt became due. A successful read can retire it without spending the
            // skill retry budget or leaving a redundant later request behind.
            if (refreshSucceeded && !skillObjectiveStillIncomplete(playerUuid, entry.getKey())) {
                iterator.remove();
                continue;
            }
            if (target.nextAttemptMillis() > attempt.startedAtMillis()) continue;
            attempted = true;
            int attempts = target.attempts() + 1;
            if (attempts >= SKILL_GAIN_REFRESH_MAX_ATTEMPTS) {
                iterator.remove();
                exhausted++;
            } else {
                entry.setValue(new SkillGainRefresh(target.epoch(), attempts,
                        clock.millis() + SKILL_GAIN_REFRESH_DELAY_MILLIS));
            }
        }
        if (exhausted > 0) {
            LOGGER.warn("Quest v2 skill-gain journal refresh exhausted player={} objectives={} attempts={}",
                    playerUuid, exhausted, SKILL_GAIN_REFRESH_MAX_ATTEMPTS);
        }
        if (targets.isEmpty()) {
            skillGainRefreshes.remove(playerUuid);
            return new SkillRefreshCompletion(attempted, null);
        }
        long next = targets.values().stream().mapToLong(SkillGainRefresh::nextAttemptMillis).min().orElseThrow();
        return new SkillRefreshCompletion(attempted, next);
    }

    private boolean skillObjectiveStillIncomplete(UUID playerUuid, SkillObjectiveKey key) {
        JournalSnapshot journal = journals.get(playerUuid);
        if (journal == null) return false;
        return journal.projections().stream()
                .filter(run -> run.runPublicId().equals(key.runPublicId()))
                .flatMap(run -> java.util.stream.Stream.concat(
                        run.currentPosition().objectiveGroups().stream()
                                .flatMap(group -> group.objectives().stream()),
                        run.currentPosition().objectives().stream()))
                .anyMatch(objective -> objective.publicId().equals(key.objectivePublicId())
                        && !objective.complete());
    }

    private synchronized List<QuestV2Models.Projection> withoutTerminalRuns(
            UUID playerUuid, List<QuestV2Models.Projection> assembled) {
        Map<UUID, QuestV2Models.Requirements> playerRequirements =
                requirements.getOrDefault(playerUuid, Map.of());
        return assembled.stream().filter(run -> {
            QuestV2Models.Requirements known = playerRequirements.get(run.runPublicId());
            return known == null || known.terminalNotice() == null;
        }).toList();
    }

    private CompletableFuture<Boolean> readPage(MinecraftServer server, UUID playerUuid, String cursor,
                                                List<QuestV2Models.Projection> assembled, UUID epoch,
                                                Set<String> cursors, int pagesRead) {
        return client.journal(server, playerUuid, cursor).thenComposeAsync(response -> {
            if (!sessionApplies(playerUuid, epoch)) return CompletableFuture.completedFuture(false);
            if (response.status() != 200) return CompletableFuture.completedFuture(false);
            try {
                QuestV2Models.JournalPage page = QuestV2Protocol.parseJournal(response.body());
                assembled.addAll(page.runs());
                if (page.nextCursor() == null) return CompletableFuture.completedFuture(true);
                int pageCount = pagesRead + 1;
                if (page.runs().isEmpty() || pageCount >= MAX_JOURNAL_PAGES
                        || !cursors.add(page.nextCursor())) {
                    LOGGER.warn("Quest v2 journal page rejected player={} reason=invalid_pagination", playerUuid);
                    return CompletableFuture.completedFuture(false);
                }
                return readPage(server, playerUuid, page.nextCursor(), assembled, epoch,
                        cursors, pageCount);
            } catch (RuntimeException malformed) {
                LOGGER.warn("Quest v2 journal page rejected player={} reason=malformed_response", playerUuid);
                return CompletableFuture.completedFuture(false);
            }
        }, completionExecutor(server));
    }

    private static boolean fitsClientFraming(byte[] body) {
        long maximum = (long) ClientboundQuestV2Payload.MAX_CHUNKS
                * ClientboundQuestV2Payload.MAX_CHUNK_BYTES;
        return body.length <= maximum;
    }

    private CompletableFuture<Boolean> readAllRequirements(MinecraftServer server, UUID playerUuid,
                                                           List<QuestV2Models.Projection> runs, UUID epoch) {
        return readRequirementsForRuns(server, playerUuid,
                runs.stream().map(QuestV2Models.Projection::runPublicId).toList(), epoch);
    }

    private CompletableFuture<Boolean> readRequirementsForRuns(MinecraftServer server, UUID playerUuid,
                                                               List<UUID> runPublicIds) {
        return readRequirementsForRuns(server, playerUuid, runPublicIds, compatibleEpoch(playerUuid));
    }

    private CompletableFuture<Boolean> readRequirementsForRuns(MinecraftServer server, UUID playerUuid,
                                                               List<UUID> runPublicIds, UUID epoch) {
        List<CompletableFuture<Boolean>> reads = new ArrayList<>();
        for (UUID runPublicId : runPublicIds) reads.add(readRequirements(server, playerUuid, runPublicId, epoch));
        return CompletableFuture.allOf(reads.toArray(CompletableFuture[]::new))
                .thenApplyAsync(ignored -> reads.stream().allMatch(CompletableFuture::join), completionExecutor(server));
    }

    private CompletableFuture<Boolean> readRequirements(MinecraftServer server, UUID playerUuid, UUID runPublicId) {
        return readRequirements(server, playerUuid, runPublicId, compatibleEpoch(playerUuid));
    }

    private CompletableFuture<Boolean> readRequirements(MinecraftServer server, UUID playerUuid, UUID runPublicId,
                                                        UUID epoch) {
        RequirementKey key = new RequirementKey(playerUuid, runPublicId);
        if (hasUncommittedSuccessfulTerminal(playerUuid, runPublicId)) {
            scheduleRequirementRetry(playerUuid, runPublicId);
            return CompletableFuture.completedFuture(false);
        }
        synchronized (this) {
            if (!requirementReadsInFlight.add(key)) {
                requirementReadRequested.add(key);
                return CompletableFuture.completedFuture(false);
            }
        }
        return client.requirements(server, playerUuid, runPublicId).thenApplyAsync(response -> {
            if (!sessionApplies(playerUuid, epoch)) return false;
            if (hasUncommittedSuccessfulTerminal(playerUuid, runPublicId)) {
                scheduleRequirementRetry(playerUuid, runPublicId);
                return false;
            }
            if (response.status() != 200) {
                scheduleRequirementRetry(playerUuid, runPublicId);
                return false;
            }
            try {
                QuestV2Models.Requirements parsed = QuestV2Protocol.parseRequirements(response.body());
                if (!parsed.runPublicId().equals(runPublicId)) throw new IllegalArgumentException("requirements run correlation");
                if (hasUncommittedSuccessfulTerminal(playerUuid, runPublicId)) {
                    scheduleRequirementRetry(playerUuid, runPublicId);
                    return false;
                }
                synchronized (this) { requirements.computeIfAbsent(playerUuid, ignored -> new HashMap<>()).put(runPublicId, parsed); }
                kills.requirementsRead(playerUuid, parsed);
                escorts.requirementsRead(server, playerUuid, parsed);
                com.seggellion.britannia_mod.quest.handin.QuestV2Handins.requirementsChanged(server, playerUuid);
                if (hasUncommittedSuccessfulTerminal(playerUuid, runPublicId)) {
                    scheduleRequirementRetry(playerUuid, runPublicId);
                    return false;
                }
                if (parsed.terminalNotice() != null && !notices.delivered(playerUuid, runPublicId)) {
                    synchronized (this) { relayedNotices.put(new NoticeKey(playerUuid, runPublicId), epoch); }
                    if (!sink.terminalNotice(playerUuid, QuestV2Protocol.clientTerminalNotice(parsed.terminalNotice()))) {
                        scheduleRequirementRetry(playerUuid, runPublicId);
                        return false;
                    }
                    notices.markDelivered(playerUuid, runPublicId);
                }
                if (parsed.terminalNotice() != null) {
                    synchronized (this) {
                        journals.computeIfPresent(playerUuid, (ignored, current) ->
                                !sessionApplies(playerUuid, epoch) || !Objects.equals(current.epoch(), epoch)
                                        ? current : new JournalSnapshot(current.epoch(), current.projections().stream()
                                        .filter(run -> !run.runPublicId().equals(runPublicId)).toList()));
                    }
                }
                followups.complete(playerUuid, runPublicId);
                clearRequirementRetry(playerUuid, runPublicId);
                return true;
            } catch (IOException durableFailure) {
                LOGGER.error("Quest v2 terminal notice proof failed player={} run={}", playerUuid, runPublicId, durableFailure);
                scheduleRequirementRetry(playerUuid, runPublicId);
                return false;
            } catch (RuntimeException malformed) {
                LOGGER.warn("Quest v2 requirements rejected player={} run={} reason=malformed_response", playerUuid, runPublicId);
                scheduleRequirementRetry(playerUuid, runPublicId);
                return false;
            }
        }, completionExecutor(server)).whenCompleteAsync((ignored, failure) -> {
            boolean readAgain;
            synchronized (this) {
                requirementReadsInFlight.remove(key);
                readAgain = requirementReadRequested.remove(key);
                if (failure != null) scheduleRequirementRetry(playerUuid, runPublicId);
            }
            if (readAgain) {
                readRequirements(server, playerUuid, runPublicId, compatibleEpoch(playerUuid)).thenAcceptAsync(success -> {
                    if (success) refresh(server, playerUuid);
                }, completionExecutor(server));
            }
        }, completionExecutor(server));
    }

    private QuestV2QueueStore.Pending pending(UUID player, QuestV2QueueStore.Kind kind, UUID identity, JsonObject body) {
        return new QuestV2QueueStore.Pending(UUID.randomUUID(), player, kind, identity,
                body.toString().getBytes(StandardCharsets.UTF_8), 0, clock.millis());
    }

    private void send(MinecraftServer server, QuestV2QueueStore.Pending pending, UUID epoch) {
        if (!inFlight.add(pending.localId())) return;
        UUID sentEpoch = epoch;
        CompletableFuture<QuestV2Client.Response> future = pending.kind() == QuestV2QueueStore.Kind.COMMAND
                ? client.command(server, pending.body()) : client.accept(server, pending.body());
        future.whenCompleteAsync((response, failure) -> {
            inFlight.remove(pending.localId());
            handle(server, pending, failure == null ? response
                    : new QuestV2Client.Response(0, new byte[0], "transport_error"), sentEpoch);
        }, completionExecutor(server));
    }

    private void handle(MinecraftServer server, QuestV2QueueStore.Pending pending,
                        QuestV2Client.Response response, UUID originEpoch) {
        if (response.retryable()) {
            beginLocalRecovery(server, new LocalRecovery(RecoveryKind.RETRY_SCHEDULE, pending,
                    clock.millis(), response.status(), null, originEpoch));
            return;
        }
        QuestV2Protocol.TerminalAnswer answer;
        try {
            answer = QuestV2Protocol.terminalAnswer(pending.kind(), pending.body(), response.status(), response.body());
        } catch (RuntimeException malformed) {
            LOGGER.warn("Quest v2 write answer rejected player={} local_id={} kind={} status={} reason=malformed_or_uncorrelated",
                    pending.playerUuid(), pending.localId(), pending.kind(), response.status());
            beginLocalRecovery(server, new LocalRecovery(RecoveryKind.HOLD, pending, 0L,
                    response.status(), null, originEpoch));
            return;
        }
        beginLocalRecovery(server, new LocalRecovery(RecoveryKind.TERMINAL, pending, 0L,
                response.status(), answer, originEpoch));
    }

    private void beginLocalRecovery(MinecraftServer server, LocalRecovery recovery) {
        UUID localId = recovery.pending().localId();
        dispatchBlocked.add(localId);
        localRecoveries.put(localId, recovery);
        retryLocalSave(server, recovery);
    }

    private void retryLocalSaves(MinecraftServer server, UUID playerUuid) {
        localRecoveries.values().stream()
                .filter(recovery -> recovery.pending().playerUuid().equals(playerUuid))
                .toList().forEach(recovery -> retryLocalSave(server, recovery));
    }

    private void retryLocalSave(MinecraftServer server, LocalRecovery recovery) {
        UUID localId = recovery.pending().localId();
        if (localRecoveries.get(localId) != recovery) return;
        try {
            switch (recovery.kind()) {
                case RETRY_SCHEDULE -> queue.retryLater(localId, recovery.retryFailureAt());
                case HOLD -> queue.hold(localId);
                case TERMINAL -> commitTerminal(recovery);
            }
        } catch (IOException durableFailure) {
            LOGGER.error("Quest v2 local {} save failed closed player={} local_id={}",
                    recovery.kind(), recovery.pending().playerUuid(), localId, durableFailure);
            return;
        }
        if (!localRecoveries.remove(localId, recovery)) return;
        dispatchBlocked.remove(localId);
        if (recovery.kind() == RecoveryKind.HOLD) {
            if (sessionApplies(recovery.pending().playerUuid(), recovery.originEpoch())) {
                sink.message(recovery.pending().playerUuid(), HELD_MESSAGE);
            }
        } else if (recovery.kind() == RecoveryKind.TERMINAL) {
            applyCommittedTerminal(server, recovery);
        }
    }

    private void commitTerminal(LocalRecovery recovery) throws IOException {
        QuestV2QueueStore.Pending pending = recovery.pending();
        QuestV2Protocol.TerminalAnswer answer = recovery.answer();
        if (answer.success() && pending.kind() == QuestV2QueueStore.Kind.ACCEPTANCE) {
            modes.activate(pending.playerUuid());
            if (pending.rowanGiver() != null) {
                rowanAcceptances.add(pending.playerUuid(), answer.runPublicId(), pending.rowanGiver());
            }
        }
        if (answer.success()) followups.add(pending.playerUuid(), answer.runPublicId());
        boolean removed = queue.retire(pending.localId());
        if (removed) removalLogger.removed(pending, recovery.responseStatus(), answer.reason());
    }

    private void applyCommittedTerminal(MinecraftServer server, LocalRecovery recovery) {
        QuestV2QueueStore.Pending pending = recovery.pending();
        QuestV2Protocol.TerminalAnswer answer = recovery.answer();
        String reason = answer.reason();
        boolean applySession = sessionApplies(pending.playerUuid(), recovery.originEpoch());
        boolean abandon = pending.kind() == QuestV2QueueStore.Kind.COMMAND && isAbandon(pending);
        if (applySession && "unsupported_capability".equals(reason)) withdrawOffers(pending.playerUuid());
        if (answer.success() && pending.kind() == QuestV2QueueStore.Kind.ACCEPTANCE && applySession) {
            sink.mode(pending.playerUuid(), false);
        }
        if (pending.kind() == QuestV2QueueStore.Kind.ACCEPTANCE && applySession) {
            sink.message(pending.playerUuid(), acceptanceMessage(answer));
        }
        if (pending.kind() == QuestV2QueueStore.Kind.COMMAND && !answer.success() && applySession) {
            if (Set.of("unauthorized", "server_not_authorized").contains(reason)) {
                sink.message(pending.playerUuid(), "The quest command was not authorized (" + reason + ").");
            } else if (!abandon && "choice_unavailable".equals(reason)) {
                sink.message(pending.playerUuid(), "That choice is no longer available.");
            } else if ("stale_revision".equals(reason)) {
                sink.message(pending.playerUuid(), abandon
                        ? "The quest changed; review it and confirm Abandon again."
                        : "The quest changed; its choices have been refreshed.");
            } else if (abandon && "conflict".equals(reason)) {
                sink.message(pending.playerUuid(), "That quest has already ended; the journal has been refreshed.");
            } else {
                sink.message(pending.playerUuid(), "The quest command was refused (" + reason + ").");
            }
        }
        if (pending.kind() == QuestV2QueueStore.Kind.COMMAND
                && ((!abandon && "choice_unavailable".equals(reason)) || "stale_revision".equals(reason)
                || abandon && "conflict".equals(reason))) {
            if (applySession) refresh(server, pending.playerUuid());
            return;
        }
        if (answer.success() && applySession) {
            discoverDeliveries(server, pending.playerUuid());
            readRequirementsForRuns(server, pending.playerUuid(), List.of(answer.runPublicId()),
                    recovery.originEpoch()).thenAcceptAsync(requirementsRead -> {
                if (requirementsRead) refresh(server, pending.playerUuid());
            }, completionExecutor(server));
        }
    }

    private static boolean isAbandon(QuestV2QueueStore.Pending pending) {
        JsonObject body = QuestV2StrictJson.read(pending.body()).getAsJsonObject();
        return "abandon".equals(body.getAsJsonObject("command").get("kind").getAsString());
    }

    private static String acceptanceMessage(QuestV2Protocol.TerminalAnswer answer) {
        if (answer.success()) return "Quest accepted.";
        return switch (answer.reason()) {
            // not_found is deliberately non-disclosing: an unmet prerequisite is one possible
            // cause, but the offer may also have been withdrawn or changed during the race.
            case "not_found" -> "That quest is not available. You may need to complete prerequisite quests, "
                    + "or the offer may have changed. Try again.";
            case "already_active" -> "You already have that quest active.";
            case "already_completed" -> "You have already completed that quest.";
            case "prerequisite_unmet" -> "You need to complete other quests before you can accept that quest.";
            case "unsupported_capability" -> "This server does not support that quest.";
            case "unauthorized", "server_not_authorized" ->
                    "That quest could not be authorized (" + answer.reason() + ").";
            default -> "The quest could not be accepted (" + answer.reason() + ").";
        };
    }

    private synchronized void withdrawOffers(UUID playerUuid) {
        offerGenerations.merge(playerUuid, 1L, Long::sum);
        offers.remove(playerUuid);
        successfulOfferGenerations.remove(playerUuid);
        dropOfferSession(playerUuid, "unsupported_capability revocation");
    }

    private void retryRequirements(MinecraftServer server, UUID playerUuid) {
        Set<UUID> due = new HashSet<>();
        Set<UUID> uncommitted = localRecoveries.values().stream()
                .filter(recovery -> recovery.kind() == RecoveryKind.TERMINAL
                        && recovery.answer().success()
                        && recovery.pending().playerUuid().equals(playerUuid))
                .map(recovery -> recovery.answer().runPublicId())
                .collect(java.util.stream.Collectors.toSet());
        synchronized (this) {
            Map<UUID, Long> scheduled = requirementRefreshDue.getOrDefault(playerUuid, Map.of());
            scheduled.entrySet().stream().filter(entry -> entry.getValue() <= clock.millis())
                    .map(Map.Entry::getKey).forEach(due::add);
            followups.runs(playerUuid).stream()
                    .filter(run -> !scheduled.containsKey(run) && !uncommitted.contains(run)).forEach(due::add);
        }
        for (UUID runPublicId : due) {
            readRequirements(server, playerUuid, runPublicId).thenAcceptAsync(success -> {
                if (success) refresh(server, playerUuid);
            }, completionExecutor(server));
        }
    }

    /** Correlates a client receipt before making terminal delivery proof durable. */
    public void acknowledgeTerminalNotice(MinecraftServer server, UUID playerUuid, UUID runPublicId,
                                          long revision, String outcome) {
        if (hasUncommittedSuccessfulTerminal(playerUuid, runPublicId)) {
            scheduleRequirementRetry(playerUuid, runPublicId);
            return;
        }
        UUID epoch = compatibleEpoch(playerUuid);
        synchronized (this) {
            if (sessionBound && (epoch == null
                    || !epoch.equals(relayedNotices.get(new NoticeKey(playerUuid, runPublicId))))) {
                LOGGER.warn("Quest v2 terminal notice acknowledgement rejected player={} run={} reason=wrong_epoch",
                        playerUuid, runPublicId);
                return;
            }
        }
        QuestV2Models.Requirements known;
        synchronized (this) {
            known = requirements.getOrDefault(playerUuid, Map.of()).get(runPublicId);
        }
        if (known == null || known.terminalNotice() == null
                || known.revision() != revision || !Objects.equals(known.outcome(), outcome)) {
            LOGGER.warn("Quest v2 terminal notice acknowledgement rejected player={} run={} reason=uncorrelated",
                    playerUuid, runPublicId);
            return;
        }
        try {
            notices.markDelivered(playerUuid, runPublicId);
            synchronized (this) { relayedNotices.remove(new NoticeKey(playerUuid, runPublicId)); }
            followups.complete(playerUuid, runPublicId);
            clearRequirementRetry(playerUuid, runPublicId);
            refresh(server, playerUuid);
        } catch (IOException durableFailure) {
            LOGGER.error("Quest v2 terminal notice acknowledgement was not persisted player={} run={}",
                    playerUuid, runPublicId, durableFailure);
            scheduleRequirementRetry(playerUuid, runPublicId);
        }
    }

    private synchronized void scheduleRequirementRetry(UUID playerUuid, UUID runPublicId) {
        requirementRefreshDue.computeIfAbsent(playerUuid, ignored -> new HashMap<>())
                .put(runPublicId, clock.millis() + 10_000);
    }

    private synchronized void scheduleJournalRetry(UUID playerUuid) {
        journalRefreshDue.merge(playerUuid, clock.millis() + 10_000L, Math::min);
    }

    private boolean hasUncommittedSuccessfulTerminal(UUID playerUuid) {
        return localRecoveries.values().stream().anyMatch(recovery -> recovery.kind() == RecoveryKind.TERMINAL
                && recovery.answer().success() && recovery.pending().playerUuid().equals(playerUuid));
    }

    private boolean hasUncommittedSuccessfulTerminal(UUID playerUuid, UUID runPublicId) {
        return localRecoveries.values().stream().anyMatch(recovery -> recovery.kind() == RecoveryKind.TERMINAL
                && recovery.answer().success() && recovery.pending().playerUuid().equals(playerUuid)
                && recovery.answer().runPublicId().equals(runPublicId));
    }

    private synchronized void reoffer(OfferSession expected, UUID playerUuid) {
        if (offerSessions.get(playerUuid) == expected && sessionApplies(playerUuid, expected.epoch)
                && clock.millis() <= expected.expiresAt && expected.giverValid.getAsBoolean()) {
            sink.offers(playerUuid, expected.token, expected.offers);
        }
    }

    private synchronized boolean consumeOfferSession(UUID playerUuid, OfferSession expected) {
        if (offerSessions.get(playerUuid) != expected) return false;
        offerSessions.remove(playerUuid);
        offerGenerations.merge(playerUuid, 1L, Long::sum);
        offers.remove(playerUuid);
        return true;
    }

    private void dropOfferSession(UUID playerUuid, String cause) {
        OfferSession removed = offerSessions.remove(playerUuid);
        if (removed != null) dropRetainedAcceptances(playerUuid, removed, cause);
    }

    private void dropRetainedAcceptances(UUID playerUuid, OfferSession session, String cause) {
        session.retainedAcceptances.values().forEach(pending -> acceptanceDropLogger.dropped(playerUuid, pending, cause));
        session.retainedAcceptances.clear();
    }

    private static void logDroppedAcceptance(UUID playerUuid, QuestV2QueueStore.Pending pending, String cause) {
        LOGGER.info("Quest v2 unpersisted acceptance dropped player={} identity={} cause={}; nothing was sent to Rails",
                playerUuid, pending.replayIdentity(), cause);
    }

    private synchronized void clearRequirementRetry(UUID playerUuid, UUID runPublicId) {
        Map<UUID, Long> playerRuns = requirementRefreshDue.get(playerUuid);
        if (playerRuns == null) return;
        playerRuns.remove(runPublicId);
        if (playerRuns.isEmpty()) requirementRefreshDue.remove(playerUuid);
    }

    public synchronized UUID loginEpoch(UUID playerUuid) { return currentEpoch(playerUuid); }

    private synchronized UUID currentEpoch(UUID playerUuid) {
        LoginSession session = loginSessions.get(playerUuid);
        return session == null ? null : session.epoch;
    }

    private synchronized UUID compatibleEpoch(UUID playerUuid) {
        LoginSession session = loginSessions.get(playerUuid);
        return session != null && session.compatibility == Compatibility.COMPATIBLE ? session.epoch : null;
    }

    private static String nullable(JsonObject object, String field) {
        JsonElement value = object.get(field);
        if (value == null) throw new IllegalArgumentException("missing " + field);
        if (value.isJsonNull()) return null;
        if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString()) {
            throw new IllegalArgumentException(field);
        }
        return value.getAsString();
    }

    private static void bounded(String value, int maximum, String field) {
        if (value != null && (value.isEmpty() || value.getBytes(StandardCharsets.UTF_8).length > maximum)) {
            throw new IllegalArgumentException(field);
        }
    }

    private synchronized boolean sessionApplies(UUID playerUuid, UUID epoch) {
        if (!sessionBound) return true;
        LoginSession session = loginSessions.get(playerUuid);
        return epoch != null && session != null && session.epoch.equals(epoch)
                && session.compatibility == Compatibility.COMPATIBLE;
    }

    private static Executor completionExecutor(MinecraftServer server) {
        return server == null ? Runnable::run : server::execute;
    }

    private static void discoverDeliveries(MinecraftServer server, UUID playerUuid) {
        if (server == null) return;
        var player = server.getPlayerList().getPlayer(playerUuid);
        if (player != null) com.seggellion.britannia_mod.quest.delivery.QuestRewardDeliveryReconciler.discoverPending(player);
    }

    private static QuestV2QueueStore.RowanGiver rowanGiver(MinecraftServer server, UUID giverEntityUuid) {
        if (server == null || giverEntityUuid == null) return null;
        for (net.minecraft.server.level.ServerLevel level : server.getAllLevels()) {
            net.minecraft.world.entity.Entity giver = level.getEntity(giverEntityUuid);
            if (giver == null) continue;
            net.minecraft.core.BlockPos position = giver.blockPosition();
            return new QuestV2QueueStore.RowanGiver(level.dimension().location().toString(),
                    position.getX(), position.getY(), position.getZ());
        }
        return null;
    }

    private static void logRemoval(QuestV2QueueStore.Pending pending, int status, String reason) {
        LOGGER.info("Quest v2 retry queue removal player={} local_id={} kind={} status={} reason={}",
                pending.playerUuid(), pending.localId(), pending.kind(), status, reason);
    }

    static void logRemovalForRuntime(QuestV2QueueStore.Pending pending, int status, String reason) {
        logRemoval(pending, status, reason);
    }
}
