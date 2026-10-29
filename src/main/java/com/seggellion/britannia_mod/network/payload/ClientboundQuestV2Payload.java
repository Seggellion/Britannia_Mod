package com.seggellion.britannia_mod.network.payload;

import com.seggellion.britannia_mod.quest.v2.QuestV2ClientJournal;
import com.seggellion.britannia_mod.quest.v2.QuestV2ClientOffers;
import com.mojang.logging.LogUtils;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import org.slf4j.Logger;

/** Bounded frames for a mode marker, redacted journal, or five-field terminal notice. */
public record ClientboundQuestV2Payload(Kind kind, UUID transferId, int chunkIndex,
                                        int chunkCount, byte[] data) implements CustomPacketPayload {
    public static final int MAX_CHUNK_BYTES = 24 * 1024;
    public static final int MAX_CHUNKS = 64;
    public enum Kind { MODE, JOURNAL, TERMINAL_NOTICE, OFFERS }
    public enum ModeState { V2(1), SUSPENDED(2); private final byte wire; ModeState(int wire) { this.wire = (byte) wire; } }
    public record HandleResult(ServerboundQuestV2NoticeAckPayload acknowledgement, boolean offersApplied) {
        private static final HandleResult APPLIED = new HandleResult(null, false);
        private static final HandleResult OFFERS_APPLIED = new HandleResult(null, true);
        private static final HandleResult REJECTED = new HandleResult(null, false);
    }
    public static final Type<ClientboundQuestV2Payload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath("britannia_mod", "quest_v2_journal"));
    public static final StreamCodec<FriendlyByteBuf, ClientboundQuestV2Payload> STREAM_CODEC = StreamCodec.of(
            ClientboundQuestV2Payload::encode, ClientboundQuestV2Payload::decode);
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final Map<Kind, Assembly> ASSEMBLIES = new EnumMap<>(Kind.class);

    public ClientboundQuestV2Payload {
        if (data == null) data = new byte[0];
        data = data.clone();
    }

    @Override public byte[] data() { return data.clone(); }

    public static ClientboundQuestV2Payload mode(ModeState state) {
        return new ClientboundQuestV2Payload(Kind.MODE, UUID.randomUUID(), 0, 1, new byte[]{state.wire});
    }

    public static ClientboundQuestV2Payload mode() { return mode(ModeState.V2); }

    public static ClientboundQuestV2Payload offers(UUID token, int count) {
        if (token == null || count < 0 || count > 25) throw new IllegalArgumentException("invalid offers frame");
        java.nio.ByteBuffer bytes = java.nio.ByteBuffer.allocate(17);
        bytes.putLong(token.getMostSignificantBits()).putLong(token.getLeastSignificantBits()).put((byte) count);
        return new ClientboundQuestV2Payload(Kind.OFFERS, UUID.randomUUID(), 0, 1, bytes.array());
    }

    public static List<ClientboundQuestV2Payload> fragments(Kind kind, byte[] bytes) {
        if (kind == Kind.MODE) throw new IllegalArgumentException("control frame requires factory");
        if (bytes == null) throw new IllegalArgumentException("missing quest v2 payload");
        int count = Math.max(1, (bytes.length + MAX_CHUNK_BYTES - 1) / MAX_CHUNK_BYTES);
        if (count > MAX_CHUNKS) throw new IllegalArgumentException("quest v2 transfer exceeds chunk bound");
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

    /** Compatibility wrapper for non-registered callers that only consume notice acknowledgements. */
    public static synchronized ServerboundQuestV2NoticeAckPayload handle(ClientboundQuestV2Payload payload) {
        return handle(payload, reason -> LOGGER.warn("Quest v2 client frame dropped reason={} kind={}",
                reason, payload == null ? null : payload.kind)).acknowledgement();
    }

    /** Testable warning seam; production dispatch uses {@link #handle(ClientboundQuestV2Payload)}. */
    public static synchronized HandleResult handle(ClientboundQuestV2Payload payload, Consumer<String> warningSink) {
        if (payload == null || !payload.valid()) {
            warningSink.accept("invalid_frame");
            return HandleResult.REJECTED;
        }
        if (payload.kind == Kind.MODE) {
            if (payload.data[0] == ModeState.V2.wire) QuestV2ClientJournal.v2Mode();
            else QuestV2ClientJournal.suspended();
            return HandleResult.APPLIED;
        }
        // Compatibility for in-flight D-0119 count-only frames during the protocol transition.
        if (payload.legacyOffersFrame()) {
            java.nio.ByteBuffer bytes = java.nio.ByteBuffer.wrap(payload.data);
            QuestV2ClientOffers.install(new UUID(bytes.getLong(), bytes.getLong()), Byte.toUnsignedInt(bytes.get()));
            return HandleResult.OFFERS_APPLIED;
        }
        Assembly assembly = ASSEMBLIES.get(payload.kind);
        if (assembly == null || !assembly.transferId.equals(payload.transferId)) {
            if (payload.chunkIndex != 0) {
                warningSink.accept("unknown_transfer");
                return HandleResult.REJECTED;
            }
            assembly = new Assembly(payload.transferId, payload.chunkCount);
            ASSEMBLIES.put(payload.kind, assembly);
        }
        if (assembly.chunkCount != payload.chunkCount) {
            warningSink.accept("inconsistent_transfer");
            return HandleResult.REJECTED;
        }
        if (assembly.has(payload.chunkIndex)) {
            warningSink.accept("duplicate_chunk");
            return HandleResult.REJECTED;
        }
        assembly.put(payload.chunkIndex, payload.data);
        if (!assembly.complete()) return HandleResult.APPLIED;
        ASSEMBLIES.remove(payload.kind);
        byte[] json = assembly.bytes();
        try {
            if (payload.kind == Kind.OFFERS) {
                QuestV2ClientOffers.install(json);
                return HandleResult.OFFERS_APPLIED;
            }
            if (payload.kind == Kind.JOURNAL) {
                QuestV2ClientJournal.install(json);
                return HandleResult.APPLIED;
            }
            QuestV2ClientJournal.TerminalReceipt receipt = QuestV2ClientJournal.terminal(json);
            return new HandleResult(new ServerboundQuestV2NoticeAckPayload(
                    receipt.runPublicId(), receipt.revision(), receipt.outcome()), false);
        } catch (RuntimeException invalid) {
            warningSink.accept("invalid_payload");
            return HandleResult.REJECTED;
        }
    }

    public static synchronized void resetIncompleteTransfers() { ASSEMBLIES.clear(); }

    private boolean valid() {
        if (kind == null || transferId == null || chunkCount < 1 || chunkCount > MAX_CHUNKS
                || chunkIndex < 0 || chunkIndex >= chunkCount || data.length > MAX_CHUNK_BYTES) return false;
        if (kind == Kind.MODE) return chunkCount == 1 && chunkIndex == 0 && data.length == 1
                && (data[0] == ModeState.V2.wire || data[0] == ModeState.SUSPENDED.wire);
        if (legacyOffersFrame()) {
            return Byte.toUnsignedInt(data[16]) <= 25;
        }
        return true;
    }

    private boolean legacyOffersFrame() {
        return kind == Kind.OFFERS && chunkCount == 1 && chunkIndex == 0 && data.length == 17;
    }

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

    private static final class Assembly {
        private final UUID transferId;
        private final int chunkCount;
        private final byte[][] chunks;
        private int received;

        private Assembly(UUID transferId, int chunkCount) {
            this.transferId = transferId;
            this.chunkCount = chunkCount;
            this.chunks = new byte[chunkCount][];
        }

        private void put(int index, byte[] bytes) {
            received++;
            chunks[index] = bytes.clone();
        }

        private boolean has(int index) { return chunks[index] != null; }

        private boolean complete() { return received == chunkCount; }

        private byte[] bytes() {
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            for (byte[] chunk : chunks) output.writeBytes(chunk);
            return output.toByteArray();
        }
    }

    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
