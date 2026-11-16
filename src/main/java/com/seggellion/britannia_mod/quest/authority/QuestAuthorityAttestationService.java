package com.seggellion.britannia_mod.quest.authority;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import com.seggellion.britannia_mod.server.auth.ServerAuthRegistry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/** Revision-3 session, acknowledgement, retry, reload-fence, and stop lifecycle. */
public final class QuestAuthorityAttestationService {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final long RETRY_NANOS = TimeUnit.SECONDS.toNanos(60);
    private static final long FENCE_RETRY_NANOS = TimeUnit.SECONDS.toNanos(1);
    private static final byte[] LOCATION_MANIFEST_UNPUBLISHED =
            "{\"error\":\"location_manifest_unpublished\"}".getBytes(StandardCharsets.US_ASCII);
    static final long RELOAD_FENCE_TIMEOUT_SECONDS = 10L;
    private static final String BOOT_ID = UUID.randomUUID().toString().replace("-", "");
    private static final Map<MinecraftServer, State> STATES = new HashMap<>();

    private QuestAuthorityAttestationService() {}

    public record Heartbeat(String sessionId, long sequence, String status, String contentDigest) {}

    public static synchronized void start(MinecraftServer server) {
        if (STATES.containsKey(server)) return;
        if (ServerAuthRegistry.credentials(server).isEmpty()) {
            LOGGER.info("Quest authority attestation is inert: credentials unavailable");
            return;
        }
        State state = new State(server, new QuestAuthorityAttestationClient(),
                TimeUnit.SECONDS.toMillis(RELOAD_FENCE_TIMEOUT_SECONDS));
        STATES.put(server, state);
        state.openSession();
    }

    /** GameTest seam: production still obtains credentials only from ServerAuthRegistry. */
    public static synchronized void startForGameTesting(MinecraftServer server,
                                                        QuestAuthorityAttestationClient client) {
        startForGameTesting(server, client, 100L);
    }

    /** GameTest seam with an explicit fence wait; production always uses {@link #RELOAD_FENCE_TIMEOUT_SECONDS}. */
    public static synchronized void startForGameTesting(MinecraftServer server,
                                                        QuestAuthorityAttestationClient client,
                                                        long reloadFenceTimeoutMillis) {
        stop(server);
        State state = new State(server, Objects.requireNonNull(client), reloadFenceTimeoutMillis);
        STATES.put(server, state);
        state.openSession();
    }

    /** Called by the reload listener before new resources can cross the preparation barrier. */
    public static synchronized CompletableFuture<Boolean> beforeDatapackReload(MinecraftServer server) {
        State state = STATES.get(server);
        return state == null ? CompletableFuture.completedFuture(true) : state.beforeReload();
    }

    /** Called after a server-wide sync, once the newly prepared resources have actually been installed. */
    public static synchronized void datapacksReloaded(MinecraftServer server) {
        State state = STATES.get(server);
        if (state != null) state.afterReload();
    }

    public static synchronized void tick(MinecraftServer server) {
        State state = STATES.get(server);
        if (state != null && state.retryDue()) state.retry();
    }

    /** Sends stopping and resolves true only for the acknowledgement of that exact sequence. */
    public static synchronized CompletableFuture<Boolean> stopping(MinecraftServer server) {
        State state = STATES.get(server);
        return state == null ? CompletableFuture.completedFuture(false) : state.stopping();
    }

    /** Cancels and removes local state; event code calls this after the bounded stopping wait. */
    public static synchronized void stop(MinecraftServer server) {
        State state = STATES.remove(server);
        if (state != null) state.close();
    }

    /** Only a current-session, acknowledged attested envelope opens new-run admission locally. */
    public static synchronized boolean admissionsAllowed(MinecraftServer server) {
        State state = STATES.get(server);
        if (state != null) return state.admissionsAllowed;
        // Existing GameTests intentionally exercise QuestV2 with no server credentials. Authority lifecycle
        // GameTests install a State and therefore still traverse the real fail-closed gate.
        return server != null && server.getClass().getName().equals("net.minecraft.gametest.framework.GameTestServer");
    }

