package com.seggellion.britannia_mod.quest.v2;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Atomic client copy of D-0118's allowlisted offers and D-0119's session token. */
public final class QuestV2ClientOffers {
    public record Offer(UUID questDefinitionPublicId, UUID questVersionPublicId,
                        UUID questPublicationPublicId, String questTitle, String questSummary) {}
    public record State(UUID token, List<Offer> offers, int count, boolean submitting) {
        public State {
            offers = List.copyOf(offers);
            if (count != offers.size() && !offers.isEmpty()) throw new IllegalArgumentException("offer count mismatch");
        }
        public State(UUID token, List<Offer> offers) { this(token, offers, offers.size(), false); }
        public State(UUID token, int count) { this(token, List.of(), count, false); }
    }
    private static State state;
    private QuestV2ClientOffers() {}

    public static synchronized void install(byte[] json) {
        if (json == null || json.length == 0 || json.length > QuestV2Protocol.MAX_BODY_BYTES) {
            throw new IllegalArgumentException("offers body size");
        }
        JsonElement parsed = QuestV2StrictJson.read(json);
        if (!parsed.isJsonObject()) throw new IllegalArgumentException("offers is not an object");
        JsonObject root = parsed.getAsJsonObject();
        if (!root.keySet().equals(Set.of("contract_version", "token", "offers"))
                || QuestV2Protocol.integer(root, "contract_version") != QuestV2Protocol.CONTRACT_VERSION
                || !root.get("offers").isJsonArray()) throw new IllegalArgumentException("offers envelope");
        UUID token = QuestV2StrictJson.canonicalUuid(string(root, "token"));
        if (root.getAsJsonArray("offers").size() > 25) throw new IllegalArgumentException("offer count");
        List<Offer> offers = new ArrayList<>();
        for (JsonElement value : root.getAsJsonArray("offers")) {
            if (!value.isJsonObject()) throw new IllegalArgumentException("offer is not an object");
            JsonObject item = value.getAsJsonObject();
            if (!item.keySet().equals(Set.of("quest_definition_public_id", "quest_version_public_id",
                    "quest_publication_public_id", "quest_title", "quest_summary"))) {
                throw new IllegalArgumentException("offer field set");
            }
            String title = nullable(item, "quest_title");
            String summary = nullable(item, "quest_summary");
            if ((title == null) != (summary == null)) throw new IllegalArgumentException("offer text mismatch");
            bounded(title, QuestV2Models.MAX_FREE_TEXT_BYTES);
            bounded(summary, QuestV2Models.MAX_SUMMARY_BYTES);
            offers.add(new Offer(uuid(item, "quest_definition_public_id"), uuid(item, "quest_version_public_id"),
                    uuid(item, "quest_publication_public_id"), title, summary));
        }
        install(new State(token, offers));
    }

    public static synchronized void install(UUID token, int count) {
        install(new State(token, count));
    }

    private static void install(State replacement) {
        UUID token = replacement.token();
        int count = replacement.count();
        if (count == 0) {
            if (state != null && state.token().equals(token)) {
                state = null;
                return;
            }
        }
        state = replacement;
    }

    public static synchronized boolean beginSubmission(UUID token) {
        if (state == null || !state.token().equals(token) || state.submitting()) return false;
        state = new State(state.token(), state.offers(), state.count(), true);
        return true;
    }
    public static synchronized boolean canAccept() { return state != null && state.count() > 0 && !state.submitting(); }
    public static synchronized State state() { return state; }
    public static synchronized void clear() { state = null; }

    private static UUID uuid(JsonObject object, String field) {
        return QuestV2StrictJson.canonicalUuid(string(object, field));
    }

    private static String string(JsonObject object, String field) {
        JsonElement value = object.get(field);
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString()) {
            throw new IllegalArgumentException(field);
        }
        return value.getAsString();
    }

    private static String nullable(JsonObject object, String field) {
        JsonElement value = object.get(field);
        if (value == null) throw new IllegalArgumentException("missing " + field);
        return value.isJsonNull() ? null : string(object, field);
    }

    private static void bounded(String value, int maximum) {
        if (value != null && (value.isEmpty() || value.getBytes(StandardCharsets.UTF_8).length > maximum)) {
            throw new IllegalArgumentException("offer text bound");
        }
    }
}
