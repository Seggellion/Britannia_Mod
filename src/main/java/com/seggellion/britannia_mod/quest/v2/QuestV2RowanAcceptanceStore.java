package com.seggellion.britannia_mod.quest.v2;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/** Durable Rowan hooks that have a successful run but have not yet been applied in-game. */
final class QuestV2RowanAcceptanceStore {
    record Pending(UUID playerUuid, UUID runPublicId, QuestV2QueueStore.RowanGiver giver) {
        Pending {
            Objects.requireNonNull(playerUuid, "playerUuid");
            Objects.requireNonNull(runPublicId, "runPublicId");
            Objects.requireNonNull(giver, "giver");
        }
    }

    private static final Set<String> ENTRY_FIELDS = Set.of(
            "player_uuid", "run_public_id", "dimension", "x", "y", "z");

    private final Path file;
    private final QuestV2DurablePaths.Operations pathOperations;
    private final Map<RunKey, Pending> pending = new HashMap<>();

    QuestV2RowanAcceptanceStore(Path directory, boolean createDirectories,
                                QuestV2DurablePaths.Operations pathOperations) throws IOException {
        file = directory.resolve("pending.json");
        this.pathOperations = pathOperations;
        if (QuestV2DurablePaths.prepare(directory, file, createDirectories, pathOperations)) load();
    }

    synchronized void add(UUID playerUuid, UUID runPublicId,
                          QuestV2QueueStore.RowanGiver giver) throws IOException {
        Pending entry = new Pending(playerUuid, runPublicId, giver);
        RunKey key = new RunKey(playerUuid, runPublicId);
        Pending existing = pending.get(key);
        if (entry.equals(existing)) return;
        if (existing != null) throw new IOException("Rowan acceptance changed giver location");
        Map<RunKey, Pending> replacement = new HashMap<>(pending);
        replacement.put(key, entry);
        persist(replacement);
        pending.put(key, entry);
    }

    synchronized Pending find(UUID playerUuid, UUID runPublicId) {
        return pending.get(new RunKey(playerUuid, runPublicId));
    }

    synchronized void complete(UUID playerUuid, UUID runPublicId) throws IOException {
        RunKey key = new RunKey(playerUuid, runPublicId);
        if (!pending.containsKey(key)) return;
        Map<RunKey, Pending> replacement = new HashMap<>(pending);
        replacement.remove(key);
        persist(replacement);
        pending.remove(key);
    }

    synchronized Set<UUID> players() {
        return pending.values().stream().map(Pending::playerUuid)
                .collect(java.util.stream.Collectors.toUnmodifiableSet());
    }

    synchronized boolean hasPending(UUID playerUuid) {
        return pending.values().stream().anyMatch(entry -> entry.playerUuid().equals(playerUuid));
    }

    private void load() throws IOException {
        try {
            JsonElement root = QuestV2StrictJson.read(QuestV2DurablePaths.readAllBytes(file, pathOperations));
            if (!root.isJsonArray()) throw new IOException("v2 Rowan acceptance store is not an array");
            for (JsonElement value : root.getAsJsonArray()) {
                if (!value.isJsonObject()) throw new IOException("v2 Rowan acceptance entry is not an object");
                JsonObject item = value.getAsJsonObject();
                if (!item.keySet().equals(ENTRY_FIELDS)) {
                    throw new IOException("v2 Rowan acceptance entry has unexpected fields");
                }
                UUID playerUuid = QuestV2StrictJson.canonicalUuid(string(item, "player_uuid"));
                UUID runPublicId = QuestV2StrictJson.canonicalUuid(string(item, "run_public_id"));
                Pending entry = new Pending(playerUuid, runPublicId,
                        new QuestV2QueueStore.RowanGiver(string(item, "dimension"),
                                integer(item, "x"), integer(item, "y"), integer(item, "z")));
                if (pending.putIfAbsent(new RunKey(playerUuid, runPublicId), entry) != null) {
                    throw new IOException("duplicate v2 Rowan acceptance entry");
                }
            }
        } catch (IOException failure) {
            throw failure;
        } catch (RuntimeException malformed) {
            throw new IOException("malformed v2 Rowan acceptance store", malformed);
        }
    }

    private static String string(JsonObject item, String field) {
        JsonElement value = item.get(field);
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString()) {
            throw new IllegalArgumentException(field + " is not a string");
        }
        return value.getAsString();
    }

    private static int integer(JsonObject item, String field) {
        JsonElement value = item.get(field);
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()) {
            throw new IllegalArgumentException(field + " is not an integer");
        }
        String lexical = value.getAsString();
        if (!lexical.matches("-?(0|[1-9][0-9]*)")) throw new IllegalArgumentException(field + " is not an integer");
        long parsed = Long.parseLong(lexical);
        if (parsed < Integer.MIN_VALUE || parsed > Integer.MAX_VALUE) {
            throw new IllegalArgumentException(field + " is out of range");
        }
        return (int) parsed;
    }

    private void persist(Map<RunKey, Pending> snapshot) throws IOException {
        JsonArray root = new JsonArray();
        snapshot.values().stream().sorted(java.util.Comparator.comparing(Pending::playerUuid)
                        .thenComparing(Pending::runPublicId)).forEach(entry -> {
            JsonObject item = new JsonObject();
            item.addProperty("player_uuid", entry.playerUuid().toString());
            item.addProperty("run_public_id", entry.runPublicId().toString());
            item.addProperty("dimension", entry.giver().dimension());
            item.addProperty("x", entry.giver().x());
            item.addProperty("y", entry.giver().y());
            item.addProperty("z", entry.giver().z());
            root.add(item);
        });
        QuestV2AtomicFile.replace(file, root.toString().getBytes(StandardCharsets.UTF_8));
    }

    private record RunKey(UUID playerUuid, UUID runPublicId) {}
}
