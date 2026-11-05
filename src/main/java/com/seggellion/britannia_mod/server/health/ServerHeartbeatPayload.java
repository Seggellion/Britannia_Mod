package com.seggellion.britannia_mod.server.health;

import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.seggellion.britannia_mod.quest.authority.QuestAuthorityAttestationService;

import javax.annotation.Nullable;
import java.nio.charset.StandardCharsets;
import java.util.Optional;

/**
 * The heartbeat body, contract v1.1 ({@code docs/server-heartbeat/README.md}; authoritative copy in
 * the website's {@code docs/shard_server_health.md}).
 *
 * <p>Split in two on purpose. {@link RuntimeIdentity} is computed once at start (mod version, build,
 * Minecraft and NeoForge versions). {@link Sample} is captured on the game thread at the tick that
 * fires a report (players, capacity, uptime). {@link #encode} turns both into the exact immutable
 * bytes that are signed and sent, so nothing mutable ever crosses to the HTTP thread.
 *
 * <p>Field mapping across repositories (questv2-m17-213, D-0164). {@code version} is the Britannia mod version,
 * exactly as heartbeat contract v1 defines it, and is not repurposed. The attestation fingerprint (r3 section 6) binds
 * the Minecraft version and the build, and this body carries those same two values, read from the same sources, as
 * {@code minecraft_version} (contract v1.1) and {@code build}. D-0152 item 2's heartbeat drift rule compares exactly
 * those two fields with the fingerprint's {@code minecraft_version} and {@code uc_mod.build}.
 *
 * <p>Every field is optional. A value that would break Rails' bounds is omitted rather than sent:
 * an out-of-contract value would make every report fail with 422, while an omitted one shows
 * "Not reported" and keeps health working.
 */
public final class ServerHeartbeatPayload {
    static final int MAX_COUNT = 1_000_000;
    static final long MAX_UPTIME_SECONDS = 315_360_000L;
    static final int VERSION_MAX_BYTES = 64;
    static final int BUILD_MAX_BYTES = 128;
    static final int RUNTIME_VERSION_MAX_BYTES = 32;

    private ServerHeartbeatPayload() {
    }

    public record RuntimeIdentity(@Nullable String version, @Nullable String build,
                                  @Nullable String minecraftVersion, @Nullable String neoforgeVersion) {
        public RuntimeIdentity {
            version = bounded(version, VERSION_MAX_BYTES);
            build = bounded(build, BUILD_MAX_BYTES);
            minecraftVersion = bounded(minecraftVersion, RUNTIME_VERSION_MAX_BYTES);
            neoforgeVersion = bounded(neoforgeVersion, RUNTIME_VERSION_MAX_BYTES);
        }
    }

    /** Values read on the game thread; a negative number means "not available". */
    public record Sample(int playerCount, int maxPlayers, long uptimeSeconds) {
    }

    public static byte[] encode(RuntimeIdentity identity, Sample sample) {
        return encode(identity, sample, Optional.empty());
    }

    public static byte[] encode(RuntimeIdentity identity, Sample sample,
                                Optional<QuestAuthorityAttestationService.Heartbeat> attestation) {
        JsonObject body = new JsonObject();
        if (inRange(sample.playerCount(), MAX_COUNT)) body.addProperty("player_count", sample.playerCount());
        if (inRange(sample.maxPlayers(), MAX_COUNT)) body.addProperty("max_players", sample.maxPlayers());
        if (identity.version() != null) body.addProperty("version", identity.version());
        if (identity.build() != null) body.addProperty("build", identity.build());
        if (identity.minecraftVersion() != null) body.addProperty("minecraft_version", identity.minecraftVersion());
        if (identity.neoforgeVersion() != null) body.addProperty("neoforge_version", identity.neoforgeVersion());
        if (sample.uptimeSeconds() >= 0) {
            body.addProperty("uptime_seconds", Math.min(sample.uptimeSeconds(), MAX_UPTIME_SECONDS));
        }
        attestation.ifPresent(heartbeat -> {
            body.addProperty("attestation_session_id", heartbeat.sessionId());
            body.addProperty("attestation_sequence", heartbeat.sequence());
            body.addProperty("attestation_status", heartbeat.status());
            if (heartbeat.contentDigest() == null) body.add("attestation_content_digest", JsonNull.INSTANCE);
            else body.addProperty("attestation_content_digest", heartbeat.contentDigest());
        });
        return body.toString().getBytes(StandardCharsets.UTF_8);
    }

    private static boolean inRange(long value, long maximum) {
        return value >= 0 && value <= maximum;
    }

    /** Trimmed, NUL-free, 1..max UTF-8 bytes, or null -- the same rule Rails applies. */
    @Nullable
    static String bounded(@Nullable String value, int maximumBytes) {
        if (value == null) return null;
        String trimmed = value.strip();
        if (trimmed.isEmpty() || trimmed.indexOf('\0') >= 0) return null;
        int bytes = trimmed.getBytes(StandardCharsets.UTF_8).length;
        return bytes <= maximumBytes ? trimmed : null;
    }
}
