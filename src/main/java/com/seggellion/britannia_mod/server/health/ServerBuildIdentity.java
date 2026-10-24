package com.seggellion.britannia_mod.server.health;

import java.io.IOException;
import java.io.InputStream;
import java.util.Locale;
import java.util.Optional;
import java.util.Properties;
import java.util.regex.Pattern;

/**
 * The deployment build identity reported in the heartbeat's {@code build} field: the first 12 hex
 * characters of the commit the running jar was built from.
 *
 * <p>Read from {@code /britannia_mod_build.properties}, which the {@code generateBuildInfo} Gradle
 * task writes into every jar and {@code verifyDeployableJar} requires on every release artifact.
 * Nothing is inferred from a branch name or the mod version. When the metadata is missing,
 * unreadable or says {@code unknown}, the field is omitted so the overview shows "Not reported"
 * rather than a guess. A jar built from a dirty tree (only possible with {@code -PallowDirty},
 * never a release) is reported as {@code <sha12>-dirty}, so it can never pass for the commit.
 */
public final class ServerBuildIdentity {
    static final String BUILD_INFO_RESOURCE = "/britannia_mod_build.properties";
    private static final Pattern FULL_SHA = Pattern.compile("[0-9a-f]{40}");

    private ServerBuildIdentity() {
    }

    public static Optional<String> fromClasspath() {
        try (InputStream in = ServerBuildIdentity.class.getResourceAsStream(BUILD_INFO_RESOURCE)) {
            if (in == null) return Optional.empty();
            Properties properties = new Properties();
            properties.load(in);
            return fromProperties(properties);
        } catch (IOException | IllegalArgumentException unreadable) {
            return Optional.empty();
        }
    }

    static Optional<String> fromProperties(Properties properties) {
        String head = properties.getProperty("git.head", "").trim().toLowerCase(Locale.ROOT);
        if (!FULL_SHA.matcher(head).matches()) return Optional.empty();
        String shortSha = head.substring(0, 12);
        boolean dirty = "true".equalsIgnoreCase(properties.getProperty("git.dirty", "").trim());
        return Optional.of(dirty ? shortSha + "-dirty" : shortSha);
    }
}
