package com.seggellion.britannia_mod.client.gui;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.seggellion.britannia_mod.quest.v2.QuestV2ClientJournal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Pure layout text used by the journal screen: node, groups, progress, completion and one choice. */
public final class QuestV2JournalPresentation {
    public record Choice(UUID runPublicId, String key, boolean locked) {}

    private QuestV2JournalPresentation() {}
    public static List<String> lines() {
        List<JsonObject> runs = QuestV2ClientJournal.runs();
        if (runs == null) return List.of("Refreshing quests...");
        List<String> lines = new ArrayList<>();
        if (QuestV2ClientJournal.lastOutcome() != null) {
            lines.add("Outcome: " + QuestV2ClientJournal.lastOutcome());
        }
        for (JsonObject projection : runs) {
            JsonObject run = projection.getAsJsonObject("run");
            JsonObject position = projection.getAsJsonObject("current_position");
            lines.add("Run " + run.get("public_id").getAsString() + " · revision " + run.get("revision").getAsLong());
            lines.add("Node " + position.get("node_public_id").getAsString());
            for (JsonElement groupValue : position.getAsJsonArray("objective_groups")) {
                JsonObject group = groupValue.getAsJsonObject();
                String suffix = group.has("required_count") ? " " + group.get("required_count").getAsInt() : "";
                lines.add("  " + group.get("composition").getAsString() + suffix);
                objectives(lines, group.getAsJsonArray("objectives"));
            }
            for (JsonElement choiceValue : position.getAsJsonArray("choices")) {
                JsonObject choice = choiceValue.getAsJsonObject();
                lines.add("Choice " + choice.get("key").getAsString() + (choice.get("locked").getAsBoolean() ? " [locked]" : ""));
            }
        }
        return List.copyOf(lines);
    }

    public static List<Choice> choices() {
        List<JsonObject> runs = QuestV2ClientJournal.runs();
        if (runs == null) return List.of();
        List<Choice> choices = new ArrayList<>();
        for (JsonObject projection : runs) {
            UUID runId = UUID.fromString(projection.getAsJsonObject("run").get("public_id").getAsString());
            for (JsonElement value : projection.getAsJsonObject("current_position").getAsJsonArray("choices")) {
                JsonObject choice = value.getAsJsonObject();
                choices.add(new Choice(runId, choice.get("key").getAsString(), choice.get("locked").getAsBoolean()));
            }
        }
        return List.copyOf(choices);
    }
    private static void objectives(List<String> lines, com.google.gson.JsonArray objectives) {
        for (JsonElement value : objectives) {
            JsonObject objective = value.getAsJsonObject();
            lines.add("    " + objective.get("progress").getAsInt() + "/" + objective.get("target").getAsInt()
                    + (objective.get("complete").getAsBoolean() ? " complete" : ""));
        }
    }
}
