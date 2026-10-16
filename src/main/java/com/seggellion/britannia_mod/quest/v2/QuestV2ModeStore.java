package com.seggellion.britannia_mod.quest.v2;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/** Durable negotiated-mode proof. Legacy players are absent and remain on the v1 journal. */
final class QuestV2ModeStore {
    private final Path file;
    private final Set<UUID> players = new HashSet<>();

    QuestV2ModeStore(Path directory) throws IOException {
        Files.createDirectories(directory);
        file = directory.resolve("players.log");
        if (Files.exists(file)) {
            for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
                if (!line.isBlank()) players.add(UUID.fromString(line));
            }
        }
    }

    synchronized boolean contains(UUID player) {
        return players.contains(player);
    }

    synchronized void activate(UUID player) throws IOException {
        if (players.contains(player)) return;
        byte[] line = (player + "\n").getBytes(StandardCharsets.UTF_8);
        try (FileChannel channel = FileChannel.open(file, StandardOpenOption.CREATE,
                StandardOpenOption.WRITE, StandardOpenOption.APPEND)) {
            channel.write(ByteBuffer.wrap(line));
            channel.force(true);
        }
        players.add(player);
    }
}
