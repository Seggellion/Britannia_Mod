package com.seggellion.britannia_mod.cannon;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
public record CannonPlacePayload(BlockPos support) implements CustomPacketPayload {
    public static final Type<CannonPlacePayload> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath("britannia_mod","cannon_place"));
    public static final StreamCodec<FriendlyByteBuf,CannonPlacePayload> STREAM_CODEC=StreamCodec.of((b,p)->b.writeBlockPos(p.support),b->new CannonPlacePayload(b.readBlockPos()));
    @Override public Type<? extends CustomPacketPayload> type(){return TYPE;}
}
