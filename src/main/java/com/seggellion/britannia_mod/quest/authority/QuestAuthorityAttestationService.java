package com.seggellion.britannia_mod.quest.authority;

import com.mojang.logging.LogUtils;
import com.seggellion.britannia_mod.server.auth.ServerAuthRegistry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/** Server-keyed lifecycle for initial and post-reload authority attestations. */
public final class QuestAuthorityAttestationService {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final long RETRY_NANOS = TimeUnit.SECONDS.toNanos(60);
    private static final Map<MinecraftServer, State> STATES = new HashMap<>();

    private QuestAuthorityAttestationService() {}

    public static synchronized void start(MinecraftServer server) {
        if (STATES.containsKey(server)) return;
        if (ServerAuthRegistry.credentials(server).isEmpty()) {
            LOGGER.info("Quest authority attestation is inert: credentials unavailable");
            return;
        }
        State state = new State(server, new QuestAuthorityAttestationClient());
        STATES.put(server, state);
        state.captureAndSend(false);
    }

    /** GameTest seam: production lifecycle still obtains credentials only from ServerAuthRegistry. */
    public static synchronized void startForGameTesting(MinecraftServer server,
                                                        QuestAuthorityAttestationClient client) {
        stop(server);
        State state = new State(server, Objects.requireNonNull(client));
        STATES.put(server, state);
        state.captureAndSend(false);
    }

    /** Called after a server-wide datapack resync. The post-reload capture never reuses old content. */
    public static synchronized void datapacksReloaded(MinecraftServer server) {
        State state = STATES.get(server);
        if (state != null) state.captureAndSend(true);
    }

    public static synchronized void tick(MinecraftServer server) {
        State state = STATES.get(server);
        if (state != null && state.retryDue()) state.captureAndSend(false);
    }

    public static synchronized void stop(MinecraftServer server) {
        State state = STATES.remove(server);
        if (state != null) state.close();
    }

    /** Server-side detector query. Missing or unacknowledged manifests fail closed. */
    public static synchronized boolean contains(MinecraftServer server, String locationPublicId,
                                                ResourceKey<Level> dimension, Vec3 position) {
        State state = STATES.get(server);
        return state != null && state.acceptedManifest != null
                && state.acceptedManifest.contains(locationPublicId, dimension, position);
    }

