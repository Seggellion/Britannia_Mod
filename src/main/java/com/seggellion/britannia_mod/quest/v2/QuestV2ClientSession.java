package com.seggellion.britannia_mod.quest.v2;

import com.seggellion.britannia_mod.network.NetworkHandler;
import com.seggellion.britannia_mod.network.payload.QuestV2HelloPayload;
import com.seggellion.britannia_mod.network.payload.ServerboundQuestV2AcceptPayload;
import com.seggellion.britannia_mod.network.payload.ServerboundQuestV2ChoosePayload;
import com.seggellion.britannia_mod.network.payload.ServerboundQuestV2AbandonPayload;
import com.seggellion.britannia_mod.network.payload.ServerboundQuestV2NoticeAckPayload;

import java.util.UUID;

/** Client-side compatibility latch. No v2 intent leaves the client before a matching hello. */
public final class QuestV2ClientSession {
    private static boolean compatible;
    private QuestV2ClientSession() {}

    public static synchronized QuestV2HelloPayload hello(int serverProtocol) {
        compatible = serverProtocol == QuestV2HelloPayload.PROTOCOL;
        return new QuestV2HelloPayload(QuestV2HelloPayload.PROTOCOL);
    }

    public static synchronized boolean compatible() { return compatible; }

    public static synchronized boolean accept(UUID token, int index) {
        if (!compatible || !QuestV2ClientOffers.beginSubmission(token)) return false;
        NetworkHandler.sendToServer(new ServerboundQuestV2AcceptPayload(token, index));
        return true;
    }

    public static synchronized boolean choose(UUID run, String key) {
        if (!compatible) return false;
        NetworkHandler.sendToServer(new ServerboundQuestV2ChoosePayload(run, key));
        return true;
    }

    public static synchronized boolean abandon(UUID run, long expectedRevision) {
        if (!compatible) return false;
        NetworkHandler.sendToServer(new ServerboundQuestV2AbandonPayload(run, expectedRevision));
        return true;
    }

    public static synchronized boolean acknowledge(ServerboundQuestV2NoticeAckPayload acknowledgement) {
        if (!compatible) return false;
        NetworkHandler.sendToServer(acknowledgement);
        return true;
    }

    public static synchronized void reset() { compatible = false; }
}
