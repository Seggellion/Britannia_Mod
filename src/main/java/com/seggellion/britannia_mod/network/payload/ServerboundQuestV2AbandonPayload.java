package com.seggellion.britannia_mod.network.payload;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.UUID;

/** A confirmed client intent, including the exact journal revision the player reviewed. */
public record ServerboundQuestV2AbandonPayload(UUID runPublicId, long expectedRevision)
        implements CustomPacketPayload {
    public static final Type<ServerboundQuestV2AbandonPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath("britannia_mod", "quest_v2_abandon"));
    public static final StreamCodec<FriendlyByteBuf, ServerboundQuestV2AbandonPayload> STREAM_CODEC = StreamCodec.of(
            (buffer, payload) -> {
                buffer.writeUUID(payload.runPublicId());
                buffer.writeVarLong(payload.expectedRevision());
            },
            buffer -> new ServerboundQuestV2AbandonPayload(buffer.readUUID(), buffer.readVarLong()));

    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
