package com.seggellion.britannia_mod.network.payload;

import com.seggellion.britannia_mod.quest.v2.QuestV2ClientJournal;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Bounded frames for a mode marker, redacted journal, or five-field terminal notice. */
public record ClientboundQuestV2Payload(Kind kind, UUID transferId, int chunkIndex,
                                        int chunkCount, byte[] data) implements CustomPacketPayload {
    public static final int MAX_CHUNK_BYTES = 24 * 1024;
    public enum Kind { MODE, JOURNAL, TERMINAL_NOTICE }
    public static final Type<ClientboundQuestV2Payload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath("britannia_mod", "quest_v2_journal"));
    public static final StreamCodec<FriendlyByteBuf, ClientboundQuestV2Payload> STREAM_CODEC = StreamCodec.of(
            ClientboundQuestV2Payload::encode, ClientboundQuestV2Payload::decode);
    private static final Map<TransferKey, Assembly> ASSEMBLIES = new HashMap<>();

    public ClientboundQuestV2Payload {
        if (kind == null || transferId == null || chunkCount < 1 || chunkIndex < 0
                || chunkIndex >= chunkCount || data == null || data.length > MAX_CHUNK_BYTES) {
            throw new IllegalArgumentException("invalid quest v2 frame");
        }
        data = data.clone();
    }

    @Override public byte[] data() { return data.clone(); }

    public static ClientboundQuestV2Payload mode() {
        return new ClientboundQuestV2Payload(Kind.MODE, UUID.randomUUID(), 0, 1, new byte[0]);
    }

    public static List<ClientboundQuestV2Payload> fragments(Kind kind, byte[] bytes) {
        if (kind == Kind.MODE) return List.of(mode());
        if (bytes == null) throw new IllegalArgumentException("missing quest v2 payload");
        int count = Math.max(1, (bytes.length + MAX_CHUNK_BYTES - 1) / MAX_CHUNK_BYTES);
        UUID transfer = UUID.randomUUID();
        List<ClientboundQuestV2Payload> result = new ArrayList<>(count);
        for (int index = 0; index < count; index++) {
            int start = index * MAX_CHUNK_BYTES;
            int length = Math.min(MAX_CHUNK_BYTES, bytes.length - start);
            result.add(new ClientboundQuestV2Payload(kind, transfer, index, count,
                    java.util.Arrays.copyOfRange(bytes, start, start + length)));
        }
        return List.copyOf(result);
    }

    /** Applies only complete transfers and returns an acknowledgement for a completed notice. */
    public static synchronized ServerboundQuestV2NoticeAckPayload handle(ClientboundQuestV2Payload payload) {
        if (payload.kind == Kind.MODE) {
            QuestV2ClientJournal.v2Mode();
            return null;
        }
        TransferKey key = new TransferKey(payload.kind, payload.transferId);
        Assembly assembly = ASSEMBLIES.computeIfAbsent(key, ignored -> new Assembly(payload.chunkCount));
        if (assembly.chunkCount != payload.chunkCount) {
            ASSEMBLIES.remove(key);
            return null;
        }
        assembly.put(payload.chunkIndex, payload.data);
        if (!assembly.complete()) return null;
        ASSEMBLIES.remove(key);
        String json = new String(assembly.bytes(), StandardCharsets.UTF_8);
        if (payload.kind == Kind.JOURNAL) {
            QuestV2ClientJournal.install(json);
            return null;
        }
        QuestV2ClientJournal.TerminalReceipt receipt = QuestV2ClientJournal.terminal(json);
        return new ServerboundQuestV2NoticeAckPayload(receipt.runPublicId(), receipt.revision(), receipt.outcome());
    }

    public static synchronized void resetIncompleteTransfers() { ASSEMBLIES.clear(); }

    private static void encode(FriendlyByteBuf buffer, ClientboundQuestV2Payload payload) {
        buffer.writeEnum(payload.kind);
        buffer.writeUUID(payload.transferId);
        buffer.writeVarInt(payload.chunkIndex);
        buffer.writeVarInt(payload.chunkCount);
        buffer.writeByteArray(payload.data);
    }

    private static ClientboundQuestV2Payload decode(FriendlyByteBuf buffer) {
        return new ClientboundQuestV2Payload(buffer.readEnum(Kind.class), buffer.readUUID(),
                buffer.readVarInt(), buffer.readVarInt(), buffer.readByteArray(MAX_CHUNK_BYTES));
    }

    private record TransferKey(Kind kind, UUID transferId) {}

    private static final class Assembly {
        private final int chunkCount;
        private final byte[][] chunks;
        private int received;

        private Assembly(int chunkCount) {
            this.chunkCount = chunkCount;
            this.chunks = new byte[chunkCount][];
        }

        private void put(int index, byte[] bytes) {
            if (chunks[index] == null) received++;
            chunks[index] = bytes.clone();
        }

        private boolean complete() { return received == chunkCount; }

        private byte[] bytes() {
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            for (byte[] chunk : chunks) output.writeBytes(chunk);
            return output.toByteArray();
        }
    }

    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
