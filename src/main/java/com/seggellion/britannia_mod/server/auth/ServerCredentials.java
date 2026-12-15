package com.seggellion.britannia_mod.server.auth;

import com.seggellion.britannia_mod.server.http.RailsApiUrlResolver;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public final class ServerCredentials {
    public enum Source { ENVIRONMENT, SERVER_FILE }
    public enum MinecraftServerKeyStatus { AVAILABLE, MISSING, INVALID }

    private final String shardName;
    private final String shardSecret;
    private final URI serviceOrigin;
    private final RailsApiUrlResolver apiUrls;
    private final Source source;
    private final boolean integratedServerAllowed;
    private final boolean railsUpdateListenerEnabled;
    private final String fingerprint;
    private final UUID minecraftServerKey;
    private final MinecraftServerKeyStatus minecraftServerKeyStatus;
    private final boolean questV2Enabled;
    private final Set<UUID> questV2Players;
    private final boolean questV1Retired;

    ServerCredentials(String shardName, String shardSecret, URI serviceOrigin, Source source,
                      boolean integratedServerAllowed, boolean railsUpdateListenerEnabled,
                      String configuredMinecraftServerKey) {
        this(shardName, shardSecret, serviceOrigin, source, integratedServerAllowed,
                railsUpdateListenerEnabled, configuredMinecraftServerKey, false, Set.of(), false);
    }

    ServerCredentials(String shardName, String shardSecret, URI serviceOrigin, Source source,
                      boolean integratedServerAllowed, boolean railsUpdateListenerEnabled,
                      String configuredMinecraftServerKey, boolean questV2Enabled,
                      Set<UUID> questV2Players) {
        this(shardName, shardSecret, serviceOrigin, source, integratedServerAllowed,
                railsUpdateListenerEnabled, configuredMinecraftServerKey, questV2Enabled,
                questV2Players, false);
    }

    ServerCredentials(String shardName, String shardSecret, URI serviceOrigin, Source source,
                      boolean integratedServerAllowed, boolean railsUpdateListenerEnabled,
                      String configuredMinecraftServerKey, boolean questV2Enabled,
                      Set<UUID> questV2Players, boolean questV1Retired) {
        this.shardName = Objects.requireNonNull(shardName, "shardName");
        this.shardSecret = Objects.requireNonNull(shardSecret, "shardSecret");
        this.serviceOrigin = Objects.requireNonNull(serviceOrigin, "serviceOrigin");
        this.apiUrls = RailsApiUrlResolver.fromServiceOrigin(serviceOrigin);
        this.source = Objects.requireNonNull(source, "source");
        this.integratedServerAllowed = integratedServerAllowed;
        this.railsUpdateListenerEnabled = railsUpdateListenerEnabled;
        this.fingerprint = fingerprint(shardSecret);
        UUID parsedKey = null;
        MinecraftServerKeyStatus parsedStatus = MinecraftServerKeyStatus.MISSING;
        if (configuredMinecraftServerKey != null && !configuredMinecraftServerKey.isBlank()) {
            try {
                parsedKey = UUID.fromString(configuredMinecraftServerKey.trim());
                parsedStatus = MinecraftServerKeyStatus.AVAILABLE;
            } catch (IllegalArgumentException invalid) {
                parsedStatus = MinecraftServerKeyStatus.INVALID;
            }
        }
        this.minecraftServerKey = parsedKey;
        this.minecraftServerKeyStatus = parsedStatus;
        this.questV2Enabled = questV2Enabled;
        this.questV2Players = Set.copyOf(Objects.requireNonNull(questV2Players, "questV2Players"));
        this.questV1Retired = questV1Retired;
    }

    /**
     * Test-only construction, analogous to {@code ServerCredentialsTestFactory} (which
     * lives in {@code src/test} and is unreachable from GameTests living in
     * {@code src/main}'s {@code gametest} package by this codebase's own convention).
     * Public for the same cross-package-test-access reason
     * {@link com.seggellion.britannia_mod.service.banking.BankingOpenClient}'s own test
     * constructor and functional interfaces were widened.
     */
    public static ServerCredentials forGameTesting(URI serviceOrigin, @javax.annotation.Nullable UUID minecraftServerKey) {
        return forGameTesting(serviceOrigin, minecraftServerKey, "Test Shard");
    }

    /**
     * Test credentials with a caller-chosen shard name.
     *
     * <p>The shard is a parameter so a test can deliberately pick something other than the
     * compiled default. NF-003 survived precisely because tests used the default: a value read
     * from the wrong place is indistinguishable from one read from the right place when the two
     * agree.
     */
    public static ServerCredentials forGameTesting(URI serviceOrigin,
                                                   @javax.annotation.Nullable UUID minecraftServerKey,
                                                   String shardName) {
        return forGameTesting(serviceOrigin, minecraftServerKey, shardName, false, Set.of());
    }

    public static ServerCredentials forGameTesting(URI serviceOrigin,
                                                   @javax.annotation.Nullable UUID minecraftServerKey,
                                                   String shardName, boolean questV2Enabled,
                                                   Set<UUID> questV2Players) {
        return forGameTesting(serviceOrigin, minecraftServerKey, shardName, questV2Enabled,
                questV2Players, false);
    }

    public static ServerCredentials forGameTesting(URI serviceOrigin,
                                                   @javax.annotation.Nullable UUID minecraftServerKey,
                                                   String shardName, boolean questV2Enabled,
                                                   Set<UUID> questV2Players, boolean questV1Retired) {
        return new ServerCredentials(
                shardName, "test-only-secret-sentinel", serviceOrigin, Source.SERVER_FILE, false, false,
                minecraftServerKey == null ? null : minecraftServerKey.toString(), questV2Enabled,
                questV2Players, questV1Retired
        );
    }

    public String shardName() { return shardName; }
    String shardSecret() { return shardSecret; }
    public URI serviceOrigin() { return serviceOrigin; }
    public RailsApiUrlResolver apiUrls() { return apiUrls; }
    public Source source() { return source; }
    public boolean integratedServerAllowed() { return integratedServerAllowed; }
    public boolean railsUpdateListenerEnabled() { return railsUpdateListenerEnabled; }
    public String fingerprint() { return fingerprint; }
    public Optional<UUID> minecraftServerKey() { return Optional.ofNullable(minecraftServerKey); }
    public MinecraftServerKeyStatus minecraftServerKeyStatus() { return minecraftServerKeyStatus; }
    public boolean questV2Enabled() { return questV2Enabled; }
    public Set<UUID> questV2Players() { return questV2Players; }
    public boolean questV1Retired() { return questV1Retired; }
    public String minecraftServerKeyUnavailableCode() {
        return minecraftServerKeyStatus == MinecraftServerKeyStatus.INVALID
            ? "minecraft_server_key_invalid" : "minecraft_server_key_missing";
    }

    @Override
    public String toString() {
        return "ServerCredentials{source=" + source + ", shardName='" + shardName
            + "', fingerprint='" + fingerprint + "'}";
    }

    private static String fingerprint(String secret) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(secret.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest, 0, 4);
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256 is unavailable", impossible);
        }
    }
}