    public static synchronized Optional<Heartbeat> heartbeat(MinecraftServer server) {
        State state = STATES.get(server);
        return state == null ? Optional.empty() : state.heartbeat();
    }

    /** Hook used by the heartbeat integration to trigger revision-3 lost-response recovery. */
    public static synchronized void heartbeatResponse(MinecraftServer server, boolean consistent,
                                                      Long latestSequence) {
        State state = STATES.get(server);
        if (state != null && !consistent) state.retryLatestImmediately(latestSequence);
    }

    /** Server-side detector query. Missing or unacknowledged manifests fail closed. */
    public static synchronized boolean contains(MinecraftServer server, String locationPublicId,
                                                ResourceKey<Level> dimension, Vec3 position) {
        State state = STATES.get(server);
        return state != null && state.admissionsAllowed && state.acceptedManifest != null
                && state.acceptedManifest.contains(locationPublicId, dimension, position);
    }

    public static synchronized Optional<String> acceptedManifestDigest(MinecraftServer server) {
        State state = STATES.get(server);
        return state == null || !state.admissionsAllowed || state.acceptedManifest == null ? Optional.empty()
                : Optional.of(state.acceptedManifest.digest());
    }

    public static synchronized long sequenceForTest(MinecraftServer server) {
        State state = STATES.get(server);
        return state == null ? 0L : state.sequence;
    }

    public static synchronized boolean inFlightForTest(MinecraftServer server) {
        State state = STATES.get(server);
        return state != null && state.inFlight;
    }

    public static synchronized boolean statePresentForTest(MinecraftServer server) {
        return STATES.containsKey(server);
    }

    /**
     * How many reloads callers asked to fence, how many deferred reloads the service itself resumed, and how many
     * reloads were applied under an acknowledged fence. Read by GameTests to prove exactly-once recovery.
     */
    public record ReloadCounts(int fenceRequests, int resumedReloads, int fencedReloadsApplied) {}

    public static synchronized ReloadCounts reloadCountsForTest(MinecraftServer server) {
        State state = STATES.get(server);
        return state == null ? new ReloadCounts(0, 0, 0)
                : new ReloadCounts(state.fenceRequests, state.resumedReloads, state.fencedReloadsApplied);
    }

    private static final class State {
        private final MinecraftServer server;
        private final QuestAuthorityAttestationClient client;
        private final long reloadFenceTimeoutMillis;
        private UUID sessionId;
        private long sequence;
        private long retryAtNanos = Long.MAX_VALUE;
        private boolean stopped;
        private boolean inFlight;
        private boolean admissionsAllowed;
        private boolean localFence = true;
        private final ReloadLifecycle reload = new ReloadLifecycle();
        private CompletableFuture<?> active;
        private CompletableFuture<Boolean> reloadAcknowledgement;
        private CompletableFuture<Boolean> stopAcknowledgement;
        private QuestLocationManifest acceptedManifest;
        private QuestLocationManifest envelopeManifest;
        private byte[] latestCanonical;
        private byte[] latestCompressed;
        private long latestSequence;
        private String latestStatus;
        private String latestContentDigest;
        private long acknowledgedSequence;
        private String acknowledgedStatus;
        private String acknowledgedContentDigest;
        private boolean heartbeatRecoveryPending;
        /** Incremented when a superseded session is replaced; a fence wait belongs to the epoch it started in. */
        private long epoch;
        /** The replacement epoch owes a caller's reload, so its first envelope is the reloading fence. */
        private boolean replacementFenceOwed;
        private int fenceRequests;
        private int resumedReloads;
        private int fencedReloadsApplied;

        private State(MinecraftServer server, QuestAuthorityAttestationClient client,
                      long reloadFenceTimeoutMillis) {
            this.server = server;
            this.client = client;
            this.reloadFenceTimeoutMillis = reloadFenceTimeoutMillis;
        }

        private boolean retryDue() {
            return !stopped && !inFlight && System.nanoTime() - retryAtNanos >= 0L;
        }

