package com.seggellion.britannia_mod.cannon;
import java.util.UUID;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
/** Display only; the existing confirm payload still sends just the one-use server session ID. */
public record CannonPromptPayload(UUID sessionId,boolean paid) implements CustomPacketPayload {
    public static final ResourceLocation TYPE_ID=ResourceLocation.fromNamespaceAndPath("britannia_mod","cannon_prompt");
    public static final Type<CannonPromptPayload> TYPE=new Type<>(TYPE_ID);
    public static final StreamCodec<FriendlyByteBuf,CannonPromptPayload> STREAM_CODEC=StreamCodec.of((b,p)->{b.writeUUID(p.sessionId);b.writeBoolean(p.paid);},b->new CannonPromptPayload(b.readUUID(),b.readBoolean()));
    @Override public Type<? extends CustomPacketPayload> type(){return TYPE;}
}
