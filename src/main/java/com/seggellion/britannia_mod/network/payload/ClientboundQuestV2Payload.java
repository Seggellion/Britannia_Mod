package com.seggellion.britannia_mod.network.payload;

import com.seggellion.britannia_mod.quest.v2.QuestV2ClientJournal;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Carries only an already-redacted projection or the five-field terminal notice. */
public record ClientboundQuestV2Payload(Kind kind, String json) implements CustomPacketPayload {
    public enum Kind { JOURNAL, TERMINAL_NOTICE }
    public static final Type<ClientboundQuestV2Payload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath("britannia_mod", "quest_v2_journal"));
    public static final StreamCodec<FriendlyByteBuf, ClientboundQuestV2Payload> STREAM_CODEC = StreamCodec.of(
            (buffer, payload) -> { buffer.writeEnum(payload.kind()); buffer.writeUtf(payload.json(), 65_536); },
            buffer -> new ClientboundQuestV2Payload(buffer.readEnum(Kind.class), buffer.readUtf(65_536)));

    public static void handle(ClientboundQuestV2Payload payload) {
        if (payload.kind == Kind.JOURNAL) QuestV2ClientJournal.install(payload.json);
        else QuestV2ClientJournal.terminal(payload.json);
    }
    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
