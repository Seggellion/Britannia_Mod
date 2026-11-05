package com.seggellion.britannia_mod.server.health;

import com.mojang.logging.LogUtils;
import com.seggellion.britannia_mod.BritanniaMod;
import com.seggellion.britannia_mod.quest.authority.QuestAuthorityAttestationService;
import com.seggellion.britannia_mod.server.auth.ServerAuthRegistry;
import com.seggellion.britannia_mod.server.auth.ServerCredentials;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.dedicated.DedicatedServer;
import net.neoforged.fml.ModList;
import net.neoforged.fml.loading.FMLLoader;
import org.slf4j.Logger;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.function.LongSupplier;

/**
 * Sends the dedicated server's signed heartbeat to Rails (heartbeat contract v1.1). The website
 * shows a server Online only while these reports keep arriving; it becomes stale three minutes after
 * the last accepted one.
 *
 * <h2>What a report proves</h2>
 * A report is captured on a game tick and sent off-thread. If the game loop stalls, no tick runs, no
 * report is sent and the server goes stale on the website. That is intended: the heartbeat means
 * "the game loop is running and Rails is reachable", not merely "the JVM is alive".
 *
 * <h2>Scheduling</h2>
 * <ul>
 *   <li>The first report goes out on the first tick after {@code ServerStartedEvent}.</li>
 *   <li>Later reports are gated on monotonic elapsed time ({@link System#nanoTime}), never on a tick
 *       count, so a lagging server at 5 TPS still reports every 60 s.</li>
 *   <li>At most one request is ever in flight. Nothing is queued and nothing is retried
 *       immediately: each attempt captures fresh state and is signed afresh (new timestamp, new
 *       nonce).</li>
 *   <li>The next attempt is due 60 s after the previous one started (success, transient failure or
 *       replay), at least 120 s after a 429 (longer if a valid {@code Retry-After} says so), and
 *       300 s after 401, 403, 400, 404, 413 or 422. A small bounded jitter (0-3 s) keeps a fleet of
 *       servers from synchronising.</li>
 * </ul>
 *
 * <h2>Lifecycle</h2>
 * Started from {@code ServerStartedEvent}, ticked from {@code ServerTickEvent.Post}, and stopped
 * from {@code ServerStoppingEvent} before the shared HTTP executor is shut down. Stopping invalidates
 * the instance: a late response is ignored, and nothing is sent on shutdown. Credentials are read
 * once at startup by {@link ServerAuthRegistry}, so a rotated secret needs a restart within Rails'
 * 24-hour rotation grace.
 */
public final class ServerHeartbeatService {
    private static final Logger LOGGER = LogUtils.getLogger();

    static final long INTERVAL_NANOS = TimeUnit.SECONDS.toNanos(60);
    static final long RATE_LIMITED_NANOS = TimeUnit.SECONDS.toNanos(120);
    static final long REJECTED_NANOS = TimeUnit.SECONDS.toNanos(300);
    static final long MAX_JITTER_NANOS = TimeUnit.SECONDS.toNanos(3);

    private static final Map<MinecraftServer, ServerHeartbeatService> ACTIVE = new HashMap<>();
    private static final Map<MinecraftServer, String> INERT_REASONS = new HashMap<>();

    /** Sends one attempt's bytes. Production: {@link ServerHeartbeatClient#send}. */
    @FunctionalInterface
    public interface Sender {
        CompletableFuture<ServerHeartbeatClient.Result> send(byte[] body);
    }

    /** Reads the live values on the game thread. Production: player list and configured capacity. */
    @FunctionalInterface
    public interface SampleSource {
        ServerHeartbeatPayload.Sample capture(long uptimeSeconds);
    }

    /** Production bridge to the current acknowledged authority envelope and its heartbeat recovery hook. */
    public interface AttestationBridge {
        Optional<QuestAuthorityAttestationService.Heartbeat> heartbeat();
        void accepted(boolean consistent, @Nullable Long latestSequence);
    }

    private static final AttestationBridge NO_ATTESTATION = new AttestationBridge() {
        @Override public Optional<QuestAuthorityAttestationService.Heartbeat> heartbeat() { return Optional.empty(); }
        @Override public void accepted(boolean consistent, @Nullable Long latestSequence) {}
    };

    private final String shardLabel;
    private final Sender sender;
    private final LongSupplier nanoClock;
    private final LongSupplier jitterNanos;
    private final SampleSource sampleSource;
    private final ServerHeartbeatPayload.RuntimeIdentity identity;
    private final AttestationBridge attestation;
    private final long startedAtNanos;