        private void openSession() {
            if (stopped || inFlight) return;
            admissionsAllowed = false;
            localFence = true;
            inFlight = true;
            active = client.openSession(server, BOOT_ID).whenComplete((response, failure) -> {
                synchronized (QuestAuthorityAttestationService.class) {
                    if (stopped) return;
                    inFlight = false;
                    active = null;
                    if (failure == null && response.successful()) {
                        try {
                            QuestAuthorityAttestationClient.Session session =
                                    QuestAuthorityAttestationClient.parseSession(response);
                            sessionId = session.sessionId();
                            sequence = 0L;
                            latestCanonical = null;
                            latestCompressed = null;
                            acknowledgedSequence = 0L;
                            if (replacementFenceOwed) {
                                // r3 section 9.2 policy P1: the owed reload keeps the local fence until a re-sent
                                // reloading is acknowledged, now in this epoch; the reload follows, then attested.
                                replacementFenceOwed = false;
                                if (reloadAcknowledgement == null || reloadAcknowledgement.isDone()) {
                                    reloadAcknowledgement = new CompletableFuture<>();
                                }
                                sendNew(QuestAuthorityEvidence.status(sessionId, ++sequence, "reloading"),
                                        "reloading", null);
                                return;
                            }
                            captureAndAttest();
                            return;
                        } catch (RuntimeException malformed) {
                            LOGGER.warn("Quest authority session response was invalid");
                        }
                    }
                    retryAtNanos = System.nanoTime() + RETRY_NANOS;
                }
            });
        }

        private void captureAndAttest() {
            if (stopped || inFlight || sessionId == null) return;
            QuestAuthorityEvidence.Capture capture;
            try {
                capture = QuestAuthorityEvidence.capture(server);
            } catch (RuntimeException failure) {
                sendFailure(failureCode(failure));
                return;
            }
            inFlight = true;
            active = client.fetchLocationManifest(server).whenComplete((manifestResponse, failure) -> {
                synchronized (QuestAuthorityAttestationService.class) {
                    if (stopped) return;
                    inFlight = false;
                    active = null;
                    if ("reloading".equals(latestStatus) && acknowledgedSequence < latestSequence) {
                        submitLatest();
                        return;
                    }
                    if (failure != null || manifestResponse == null) {
                        retryAtNanos = System.nanoTime() + RETRY_NANOS;
                        return;
                    }
                    QuestLocationManifest manifest = null;
                    if (manifestResponse.successful()) {
                        try {
                            manifest = QuestLocationManifest.parse(manifestResponse.body());
                        } catch (RuntimeException invalid) {
                            sendFailure("manifest_unverified");
                            return;
                        }
                    } else if (!isLocationManifestUnpublished(manifestResponse)) {
                        retryAtNanos = System.nanoTime() + RETRY_NANOS;
                        return;
                    }
                    try {
                        byte[] envelope = QuestAuthorityEvidence.attested(sessionId, ++sequence, capture, manifest);
                        sendNew(envelope, "attested", manifest);
                    } catch (RuntimeException invalid) {
                        sendFailure(failureCode(invalid));
                    }
                }
            });
        }

        private CompletableFuture<Boolean> beforeReload() {
            admissionsAllowed = false;
            localFence = true;
            if (reload.permit) {
                reload.permit = false;
                reload.authorized = true;
                return CompletableFuture.completedFuture(true);
            }
            fenceRequests++;
            if (sessionId == null) return CompletableFuture.completedFuture(false);
            if (reloadAcknowledgement == null || reloadAcknowledgement.isDone()) {
                reloadAcknowledgement = new CompletableFuture<>();
                byte[] envelope = QuestAuthorityEvidence.status(sessionId, ++sequence, "reloading");
                sendNew(envelope, "reloading", null);
            }
            CompletableFuture<Boolean> waiting = reloadAcknowledgement;
            long fencedEpoch = epoch;
            CompletableFuture<Boolean> timeout = CompletableFuture.supplyAsync(() -> {
                synchronized (QuestAuthorityAttestationService.class) {
                    if (!waiting.isDone()) {
                        reload.deferred = true;
                        // A fence that timed out in an epoch since superseded is not this epoch's failure.
                        if (fencedEpoch == epoch) reload.fenceFailurePending = true;
                        retryAtNanos = System.nanoTime();
                        return false;
                    }
                    return true;
                }
            }, CompletableFuture.delayedExecutor(reloadFenceTimeoutMillis, TimeUnit.MILLISECONDS));
            return waiting.applyToEither(timeout, value -> value);
        }

