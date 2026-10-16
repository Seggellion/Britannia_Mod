package com.seggellion.britannia_mod.network.payload;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import java.util.UUID;

/** Choice is an intent only; the server revalidates it against its installed projection. */
public record ServerboundQuestV2ChoosePayload(UUID runPublicId, String choiceKey) implements CustomPacketPayload {
    public static final Type<ServerboundQuestV2ChoosePayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath("britannia_mod", "quest_v2_choose"));
    public static final StreamCodec<FriendlyByteBuf, ServerboundQuestV2ChoosePayload> STREAM_CODEC = StreamCodec.of(
            (buffer, payload) -> { buffer.writeUUID(payload.runPublicId()); buffer.writeUtf(payload.choiceKey(), 256); },
            buffer -> new ServerboundQuestV2ChoosePayload(buffer.readUUID(), buffer.readUtf(256)));
    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
