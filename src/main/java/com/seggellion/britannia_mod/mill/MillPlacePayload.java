package com.seggellion.britannia_mod.mill;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record MillPlacePayload(BlockPos support) implements CustomPacketPayload {
    public static final Type<MillPlacePayload> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath("britannia_mod","grain_mill_place"));
    public static final StreamCodec<FriendlyByteBuf,MillPlacePayload> STREAM_CODEC=StreamCodec.of(
            (buffer,payload)->buffer.writeBlockPos(payload.support),buffer->new MillPlacePayload(buffer.readBlockPos()));
    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
