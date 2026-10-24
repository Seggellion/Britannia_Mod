package com.seggellion.britannia_mod.server.health;

import org.junit.jupiter.api.Test;

import java.util.Optional;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ServerBuildIdentityTest {
    private static final String HEAD = "acceb8bce5f52fdaaf99d8ee124e3227c130a038";

    @Test
    void reportsTheFirstTwelveHexOfACleanBuildsCommit() {
        assertEquals(Optional.of("acceb8bce5f5"), ServerBuildIdentity.fromProperties(props(HEAD, "false")));
    }

    @Test
    void marksADirtyDevelopmentBuildSoItCannotPassForTheCommit() {
        assertEquals(Optional.of("acceb8bce5f5-dirty"), ServerBuildIdentity.fromProperties(props(HEAD, "true")));
    }

    @Test
    void omitsTheBuildWhenProvenanceIsMissingUnknownOrMalformed() {
        assertEquals(Optional.empty(), ServerBuildIdentity.fromProperties(new Properties()));
        assertEquals(Optional.empty(), ServerBuildIdentity.fromProperties(props("unknown", "false")));
        assertEquals(Optional.empty(), ServerBuildIdentity.fromProperties(props("acceb8bc", "false")));
        assertEquals(Optional.empty(), ServerBuildIdentity.fromProperties(props("patch-19", "false")));
    }

    @Test
    void normalisesCase() {
        assertEquals(Optional.of("acceb8bce5f5"), ServerBuildIdentity.fromProperties(props(HEAD.toUpperCase(), "false")));
    }

    private static Properties props(String head, String dirty) {
        Properties properties = new Properties();
        properties.setProperty("git.head", head);
        properties.setProperty("git.dirty", dirty);
        return properties;
    }
}
