package com.seggellion.britannia_mod.mill;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Intent and a short renewable lease; neither progress nor recipes are client supplied. */
public record MillHoldPayload(BlockPos root,UUID installation,UUID gesture,int sequence,int action) implements CustomPacketPayload {
    public static final int START=0,PULSE=1,RELEASE=2,ABORT=3,LEVER=4;
    public static final Type<MillHoldPayload> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath("britannia_mod","mill_hold"));
    public static final StreamCodec<FriendlyByteBuf,MillHoldPayload> STREAM_CODEC=StreamCodec.of(
        (b,p)->{b.writeBlockPos(p.root);b.writeUUID(p.installation);b.writeUUID(p.gesture);b.writeVarInt(p.sequence);b.writeByte(p.action);},
        b->new MillHoldPayload(b.readBlockPos(),b.readUUID(),b.readUUID(),b.readVarInt(),b.readUnsignedByte()));
    @Override public Type<? extends CustomPacketPayload> type(){return TYPE;}
}
