package com.seggellion.britannia_mod.client.gui;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.seggellion.britannia_mod.quest.v2.QuestV2ClientJournal;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Pure layout text used by the journal screen: node, groups, progress, completion and choices. */
public final class QuestV2JournalPresentation {
    public record Choice(UUID runPublicId, String key, String label, boolean locked) {}
    public record Line(String text, String trailingStatus, Choice choice) {
        public Line(String text, Choice choice) {
            this(text, null, choice);
        }

        public String displayText() {
            return text + (trailingStatus == null ? "" : trailingStatus);
        }
    }
    public record Page(int firstLine, int totalLines, List<Line> lines) {
        public boolean scrolls() { return lines.size() < totalLines; }
        public int lastLineExclusive() { return firstLine + lines.size(); }
    }

    private QuestV2JournalPresentation() {}

    public static List<String> lines() {
        return entries().stream().map(Line::displayText).toList();
    }

    public static List<Line> entries() {
        if (QuestV2ClientJournal.mode() == QuestV2ClientJournal.Mode.SUSPENDED) {
            return List.of(new Line("V2 quests are suspended on this server.", null));
        }
        List<JsonObject> runs = QuestV2ClientJournal.runs();
        if (runs == null) return List.of(new Line("Refreshing quests...", null));
        List<Line> lines = new ArrayList<>();
        if (QuestV2ClientJournal.lastOutcome() != null) {
            lines.add(new Line("Outcome: " + QuestV2ClientJournal.lastOutcome(), null));
        }
        for (JsonObject projection : runs) {
            JsonObject run = projection.getAsJsonObject("run");
            JsonObject position = projection.getAsJsonObject("current_position");
            UUID runId = UUID.fromString(run.get("public_id").getAsString());
            if (!run.get("quest_title").isJsonNull()) {
                lines.add(new Line(run.get("quest_title").getAsString(), null));
                for (String summaryLine : run.get("quest_summary").getAsString().split("\\n", -1)) {
                    lines.add(new Line(summaryLine, null));
                }
            }
            lines.add(new Line("Run " + runId + " - revision " + run.get("revision").getAsLong(), null));
            lines.add(new Line("Node " + position.get("node_public_id").getAsString(), null));
            for (JsonElement groupValue : position.getAsJsonArray("objective_groups")) {
                JsonObject group = groupValue.getAsJsonObject();
                String suffix = group.has("required_count") ? " " + group.get("required_count").getAsInt() : "";
                lines.add(new Line("  " + group.get("composition").getAsString() + suffix, null));
                objectives(lines, group.getAsJsonArray("objectives"), "    ");
            }
            objectives(lines, position.getAsJsonArray("objectives"), "  required ");
            for (JsonElement choiceValue : position.getAsJsonArray("choices")) {
                JsonObject choice = choiceValue.getAsJsonObject();
                Choice presented = new Choice(runId, choice.get("key").getAsString(),
                        choice.get("label").isJsonNull() ? null : choice.get("label").getAsString(),
                        choice.get("locked").getAsBoolean());
                lines.add(new Line("Choice " + (presented.label() == null ? presented.key() : presented.label())
                        + (presented.locked() ? " [locked]" : ""), presented));
            }
        }
        return List.copyOf(lines);
    }

    public static Page page(int requestedFirstLine, int capacity) {
        List<Line> all = entries();
        int safeCapacity = Math.max(1, capacity);
        int first = Math.max(0, Math.min(requestedFirstLine, Math.max(0, all.size() - safeCapacity)));
        return new Page(first, all.size(), List.copyOf(all.subList(first, Math.min(all.size(), first + safeCapacity))));
    }

    public static List<Choice> choices() {
        return entries().stream().map(Line::choice).filter(java.util.Objects::nonNull).toList();
    }

    private static void objectives(List<Line> lines, com.google.gson.JsonArray objectives, String prefix) {
        for (JsonElement value : objectives) {
            JsonObject objective = value.getAsJsonObject();
            String label = objective.get("label").isJsonNull() ? "" : objective.get("label").getAsString() + " ";
            String status = objective.get("progress").getAsInt() + "/" + objective.get("target").getAsInt()
                    + (objective.get("complete").getAsBoolean() ? " complete" : "");
            lines.add(new Line(prefix + label, status, null));
        }
    }
}
