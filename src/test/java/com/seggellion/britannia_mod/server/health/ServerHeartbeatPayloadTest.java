package com.seggellion.britannia_mod.server.health;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.seggellion.britannia_mod.quest.authority.QuestAuthorityAttestationService;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ServerHeartbeatPayloadTest {
    private static final ServerHeartbeatPayload.RuntimeIdentity FULL =
        new ServerHeartbeatPayload.RuntimeIdentity("0.1.8c", "0123456789ab", "1.21.1", "21.1.72");

    @Test
    void encodesTheDocumentedV11BodyByteForByte() {
        byte[] body = ServerHeartbeatPayload.encode(FULL, new ServerHeartbeatPayload.Sample(0, 20, 5412));

        assertEquals("{\"player_count\":0,\"max_players\":20,\"version\":\"0.1.8c\",\"build\":\"0123456789ab\","
            + "\"minecraft_version\":\"1.21.1\",\"neoforge_version\":\"21.1.72\",\"uptime_seconds\":5412}",
            new String(body, StandardCharsets.UTF_8));
    }

    @Test
    void appendsAcknowledgedAttestationWithoutChangingExistingRuntimeAndPlayerFields() {
        var heartbeat = new QuestAuthorityAttestationService.Heartbeat(
            "11111111-2222-4333-8444-555555555555", 7L, "attested", "a".repeat(64));

        JsonObject body = parse(ServerHeartbeatPayload.encode(FULL,
            new ServerHeartbeatPayload.Sample(3, 20, 5412), Optional.of(heartbeat)));

        assertEquals(3, body.get("player_count").getAsInt());
        assertEquals(20, body.get("max_players").getAsInt());
        assertEquals("0.1.8c", body.get("version").getAsString());
        assertEquals("0123456789ab", body.get("build").getAsString());
        assertEquals("1.21.1", body.get("minecraft_version").getAsString());
        assertEquals("21.1.72", body.get("neoforge_version").getAsString());
        assertEquals(5412L, body.get("uptime_seconds").getAsLong());
        assertEquals(heartbeat.sessionId(), body.get("attestation_session_id").getAsString());
        assertEquals(heartbeat.sequence(), body.get("attestation_sequence").getAsLong());
        assertEquals(heartbeat.status(), body.get("attestation_status").getAsString());
        assertEquals(heartbeat.contentDigest(), body.get("attestation_content_digest").getAsString());
    }

    @Test
    void acknowledgedNonContentStatusCarriesAnExplicitNullDigest() {
        var heartbeat = new QuestAuthorityAttestationService.Heartbeat(
            "11111111-2222-4333-8444-555555555555", 8L, "reloading", null);

        JsonObject body = parse(ServerHeartbeatPayload.encode(FULL,
            new ServerHeartbeatPayload.Sample(0, 20, 1), Optional.of(heartbeat)));

        assertTrue(body.has("attestation_content_digest"));
        assertTrue(body.get("attestation_content_digest").isJsonNull());
    }

    @Test
    void zeroPlayersIsSentAsDataWhileUnavailableValuesAreOmittedNotGuessed() {
        ServerHeartbeatPayload.RuntimeIdentity sparse = new ServerHeartbeatPayload.RuntimeIdentity(null, null, null, null);
        JsonObject body = parse(ServerHeartbeatPayload.encode(sparse, new ServerHeartbeatPayload.Sample(0, -1, -1)));

        assertEquals(0, body.get("player_count").getAsInt());
        assertEquals(1, body.size(), "only the measured player count is present: " + body);
    }

    @Test
    void outOfContractValuesAreOmittedSoOneBadFieldCannotFailEveryReport() {
        ServerHeartbeatPayload.RuntimeIdentity oversized = new ServerHeartbeatPayload.RuntimeIdentity(
            "v".repeat(65), "b".repeat(129), "m".repeat(33), "  ");
        JsonObject body = parse(ServerHeartbeatPayload.encode(oversized,
            new ServerHeartbeatPayload.Sample(1_000_001, 2_000_000, 400_000_000L)));

        assertFalse(body.has("version"));
        assertFalse(body.has("build"));
        assertFalse(body.has("minecraft_version"));
        assertFalse(body.has("neoforge_version"));
        assertFalse(body.has("player_count"));
        assertFalse(body.has("max_players"));
        assertEquals(315_360_000L, body.get("uptime_seconds").getAsLong(), "uptime is capped, not dropped");
    }

    @Test
    void boundedTrimsAndAppliesRailsByteLimits() {
        assertEquals("1.21.1", ServerHeartbeatPayload.bounded(" 1.21.1 ", 32));
        assertEquals("é".repeat(16), ServerHeartbeatPayload.bounded("é".repeat(16), 32));
        assertNull(ServerHeartbeatPayload.bounded("é".repeat(17), 32), "34 UTF-8 bytes");
        assertNull(ServerHeartbeatPayload.bounded("bad\0value", 32));
        assertNull(ServerHeartbeatPayload.bounded("", 32));
        assertNull(ServerHeartbeatPayload.bounded(null, 32));
    }

    @Test
    void theBodyNeverCarriesCredentialsOrIdentityOfPlayers() {
        String body = new String(ServerHeartbeatPayload.encode(FULL, new ServerHeartbeatPayload.Sample(3, 20, 60)),
            StandardCharsets.UTF_8);

        assertFalse(body.contains("secret"));
        assertFalse(body.contains("shard"));
        assertTrue(parse(body.getBytes(StandardCharsets.UTF_8)).keySet().stream()
            .allMatch(key -> key.matches("player_count|max_players|version|build|minecraft_version|neoforge_version|uptime_seconds")));
    }

    private static JsonObject parse(byte[] body) {
        return JsonParser.parseString(new String(body, StandardCharsets.UTF_8)).getAsJsonObject();
    }
}