    private boolean stopped;
    private boolean inFlight;
    @Nullable private CompletableFuture<ServerHeartbeatClient.Result> inFlightFuture;
    private long nextAttemptAtNanos;
    @Nullable private String lastFailureClass;
    private boolean everAccepted;
    private int attempts;
    @Nullable private ServerHeartbeatClient.Result lastResult;

    ServerHeartbeatService(String shardLabel, Sender sender, LongSupplier nanoClock, LongSupplier jitterNanos,
                           SampleSource sampleSource, ServerHeartbeatPayload.RuntimeIdentity identity) {
        this(shardLabel, sender, nanoClock, jitterNanos, sampleSource, identity, NO_ATTESTATION);
    }

    ServerHeartbeatService(String shardLabel, Sender sender, LongSupplier nanoClock, LongSupplier jitterNanos,
                           SampleSource sampleSource, ServerHeartbeatPayload.RuntimeIdentity identity,
                           AttestationBridge attestation) {
        this.shardLabel = Objects.requireNonNull(shardLabel, "shardLabel");
        this.sender = Objects.requireNonNull(sender, "sender");
        this.nanoClock = Objects.requireNonNull(nanoClock, "nanoClock");
        this.jitterNanos = Objects.requireNonNull(jitterNanos, "jitterNanos");
        this.sampleSource = Objects.requireNonNull(sampleSource, "sampleSource");
        this.identity = Objects.requireNonNull(identity, "identity");
        this.attestation = Objects.requireNonNull(attestation, "attestation");
        this.startedAtNanos = nanoClock.getAsLong();
        this.nextAttemptAtNanos = startedAtNanos; // the first tick after start reports immediately
    }

    // ---- Production lifecycle (server-keyed, like the repository's pollers) ------------------------

    /** Called from {@code ServerStartedEvent}. Inert (one log line) unless fully configured. */
    public static synchronized void start(MinecraftServer server) {
        start(server, server instanceof DedicatedServer, new ServerHeartbeatClient(), ServerAuthRegistry.credentials(server));
    }

    /**
     * GameTest seam. A {@code GameTestServer} is not a {@link DedicatedServer}, and the GameTest
     * session's shared {@link ServerAuthRegistry} must not be overwritten by one test, so the caller
     * supplies the credentials and a client built on them. Production never calls this;
     * {@link #start(MinecraftServer)} keeps both the dedicated-server gate and the registry.
     */
    public static synchronized void startForGameTesting(MinecraftServer server, ServerCredentials credentials) {
        Objects.requireNonNull(credentials, "credentials");
        ServerHeartbeatClient client = new ServerHeartbeatClient(ignored -> Optional.of(credentials),
            com.seggellion.britannia_mod.server.http.ServerHttpExecutor::submit,
            com.seggellion.britannia_mod.server.http.CancellableHttpRequest::new);
        start(server, true, client, Optional.of(credentials));
    }

    /**
     * Builds the production heartbeat sender without registering it in the server lifecycle map.
     * This lets a GameTest prove the attestation bridge without racing the lifecycle GameTest that
     * owns the one shared {@link MinecraftServer}.
     */
    public static ServerHeartbeatService detachedForGameTesting(
            MinecraftServer server, ServerCredentials credentials) {
        Objects.requireNonNull(server, "server");
        Objects.requireNonNull(credentials, "credentials");
        ServerHeartbeatClient client = new ServerHeartbeatClient(ignored -> Optional.of(credentials),
            com.seggellion.britannia_mod.server.http.ServerHttpExecutor::submit,
            com.seggellion.britannia_mod.server.http.CancellableHttpRequest::new);
        return productionService(server, credentials, client);
    }

    private static void start(MinecraftServer server, boolean dedicated, ServerHeartbeatClient client,
                              Optional<ServerCredentials> credentials) {
        Objects.requireNonNull(server, "server");
        if (ACTIVE.containsKey(server)) return;
        String inert = inertReason(dedicated, credentials, server);
        if (inert != null) {
            INERT_REASONS.put(server, inert);
            if (dedicated) {
                LOGGER.warn("UltimaCraft server heartbeat is disabled: {}. The website will show this server as Unknown.", inert);
            } else {
                LOGGER.info("UltimaCraft server heartbeat is disabled: {}", inert);
            }
            return;
        }
        INERT_REASONS.remove(server);
        ServerHeartbeatService service = productionService(server, credentials.orElseThrow(), client);
        ACTIVE.put(server, service);
        LOGGER.info("UltimaCraft server heartbeat started: shard={}, every {} s, build={}",
            service.shardLabel, TimeUnit.NANOSECONDS.toSeconds(INTERVAL_NANOS),
            Objects.requireNonNullElse(service.identity.build(), "not reported"));
    }

