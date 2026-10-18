package com.seggellion.britannia_mod.quest.v2;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/** Local proof that a terminal notice has already crossed to this player. */
final class QuestV2NoticeStore {
    private final Path file;
    private final QuestV2AtomicFile.Operations operations;
    private final Set<String> delivered = new HashSet<>();

    QuestV2NoticeStore(Path directory) throws IOException {
        this(directory, true);
    }

    QuestV2NoticeStore(Path directory, boolean createDirectories) throws IOException {
        this(directory, createDirectories, null);
    }

    QuestV2NoticeStore(Path directory, boolean createDirectories, QuestV2AtomicFile.Operations operations) throws IOException {
        this(directory, createDirectories, operations, QuestV2DurablePaths.realOperations());
    }

    QuestV2NoticeStore(Path directory, boolean createDirectories, QuestV2AtomicFile.Operations operations,
                       QuestV2DurablePaths.Operations pathOperations) throws IOException {
        file = directory.resolve("delivered.log");
        this.operations = operations;
        if (QuestV2DurablePaths.prepare(directory, file, createDirectories, pathOperations)) {
            for (String line : QuestV2DurablePaths.readAllLines(file, StandardCharsets.UTF_8, pathOperations)) {
                String[] fields = line.split(" ", -1);
                if (fields.length != 2) throw new IllegalArgumentException("invalid v2 notice entry");
                QuestV2StrictJson.canonicalUuid(fields[0]);
                QuestV2StrictJson.canonicalUuid(fields[1]);
                delivered.add(line);
            }
        }
    }

    synchronized boolean delivered(UUID player, UUID run) {
        return delivered.contains(key(player, run));
    }

    synchronized Set<UUID> players() {
        return delivered.stream().map(line -> UUID.fromString(line.substring(0, line.indexOf(' '))))
                .collect(java.util.stream.Collectors.toUnmodifiableSet());
    }

    synchronized void markDelivered(UUID player, UUID run) throws IOException {
        String key = key(player, run);
        if (delivered.contains(key)) return;
        Set<String> replacement = new HashSet<>(delivered);
        replacement.add(key);
        String snapshot = replacement.stream().sorted()
                .collect(java.util.stream.Collectors.joining("\n", "", "\n"));
        byte[] bytes = snapshot.getBytes(StandardCharsets.UTF_8);
        if (operations == null) QuestV2AtomicFile.replace(file, bytes);
        else QuestV2AtomicFile.replace(file, bytes, operations);
        delivered.add(key);
    }

    private static String key(UUID player, UUID run) {
        return player + " " + run;
    }
}
