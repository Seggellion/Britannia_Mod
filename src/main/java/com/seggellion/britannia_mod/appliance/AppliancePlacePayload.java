package com.seggellion.britannia_mod.appliance;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record AppliancePlacePayload(BlockPos support) implements CustomPacketPayload {
    public static final Type<AppliancePlacePayload> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath("britannia_mod","appliance_place"));
    public static final StreamCodec<FriendlyByteBuf,AppliancePlacePayload> STREAM_CODEC=StreamCodec.of((b,p)->b.writeBlockPos(p.support),b->new AppliancePlacePayload(b.readBlockPos()));
    @Override public Type<? extends CustomPacketPayload> type(){return TYPE;}
}
