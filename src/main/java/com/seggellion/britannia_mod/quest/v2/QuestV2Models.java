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
    public static final int MAX_SUMMARY_BYTES = 2048;

    private QuestV2Models() {}

    public record Objective(UUID publicId, int progress, int target, boolean complete, String label) {
        public Objective {
            Objects.requireNonNull(publicId, "publicId");
            if (progress < 0 || target < 0) throw new IllegalArgumentException("negative objective progress");
            boundedText(label, MAX_FREE_TEXT_BYTES, "objective label");
        }

        public Objective(UUID publicId, int progress, int target, boolean complete) {
            this(publicId, progress, target, complete, null);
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

    public record Choice(String key, boolean locked, String label) {
        public Choice {
            if (key == null || key.isBlank()) throw new IllegalArgumentException("blank choice key");
            if (key.getBytes(StandardCharsets.UTF_8).length > MAX_FREE_TEXT_BYTES) {
                throw new IllegalArgumentException("choice key is too large");
            }
            boundedText(label, MAX_FREE_TEXT_BYTES, "choice label");
        }

        public Choice(String key, boolean locked) { this(key, locked, null); }
    }

    public record CurrentPosition(UUID nodePublicId, List<ObjectiveGroup> objectiveGroups,
                                  List<Objective> objectives, List<Choice> choices) {
        public CurrentPosition {
            Objects.requireNonNull(nodePublicId, "nodePublicId");
            objectiveGroups = List.copyOf(objectiveGroups);
            objectives = List.copyOf(objectives);
            choices = List.copyOf(choices);
            if (objectiveGroups.size() > MAX_OBJECTIVE_GROUPS) {
                throw new IllegalArgumentException("too many objective groups");
            }
            if (objectives.size() > MAX_OBJECTIVES_PER_GROUP) {
                throw new IllegalArgumentException("too many ungrouped objectives");
            }
            if (choices.size() > MAX_CHOICES) {
                throw new IllegalArgumentException("too many choices");
            }
        }

        public CurrentPosition(UUID nodePublicId, List<ObjectiveGroup> objectiveGroups, List<Choice> choices) {
            this(nodePublicId, objectiveGroups, List.of(), choices);
        }
    }

    public record Projection(UUID runPublicId, long revision, String status, String outcome,
                             UUID questDefinitionPublicId, UUID questVersionPublicId,
                             UUID questPublicationPublicId, String questTitle, String questSummary,
                             CurrentPosition currentPosition) {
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
            boundedText(questTitle, MAX_FREE_TEXT_BYTES, "quest title");
            boundedText(questSummary, MAX_SUMMARY_BYTES, "quest summary");
            boolean textPresent = questTitle != null || questSummary != null
                    || currentPosition.objectiveGroups().stream().flatMap(group -> group.objectives().stream())
                            .anyMatch(objective -> objective.label() != null)
                    || currentPosition.objectives().stream().anyMatch(objective -> objective.label() != null)
                    || currentPosition.choices().stream().anyMatch(choice -> choice.label() != null);
            boolean textComplete = questTitle != null && questSummary != null
                    && currentPosition.objectiveGroups().stream().flatMap(group -> group.objectives().stream())
                            .allMatch(objective -> objective.label() != null)
                    && currentPosition.objectives().stream().allMatch(objective -> objective.label() != null)
                    && currentPosition.choices().stream().allMatch(choice -> choice.label() != null);
            if (textPresent != textComplete) throw new IllegalArgumentException("projection text must be all null or complete");
        }

        public Projection(UUID runPublicId, long revision, String status, String outcome,
                          UUID questDefinitionPublicId, UUID questVersionPublicId,
                          UUID questPublicationPublicId, CurrentPosition currentPosition) {
            this(runPublicId, revision, status, outcome, questDefinitionPublicId, questVersionPublicId,
                    questPublicationPublicId, null, null, currentPosition);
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

    private static void boundedText(String value, int maximumBytes, String name) {
        if (value == null) return;
        int bytes = value.getBytes(StandardCharsets.UTF_8).length;
        if (bytes < 1 || bytes > maximumBytes) throw new IllegalArgumentException(name + " byte length");
    }

    public record Requirement(UUID publicId, String objectiveType, String referenceType,
                              String referenceKey, int quantity, String comparator,
                              String progressPolicy, UUID activationPublicId, boolean complete,
                              String recipientKey, KillRequirement killRequirement,
                              EscortRequirement escortRequirement) {
        public Requirement(UUID publicId, String objectiveType, String referenceType, String referenceKey,
                           int quantity, String comparator, String progressPolicy, UUID activationPublicId,
                           boolean complete, String recipientKey) {
            this(publicId, objectiveType, referenceType, referenceKey, quantity, comparator, progressPolicy,
                    activationPublicId, complete, recipientKey, null, null);
        }

        public Requirement(UUID publicId, String objectiveType, String referenceType, String referenceKey,
                           int quantity, String comparator, String progressPolicy, UUID activationPublicId,
                           boolean complete, String recipientKey, KillRequirement killRequirement) {
            this(publicId, objectiveType, referenceType, referenceKey, quantity, comparator, progressPolicy,
                    activationPublicId, complete, recipientKey, killRequirement, null);
        }
    }

    /** Contract v2-r7 {@code kill:1}. Shard-only: no part of it is ever projected to a client. */
    public record KillRequirement(String entityTypeId, AuthoritySelector authoritySelector) {
        public KillRequirement {
            requireRegistryKey(entityTypeId);
            java.util.Objects.requireNonNull(authoritySelector, "authoritySelector");
        }
    }

    /** The pinned entity snapshot a slay objective was published against. */
    public record AuthoritySelector(UUID publicId, int revision, String sha256, UUID shardPublicId,
                                    String loader, String buildFingerprint, String contentFingerprint) {}

    /** Contract v2-r7 {@code escort:1}. Shard-only and never serialized to a player. */
    public record EscortRequirement(EscortAssignment assignment) {
        public EscortRequirement {
            Objects.requireNonNull(assignment, "assignment");
        }
    }

    public record EscortAssignment(UUID bindingUuid, UUID activationPublicId, String state,
                                   UUID entityUuid, UUID giverPublicId, String destinationKey,
                                   DestinationBinding destinationBinding) {
        public EscortAssignment {
            Objects.requireNonNull(bindingUuid, "bindingUuid");
            Objects.requireNonNull(activationPublicId, "activationPublicId");
            Objects.requireNonNull(giverPublicId, "giverPublicId");
            Objects.requireNonNull(destinationBinding, "destinationBinding");
            if (!List.of("pending_spawn", "bound", "arrived", "died", "cancelled").contains(state)) {
                throw new IllegalArgumentException("escort assignment state");
            }
            if (destinationKey == null || destinationKey.isBlank()
                    || destinationKey.getBytes(StandardCharsets.UTF_8).length > MAX_FREE_TEXT_BYTES) {
                throw new IllegalArgumentException("escort destination key");
            }
            if (state.equals("pending_spawn") != (entityUuid == null)) {
                throw new IllegalArgumentException("escort assignment entity state");
            }
        }
    }

    public record DestinationBlock(int x, int y, int z) {}

    public record DestinationBinding(String dimensionKey, List<DestinationBlock> blockPositions,
                                     double playerRadius, double escortRadius) {
        public static final int MAX_BLOCK_POSITIONS = 64;

        public DestinationBinding {
            requireRegistryKey(dimensionKey);
            blockPositions = List.copyOf(blockPositions);
            if (blockPositions.isEmpty() || blockPositions.size() > MAX_BLOCK_POSITIONS) {
                throw new IllegalArgumentException("escort destination positions");
            }
            if (!Double.isFinite(playerRadius) || playerRadius <= 0.0D
                    || !Double.isFinite(escortRadius) || escortRadius <= 0.0D) {
                throw new IllegalArgumentException("escort destination radii");
            }
        }
    }

    private static final java.util.regex.Pattern REGISTRY_KEY =
            java.util.regex.Pattern.compile("[a-z0-9_.-]+:[a-z0-9_./-]+");

    static void requireRegistryKey(String value) {
        if (value == null || !REGISTRY_KEY.matcher(value).matches()) {
            throw new IllegalArgumentException("registry key");
        }
    }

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
