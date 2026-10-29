package com.seggellion.britannia_mod.quest.v2;

import com.google.gson.JsonArray;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

final class QuestV2TestJson {
    static final UUID RUN = UUID.fromString("40000000-0000-4000-8000-000000000001");
    static final UUID NODE = UUID.fromString("60000000-0000-4000-8000-000000000001");
    static final String CHOICE = "70000000-0000-4000-8000-000000000001";
    private QuestV2TestJson() {}

    static QuestV2Models.Projection projection(boolean locked) {
        QuestV2Models.Objective objective = new QuestV2Models.Objective(
                UUID.fromString("61000000-0000-4000-8000-000000000001"), 1, 2, false);
        QuestV2Models.ObjectiveGroup group = new QuestV2Models.ObjectiveGroup(
                UUID.fromString("62000000-0000-4000-8000-000000000001"), "all", null, List.of(objective));
        return new QuestV2Models.Projection(RUN, 4, "active", null,
                UUID.fromString("20000000-0000-4000-8000-000000000001"),
                UUID.fromString("30000000-0000-4000-8000-000000000001"),
                UUID.fromString("50000000-0000-4000-8000-000000000001"),
                new QuestV2Models.CurrentPosition(NODE, List.of(group),
                        List.of(new QuestV2Models.Choice(CHOICE, locked))));
    }

    static String journal(String cursor, boolean locked) {
        JsonObject root = new JsonObject(); root.addProperty("contract_version", 2);
        root.add("runs", JsonParserBridge.runs(projection(locked)));
        if (cursor == null) root.add("next_cursor", JsonNull.INSTANCE); else root.addProperty("next_cursor", cursor);
        return root.toString();
    }

    static String emptyJournal() {
        JsonObject root = new JsonObject(); root.addProperty("contract_version", 2);
        root.add("runs", new JsonArray()); root.add("next_cursor", JsonNull.INSTANCE); return root.toString();
    }

    static String requirements(boolean terminal) {
        JsonObject root = new JsonObject(); root.addProperty("contract_version", 2);
        root.addProperty("run_public_id", RUN.toString()); root.addProperty("run_revision", 4);
        root.addProperty("run_status", terminal ? "terminal" : "active");
        if (terminal) root.addProperty("run_outcome", "success"); else root.add("run_outcome", JsonNull.INSTANCE);
        root.addProperty("node_public_id", NODE.toString());
        JsonArray objectives = new JsonArray();
        if (!terminal) {
            JsonObject item = new JsonObject(); item.addProperty("public_id", "61000000-0000-4000-8000-000000000001");
            item.addProperty("objective_type", "deliver"); item.addProperty("reference_type", "item");
            item.addProperty("reference_key", "minecraft:apple"); item.addProperty("quantity", 2);
            item.addProperty("comparator", "exactly"); item.addProperty("progress_policy", "consumption");
            item.addProperty("activation_public_id", "63000000-0000-4000-8000-000000000001");
            item.addProperty("complete", false); item.addProperty("recipient_key", "64000000-0000-4000-8000-000000000001");
            objectives.add(item);
        }
        root.add("objectives", objectives);
        if (terminal) {
            JsonObject notice = new JsonObject(); notice.addProperty("contract_version", 2);
            JsonObject run = new JsonObject(); run.addProperty("public_id", RUN.toString()); run.addProperty("status", "terminal");
            run.addProperty("revision", 4); run.addProperty("outcome", "success"); notice.add("run", run); root.add("terminal_notice", notice);
        } else root.add("terminal_notice", JsonNull.INSTANCE);
        return root.toString();
    }

    static String nonCanonicalTerminalNotice() {
        return """
                {
                  "contract_version" : 2,
                  "run": {
                    "public_id" : "40000000-0000-4000-8000-000000000001",
                    "status": "terminal",
                    "revision" : 4,
                    "outcome" : "\\u0073uccess"
                  }
                }""";
    }

