package com.seggellion.britannia_mod.network.payload;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.UUID;

/** Client receipt for one correlated terminal notice. */
public record ServerboundQuestV2NoticeAckPayload(UUID runPublicId, long revision,
                                                 String outcome) implements CustomPacketPayload {
    public static final Type<ServerboundQuestV2NoticeAckPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath("britannia_mod", "quest_v2_notice_ack"));
    public static final StreamCodec<FriendlyByteBuf, ServerboundQuestV2NoticeAckPayload> STREAM_CODEC = StreamCodec.of(
            (buffer, payload) -> {
                buffer.writeUUID(payload.runPublicId);
                buffer.writeVarLong(payload.revision);
                buffer.writeUtf(payload.outcome, 16);
            },
            buffer -> new ServerboundQuestV2NoticeAckPayload(buffer.readUUID(), buffer.readVarLong(),
                    buffer.readUtf(16)));

    public ServerboundQuestV2NoticeAckPayload {
        if (runPublicId == null || revision < 0
                || !java.util.Set.of("success", "failure", "abandoned").contains(outcome)) {
            throw new IllegalArgumentException("invalid quest v2 terminal acknowledgement");
        }
    }

    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