    public static synchronized Optional<String> acceptedManifestDigest(MinecraftServer server) {
        State state = STATES.get(server);
        return state == null || state.acceptedManifest == null ? Optional.empty()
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

    private static final class State {
        private final MinecraftServer server;
        private final QuestAuthorityAttestationClient client;
        private final UUID sessionId = UUID.randomUUID();
        private long sequence;
        private long retryAtNanos = Long.MAX_VALUE;
        private boolean stopped;
        private boolean inFlight;
        private boolean pendingReload;
        private CompletableFuture<?> active;
        private QuestLocationManifest acceptedManifest;
        private byte[] retryEnvelope;
        private QuestLocationManifest retryManifest;
        private QuestAuthorityEvidence.Capture retryFenceCapture;

        private State(MinecraftServer server, QuestAuthorityAttestationClient client) {
            this.server = server;
            this.client = client;
        }

        private boolean retryDue() {
            return !stopped && !inFlight && System.nanoTime() - retryAtNanos >= 0L;
        }

        private void captureAndSend(boolean afterReload) {
            if (stopped) return;
            if (inFlight) {
                pendingReload |= afterReload;
                return;
            }
            inFlight = true;
            if (!afterReload && retryEnvelope != null) {
                byte[] sameEnvelope = retryEnvelope.clone();
                QuestLocationManifest sameManifest = retryManifest;
                QuestAuthorityEvidence.Capture fencedCapture = retryFenceCapture;
                active = client.submit(server, sameEnvelope).thenCompose(response -> {
                    if (!response.successful()) return CompletableFuture.completedFuture(response);
                    if (fencedCapture != null) {
                        retryEnvelope = null;
                        retryFenceCapture = null;
                        return fetchAndAttest(fencedCapture);
                    }
                    acceptedManifest = sameManifest;
                    return CompletableFuture.completedFuture(response);
                }).whenComplete((response, failure) -> complete(response, failure));
                return;
            }
            if (afterReload) {
                // A reload supersedes an unacknowledged older content envelope. Its explicit
                // unfenced_reload envelope establishes the only contract-approved continuity.
                retryEnvelope = null;
                retryManifest = null;
                retryFenceCapture = null;
            }
            acceptedManifest = afterReload ? null : acceptedManifest;
            QuestAuthorityEvidence.Capture capture;
            try {
                capture = QuestAuthorityEvidence.capture(server);
            } catch (RuntimeException failure) {
                fail("capture_failed:" + safe(failure.getMessage()));
                return;
            }
            if (afterReload) {
                byte[] fence = QuestAuthorityEvidence.failed(sessionId, ++sequence, capture.fingerprint(),
                        "unfenced_reload");
                retryEnvelope = fence.clone();
                retryManifest = null;
                retryFenceCapture = capture;
                active = client.submit(server, fence).thenCompose(response -> {
                    if (!response.successful()) {
                        return CompletableFuture.completedFuture(response);
                    }
                    retryEnvelope = null;
                    retryFenceCapture = null;
                    return fetchAndAttest(capture);
                }).whenComplete((response, failure) -> complete(response, failure));
            } else {
                active = fetchAndAttest(capture).whenComplete((response, failure) -> complete(response, failure));
            }
        }

        private CompletableFuture<QuestAuthorityAttestationClient.Response> fetchAndAttest(
                QuestAuthorityEvidence.Capture capture) {
            return client.fetchLocationManifest(server).thenCompose(manifestResponse -> {
                if (!manifestResponse.successful()) return CompletableFuture.completedFuture(manifestResponse);
                QuestLocationManifest manifest;
                try {
                    manifest = QuestLocationManifest.parse(manifestResponse.body());
                } catch (RuntimeException invalid) {
                    return CompletableFuture.completedFuture(new QuestAuthorityAttestationClient.Response(
                            0, new byte[0], "invalid_location_manifest"));
                }
                byte[] envelope = QuestAuthorityEvidence.attested(sessionId, ++sequence, capture, manifest);
                retryEnvelope = envelope.clone();
                retryManifest = manifest;
                retryFenceCapture = null;
                return client.submit(server, envelope).thenApply(response -> {
                    if (response.successful()) acceptedManifest = manifest;
                    return response;
                });
            });
        }

        private synchronized void complete(Object value, Throwable failure) {
            synchronized (QuestAuthorityAttestationService.class) {
                if (stopped) return;
                inFlight = false;
                active = null;
                boolean accepted = failure == null
                        && value instanceof QuestAuthorityAttestationClient.Response response
                        && response.successful();
                if (accepted) {
                    retryEnvelope = null;
                    retryManifest = null;
                    retryFenceCapture = null;
                    retryAtNanos = Long.MAX_VALUE;
                    LOGGER.info("Quest authority attestation accepted: session={}, sequence={}, location_manifest={}",
                            sessionId, sequence, acceptedManifest == null ? "not loaded" : acceptedManifest.digest());
                } else {
                    retryAtNanos = System.nanoTime() + RETRY_NANOS;
                    String reason = failure == null && value instanceof QuestAuthorityAttestationClient.Response response
                            ? (response.failure() == null ? "http_" + response.status() : response.failure())
                            : "transport_error";
                    LOGGER.warn("Quest authority attestation failed: {} (retry in 60 s)", reason);
                }
                if (pendingReload) {
                    pendingReload = false;
                    captureAndSend(true);
                }
            }
        }

        private void fail(String reason) {
            inFlight = false;
            active = null;
            retryAtNanos = System.nanoTime() + RETRY_NANOS;
            LOGGER.warn("Quest authority attestation failed: {} (retry in 60 s)", reason);
        }

        private void close() {
            stopped = true;
            inFlight = false;
            if (active != null) active.cancel(false);
            active = null;
            acceptedManifest = null;
            retryEnvelope = null;
            retryManifest = null;
            retryFenceCapture = null;
        }

        private static String safe(String message) {
            if (message == null || message.isBlank()) return "unknown";
            String value = message.replaceAll("[^A-Za-z0-9_.:-]", "_");
            return value.substring(0, Math.min(80, value.length()));
        }
    }
}
