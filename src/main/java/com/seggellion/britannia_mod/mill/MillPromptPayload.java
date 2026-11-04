package com.seggellion.britannia_mod.mill;

import java.util.UUID;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Separate negotiated display channel; existing furniture/appliance warning codecs stay unchanged. */
public record MillPromptPayload(UUID sessionId) implements CustomPacketPayload {
    public static final ResourceLocation TYPE_ID=ResourceLocation.fromNamespaceAndPath("britannia_mod","grain_mill_prompt");
    public static final Type<MillPromptPayload> TYPE=new Type<>(TYPE_ID);
    public static final StreamCodec<FriendlyByteBuf,MillPromptPayload> STREAM_CODEC=StreamCodec.of(
            (buffer,payload)->buffer.writeUUID(payload.sessionId),buffer->new MillPromptPayload(buffer.readUUID()));
    @Override public Type<? extends CustomPacketPayload> type() {return TYPE;}
}
