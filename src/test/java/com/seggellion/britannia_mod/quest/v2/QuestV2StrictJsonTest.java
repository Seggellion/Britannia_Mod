package com.seggellion.britannia_mod.quest.v2;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.WritableByteChannel;

import static org.junit.jupiter.api.Assertions.*;

class QuestV2StrictJsonTest {
    @Test
    void writeFullyCompletesOneByteWrites() throws Exception {
        byte[] expected = "complete every partial write".getBytes(java.nio.charset.StandardCharsets.UTF_8);
        java.io.ByteArrayOutputStream output = new java.io.ByteArrayOutputStream();
        WritableByteChannel oneByte = new WritableByteChannel() {
            private boolean open = true;
            @Override public int write(ByteBuffer source) {
                if (!source.hasRemaining()) return 0;
                output.write(source.get());
                return 1;
            }
            @Override public boolean isOpen() { return open; }
            @Override public void close() { open = false; }
        };
        QuestV2StrictJson.writeFully(oneByte, ByteBuffer.wrap(expected));
        assertArrayEquals(expected, output.toByteArray());
    }

    @Test
    void writeFullyFailsIfTheChannelMakesNoProgress() {
        WritableByteChannel stalled = new WritableByteChannel() {
            @Override public int write(ByteBuffer source) { return 0; }
            @Override public boolean isOpen() { return true; }
            @Override public void close() {}
        };
        assertThrows(IOException.class,
                () -> QuestV2StrictJson.writeFully(stalled, ByteBuffer.wrap(new byte[]{1})));
    }
}
