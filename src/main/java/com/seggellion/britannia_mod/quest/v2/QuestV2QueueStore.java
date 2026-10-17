package com.seggellion.britannia_mod.quest.v2;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/** Atomic durable retry queue. A successful enqueue is on disk before any caller may send. */
public final class QuestV2QueueStore {
    public static final int MAX_PENDING_PER_PLAYER = 64;
    private static final Set<String> ENTRY_FIELDS = Set.of("local_id", "player_uuid", "kind",
            "replay_identity", "body", "attempts", "next_attempt_at");
    private static final Set<String> HELD_ENTRY_FIELDS = Set.of("local_id", "player_uuid", "kind",
            "replay_identity", "body", "attempts", "next_attempt_at", "held");
    private static final Set<String> ACCEPTANCE_FIELDS = Set.of("contract_version", "player_uuid",
            "quest_definition_public_id", "acceptance_replay_identity");
    private static final Set<String> COMMAND_FIELDS = Set.of("contract_version", "run_public_id",
            "command_replay_identity", "request_uuid", "expected_revision", "command");
    private static final Set<String> CHOOSE_FIELDS = Set.of("kind", "choice_key");

    public enum Kind { ACCEPTANCE, COMMAND }
    public record Pending(UUID localId, UUID playerUuid, Kind kind, UUID replayIdentity,
                          byte[] body, int attempts, long nextAttemptEpochMillis, boolean held) {
        public Pending(UUID localId, UUID playerUuid, Kind kind, UUID replayIdentity,
                       byte[] body, int attempts, long nextAttemptEpochMillis) {
            this(localId, playerUuid, kind, replayIdentity, body, attempts, nextAttemptEpochMillis, false);
        }
        public Pending {
            Objects.requireNonNull(localId); Objects.requireNonNull(playerUuid); Objects.requireNonNull(kind);
            Objects.requireNonNull(replayIdentity); body = body.clone();
        }
        @Override public byte[] body() { return body.clone(); }
        Pending afterFailure(long now) {
            int next = attempts == Integer.MAX_VALUE ? Integer.MAX_VALUE : attempts + 1;
            long[] delays = {0, 10_000, 30_000, 60_000, 120_000, 300_000};
            long delay = delays[Math.min(attempts, delays.length - 1)];
            return new Pending(localId, playerUuid, kind, replayIdentity, body, next, now + delay, held);
        }
        Pending heldEntry() {
            return held ? this : new Pending(localId, playerUuid, kind, replayIdentity, body,
                    attempts, nextAttemptEpochMillis, true);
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
        return pending.stream().filter(item -> item.playerUuid().equals(player) && !item.held()
                        && item.nextAttemptEpochMillis() <= now)
                .sorted(Comparator.comparingLong(Pending::nextAttemptEpochMillis)).toList();
    }

    public synchronized List<Pending> all() { return List.copyOf(pending); }

    synchronized Set<UUID> players() {
        return pending.stream().map(Pending::playerUuid).collect(java.util.stream.Collectors.toUnmodifiableSet());
    }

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

    public synchronized void hold(UUID localId) throws IOException {
        for (int i = 0; i < pending.size(); i++) if (pending.get(i).localId().equals(localId)) {
            Pending held = pending.get(i).heldEntry();
            if (held == pending.get(i)) return;
            List<Pending> replacement = new ArrayList<>(pending);
            replacement.set(i, held);
            persist(replacement);
            pending.set(i, held);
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
        List<Pending> loaded = new ArrayList<>();
        Set<UUID> localIds = new HashSet<>();
        Set<UUID> replayIdentities = new HashSet<>();
        Map<UUID, Integer> perPlayer = new HashMap<>();
        try {
            JsonElement parsed = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8));
            if (!parsed.isJsonArray()) throw malformed("root is not an array");
            for (JsonElement value : parsed.getAsJsonArray()) {
                if (!value.isJsonObject()) throw malformed("entry is not an object");
                Pending entry = parseEntry(value.getAsJsonObject());
                if (!localIds.add(entry.localId())) throw malformed("duplicate local_id");
                if (!replayIdentities.add(entry.replayIdentity())) throw malformed("duplicate replay_identity");
                int count = perPlayer.merge(entry.playerUuid(), 1, Integer::sum);
                if (count > MAX_PENDING_PER_PLAYER) throw malformed("player queue exceeds capacity");
                loaded.add(entry);
            }
        } catch (IOException failure) {
            throw failure;
        } catch (RuntimeException failure) {
            throw new IOException("malformed v2 queue", failure);
        }
        pending.addAll(loaded);
    }