    static String nonCanonicalTerminalRequirements(boolean escapedMemberName) {
        JsonObject root = JsonParser.parseString(requirements(true)).getAsJsonObject();
        root.remove("terminal_notice");
        String envelope = root.toString();
        String memberName = escapedMemberName ? "terminal\\u005fnotice" : "terminal_notice";
        return envelope.substring(0, envelope.length() - 1)
                + ",\"" + memberName + "\":" + nonCanonicalTerminalNotice() + "}";
    }

    static String refusal(String reason, int revision) {
        JsonObject root = new JsonObject(); root.addProperty("contract_version", 2); root.addProperty("run_public_id", RUN.toString());
        root.addProperty("request_uuid", UUID.randomUUID().toString()); root.addProperty("result", "refused");
        root.addProperty("reason", reason); root.addProperty("run_revision", revision); return root.toString();
    }

    static String refusal(String reason, int revision, byte[] requestBody) {
        JsonObject request = request(requestBody);
        JsonObject root = new JsonObject(); root.addProperty("contract_version", 2);
        root.addProperty("run_public_id", request.get("run_public_id").getAsString());
        root.addProperty("request_uuid", request.get("request_uuid").getAsString());
        root.addProperty("result", "refused"); root.addProperty("reason", reason);
        root.addProperty("run_revision", revision); return root.toString();
    }

    static String offers() {
        JsonObject root = new JsonObject(); root.addProperty("contract_version", 2); JsonArray offers = new JsonArray();
        JsonObject offer = new JsonObject(); offer.addProperty("quest_definition_public_id", "20000000-0000-4000-8000-000000000001");
        offer.addProperty("quest_version_public_id", "30000000-0000-4000-8000-000000000001");
        offer.addProperty("quest_publication_public_id", "50000000-0000-4000-8000-000000000001");
        offer.addProperty("quest_title", "The Ferryman's Debt");
        offer.addProperty("quest_summary", "Settle the ferryman's account before the river closes for winter.");
        offers.add(offer); root.add("offers", offers); return root.toString();
    }

    static String applied(byte[] requestBody) {
        JsonObject request = request(requestBody);
        JsonObject root = new JsonObject(); root.addProperty("contract_version", 2);
        root.addProperty("run_public_id", request.get("run_public_id").getAsString());
        root.addProperty("command_replay_identity", request.get("command_replay_identity").getAsString());
        root.addProperty("request_uuid", request.get("request_uuid").getAsString());
        root.addProperty("result", "applied"); root.addProperty("run_revision", 5);
        root.addProperty("replayed", false); return root.toString();
    }

    static String replayed(byte[] requestBody) {
        JsonObject root = JsonParser.parseString(applied(requestBody)).getAsJsonObject();
        root.addProperty("replayed", true);
        root.addProperty("original_request_uuid", request(requestBody).get("request_uuid").getAsString());
        return root.toString();
    }

    static String accepted(byte[] requestBody) {
        JsonObject request = request(requestBody);
        JsonObject root = new JsonObject(); root.addProperty("contract_version", 2);
        root.addProperty("result", "accepted"); root.addProperty("replayed", false);
        root.addProperty("run_public_id", RUN.toString());
        root.addProperty("quest_definition_public_id", request.get("quest_definition_public_id").getAsString());
        root.addProperty("quest_version_public_id", "30000000-0000-4000-8000-000000000001");
        root.addProperty("quest_publication_public_id", "50000000-0000-4000-8000-000000000001");
        root.addProperty("acceptance_replay_identity", request.get("acceptance_replay_identity").getAsString());
        return root.toString();
    }

    private static JsonObject request(byte[] body) {
        return JsonParser.parseString(new String(body, StandardCharsets.UTF_8)).getAsJsonObject();
    }

    private static final class JsonParserBridge {
        static JsonArray runs(QuestV2Models.Projection projection) {
            JsonObject root = com.google.gson.JsonParser.parseString(new String(QuestV2Protocol.clientJournal(List.of(projection)), java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
            return root.getAsJsonArray("runs");
        }
    }
}
