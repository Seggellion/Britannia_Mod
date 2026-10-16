package com.seggellion.britannia_mod.network.payload;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Explicit build compatibility handshake; the shared registrar version is not sufficient. */
public record QuestV2HelloPayload(int protocol) implements CustomPacketPayload {
    public static final int PROTOCOL = 2;
    public static final Type<QuestV2HelloPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath("britannia_mod", "quest_v2_hello"));
    public static final StreamCodec<FriendlyByteBuf, QuestV2HelloPayload> STREAM_CODEC = StreamCodec.of(
            (buffer, payload) -> buffer.writeVarInt(payload.protocol),
            buffer -> new QuestV2HelloPayload(buffer.readVarInt()));

    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
