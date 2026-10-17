package com.seggellion.britannia_mod.quest.v2;

import java.util.UUID;

/** Client holds only interface control metadata, never Rails offer ids or quest text. */
public final class QuestV2ClientOffers {
    public record State(UUID token, int count, boolean submitting) {
        public State(UUID token, int count) { this(token, count, false); }
    }
    private static State state;
    private QuestV2ClientOffers() {}
    public static synchronized void install(UUID token, int count) {
        if (count == 0) {
            if (state != null && state.token().equals(token)) {
                state = null;
                return;
            }
        }
        state = new State(token, count, false);
    }
    public static synchronized boolean beginSubmission(UUID token) {
        if (state == null || !state.token().equals(token) || state.submitting()) return false;
        state = new State(state.token(), state.count(), true);
        return true;
    }
    public static synchronized boolean canAccept() { return state != null && state.count() > 0 && !state.submitting(); }
    public static synchronized State state() { return state; }
    public static synchronized void clear() { state = null; }
}
