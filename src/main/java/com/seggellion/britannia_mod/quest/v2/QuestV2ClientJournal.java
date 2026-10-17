package com.seggellion.britannia_mod.quest.v2;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.nio.charset.StandardCharsets;
import java.util.Set;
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
        JsonElement parsed = QuestV2StrictJson.read(json.getBytes(StandardCharsets.UTF_8));
        if (!parsed.isJsonObject()) throw new IllegalArgumentException("journal is not an object");
        JsonObject root = parsed.getAsJsonObject();
        if (!root.keySet().equals(Set.of("contract_version", "runs"))
                || QuestV2Protocol.integer(root, "contract_version") != QuestV2Protocol.CONTRACT_VERSION
                || !root.get("runs").isJsonArray()) {
            throw new IllegalArgumentException("journal envelope");
        }
        List<JsonObject> replacement = new ArrayList<>();
        for (JsonElement run : root.getAsJsonArray("runs")) {
            if (!run.isJsonObject()) throw new IllegalArgumentException("journal run is not an object");
            replacement.add(run.getAsJsonObject().deepCopy());
        }
        mode = Mode.V2;
        runs = List.copyOf(replacement);
    }

    public static synchronized TerminalReceipt terminal(String json) {
        JsonElement parsed = QuestV2StrictJson.read(json.getBytes(StandardCharsets.UTF_8));
        if (!parsed.isJsonObject()) throw new IllegalArgumentException("terminal notice is not an object");
        JsonObject root = parsed.getAsJsonObject();
        if (!root.keySet().equals(Set.of("contract_version", "run"))
                || QuestV2Protocol.integer(root, "contract_version") != QuestV2Protocol.CONTRACT_VERSION
                || !root.get("run").isJsonObject()) {
            throw new IllegalArgumentException("terminal notice envelope");
        }
        JsonObject run = root.getAsJsonObject("run");
        if (!run.keySet().equals(Set.of("public_id", "status", "revision", "outcome"))
                || !string(run, "status").equals("terminal")) {
            throw new IllegalArgumentException("terminal notice run");
        }
        UUID id = QuestV2StrictJson.canonicalUuid(string(run, "public_id").toLowerCase(java.util.Locale.ROOT));
        long revision = QuestV2Protocol.longValue(run, "revision");
        String outcome = string(run, "outcome");
        if (revision < 0 || !Set.of("success", "failure", "abandoned").contains(outcome)) {
            throw new IllegalArgumentException("terminal notice values");
        }
        if (runs != null) runs = runs.stream()
                .filter(entry -> !UUID.fromString(entry.getAsJsonObject("run").get("public_id").getAsString()).equals(id))
                .toList();
        lastOutcome = outcome;
        mode = Mode.V2;
        return new TerminalReceipt(id, revision, outcome);
    }

    private static String string(JsonObject object, String field) {
        JsonElement value = object.get(field);
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString()) {
            throw new IllegalArgumentException("terminal notice " + field);
        }
        return value.getAsString();
    }

    public static synchronized Mode mode() { return mode; }
    public static synchronized void v2Mode() { mode = Mode.V2; }
    public static synchronized void suspended() { mode = Mode.SUSPENDED; runs = null; }
    public static synchronized void legacyMode() { if (mode == Mode.UNKNOWN) mode = Mode.LEGACY; }
    public static synchronized List<JsonObject> runs() { return runs == null ? null : runs.stream().map(JsonObject::deepCopy).toList(); }
    public static synchronized String lastOutcome() { return lastOutcome; }
    public static synchronized void unknown() { mode = Mode.UNKNOWN; runs = null; lastOutcome = null; }
}