        private void afterReload() {
            admissionsAllowed = false;
            acceptedManifest = null;
            if (reload.authorized) {
                reload.authorized = false;
                fencedReloadsApplied++;
                captureAndAttest();
                return;
            }
            // A sync that did not consume an acknowledged fence is contractually unfenced.
            reload.captureAfterAcknowledgement = true;
            sendFailure("unfenced_reload");
        }

        private CompletableFuture<Boolean> stopping() {
            admissionsAllowed = false;
            localFence = true;
            if (sessionId == null) return CompletableFuture.completedFuture(false);
            if (stopAcknowledgement == null || stopAcknowledgement.isDone()) {
                stopAcknowledgement = new CompletableFuture<>();
                sendNew(QuestAuthorityEvidence.status(sessionId, ++sequence, "stopping"), "stopping", null);
            }
            return stopAcknowledgement;
        }

        private void sendFailure(String code) {
            admissionsAllowed = false;
            localFence = true;
            if (sessionId == null) {
                retryAtNanos = System.nanoTime() + RETRY_NANOS;
                return;
            }
            sendNew(QuestAuthorityEvidence.failed(sessionId, ++sequence, code), "failed", null);
        }

        private void sendNew(byte[] canonical, String status, QuestLocationManifest manifest) {
            byte[] compressed = QuestAuthorityAttestationClient.gzip(canonical);
            try {
                QuestAuthorityLimits.requireEnvelopeSize(canonical, compressed);
            } catch (IllegalStateException oversized) {
                if (status.equals("failed")) throw oversized;
                sendFailure("limit_exceeded");
                return;
            }
            latestCanonical = canonical.clone();
            latestCompressed = compressed;
            latestSequence = sequence;
            latestStatus = status;
            latestContentDigest = contentDigest(canonical);
            envelopeManifest = manifest;
            submitLatest();
        }

        private void submitLatest() {
            if (stopped || inFlight || latestCompressed == null) return;
            inFlight = true;
            byte[] exactBytes = latestCompressed.clone();
            long sentSequence = latestSequence;
            active = client.submitCompressed(server, exactBytes).whenComplete((response, failure) -> {
                synchronized (QuestAuthorityAttestationService.class) {
                    if (stopped) return;
                    inFlight = false;
                    active = null;
                    if (sentSequence != latestSequence) {
                        submitLatest();
                        return;
                    }
                    if (failure == null && sessionSuperseded(response)) {
                        recoverSupersededSession();
                    } else if (failure == null && latestAcknowledgement(response)) {
                        acknowledgeLatest();
                    } else {
                        retryAtNanos = System.nanoTime()
                                + (latestStatus.equals("reloading") ? FENCE_RETRY_NANOS : RETRY_NANOS);
                    }
                }
            });
        }

        private void recoverSupersededSession() {
            admissionsAllowed = false;
            localFence = true;
            acceptedManifest = null;
            envelopeManifest = null;
            sessionId = null;
            sequence = 0L;
            latestCanonical = null;
            latestCompressed = null;
            latestSequence = 0L;
            latestStatus = null;
            latestContentDigest = null;
            acknowledgedSequence = 0L;
            acknowledgedStatus = null;
            acknowledgedContentDigest = null;
            // A caller still waiting on the dead epoch's fence keeps waiting: the replacement epoch's fence answers
            // it. A caller whose wait already timed out left the reload deferred, and that is resumed after the
            // replacement fence. Either way the reload is owed, and nothing else of the dead epoch's lifecycle is kept.
            boolean callerWaiting = reloadAcknowledgement != null && !reloadAcknowledgement.isDone();
            epoch++;
            replacementFenceOwed = reload.carryIntoReplacementSession(callerWaiting);
            heartbeatRecoveryPending = false;
            retryAtNanos = Long.MAX_VALUE;
            if (!callerWaiting) reloadAcknowledgement = null;
            if (stopAcknowledgement != null) stopAcknowledgement.complete(false);
            stopAcknowledgement = null;
            openSession();
        }