    private static Pending parseEntry(JsonObject item) throws IOException {
        if (!item.keySet().equals(ENTRY_FIELDS) && !item.keySet().equals(HELD_ENTRY_FIELDS)) {
            throw malformed("entry field set");
        }
        UUID localId = canonicalUuid(item, "local_id");
        UUID playerUuid = canonicalUuid(item, "player_uuid");
        String kindName = string(item, "kind");
        Kind kind = switch (kindName) {
            case "ACCEPTANCE" -> Kind.ACCEPTANCE;
            case "COMMAND" -> Kind.COMMAND;
            default -> throw malformed("unknown kind");
        };
        UUID replayIdentity = canonicalUuid(item, "replay_identity");
        byte[] body = body(item);
        int attempts = exactInt(item, "attempts");
        long nextAttempt = exactLong(item, "next_attempt_at");
        boolean held = optionalBoolean(item, "held");
        if (attempts < 0) throw malformed("negative attempts");
        if (nextAttempt < 0) throw malformed("negative next_attempt_at");
        validateBody(kind, body, playerUuid, replayIdentity);
        return new Pending(localId, playerUuid, kind, replayIdentity, body, attempts, nextAttempt, held);
    }

    private static byte[] body(JsonObject item) throws IOException {
        String encoded = string(item, "body");
        final byte[] decoded;
        try {
            decoded = Base64.getDecoder().decode(encoded);
        } catch (IllegalArgumentException malformed) {
            throw malformed("body is not standard Base64", malformed);
        }
        if (!Base64.getEncoder().encodeToString(decoded).equals(encoded)) {
            throw malformed("body Base64 is not canonical");
        }
        if (decoded.length > QuestV2Protocol.MAX_BODY_BYTES) throw malformed("body exceeds size limit");
        return decoded;
    }

