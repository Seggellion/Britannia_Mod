package com.seggellion.britannia_mod.network.payload.grabby;

import com.seggellion.britannia_mod.BritanniaMod;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import java.util.Objects;
import java.util.UUID;

/** Appliance dismissal only: no target/authority fields, and no effect on a superseding session. */
public record C2SCancelGrabbyDestructionPayload(UUID sessionId) implements CustomPacketPayload {
    public static final Type<C2SCancelGrabbyDestructionPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(BritanniaMod.MODID, "cancel_grabby_destruction"));
    public static final StreamCodec<FriendlyByteBuf, C2SCancelGrabbyDestructionPayload> STREAM_CODEC =
            StreamCodec.of((b, p) -> b.writeUUID(p.sessionId), b -> new C2SCancelGrabbyDestructionPayload(b.readUUID()));
    public C2SCancelGrabbyDestructionPayload { Objects.requireNonNull(sessionId); }
    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
