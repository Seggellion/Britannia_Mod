package com.seggellion.britannia_mod.quest.v2;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Client-side structural view. UNKNOWN is represented by {@code null}; only complete payloads install. */
public final class QuestV2ClientJournal {
    private static List<JsonObject> runs;
    private static String lastOutcome;
    private QuestV2ClientJournal() {}

    public static synchronized void install(String json) {
        JsonObject root = JsonParser.parseString(json).getAsJsonObject();
        if (root.get("contract_version").getAsInt() != 2) return;
        List<JsonObject> replacement = new ArrayList<>();
        for (JsonElement run : root.getAsJsonArray("runs")) replacement.add(run.getAsJsonObject().deepCopy());
        runs = List.copyOf(replacement);
    }

    public static synchronized void terminal(String json) {
        JsonObject root = JsonParser.parseString(json).getAsJsonObject();
        JsonObject run = root.getAsJsonObject("run");
        UUID id = UUID.fromString(run.get("public_id").getAsString());
        if (runs != null) runs = runs.stream()
                .filter(entry -> !UUID.fromString(entry.getAsJsonObject("run").get("public_id").getAsString()).equals(id))
                .toList();
        lastOutcome = run.get("outcome").getAsString();
    }

    public static synchronized List<JsonObject> runs() { return runs == null ? null : runs.stream().map(JsonObject::deepCopy).toList(); }
    public static synchronized String lastOutcome() { return lastOutcome; }
    public static synchronized void unknown() { runs = null; lastOutcome = null; }
}
