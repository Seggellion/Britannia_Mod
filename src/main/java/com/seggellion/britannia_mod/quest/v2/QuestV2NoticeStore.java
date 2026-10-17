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

/** Append-only local proof that a terminal notice has already crossed to this player. */
final class QuestV2NoticeStore {
    private final Path file;
    private final Set<String> delivered = new HashSet<>();

    QuestV2NoticeStore(Path directory) throws IOException {
        this(directory, true);
    }

    QuestV2NoticeStore(Path directory, boolean createDirectories) throws IOException {
        if (createDirectories) Files.createDirectories(directory); file = directory.resolve("delivered.log");
        if (Files.exists(file)) {
            for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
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
        byte[] line = (key + "\n").getBytes(StandardCharsets.UTF_8);
        try (FileChannel channel = FileChannel.open(file, StandardOpenOption.CREATE, StandardOpenOption.WRITE, StandardOpenOption.APPEND)) {
            QuestV2StrictJson.writeFully(channel, ByteBuffer.wrap(line)); channel.force(true);
        }
        delivered.add(key);
    }

    private static String key(UUID player, UUID run) {
        return player + " " + run;
    }
}
