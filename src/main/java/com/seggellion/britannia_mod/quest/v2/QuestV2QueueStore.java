package com.seggellion.britannia_mod.quest.v2;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/** Atomic durable retry queue. A successful enqueue is on disk before any caller may send. */
public final class QuestV2QueueStore {
    public static final int MAX_PENDING_PER_PLAYER = 64;

    public enum Kind { ACCEPTANCE, COMMAND }
    public record Pending(UUID localId, UUID playerUuid, Kind kind, UUID replayIdentity,
                          byte[] body, int attempts, long nextAttemptEpochMillis) {
        public Pending {
            Objects.requireNonNull(localId); Objects.requireNonNull(playerUuid); Objects.requireNonNull(kind);
            Objects.requireNonNull(replayIdentity); body = body.clone();
        }
        @Override public byte[] body() { return body.clone(); }
        Pending afterFailure(long now) {
            int next = attempts + 1;
            long[] delays = {0, 10_000, 30_000, 60_000, 120_000, 300_000};
            long delay = delays[Math.min(attempts, delays.length - 1)];
            return new Pending(localId, playerUuid, kind, replayIdentity, body, next, now + delay);
        }
    }

    private final Path file;
    private final List<Pending> pending = new ArrayList<>();

    public QuestV2QueueStore(Path directory) throws IOException {
        this(directory, true);
    }

    QuestV2QueueStore(Path directory, boolean createDirectories) throws IOException {
        if (createDirectories) Files.createDirectories(directory);
        this.file = directory.resolve("pending.json");
        load();
    }

    public synchronized boolean enqueue(Pending entry) throws IOException {
        long count = pending.stream().filter(item -> item.playerUuid().equals(entry.playerUuid())).count();
        if (count >= MAX_PENDING_PER_PLAYER) return false;
        if (pending.stream().anyMatch(item -> item.localId().equals(entry.localId()))) return true;
        List<Pending> replacement = new ArrayList<>(pending);
        replacement.add(entry);
        persist(replacement);
        pending.add(entry);
        return true;
    }

    public synchronized boolean canEnqueue(UUID player) {
        return pending.stream().filter(item -> item.playerUuid().equals(player)).count()
                < MAX_PENDING_PER_PLAYER;
    }

    public synchronized List<Pending> due(UUID player, long now) {
        return pending.stream().filter(item -> item.playerUuid().equals(player) && item.nextAttemptEpochMillis() <= now)
                .sorted(Comparator.comparingLong(Pending::nextAttemptEpochMillis)).toList();
    }

    public synchronized List<Pending> all() { return List.copyOf(pending); }

    public synchronized boolean hasPending(UUID player) {
        return pending.stream().anyMatch(item -> item.playerUuid().equals(player));
    }

    public synchronized void retryLater(UUID localId, long now) throws IOException {
        for (int i = 0; i < pending.size(); i++) if (pending.get(i).localId().equals(localId)) {
            Pending retried = pending.get(i).afterFailure(now);
            List<Pending> replacement = new ArrayList<>(pending);
            replacement.set(i, retried);
            persist(replacement);
            pending.set(i, retried);
            return;
        }
    }

    public synchronized boolean retire(UUID localId) throws IOException {
        for (int i = 0; i < pending.size(); i++) if (pending.get(i).localId().equals(localId)) {
            List<Pending> replacement = new ArrayList<>(pending);
            replacement.remove(i);
            persist(replacement);
            pending.remove(i);
            return true;
        }
        return false;
    }

    private void load() throws IOException {
        if (!Files.exists(file)) return;
        JsonElement parsed = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8));
        if (!parsed.isJsonArray()) throw new IOException("v2 queue is not an array");
        for (JsonElement value : parsed.getAsJsonArray()) {
            JsonObject item = value.getAsJsonObject();
            pending.add(new Pending(UUID.fromString(item.get("local_id").getAsString()),
                    UUID.fromString(item.get("player_uuid").getAsString()), Kind.valueOf(item.get("kind").getAsString()),
                    UUID.fromString(item.get("replay_identity").getAsString()),
                    Base64.getDecoder().decode(item.get("body").getAsString()), item.get("attempts").getAsInt(),
                    item.get("next_attempt_at").getAsLong()));
        }
    }

    private void persist(List<Pending> entries) throws IOException {
        JsonArray root = new JsonArray();
        for (Pending entry : entries) {
            JsonObject item = new JsonObject(); item.addProperty("local_id", entry.localId().toString());
            item.addProperty("player_uuid", entry.playerUuid().toString()); item.addProperty("kind", entry.kind().name());
            item.addProperty("replay_identity", entry.replayIdentity().toString());
            item.addProperty("body", Base64.getEncoder().encodeToString(entry.body())); item.addProperty("attempts", entry.attempts());
            item.addProperty("next_attempt_at", entry.nextAttemptEpochMillis()); root.add(item);
        }
        byte[] bytes = root.toString().getBytes(StandardCharsets.UTF_8);
        Path temp = file.resolveSibling(file.getFileName() + ".tmp");
        try (FileChannel channel = FileChannel.open(temp, StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.WRITE)) {
            channel.write(ByteBuffer.wrap(bytes)); channel.force(true);
        }
        try { Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE); }
        catch (AtomicMoveNotSupportedException unsupported) { Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING); }
    }
}
