package com.seggellion.britannia_mod.quest.v2;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/** Immutable, client-safe forms of D-0088/D-0115's journal projection. */
public final class QuestV2Models {
    public static final int MAX_OBJECTIVE_GROUPS = 16;
    public static final int MAX_OBJECTIVES_PER_GROUP = 32;
    public static final int MAX_CHOICES = 16;
    public static final int MAX_RUNS_PER_PAGE = 50;
    public static final int MAX_FREE_TEXT_BYTES = 256;

    private QuestV2Models() {}

    public record Objective(UUID publicId, int progress, int target, boolean complete) {
        public Objective {
            Objects.requireNonNull(publicId, "publicId");
            if (progress < 0 || target < 0) throw new IllegalArgumentException("negative objective progress");
        }
    }

    public record ObjectiveGroup(UUID publicId, String composition, Integer requiredCount,
                                 List<Objective> objectives) {
        public ObjectiveGroup {
            Objects.requireNonNull(publicId, "publicId");
            composition = Objects.requireNonNull(composition, "composition");
            if (!List.of("all", "any", "count", "sequence", "optional").contains(composition)) {
                throw new IllegalArgumentException("unsupported composition");
            }
            if ((composition.equals("count")) != (requiredCount != null)) {
                throw new IllegalArgumentException("required_count is present iff composition=count");
            }
            if (requiredCount != null && requiredCount < 1) {
                throw new IllegalArgumentException("required_count must be positive");
            }
            objectives = List.copyOf(objectives);
            if (objectives.size() > MAX_OBJECTIVES_PER_GROUP) {
                throw new IllegalArgumentException("too many objectives in group");
            }
        }
    }

    public record Choice(String key, boolean locked) {
        public Choice {
            if (key == null || key.isBlank()) throw new IllegalArgumentException("blank choice key");
            if (key.getBytes(StandardCharsets.UTF_8).length > MAX_FREE_TEXT_BYTES) {
                throw new IllegalArgumentException("choice key is too large");
            }
        }
    }

    public record CurrentPosition(UUID nodePublicId, List<ObjectiveGroup> objectiveGroups,
                                  List<Choice> choices) {
        public CurrentPosition {
            Objects.requireNonNull(nodePublicId, "nodePublicId");
            objectiveGroups = List.copyOf(objectiveGroups);
            choices = List.copyOf(choices);
            if (objectiveGroups.size() > MAX_OBJECTIVE_GROUPS) {
                throw new IllegalArgumentException("too many objective groups");
            }
            if (choices.size() > MAX_CHOICES) {
                throw new IllegalArgumentException("too many choices");
            }
        }
    }

    public record Projection(UUID runPublicId, long revision, String status, String outcome,
                             UUID questDefinitionPublicId, UUID questVersionPublicId,
                             UUID questPublicationPublicId, CurrentPosition currentPosition) {
        public Projection {
            Objects.requireNonNull(runPublicId, "runPublicId");
            if (revision < 0) throw new IllegalArgumentException("negative revision");
            if (!List.of("accepted", "active", "terminal").contains(status)) {
                throw new IllegalArgumentException("unsupported run status");
            }
            if (status.equals("terminal") != (outcome != null)) {
                throw new IllegalArgumentException("terminal outcome mismatch");
            }
            if (outcome != null && !List.of("success", "failure", "abandoned").contains(outcome)) {
                throw new IllegalArgumentException("unsupported outcome");
            }
            Objects.requireNonNull(questDefinitionPublicId, "questDefinitionPublicId");
            Objects.requireNonNull(questVersionPublicId, "questVersionPublicId");
            Objects.requireNonNull(questPublicationPublicId, "questPublicationPublicId");
            Objects.requireNonNull(currentPosition, "currentPosition");
        }

        public Choice unlockedChoice(String key) {
            return currentPosition.choices().stream()
                    .filter(choice -> choice.key().equals(key) && !choice.locked())
                    .findFirst().orElse(null);
        }
    }

    public record JournalPage(List<Projection> runs, String nextCursor) {
        public JournalPage { runs = List.copyOf(runs); }
    }

    public record Requirement(UUID publicId, String objectiveType, String referenceType,
                              String referenceKey, int quantity, String comparator,
                              String progressPolicy, UUID activationPublicId, boolean complete,
                              String recipientKey) {}

    /** The only requirements field permitted to cross the shard/client boundary. */
    public record TerminalNotice(int contractVersion, UUID runPublicId, String status,
                                 long revision, String outcome, byte[] wireBytes) {
        public TerminalNotice {
            wireBytes = wireBytes.clone();
        }
        @Override public byte[] wireBytes() { return wireBytes.clone(); }
    }

    public record Requirements(UUID runPublicId, long revision, String status, String outcome,
                               UUID nodePublicId, List<Requirement> objectives,
                               TerminalNotice terminalNotice) {
        public Requirements { objectives = List.copyOf(objectives); }
    }
}
