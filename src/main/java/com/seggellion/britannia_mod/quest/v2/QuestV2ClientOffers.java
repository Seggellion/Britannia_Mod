package com.seggellion.britannia_mod.quest.v2;

import java.util.UUID;

/** Client holds only interface control metadata, never Rails offer ids or quest text. */
public final class QuestV2ClientOffers {
    public record State(UUID token, int count) {}
    private static State state;
    private QuestV2ClientOffers() {}
    public static synchronized void install(UUID token, int count) { state = new State(token, count); }
    public static synchronized State state() { return state; }
    public static synchronized void clear() { state = null; }
}
