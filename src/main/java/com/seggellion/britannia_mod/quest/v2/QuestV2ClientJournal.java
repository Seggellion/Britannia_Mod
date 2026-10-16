package com.seggellion.britannia_mod.quest.v2;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Client-side structural view. Cohort mode is independent of whether a complete projection exists. */
public final class QuestV2ClientJournal {
    public enum Mode { UNKNOWN, LEGACY, V2, SUSPENDED }
    public record TerminalReceipt(UUID runPublicId, long revision, String outcome) {}

    private static Mode mode = Mode.UNKNOWN;
    private static List<JsonObject> runs;
    private static String lastOutcome;
    private QuestV2ClientJournal() {}

    public static synchronized void install(String json) {
        JsonObject root = JsonParser.parseString(json).getAsJsonObject();
        if (root.get("contract_version").getAsInt() != 2) return;
        List<JsonObject> replacement = new ArrayList<>();
        for (JsonElement run : root.getAsJsonArray("runs")) replacement.add(run.getAsJsonObject().deepCopy());
        mode = Mode.V2;
        runs = List.copyOf(replacement);
    }

    public static synchronized TerminalReceipt terminal(String json) {
        JsonObject root = JsonParser.parseString(json).getAsJsonObject();
        JsonObject run = root.getAsJsonObject("run");
        UUID id = UUID.fromString(run.get("public_id").getAsString());
        if (runs != null) runs = runs.stream()
                .filter(entry -> !UUID.fromString(entry.getAsJsonObject("run").get("public_id").getAsString()).equals(id))
                .toList();
        lastOutcome = run.get("outcome").getAsString();
        mode = Mode.V2;
        return new TerminalReceipt(id, run.get("revision").getAsLong(), lastOutcome);
    }

    public static synchronized Mode mode() { return mode; }
    public static synchronized void v2Mode() { mode = Mode.V2; }
    public static synchronized void suspended() { mode = Mode.SUSPENDED; runs = null; }
    public static synchronized void legacyMode() { if (mode == Mode.UNKNOWN) mode = Mode.LEGACY; }
    public static synchronized List<JsonObject> runs() { return runs == null ? null : runs.stream().map(JsonObject::deepCopy).toList(); }
    public static synchronized String lastOutcome() { return lastOutcome; }
    public static synchronized void unknown() { mode = Mode.UNKNOWN; runs = null; lastOutcome = null; }
}
