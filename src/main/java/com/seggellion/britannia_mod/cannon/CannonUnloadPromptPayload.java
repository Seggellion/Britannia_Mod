package com.seggellion.britannia_mod.cannon;
import java.util.UUID;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
/** Display intent only; existing confirm/cancel packets carry the one-use server token. */
public record CannonUnloadPromptPayload(UUID sessionId) implements CustomPacketPayload {
    public static final ResourceLocation TYPE_ID=ResourceLocation.fromNamespaceAndPath("britannia_mod","cannon_unload_prompt");
    public static final Type<CannonUnloadPromptPayload> TYPE=new Type<>(TYPE_ID);
    public static final StreamCodec<FriendlyByteBuf,CannonUnloadPromptPayload> STREAM_CODEC=StreamCodec.of((b,p)->b.writeUUID(p.sessionId),b->new CannonUnloadPromptPayload(b.readUUID()));
    @Override public Type<? extends CustomPacketPayload> type(){return TYPE;}
}
