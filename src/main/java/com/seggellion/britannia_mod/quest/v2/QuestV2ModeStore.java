package com.seggellion.britannia_mod.quest.v2;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/** Durable negotiated-mode proof. Legacy players are absent and remain on the v1 journal. */
final class QuestV2ModeStore {
    private final Path file;
    private final QuestV2AtomicFile.Operations operations;
    private final Set<UUID> players = new HashSet<>();

    QuestV2ModeStore(Path directory) throws IOException {
        this(directory, true);
    }

    QuestV2ModeStore(Path directory, boolean createDirectories) throws IOException {
        this(directory, createDirectories, null);
    }

    QuestV2ModeStore(Path directory, boolean createDirectories, QuestV2AtomicFile.Operations operations) throws IOException {
        this(directory, createDirectories, operations, QuestV2DurablePaths.realOperations());
    }

    QuestV2ModeStore(Path directory, boolean createDirectories, QuestV2AtomicFile.Operations operations,
                     QuestV2DurablePaths.Operations pathOperations) throws IOException {
        file = directory.resolve("players.log");
        this.operations = operations;
        if (QuestV2DurablePaths.prepare(directory, file, createDirectories, pathOperations)) {
            players.addAll(readPlayers(file, pathOperations));
        }
    }

    static Set<UUID> readPlayers(Path directory) throws IOException {
        Path source = directory.resolve("players.log");
        if (!QuestV2DurablePaths.prepare(directory, source, false, QuestV2DurablePaths.realOperations())) {
            return Set.of();
        }
        return readPlayers(source, QuestV2DurablePaths.realOperations());
    }

    private static Set<UUID> readPlayers(Path source, QuestV2DurablePaths.Operations pathOperations)
            throws IOException {
        Set<UUID> result = new HashSet<>();
        for (String line : QuestV2DurablePaths.readAllLines(source, StandardCharsets.UTF_8, pathOperations)) {
            try {
                result.add(QuestV2StrictJson.canonicalUuid(line));
            } catch (IllegalArgumentException malformed) {
                throw new IOException("invalid v2 mode entry", malformed);
            }
        }
        return Set.copyOf(result);
    }

    synchronized boolean contains(UUID player) {
        return players.contains(player);
    }

    synchronized Set<UUID> players() {
        return Set.copyOf(players);
    }

    synchronized void activate(UUID player) throws IOException {
        if (players.contains(player)) return;
        Set<UUID> replacement = new HashSet<>(players);
        replacement.add(player);
        String snapshot = replacement.stream().sorted().map(UUID::toString)
                .collect(java.util.stream.Collectors.joining("\n", "", "\n"));
        byte[] bytes = snapshot.getBytes(StandardCharsets.UTF_8);
        if (operations == null) QuestV2AtomicFile.replace(file, bytes);
        else QuestV2AtomicFile.replace(file, bytes, operations);
        players.add(player);
    }
}