        private void acknowledgeLatest() {
            boolean replayLatest = heartbeatRecoveryPending;
            heartbeatRecoveryPending = false;
            acknowledgedSequence = latestSequence;
            acknowledgedStatus = latestStatus;
            acknowledgedContentDigest = latestContentDigest;
            retryAtNanos = Long.MAX_VALUE;
            if (latestStatus.equals("attested")) {
                acceptedManifest = envelopeManifest;
                admissionsAllowed = true;
                localFence = false;
            } else if (latestStatus.equals("reloading")) {
                if (reload.deferred && reload.fenceFailurePending) {
                    reload.fenceFailurePending = false;
                    reload.resumeAfterFailure = true;
                    sendNew(QuestAuthorityEvidence.failed(sessionId, ++sequence,
                            "fence_unacknowledged"), "failed", null);
                    replayLatestAfterAcknowledgement(replayLatest);
                    return;
                }
                reload.authorized = true;
                if (reloadAcknowledgement != null) reloadAcknowledgement.complete(true);
                if (reload.deferred) {
                    reload.deferred = false;
                    reload.permit = true;
                    reload.authorized = false;
                    resumedReloads++;
                    var packs = server.getPackRepository().getSelectedPacks().stream().map(pack -> pack.getId()).toList();
                    server.execute(() -> server.reloadResources(packs));
                }
            } else if (latestStatus.equals("failed") && reload.resumeAfterFailure) {
                reload.resumeAfterFailure = false;
                sendNew(QuestAuthorityEvidence.status(sessionId, ++sequence, "reloading"), "reloading", null);
            } else if (latestStatus.equals("stopping")) {
                if (stopAcknowledgement != null) stopAcknowledgement.complete(true);
            }
            if (reload.captureAfterAcknowledgement) {
                reload.captureAfterAcknowledgement = false;
                captureAndAttest();
            }
            // An inconsistent heartbeat can arrive while this acknowledgement is still in flight. Consume that
            // recovery request only after the acknowledged transition above, then replay whichever envelope is now
            // latest. If the transition started another request, leave the replay pending for its completion.
            replayLatestAfterAcknowledgement(replayLatest);
        }

        private void replayLatestAfterAcknowledgement(boolean replayLatest) {
            if (!replayLatest) return;
            if (inFlight) {
                heartbeatRecoveryPending = true;
                retryAtNanos = System.nanoTime();
            } else {
                submitLatest();
            }
        }

        private void retry() {
            retryAtNanos = Long.MAX_VALUE;
            if (sessionId == null) openSession();
            else if (heartbeatRecoveryPending && latestCompressed != null) submitLatest();
            else if (latestCompressed != null && acknowledgedSequence < latestSequence) submitLatest();
            else if (!admissionsAllowed) captureAndAttest();
        }

        private void retryLatestImmediately(Long railsLatestSequence) {
            if (latestCompressed == null) return;
            if (railsLatestSequence == null || railsLatestSequence <= latestSequence) {
                heartbeatRecoveryPending = true;
                retryAtNanos = System.nanoTime();
            } else {
                // Rails is ahead of bytes retained by this process: fail closed and replace the session.
                sessionId = null;
                latestCompressed = null;
                heartbeatRecoveryPending = false;
                admissionsAllowed = false;
                retryAtNanos = System.nanoTime();
            }
        }

