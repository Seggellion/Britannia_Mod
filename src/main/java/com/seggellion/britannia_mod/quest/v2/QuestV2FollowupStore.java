package com.seggellion.britannia_mod.quest.v2;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Durable post-answer requirements work, independent of the retired write queue entry. */
final class QuestV2FollowupStore {
    record Pending(UUID playerUuid, UUID runPublicId) {}

    private final Path file;
    private final QuestV2DurablePaths.Operations pathOperations;
    private final Set<Pending> pending = new HashSet<>();

    QuestV2FollowupStore(Path directory) throws IOException {
        this(directory, true);
    }

    QuestV2FollowupStore(Path directory, boolean createDirectories) throws IOException {
        this(directory, createDirectories, QuestV2DurablePaths.realOperations());
    }

    QuestV2FollowupStore(Path directory, boolean createDirectories,
                         QuestV2DurablePaths.Operations pathOperations) throws IOException {
        file = directory.resolve("pending.json");
        this.pathOperations = pathOperations;
        if (QuestV2DurablePaths.prepare(directory, file, createDirectories, pathOperations)) load();
    }

    synchronized void add(UUID playerUuid, UUID runPublicId) throws IOException {
        Pending entry = new Pending(playerUuid, runPublicId);
        if (pending.contains(entry)) return;
        Set<Pending> replacement = new HashSet<>(pending);
        replacement.add(entry);
        persist(replacement);
        pending.add(entry);
    }

    synchronized void complete(UUID playerUuid, UUID runPublicId) throws IOException {
        Pending entry = new Pending(playerUuid, runPublicId);
        if (!pending.contains(entry)) return;
        Set<Pending> replacement = new HashSet<>(pending);
        replacement.remove(entry);
        persist(replacement);
        pending.remove(entry);
    }

    synchronized List<UUID> runs(UUID playerUuid) {
        return pending.stream().filter(value -> value.playerUuid().equals(playerUuid))
                .map(Pending::runPublicId).toList();
    }

    synchronized boolean hasPending(UUID playerUuid) {
        return pending.stream().anyMatch(value -> value.playerUuid().equals(playerUuid));
    }

    synchronized Set<UUID> players() {
        return pending.stream().map(Pending::playerUuid).collect(java.util.stream.Collectors.toUnmodifiableSet());
    }

    private void load() throws IOException {
        try {
            JsonElement root = QuestV2StrictJson.read(QuestV2DurablePaths.readAllBytes(file, pathOperations));
            if (!root.isJsonArray()) throw new IOException("v2 follow-up store is not an array");
            for (JsonElement value : root.getAsJsonArray()) {
                if (!value.isJsonObject()) throw new IOException("v2 follow-up entry is not an object");
                JsonObject item = value.getAsJsonObject();
                if (!item.keySet().equals(Set.of("player_uuid", "run_public_id"))) {
                    throw new IOException("v2 follow-up entry has unexpected fields");
                }
                pending.add(new Pending(
                        QuestV2StrictJson.canonicalUuid(string(item, "player_uuid")),
                        QuestV2StrictJson.canonicalUuid(string(item, "run_public_id"))));
            }
        } catch (IOException failure) {
            throw failure;
        } catch (RuntimeException malformed) {
            throw new IOException("malformed v2 follow-up store", malformed);
        }
    }

    private static String string(JsonObject item, String field) {
        JsonElement value = item.get(field);
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString()) {
            throw new IllegalArgumentException(field + " is not a string");
        }
        return value.getAsString();
    }

    private void persist(Set<Pending> snapshot) throws IOException {
        JsonArray root = new JsonArray();
        snapshot.stream().sorted(java.util.Comparator.comparing(Pending::playerUuid)
                        .thenComparing(Pending::runPublicId)).forEach(entry -> {
            JsonObject item = new JsonObject();
            item.addProperty("player_uuid", entry.playerUuid().toString());
            item.addProperty("run_public_id", entry.runPublicId().toString());
            root.add(item);
        });
        byte[] bytes = root.toString().getBytes(StandardCharsets.UTF_8);
        QuestV2AtomicFile.replace(file, bytes);
    }
}