    private static ServerHeartbeatService productionService(
            MinecraftServer server, ServerCredentials credentials, ServerHeartbeatClient client) {
        return new ServerHeartbeatService(
            credentials.shardName(), body -> client.send(server, body), System::nanoTime,
            () -> ThreadLocalRandom.current().nextLong(MAX_JITTER_NANOS + 1),
            uptime -> new ServerHeartbeatPayload.Sample(server.getPlayerCount(), server.getMaxPlayers(), uptime),
            runtimeIdentity(), new AttestationBridge() {
                @Override public Optional<QuestAuthorityAttestationService.Heartbeat> heartbeat() {
                    return QuestAuthorityAttestationService.heartbeat(server);
                }

                @Override public void accepted(boolean consistent, @Nullable Long latestSequence) {
                    QuestAuthorityAttestationService.heartbeatResponse(server, consistent, latestSequence);
                }
            });
    }

    @Nullable
    private static String inertReason(boolean dedicated, Optional<ServerCredentials> credentials, MinecraftServer server) {
        if (!dedicated) return "not_a_dedicated_server";
        if (credentials.isEmpty()) return "credentials_unavailable (" + ServerAuthRegistry.unavailableReason(server) + ")";
        if (credentials.get().minecraftServerKey().isEmpty()) return credentials.get().minecraftServerKeyUnavailableCode();
        return null;
    }

    public static synchronized void tick(MinecraftServer server) {
        ServerHeartbeatService service = ACTIVE.get(server);
        if (service != null) service.onTick();
    }

    /** Called from {@code ServerStoppingEvent}, before the shared executor shuts down. Sends nothing. */
    public static synchronized void stop(MinecraftServer server) {
        INERT_REASONS.remove(server);
        ServerHeartbeatService service = ACTIVE.remove(server);
        if (service != null) service.close();
    }

    public static synchronized boolean isActive(MinecraftServer server) {
        return ACTIVE.containsKey(server);
    }

    @Nullable
    public static synchronized ServerHeartbeatService activeForTest(MinecraftServer server) {
        return ACTIVE.get(server);
    }

    /** Why {@link #start} left this server inert, or null when it is active or was never started. */
    @Nullable
    public static synchronized String inertReasonForTest(MinecraftServer server) {
        return INERT_REASONS.get(server);
    }

    /**
     * The runtime identity the heartbeat reports. Its Minecraft version and build come from the same sources the
     * attestation fingerprint reads ({@code FMLLoader.versionInfo().mcVersion()} and
     * {@link ServerBuildIdentity#fromClasspath()}), so the heartbeat's {@code minecraft_version} and {@code build}
     * equal the fingerprint's {@code minecraft_version} and {@code uc_mod.build}. Public for the GameTest that proves it.
     */
    public static ServerHeartbeatPayload.RuntimeIdentity runtimeIdentity() {
        String version = null;
        String minecraft = null;
        String neoforge = null;
        try {
            version = ModList.get().getModContainerById(BritanniaMod.MODID)
                .map(container -> container.getModInfo().getVersion().toString()).orElse(null);
        } catch (RuntimeException unavailable) {
            // Reported as "Not reported" rather than guessed.
        }
        try {
            minecraft = FMLLoader.versionInfo().mcVersion();
            neoforge = FMLLoader.versionInfo().neoForgeVersion();
        } catch (RuntimeException unavailable) {
            // Same: omit rather than invent.
        }
        return new ServerHeartbeatPayload.RuntimeIdentity(version, ServerBuildIdentity.fromClasspath().orElse(null),
            minecraft, neoforge);
    }

    // ---- Instance behaviour --------------------------------------------------------------------------

    /** Game thread. Cheap when nothing is due: one clock read and a comparison. */
    public synchronized void onTick() {
        if (stopped || inFlight) return;
        long now = nanoClock.getAsLong();
        if (now - nextAttemptAtNanos < 0) return;

        long uptimeSeconds = Math.max(0L, TimeUnit.NANOSECONDS.toSeconds(now - startedAtNanos));
        byte[] body = ServerHeartbeatPayload.encode(identity, sampleSource.capture(uptimeSeconds),
            attestation.heartbeat());
        inFlight = true;
        attempts++;
        CompletableFuture<ServerHeartbeatClient.Result> sending;
        try {
            sending = Objects.requireNonNull(sender.send(body), "sender returned null");
        } catch (RuntimeException failed) {
            sending = CompletableFuture.completedFuture(new ServerHeartbeatClient.Transient("send_failed"));
        }
        CompletableFuture<ServerHeartbeatClient.Result> pending = sending;
        inFlightFuture = pending;
        pending.whenComplete((result, failure) -> complete(pending, now,
            failure == null && result != null ? result : new ServerHeartbeatClient.Transient("transport_error")));
    }

