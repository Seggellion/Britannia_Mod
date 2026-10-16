package com.seggellion.britannia_mod.network.payload;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.UUID;

/** Names only a server-minted offer session and an index within that session. */
public record ServerboundQuestV2AcceptPayload(UUID token, int index) implements CustomPacketPayload {
    public static final Type<ServerboundQuestV2AcceptPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath("britannia_mod", "quest_v2_accept"));
    public static final StreamCodec<FriendlyByteBuf, ServerboundQuestV2AcceptPayload> STREAM_CODEC = StreamCodec.of(
            (buffer, payload) -> { buffer.writeUUID(payload.token); buffer.writeVarInt(payload.index); },
            buffer -> new ServerboundQuestV2AcceptPayload(buffer.readUUID(), buffer.readVarInt()));

    public ServerboundQuestV2AcceptPayload {
        if (token == null || index < 0 || index >= 25) {
            throw new IllegalArgumentException("invalid quest v2 accept intent");
        }
    }

    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