        private Optional<Heartbeat> heartbeat() {
            if (sessionId == null || acknowledgedSequence == 0 || acknowledgedStatus == null) return Optional.empty();
            return Optional.of(new Heartbeat(sessionId.toString(), acknowledgedSequence,
                    acknowledgedStatus, acknowledgedContentDigest));
        }

        private void close() {
            stopped = true;
            admissionsAllowed = false;
            if (active != null) active.cancel(false);
            if (reloadAcknowledgement != null) reloadAcknowledgement.complete(false);
            if (stopAcknowledgement != null) stopAcknowledgement.complete(false);
            active = null;
            acceptedManifest = null;
            latestCanonical = null;
            latestCompressed = null;
        }

        private static boolean latestAcknowledgement(QuestAuthorityAttestationClient.Response response) {
            if (!response.successful()) return false;
            try {
                JsonObject body = JsonParser.parseString(new String(response.body(), StandardCharsets.UTF_8))
                        .getAsJsonObject();
                return body.has("latest") && body.get("latest").isJsonPrimitive()
                        && body.get("latest").getAsJsonPrimitive().isBoolean()
                        && body.get("latest").getAsBoolean();
            } catch (RuntimeException malformed) {
                return false;
            }
        }

        private static boolean sessionSuperseded(QuestAuthorityAttestationClient.Response response) {
            if (response == null || response.status() != 409) return false;
            try {
                JsonObject body = JsonParser.parseString(new String(response.body(), StandardCharsets.UTF_8))
                        .getAsJsonObject();
                for (String field : java.util.List.of("error", "code")) {
                    if (body.has(field) && body.get(field).isJsonPrimitive()
                            && "session_superseded".equals(body.get(field).getAsString())) return true;
                }
            } catch (RuntimeException ignored) {
                // A different 409 is a normal retryable refusal, not proof that this epoch is dead.
            }
            return false;
        }

        private static String contentDigest(byte[] envelope) {
            try {
                JsonObject object = QuestAuthorityEvidence.parseForTest(envelope);
                if (!"attested".equals(object.get("status").getAsString())) return null;
                return QuestAuthorityEvidence.contentDigest(object.getAsJsonObject("fingerprint"),
                        object.getAsJsonObject("section_digests"));
            } catch (RuntimeException malformed) {
                return null;
            }
        }

        private static String failureCode(RuntimeException failure) {
            String message = String.valueOf(failure.getMessage());
            if (message.contains("datapack_unenumerable")) return "datapack_unenumerable";
            if (message.contains("mod_file_unhashable")) return "mod_file_unhashable";
            if (message.contains("limit")) return "limit_exceeded";
            return "computation_error";
        }
    }

    /**
     * Reload state belongs to one attestation epoch. When that epoch is superseded only one fact survives it: that a
     * caller's reload is still owed (r3 section 9.2 policy P1). Everything else is discarded.
     */
    static final class ReloadLifecycle {
        boolean deferred;
        boolean fenceFailurePending;
        boolean resumeAfterFailure;
        boolean permit;
        boolean authorized;
        boolean captureAfterAcknowledgement;

        void resetForReplacementSession() {
            deferred = false;
            fenceFailurePending = false;
            resumeAfterFailure = false;
            permit = false;
            authorized = false;
            captureAfterAcknowledgement = false;
        }

        /**
         * Clears the superseded epoch's fence state and reports whether the replacement epoch owes a reload: one
         * deferred after its fence timed out (kept deferred, so it is resumed once the new fence is acknowledged), or
         * one whose caller is still waiting (its wait is answered by the new fence). The old fence failure, the
         * resume-after-failure step, an unconsumed permit and an authorization never cross epochs.
         */
        boolean carryIntoReplacementSession(boolean callerWaiting) {
            boolean deferredReload = deferred;
            resetForReplacementSession();
            deferred = deferredReload;
            return deferredReload || callerWaiting;
        }
    }

    static boolean isLocationManifestUnpublished(QuestAuthorityAttestationClient.Response response) {
        return response != null && response.failure() == null && response.status() == 404
                && Arrays.equals(LOCATION_MANIFEST_UNPUBLISHED, response.body());
    }
}