    private synchronized void complete(CompletableFuture<ServerHeartbeatClient.Result> attempt, long attemptStartedAtNanos,
                                       ServerHeartbeatClient.Result result) {
        if (stopped || attempt != inFlightFuture) return; // a late answer for a stopped or replaced attempt
        inFlight = false;
        inFlightFuture = null;
        lastResult = result;
        if (result instanceof ServerHeartbeatClient.Accepted accepted) {
            attestation.accepted(accepted.attestationConsistent(), accepted.attestationLatestSequence());
        }
        long delay = delayAfter(result);
        long jitter = Math.max(0L, Math.min(MAX_JITTER_NANOS, jitterNanos.getAsLong()));
        nextAttemptAtNanos = attemptStartedAtNanos + delay + jitter;
        logTransition(result, delay);
    }

    static long delayAfter(ServerHeartbeatClient.Result result) {
        if (result instanceof ServerHeartbeatClient.RateLimited limited) {
            long retryAfter = limited.retryAfterSeconds().isPresent()
                ? TimeUnit.SECONDS.toNanos(limited.retryAfterSeconds().getAsLong()) : 0L;
            return Math.max(RATE_LIMITED_NANOS, retryAfter);
        }
        if (result instanceof ServerHeartbeatClient.Rejected) return REJECTED_NANOS;
        return INTERVAL_NANOS;
    }

    private void logTransition(ServerHeartbeatClient.Result result, long delayNanos) {
        long nextSeconds = TimeUnit.NANOSECONDS.toSeconds(delayNanos);
        if (result instanceof ServerHeartbeatClient.Accepted accepted) {
            if (lastFailureClass != null) {
                LOGGER.info("UltimaCraft server heartbeat recovered after {}: shard={}", lastFailureClass, shardLabel);
            } else if (!everAccepted) {
                LOGGER.info("UltimaCraft server heartbeat accepted: shard={}{}", shardLabel,
                    accepted.superseded() ? " (superseded by a newer report)" : "");
            } else {
                LOGGER.debug("UltimaCraft server heartbeat accepted: shard={} superseded={}", shardLabel, accepted.superseded());
            }
            everAccepted = true;
            lastFailureClass = null;
            return;
        }
        String failureClass = failureClass(result);
        if (failureClass.equals(lastFailureClass)) {
            LOGGER.debug("UltimaCraft server heartbeat still failing: {} next_attempt_in_s={}", failureClass, nextSeconds);
            return;
        }
        lastFailureClass = failureClass;
        LOGGER.warn("UltimaCraft server heartbeat failed: {} shard={} next_attempt_in_s={}{}",
            failureClass, shardLabel, nextSeconds, hint(result));
    }

    static String failureClass(ServerHeartbeatClient.Result result) {
        if (result instanceof ServerHeartbeatClient.Rejected rejected) return rejected.safeCode();
        if (result instanceof ServerHeartbeatClient.RateLimited) return "rate_limited";
        if (result instanceof ServerHeartbeatClient.Replayed) return "signature_replayed";
        if (result instanceof ServerHeartbeatClient.Transient failure) return failure.safeCode();
        return "unknown";
    }

    private static String hint(ServerHeartbeatClient.Result result) {
        if (!(result instanceof ServerHeartbeatClient.Rejected rejected)) return "";
        return switch (rejected.kind()) {
            case AUTHENTICATION -> " -- check shard_name and shard_secret; after a secret rotation, restart within the grace period";
            case SERVER_KEY -> " -- check that minecraft_server_key is this shard's active server key";
            case INVALID_PAYLOAD -> rejected.safeCode().equals("invalid_fields:payload")
                ? " -- the website may predate heartbeat contract v1.1" : "";
            case ENDPOINT_UNAVAILABLE -> " -- the website does not offer /api/server_heartbeat";
        };
    }

    synchronized void close() {
        stopped = true;
        inFlight = false;
        if (inFlightFuture != null) inFlightFuture.cancel(false);
        inFlightFuture = null;
    }

    // ---- Observation for tests -------------------------------------------------------------------------

    public synchronized boolean isStopped() {
        return stopped;
    }

    public synchronized boolean isInFlight() {
        return inFlight;
    }

    public synchronized int attemptsForTest() {
        return attempts;
    }

    @Nullable
    public synchronized ServerHeartbeatClient.Result lastResultForTest() {
        return lastResult;
    }

    /** Nanoseconds until the next attempt is due (negative or zero: due now). */
    public synchronized long nanosUntilNextAttemptForTest() {
        return nextAttemptAtNanos - nanoClock.getAsLong();
    }

    ServerHeartbeatPayload.RuntimeIdentity identityForTest() {
        return identity;
    }
}