    private static void validateBody(Kind kind, byte[] body, UUID playerUuid,
                                     UUID replayIdentity) throws IOException {
        final String json;
        try {
            json = StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(body)).toString();
        } catch (CharacterCodingException malformed) {
            throw malformed("body is not UTF-8", malformed);
        }
        final JsonElement parsed;
        try {
            parsed = JsonParser.parseString(json);
        } catch (RuntimeException malformed) {
            throw malformed("body is not JSON", malformed);
        }
        if (!parsed.isJsonObject()) throw malformed("body is not an object");
        JsonObject object = parsed.getAsJsonObject();
        if (kind == Kind.ACCEPTANCE) validateAcceptance(object, playerUuid, replayIdentity);
        else validateCommand(object, replayIdentity);
    }

    private static void validateAcceptance(JsonObject body, UUID playerUuid,
                                           UUID replayIdentity) throws IOException {
        exact(body, ACCEPTANCE_FIELDS, "acceptance body");
        if (exactInt(body, "contract_version") != QuestV2Protocol.CONTRACT_VERSION) {
            throw malformed("acceptance contract_version");
        }
        if (!canonicalUuid(body, "player_uuid").equals(playerUuid)) {
            throw malformed("acceptance player_uuid mismatch");
        }
        canonicalUuid(body, "quest_definition_public_id");
        if (!canonicalUuid(body, "acceptance_replay_identity").equals(replayIdentity)) {
            throw malformed("acceptance replay identity mismatch");
        }
    }

    private static void validateCommand(JsonObject body, UUID replayIdentity) throws IOException {
        exact(body, COMMAND_FIELDS, "command body");
        if (exactInt(body, "contract_version") != QuestV2Protocol.CONTRACT_VERSION) {
            throw malformed("command contract_version");
        }
        canonicalUuid(body, "run_public_id");
        if (!canonicalUuid(body, "command_replay_identity").equals(replayIdentity)) {
            throw malformed("command replay identity mismatch");
        }
        canonicalUuid(body, "request_uuid");
        if (exactLong(body, "expected_revision") < 0) throw malformed("negative expected_revision");
        JsonElement commandValue = body.get("command");
        if (commandValue == null || !commandValue.isJsonObject()) throw malformed("command is not an object");
        JsonObject command = commandValue.getAsJsonObject();
        exact(command, CHOOSE_FIELDS, "choose command");
        if (!"choose".equals(string(command, "kind"))) throw malformed("unsupported command kind");
        String choiceKey = string(command, "choice_key");
        if (choiceKey.isEmpty() || utf8Length(choiceKey) > 256) throw malformed("invalid choice_key");
    }

    private static int utf8Length(String value) throws IOException {
        try {
            return StandardCharsets.UTF_8.newEncoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .encode(java.nio.CharBuffer.wrap(value)).remaining();
        } catch (CharacterCodingException malformed) {
            throw malformed("string is not valid Unicode", malformed);
        }
    }

    private static void exact(JsonObject object, Set<String> fields, String name) throws IOException {
        if (!object.keySet().equals(fields)) throw malformed(name + " field set");
    }

    private static String string(JsonObject object, String field) throws IOException {
        JsonElement value = object.get(field);
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString()) {
            throw malformed(field + " is not a string");
        }
        return value.getAsString();
    }

    private static boolean optionalBoolean(JsonObject object, String field) throws IOException {
        if (!object.has(field)) return false;
        JsonElement value = object.get(field);
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isBoolean()) {
            throw malformed(field + " is not a boolean");
        }
        return value.getAsBoolean();
    }

    private static UUID canonicalUuid(JsonObject object, String field) throws IOException {
        String value = string(object, field);
        final UUID parsed;
        try {
            parsed = UUID.fromString(value);
        } catch (IllegalArgumentException malformed) {
            throw malformed(field + " is not a UUID", malformed);
        }
        if (!parsed.toString().equals(value)) throw malformed(field + " is not canonical");
        return parsed;
    }

    private static int exactInt(JsonObject object, String field) throws IOException {
        long value = exactLong(object, field);
        if (value < Integer.MIN_VALUE || value > Integer.MAX_VALUE) throw malformed(field + " is out of range");
        return (int) value;
    }

    private static long exactLong(JsonObject object, String field) throws IOException {
        JsonElement value = object.get(field);
        if (value == null || !value.isJsonPrimitive()) throw malformed(field + " is not an integer");
        JsonPrimitive primitive = value.getAsJsonPrimitive();
        if (!primitive.isNumber()) throw malformed(field + " is not an integer");
        String lexical = primitive.getAsString();
        if (!lexical.matches("-?(0|[1-9][0-9]*)")) throw malformed(field + " is not an integer");
        try {
            return Long.parseLong(lexical);
        } catch (NumberFormatException malformed) {
            throw malformed(field + " is out of range", malformed);
        }
    }

    private static IOException malformed(String message) {
        return new IOException("malformed v2 queue: " + message);
    }

    private static IOException malformed(String message, Throwable cause) {
        return new IOException("malformed v2 queue: " + message, cause);
    }

    private void persist(List<Pending> entries) throws IOException {
        JsonArray root = new JsonArray();
        for (Pending entry : entries) {
            JsonObject item = new JsonObject(); item.addProperty("local_id", entry.localId().toString());
            item.addProperty("player_uuid", entry.playerUuid().toString()); item.addProperty("kind", entry.kind().name());
            item.addProperty("replay_identity", entry.replayIdentity().toString());
            item.addProperty("body", Base64.getEncoder().encodeToString(entry.body())); item.addProperty("attempts", entry.attempts());
            item.addProperty("next_attempt_at", entry.nextAttemptEpochMillis());
            if (entry.held()) item.addProperty("held", true);
            root.add(item);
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
