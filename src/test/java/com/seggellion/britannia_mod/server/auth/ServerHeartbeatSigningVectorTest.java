package com.seggellion.britannia_mod.server.auth;

import com.seggellion.britannia_mod.server.health.ServerHeartbeatPayload;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The cross-language heartbeat signing vector. The website pins the same values in
 * {@code test/services/shard_health/signing_vector_test.rb} and publishes them in
 * {@code docs/shard_server_health.md}, so a canonical-string drift on either side fails a test.
 */
class ServerHeartbeatSigningVectorTest {
    static final String SECRET = "test-only-secret-sentinel";
    static final String TIMESTAMP = "1793011200";
    static final String NONCE = "6f1d2c0e-5b8a-4c1e-9f7a-2d3b4c5e6f70";
    static final String BODY = "{\"player_count\":0,\"max_players\":20,\"version\":\"0.1.8c\",\"build\":\"0123456789ab\","
        + "\"minecraft_version\":\"1.21.1\",\"neoforge_version\":\"21.1.72\",\"uptime_seconds\":5412}";
    static final String SIGNATURE = "e115996b69c5b59f00b9964e11303e70eb7894df2f631462937216b58b2d724d";

    @Test
    void theSharedSignerProducesTheWebsitesDocumentedSignature() {
        RequestSignature signature = RequestSignature.computeForTesting(SECRET, "POST", "/api/server_heartbeat",
            TIMESTAMP, NONCE, BODY.getBytes(StandardCharsets.UTF_8));

        assertEquals(SIGNATURE, signature.signature());
    }

    @Test
    void thePayloadEncoderProducesTheVectorBodyBytes() {
        byte[] encoded = ServerHeartbeatPayload.encode(
            new ServerHeartbeatPayload.RuntimeIdentity("0.1.8c", "0123456789ab", "1.21.1", "21.1.72"),
            new ServerHeartbeatPayload.Sample(0, 20, 5412));

        assertEquals(BODY, new String(encoded, StandardCharsets.UTF_8));
    }
}
