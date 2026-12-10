package com.seggellion.britannia_mod.palm;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.seggellion.britannia_mod.server.auth.RailsRequestAuthenticator;
import com.seggellion.britannia_mod.server.auth.ServerAuthRegistry;
import com.seggellion.britannia_mod.server.http.BoundedHttp;
import com.seggellion.britannia_mod.server.http.RailsApiUrlResolver.Endpoint;
import com.seggellion.britannia_mod.server.http.ServerHttpExecutor;
import net.minecraft.server.level.ServerLevel;

import java.io.IOException;
import java.net.HttpURLConnection;
import java.nio.charset.StandardCharsets;
import java.util.Map;

final class PalmEstablishmentRewards {
    private PalmEstablishmentRewards() {}

    static void tick(ServerLevel level, PalmWorld world) {
        var award = world.beginEstablishmentDelivery(level.getGameTime());
        if (award == null) return;
        var server = level.getServer();
        var credentials = ServerAuthRegistry.credentials(server).orElse(null);
        if (credentials == null) {
            world.finishEstablishmentDelivery(award, level.getGameTime(), false);
            return;
        }

        var savedPath = PalmWorld.savedPath(level);
        ServerHttpExecutor.submit(server, () -> {
            // Do not send an award that would vanish if the server stopped before its next save.
            if (!PalmWorld.establishmentOnDisk(savedPath, award)) return false;
            var uri = credentials.apiUrls().resolvePath(Endpoint.SHARD_USER_TREE_ESTABLISHMENT,
                    Map.of("user_id", award.planter().toString()));
            var payload = new JsonObject();
            payload.addProperty("shard", credentials.shardName());
            payload.addProperty("planting_uuid", award.planting().toString());
            var body = payload.toString().getBytes(StandardCharsets.UTF_8);

            HttpURLConnection connection = null;
            try {
                connection = (HttpURLConnection) uri.toURL().openConnection();
                BoundedHttp.configure(connection);
                connection.setRequestMethod("POST");
                connection.setRequestProperty("Content-Type", "application/json");
                if (!RailsRequestAuthenticator.apply(connection, credentials, body)) return false;
                connection.setDoOutput(true);
                // Prevent HttpURLConnection from silently resending the same signed nonce.
                connection.setFixedLengthStreamingMode(body.length);
                try (var output = connection.getOutputStream()) {
                    output.write(body);
                }
                if (connection.getResponseCode() != HttpURLConnection.HTTP_OK) return false;
                try (var input = connection.getInputStream()) {
                    var receipt = JsonParser.parseString(BoundedHttp.readUtf8(input, 16 * 1024)).getAsJsonObject();
                    return receipt.get("success").getAsBoolean()
                            && receipt.get("planting_uuid").getAsString().equals(award.planting().toString())
                            && receipt.get("planter_uuid").getAsString().equals(award.planter().toString())
                            && !receipt.get("receipt_id").getAsString().isBlank();
                }
            } catch (IOException | RuntimeException retryable) {
                return false;
            } finally {
                if (connection != null) connection.disconnect();
            }
        }).whenComplete((acknowledged, failure) -> server.execute(() ->
                world.finishEstablishmentDelivery(award, level.getGameTime(),
                        failure == null && Boolean.TRUE.equals(acknowledged))));
    }
}
