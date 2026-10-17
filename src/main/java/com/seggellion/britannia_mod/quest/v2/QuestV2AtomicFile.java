package com.seggellion.britannia_mod.quest.v2;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;

/** Complete, forced, same-directory replacement used by the small proof stores. */
final class QuestV2AtomicFile {
    private QuestV2AtomicFile() {}

    interface DurableChannel extends AutoCloseable {
        int write(ByteBuffer bytes) throws IOException;
        void force() throws IOException;
        @Override void close() throws IOException;
    }

    interface Operations {
        DurableChannel open(Path temporary) throws IOException;
        void move(Path temporary, Path file, boolean atomic) throws IOException;
    }

    private static final Operations FILES = new Operations() {
        @Override public DurableChannel open(Path temporary) throws IOException {
            FileChannel channel = FileChannel.open(temporary, StandardOpenOption.CREATE,
                    StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.WRITE);
            return new DurableChannel() {
                @Override public int write(ByteBuffer bytes) throws IOException { return channel.write(bytes); }
                @Override public void force() throws IOException { channel.force(true); }
                @Override public void close() throws IOException { channel.close(); }
            };
        }

        @Override public void move(Path temporary, Path file, boolean atomic) throws IOException {
            if (atomic) {
                Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } else {
                Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
            }
        }
    };

    static Operations systemOperations() { return FILES; }

    static void replace(Path file, byte[] bytes) throws IOException {
        replace(file, bytes, FILES);
    }

    static void replace(Path file, byte[] bytes, Operations operations) throws IOException {
        Path temporary = file.resolveSibling(file.getFileName() + ".tmp");
        try (DurableChannel channel = operations.open(temporary)) {
            ByteBuffer remaining = ByteBuffer.wrap(bytes);
            while (remaining.hasRemaining()) {
                if (channel.write(remaining) == 0) throw new IOException("durable write made no progress");
            }
            channel.force();
        }
        try {
            operations.move(temporary, file, true);
        } catch (AtomicMoveNotSupportedException unsupported) {
            operations.move(temporary, file, false);
        }
    }
}
