package com.seggellion.britannia_mod.quest.v2;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

/** Strict parsers and the sole client-bound serializer for the v2 consumer contract. */
public final class QuestV2Protocol {
    public static final int CONTRACT_VERSION = 2;
    public static final int MAX_BODY_BYTES = 64 * 1024;
    private static final Pattern CANONICAL_UUID = Pattern.compile(
            "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");
    private static final Pattern SHA256 = Pattern.compile("[0-9a-f]{64}");

    private QuestV2Protocol() {}

    public record TerminalAnswer(boolean success, String reason, UUID runPublicId) {}

    public static QuestV2Models.JournalPage parseJournal(byte[] body) {
        JsonObject root = object(body, "journal");
        exact(root, Set.of("contract_version", "runs", "next_cursor"), "journal");
        version(root);
        JsonArray runs = array(root, "runs");
        if (runs.size() > QuestV2Models.MAX_RUNS_PER_PAGE) {
            throw new IllegalArgumentException("too many runs in journal page");
        }
        List<QuestV2Models.Projection> parsed = new ArrayList<>();
        for (JsonElement element : runs) parsed.add(parseProjection(element.getAsJsonObject()));
        String cursor = root.get("next_cursor").isJsonNull() ? null : string(root, "next_cursor");
        return new QuestV2Models.JournalPage(parsed, cursor);
    }

    public static QuestV2Models.Requirements parseRequirements(byte[] body) {
        JsonObject root = object(body, "requirements");
        exact(root, Set.of("contract_version", "run_public_id", "run_revision", "run_status",
                "run_outcome", "node_public_id", "objectives", "terminal_notice"), "requirements");
        version(root);
        List<QuestV2Models.Requirement> requirements = new ArrayList<>();
        for (JsonElement value : array(root, "objectives")) {
            JsonObject item = value.getAsJsonObject();
            Set<String> base = Set.of("public_id", "objective_type", "reference_type", "reference_key",
                    "quantity", "comparator", "progress_policy", "activation_public_id", "complete");
            String objectiveType = string(item, "objective_type");
            boolean deliver = objectiveType.equals("deliver");
            java.util.HashSet<String> expected = new java.util.HashSet<>(base);
            if (deliver) expected.add("recipient_key");
            // v2-r7: an open slay or escort row adds its detector; a closed one arms none.
            boolean detector = Set.of("slay", "escort").contains(objectiveType) && item.has("activation_public_id")
                    && !item.get("activation_public_id").isJsonNull();
            if (detector) expected.add("observation_requirement");
            exact(item, expected, "requirement objective");
            UUID activationPublicId = nullableUuid(item, "activation_public_id");
            boolean complete = bool(item, "complete");
            if (Set.of("slay", "escort").contains(objectiveType) && detector == complete) {
                throw new IllegalArgumentException(objectiveType + " activation state");
            }
            int quantity = integer(item, "quantity");
            if (deliver && (quantity < 1 || quantity > 1024)) {
                throw new IllegalArgumentException("deliver requirement quantity");
            }
            String comparator = string(item, "comparator");
            String progressPolicy = string(item, "progress_policy");
            boolean validDomain = switch (objectiveType) {
                case "action" -> progressPolicy.equals("event_count")
                        && Set.of("at_least", "exactly").contains(comparator);
                case "deliver" -> progressPolicy.equals("consumption")
                        && Set.of("at_least", "exactly").contains(comparator);
                case "skill_attainment" -> progressPolicy.equals("current_possession")
                        && comparator.equals("at_least");
                case "slay" -> progressPolicy.equals("event_count") && comparator.equals("at_least")
                        && quantity > 0 && string(item, "reference_type").equals("entity");
                case "escort" -> progressPolicy.equals("event_count") && comparator.equals("at_least")
                        && quantity == 1 && string(item, "reference_type").equals("npc");
                default -> false;
            };
            if (!validDomain) {
                com.mojang.logging.LogUtils.getLogger().warn("event=quest_v2_unsupported_objective family={} policy={} comparator={}",
                        objectiveType, progressPolicy, comparator);
                throw new IllegalArgumentException("requirement objective domain");
            }
            requirements.add(new QuestV2Models.Requirement(uuid(item, "public_id"),
                    objectiveType, string(item, "reference_type"),
                    string(item, "reference_key"), quantity,
                    comparator, progressPolicy,
                    activationPublicId, complete,
                    deliver ? uuid(item, "recipient_key").toString() : null,
                    detector && objectiveType.equals("slay") ? killRequirement(item) : null,
                    detector && objectiveType.equals("escort") ? escortRequirement(item) : null));
        }
        if (requirements.stream().filter(value -> value.objectiveType().equals("escort")).count() > 1) {
            throw new IllegalArgumentException("several escort objectives");
        }
        UUID runPublicId = uuid(root, "run_public_id");
        long revision = longValue(root, "run_revision");
        String status = string(root, "run_status");
        String outcome = nullableString(root, "run_outcome");
        if (revision < 0 || !Set.of("active", "terminal").contains(status)) {
            throw new IllegalArgumentException("requirements run state");
        }
        if (status.equals("terminal") && !requirements.isEmpty()) {
            throw new IllegalArgumentException("terminal requirements objectives");
        }
        if (outcome != null && !Set.of("success", "failure", "abandoned").contains(outcome)) {
            throw new IllegalArgumentException("requirements outcome");
        }
        QuestV2Models.TerminalNotice notice = null;
        if (!root.get("terminal_notice").isJsonNull()) {
            notice = parseTerminalNotice(root.getAsJsonObject("terminal_notice"), body);
            if (!runPublicId.equals(notice.runPublicId()) || revision != notice.revision()
                    || !status.equals(notice.status()) || !java.util.Objects.equals(outcome, notice.outcome())) {
                throw new IllegalArgumentException("terminal notice does not match requirements envelope");
            }
        }
        if (status.equals("terminal") != (notice != null) || status.equals("terminal") != (outcome != null)) {
            throw new IllegalArgumentException("requirements terminal state mismatch");
        }
        return new QuestV2Models.Requirements(runPublicId, revision, status, outcome,
                uuid(root, "node_public_id"), requirements, notice);
    }

    /** The closed v2-r7 {@code kill:1} union member; any unknown or disagreeing field refuses the read. */
    private static QuestV2Models.KillRequirement killRequirement(JsonObject objective) {
        JsonObject requirement = member(objective, "observation_requirement");
        exact(requirement, Set.of("schema", "activation_public_id", "entity_type_id", "authority_selector"),
                "kill requirement");
        String entityTypeId = string(requirement, "entity_type_id");
        if (!string(requirement, "schema").equals("kill:1")
                || !uuid(requirement, "activation_public_id").equals(uuid(objective, "activation_public_id"))
                || !entityTypeId.equals(string(objective, "reference_key"))) {
            throw new IllegalArgumentException("kill requirement binding");
        }
        JsonObject selector = member(requirement, "authority_selector");
        exact(selector, Set.of("kind", "public_id", "revision", "sha256", "applicability"), "authority selector");
        JsonObject applicability = member(selector, "applicability");
        exact(applicability, Set.of("shard_public_id", "loader", "build_fingerprint", "content_fingerprint"),
                "authority applicability");
        String sha256 = string(selector, "sha256");
        int revision = integer(selector, "revision");
        if (!string(selector, "kind").equals("entity_snapshot") || revision < 1 || !SHA256.matcher(sha256).matches()) {
            throw new IllegalArgumentException("authority selector");
        }
        return new QuestV2Models.KillRequirement(entityTypeId, new QuestV2Models.AuthoritySelector(
                uuid(selector, "public_id"), revision, sha256, uuid(applicability, "shard_public_id"),
                nonEmpty(applicability, "loader"), nonEmpty(applicability, "build_fingerprint"),
                nonEmpty(applicability, "content_fingerprint")));
    }

    /** The closed v2-r7 {@code escort:1} member, including its pinned WorldNpc and destination. */
    private static QuestV2Models.EscortRequirement escortRequirement(JsonObject objective) {
        JsonObject requirement = member(objective, "observation_requirement");
        exact(requirement, Set.of("schema", "activation_public_id", "escort_assignment"),
                "escort requirement");
        if (!string(requirement, "schema").equals("escort:1")
                || !uuid(requirement, "activation_public_id").equals(uuid(objective, "activation_public_id"))) {
            throw new IllegalArgumentException("escort requirement binding");
        }
        JsonObject assignment = member(requirement, "escort_assignment");
        exact(assignment, Set.of("binding_uuid", "activation_public_id", "state", "entity_uuid",
                "giver_public_id", "destination_key", "destination_binding"), "escort assignment");
        UUID activation = uuid(assignment, "activation_public_id");
        UUID giver = uuid(assignment, "giver_public_id");
        if (!activation.equals(uuid(objective, "activation_public_id"))
                || !giver.toString().equals(string(objective, "reference_key"))) {
            throw new IllegalArgumentException("escort assignment objective binding");
        }
        JsonObject destination = member(assignment, "destination_binding");
        exact(destination, Set.of("dimension_key", "block_positions", "player_radius", "escort_radius"),
                "escort destination binding");
        JsonArray positions = array(destination, "block_positions");
        if (positions.size() == 0 || positions.size() > QuestV2Models.DestinationBinding.MAX_BLOCK_POSITIONS) {
            throw new IllegalArgumentException("escort destination positions");
        }
        List<QuestV2Models.DestinationBlock> blocks = new ArrayList<>();
        for (JsonElement value : positions) {
            if (!value.isJsonObject()) throw new IllegalArgumentException("escort destination block");
            JsonObject block = value.getAsJsonObject();
            exact(block, Set.of("x", "y", "z"), "escort destination block");
            blocks.add(new QuestV2Models.DestinationBlock(integer(block, "x"), integer(block, "y"),
                    integer(block, "z")));
        }
        String state = string(assignment, "state");
        UUID entity = assignment.get("entity_uuid").isJsonNull() ? null : uuid(assignment, "entity_uuid");
        return new QuestV2Models.EscortRequirement(new QuestV2Models.EscortAssignment(
                uuid(assignment, "binding_uuid"), activation, state, entity, giver,
                nonEmpty(assignment, "destination_key"), new QuestV2Models.DestinationBinding(
                nonEmpty(destination, "dimension_key"), blocks,
                finiteNumber(destination, "player_radius"), finiteNumber(destination, "escort_radius"))));
    }

    private static JsonObject member(JsonObject object, String key) {
        if (!object.has(key) || !object.get(key).isJsonObject()) throw new IllegalArgumentException(key);
        return object.getAsJsonObject(key);
    }

    private static String nonEmpty(JsonObject object, String key) {
        String value = string(object, key);
        if (value.isEmpty()) throw new IllegalArgumentException(key);
        return value;
    }

    public static JsonObject parseEnvelope(byte[] body) {
        JsonObject result = object(body, "v2 response");
        version(result);
        return result;
    }

    /** Validates a terminal write answer against the durable request before queue retirement. */
    public static TerminalAnswer terminalAnswer(QuestV2QueueStore.Kind kind, byte[] requestBody,
                                                int status, byte[] responseBody) {
        JsonObject request = object(requestBody, "durable request");
        JsonObject response = object(responseBody, "write response");
        return kind == QuestV2QueueStore.Kind.ACCEPTANCE
                ? acceptanceAnswer(request, status, response)
                : commandAnswer(request, status, response);
    }

    public static String refusalReason(byte[] body) {
        try {
            JsonObject object = parseEnvelope(body);
            return object.has("result") && "refused".equals(string(object, "result"))
                    ? string(object, "reason") : "";
        } catch (RuntimeException malformed) {
            return "";
        }
    }

    private static TerminalAnswer acceptanceAnswer(JsonObject request, int status, JsonObject response) {
        exact(request, Set.of("contract_version", "player_uuid", "quest_definition_public_id",
                "acceptance_replay_identity"), "acceptance request");
        version(request);
        UUID definition = uuid(request, "quest_definition_public_id");
        UUID replayIdentity = uuid(request, "acceptance_replay_identity");

        TerminalAnswer authentication = authenticationAnswer(status, response);
        if (authentication != null) return authentication;

        if (status == 200) {
            exact(response, Set.of("contract_version", "result", "replayed", "run_public_id",
                    "quest_definition_public_id", "quest_version_public_id", "quest_publication_public_id",
                    "acceptance_replay_identity"), "acceptance success");
            version(response);
            if (!"accepted".equals(string(response, "result"))
                    || !definition.equals(uuid(response, "quest_definition_public_id"))
                    || !replayIdentity.equals(uuid(response, "acceptance_replay_identity"))) {
                throw new IllegalArgumentException("acceptance response correlation");
            }
            bool(response, "replayed");
            uuid(response, "quest_version_public_id");
            uuid(response, "quest_publication_public_id");
            return new TerminalAnswer(true, "", uuid(response, "run_public_id"));
        }

        exact(response, Set.of("contract_version", "result", "reason"), "acceptance refusal");
        version(response);
        if (!"refused".equals(string(response, "result"))) {
            throw new IllegalArgumentException("acceptance refusal result");
        }
        String reason = string(response, "reason");
        if (!acceptanceRefusalMatches(status, reason)) {
            throw new IllegalArgumentException("acceptance refusal status");
        }
        return new TerminalAnswer(false, reason, null);
    }

    private static TerminalAnswer commandAnswer(JsonObject request, int status, JsonObject response) {
        exact(request, Set.of("contract_version", "run_public_id", "command_replay_identity",
                "request_uuid", "expected_revision", "command"), "command request");
        version(request);
        UUID run = uuid(request, "run_public_id");
        UUID replayIdentity = uuid(request, "command_replay_identity");
        UUID requestUuid = uuid(request, "request_uuid");

        TerminalAnswer authentication = authenticationAnswer(status, response);
        if (authentication != null) return authentication;

        if (status == 200) {
            boolean replayed = response.has("replayed") && bool(response, "replayed");
            exact(response, replayed
                    ? Set.of("contract_version", "run_public_id", "command_replay_identity", "request_uuid",
                            "original_request_uuid", "result", "run_revision", "replayed")
                    : Set.of("contract_version", "run_public_id", "command_replay_identity", "request_uuid",
                            "result", "run_revision", "replayed"), "command success");
            version(response);
            if (!"applied".equals(string(response, "result"))
                    || !run.equals(uuid(response, "run_public_id"))
                    || !replayIdentity.equals(uuid(response, "command_replay_identity"))
                    || !requestUuid.equals(uuid(response, "request_uuid"))
                    || longValue(response, "run_revision") < 0) {
                throw new IllegalArgumentException("command response correlation");
            }
            if (replayed) uuid(response, "original_request_uuid");
            return new TerminalAnswer(true, "", run);
        }

        String reason = refusalEnvelope(run, requestUuid, response, "command refusal");
        if (!commandRefusalMatches(status, reason)) {
            throw new IllegalArgumentException("command refusal status");
        }
        return new TerminalAnswer(false, reason, run);
    }

    /**
     * The contract 3.4 refusal envelope of commands and observations, correlated to the request. Returns
     * its reason. Rails omits {@code run_revision} when it could not identify the run, yet still echoes
     * {@code run_public_id}; a revision without its run is never valid. {@code request_uuid} stays
     * required: Rails omits it only when it could not read the request, and ours is always readable.
     */
    private static String refusalEnvelope(UUID run, UUID request, JsonObject response, String name) {
        Set<String> fields = new java.util.HashSet<>(Set.of("contract_version", "run_public_id", "request_uuid",
                "result", "reason"));
        if (response.has("run_revision")) fields.add("run_revision");
        exact(response, fields, name);
        version(response);
        if (!"refused".equals(string(response, "result")) || !request.equals(uuid(response, "request_uuid"))) {
            throw new IllegalArgumentException(name + " correlation");
        }
        if (!run.equals(uuid(response, "run_public_id"))
                || response.has("run_revision") && longValue(response, "run_revision") < 0) {
            throw new IllegalArgumentException(name + " run correlation");
        }
        return string(response, "reason");
    }

    /** D-0109 observations share the closed refusal/authentication envelope, never routing errors. */
    public static void observationRefusal(UUID run, UUID request, int status, byte[] body) {
        observationRefusal(run, request, status, body, Set.of("unsupported_capability"));
    }

    /** Returns the refusal reason. {@code unprocessable} is the closed 422 set for the observation kind. */
    private static String observationRefusal(UUID run, UUID request, int status, byte[] body,
                                             Set<String> unprocessable) {
        JsonObject response = object(body, "observation refusal");
        TerminalAnswer authentication = authenticationAnswer(status, response);
        if (authentication != null) return authentication.reason();
        String reason = refusalEnvelope(run, request, response, "observation refusal");
        boolean supported = switch (status) {
            case 400 -> Set.of("invalid_request", "unsupported_version", "invalid_identity").contains(reason);
            case 404 -> reason.equals("not_found");
            case 409 -> reason.equals("conflict");
            case 422 -> unprocessable.contains(reason);
            default -> false;
        };
        if (!supported) throw new IllegalArgumentException("observation refusal status");
        return reason;
    }

    /** The closed kill receipt, correlated to the durable request. Returns its result. */
    private static String killReceipt(UUID run, UUID event, UUID request, byte[] body) {
        JsonObject root = parseEnvelope(body);
        Set<String> fields = new java.util.HashSet<>(Set.of("contract_version", "run_public_id", "event_uuid",
                "request_uuid", "result", "run_revision", "replayed"));
        if (bool(root, "replayed")) {
            fields.add("original_request_uuid");
            uuid(root, "original_request_uuid");
        }
        exact(root, fields, "observation receipt");
        String result = string(root, "result");
        if (longValue(root, "run_revision") < 0 || !event.toString().equals(string(root, "event_uuid"))
                || !request.toString().equals(string(root, "request_uuid"))
                || !run.toString().equals(string(root, "run_public_id"))
                || !Set.of("applied", "stale", "irrelevant").contains(result)) {
            throw new IllegalArgumentException("observation receipt correlation");
        }
        return result;
    }

    /** v2-r7 extends 422 with evidence_rejected for kills only; the action answer set is unchanged. */
    static String killAnswer(QuestV2KillOutbox.Kill kill, int status, byte[] body) {
        if (status == 401 && invalidSignature(object(body, "authentication refusal"))) return "invalid_signature";
        return status == 200
                ? killReceipt(kill.runPublicId(), kill.eventUuid(), kill.requestUuid(), body)
                : observationRefusal(kill.runPublicId(), kill.requestUuid(), status, body,
                        Set.of("unsupported_capability", "evidence_rejected"));
    }

    /** Closed v2-r7 escort answer, including the causal spawn-before-terminal refusal. */
    static String escortAnswer(QuestV2EscortStore.Fact fact, int status, byte[] body) {
        if (status == 401 && invalidSignature(object(body, "authentication refusal"))) return "invalid_signature";
        if (status == 200) {
            return killReceipt(fact.runPublicId(), fact.eventUuid(), fact.requestUuid(), body);
        }
        JsonObject response = object(body, "escort observation refusal");
        TerminalAnswer authentication = authenticationAnswer(status, response);
        if (authentication != null) return authentication.reason();
        String reason = refusalEnvelope(fact.runPublicId(), fact.requestUuid(), response,
                "escort observation refusal");
        boolean supported = switch (status) {
            case 400 -> Set.of("invalid_request", "unsupported_version", "invalid_identity").contains(reason);
            case 404 -> reason.equals("not_found");
            case 409 -> Set.of("conflict", "escort_not_bound").contains(reason)
                    || reason.equals("already_escorting") && fact.kind().equals("escort_spawned");
            case 422 -> Set.of("unsupported_capability", "evidence_rejected").contains(reason);
            default -> false;
        };
        if (!supported) throw new IllegalArgumentException("escort observation refusal status");
        return reason;
    }

    /**
     * Rails' shared signature check answers with its own envelope, not {@code {"error":"unauthorized"}}.
     * Only kills read it, because only their queue keeps the row after an authentication refusal.
     */
    private static boolean invalidSignature(JsonObject response) {
        if (!response.keySet().equals(Set.of("success", "error", "message"))) return false;
        string(response, "message");
        return !bool(response, "success") && string(response, "error").equals("invalid_signature");
    }

    private static TerminalAnswer authenticationAnswer(int status, JsonObject response) {
        String expected = switch (status) {
            case 401 -> "unauthorized";
            case 403 -> "server_not_authorized";
            default -> null;
        };
        if (expected == null) return null;
        exact(response, Set.of("error"), "authentication refusal");
        String reason = string(response, "error");
        if (!expected.equals(reason)) throw new IllegalArgumentException("authentication refusal status");
        return new TerminalAnswer(false, reason, null);
    }

    private static boolean acceptanceRefusalMatches(int status, String reason) {
        return switch (status) {
            case 400 -> Set.of("unsupported_version", "invalid_request", "invalid_identity").contains(reason);
            case 404 -> reason.equals("not_found");
            case 409 -> Set.of("conflict", "already_active", "already_completed", "prerequisite_unmet")
                    .contains(reason);
            case 422 -> reason.equals("unsupported_capability");
            default -> false;
        };
    }

    private static boolean commandRefusalMatches(int status, String reason) {
        return switch (status) {
            case 400 -> Set.of("invalid_request", "unsupported_version", "invalid_identity", "revision_ahead").contains(reason);
            case 404 -> reason.equals("not_found");
            case 409 -> Set.of("conflict", "stale_revision").contains(reason);
            case 422 -> Set.of("choice_unavailable", "unsupported_capability").contains(reason);
            default -> false;
        };
    }

    /** Rebuilds, rather than filters, so a future Rails field cannot accidentally reach a client. */
    public static byte[] clientJournal(List<QuestV2Models.Projection> projections) {
        JsonObject root = new JsonObject();
        root.addProperty("contract_version", CONTRACT_VERSION);
        JsonArray runs = new JsonArray();
        projections.forEach(projection -> runs.add(projectionJson(projection)));
        root.add("runs", runs);
        return root.toString().getBytes(StandardCharsets.UTF_8);
    }

    /** Rebuilds the D-0118 offer allowlist; the session token is D-0119 control metadata. */
    public static byte[] clientOffers(UUID token, List<QuestV2Loader.Offer> offers) {
        JsonObject root = new JsonObject();
        root.addProperty("contract_version", CONTRACT_VERSION);
        root.addProperty("token", token.toString());
        JsonArray array = new JsonArray();
        for (QuestV2Loader.Offer offer : offers) {
            JsonObject item = new JsonObject();
            item.addProperty("quest_definition_public_id", offer.questDefinitionPublicId().toString());
            item.addProperty("quest_version_public_id", offer.questVersionPublicId().toString());
            item.addProperty("quest_publication_public_id", offer.questPublicationPublicId().toString());
            nullableProperty(item, "quest_title", offer.questTitle());
            nullableProperty(item, "quest_summary", offer.questSummary());
            array.add(item);
        }
        root.add("offers", array);
        byte[] result = root.toString().getBytes(StandardCharsets.UTF_8);
        if (result.length > MAX_BODY_BYTES) throw new IllegalArgumentException("offers body size");
        return result;
    }

    public static byte[] clientTerminalNotice(QuestV2Models.TerminalNotice notice) {
        return notice.wireBytes();
    }

    private static QuestV2Models.Projection parseProjection(JsonObject object) {
        exact(object, Set.of("contract_version", "run", "current_position"), "projection");
        version(object);
        JsonObject run = object.getAsJsonObject("run");
        exact(run, Set.of("public_id", "revision", "status", "outcome", "quest_definition_public_id",
                "quest_version_public_id", "quest_publication_public_id", "quest_title", "quest_summary"),
                "projection run");
        JsonObject position = object.getAsJsonObject("current_position");
        exact(position, Set.of("node_public_id", "objective_groups", "objectives", "choices"), "current position");
        List<QuestV2Models.ObjectiveGroup> groups = new ArrayList<>();
        for (JsonElement value : array(position, "objective_groups")) {
            JsonObject group = value.getAsJsonObject();
            boolean count = string(group, "composition").equals("count");
            exact(group, count ? Set.of("public_id", "composition", "required_count", "objectives")
                    : Set.of("public_id", "composition", "objectives"), "objective group");
            groups.add(new QuestV2Models.ObjectiveGroup(uuid(group, "public_id"), string(group, "composition"),
                    count ? integer(group, "required_count") : null, objectives(array(group, "objectives"))));
        }
        List<QuestV2Models.Choice> choices = new ArrayList<>();
        for (JsonElement value : array(position, "choices")) {
            JsonObject choice = value.getAsJsonObject();
            exact(choice, Set.of("key", "locked", "label"), "choice");
            choices.add(new QuestV2Models.Choice(string(choice, "key"), bool(choice, "locked"),
                    nullableString(choice, "label")));
        }
        QuestV2Models.CurrentPosition current = new QuestV2Models.CurrentPosition(uuid(position, "node_public_id"),
                groups, objectives(array(position, "objectives")), choices);
        return new QuestV2Models.Projection(uuid(run, "public_id"), longValue(run, "revision"),
                string(run, "status"), nullableString(run, "outcome"), uuid(run, "quest_definition_public_id"),
                uuid(run, "quest_version_public_id"), uuid(run, "quest_publication_public_id"),
                nullableString(run, "quest_title"), nullableString(run, "quest_summary"), current);
    }

    private static List<QuestV2Models.Objective> objectives(JsonArray array) {
        List<QuestV2Models.Objective> result = new ArrayList<>();
        for (JsonElement value : array) {
            JsonObject item = value.getAsJsonObject();
            exact(item, Set.of("public_id", "progress", "target", "complete", "label"), "objective");
            result.add(new QuestV2Models.Objective(uuid(item, "public_id"), integer(item, "progress"),
                    integer(item, "target"), bool(item, "complete"), nullableString(item, "label")));
        }
        return result;
    }

    private static QuestV2Models.TerminalNotice parseTerminalNotice(JsonObject root, byte[] requirementsBody) {
        exact(root, Set.of("contract_version", "run"), "terminal notice");
        version(root);
        JsonObject run = root.getAsJsonObject("run");
        exact(run, Set.of("public_id", "status", "revision", "outcome"), "terminal notice run");
        if (!"terminal".equals(string(run, "status"))) throw new IllegalArgumentException("notice is not terminal");
        return new QuestV2Models.TerminalNotice(CONTRACT_VERSION, uuid(run, "public_id"), "terminal",
                longValue(run, "revision"), string(run, "outcome"),
                terminalNoticeWireBytes(requirementsBody, root));
    }

    private static byte[] terminalNoticeWireBytes(byte[] requirementsBody, JsonObject validatedNotice) {
        String source = new String(requirementsBody, StandardCharsets.UTF_8);
        int index = skipJsonWhitespace(source, 0);
        if (index >= source.length() || source.charAt(index++) != '{') {
            throw new IllegalArgumentException("requirements source is not an object");
        }
        while (true) {
            index = skipJsonWhitespace(source, index);
            if (index >= source.length() || source.charAt(index) == '}') break;
            int nameStart = index;
            int nameEnd = jsonStringEnd(source, nameStart);
            String name = QuestV2StrictJson.read(source.substring(nameStart, nameEnd)
                    .getBytes(StandardCharsets.UTF_8)).getAsString();
            index = skipJsonWhitespace(source, nameEnd);
            if (index >= source.length() || source.charAt(index++) != ':') {
                throw new IllegalArgumentException("requirements member has no value");
            }
            int valueStart = skipJsonWhitespace(source, index);
            int valueEnd = jsonValueEnd(source, valueStart);
            if ("terminal_notice".equals(name)) {
                byte[] wireBytes = source.substring(valueStart, valueEnd).getBytes(StandardCharsets.UTF_8);
                JsonElement located = QuestV2StrictJson.read(wireBytes);
                if (!located.equals(validatedNotice)) {
                    throw new IllegalArgumentException("terminal notice source does not match validated value");
                }
                return wireBytes;
            }
            index = skipJsonWhitespace(source, valueEnd);
            if (index < source.length() && source.charAt(index) == ',') index++;
        }
        throw new IllegalArgumentException("terminal notice source not found");
    }

    private static int jsonValueEnd(String source, int start) {
        if (start >= source.length()) throw new IllegalArgumentException("missing JSON value");
        char first = source.charAt(start);
        if (first == '"') return jsonStringEnd(source, start);
        if (first == '{' || first == '[') {
            int depth = 0;
            for (int index = start; index < source.length(); index++) {
                char character = source.charAt(index);
                if (character == '"') {
                    index = jsonStringEnd(source, index) - 1;
                } else if (character == '{' || character == '[') {
                    depth++;
                } else if (character == '}' || character == ']') {
                    if (--depth == 0) return index + 1;
                }
            }
            throw new IllegalArgumentException("unterminated JSON container");
        }
        int index = start;
        while (index < source.length()) {
            char character = source.charAt(index);
            if (character == ',' || character == '}' || character == ']' || jsonWhitespace(character)) break;
            index++;
        }
        if (index == start) throw new IllegalArgumentException("missing JSON value");
        return index;
    }

    private static int jsonStringEnd(String source, int start) {
        if (start >= source.length() || source.charAt(start) != '"') {
            throw new IllegalArgumentException("JSON member name is not a string");
        }
        boolean escaped = false;
        for (int index = start + 1; index < source.length(); index++) {
            char character = source.charAt(index);
            if (escaped) {
                escaped = false;
            } else if (character == '\\') {
                escaped = true;
            } else if (character == '"') {
                return index + 1;
            }
        }
        throw new IllegalArgumentException("unterminated JSON string");
    }

    private static int skipJsonWhitespace(String source, int index) {
        while (index < source.length() && jsonWhitespace(source.charAt(index))) index++;
        return index;
    }

    private static boolean jsonWhitespace(char character) {
        return character == ' ' || character == '\t' || character == '\r' || character == '\n';
    }

    private static JsonObject projectionJson(QuestV2Models.Projection projection) {
        JsonObject root = new JsonObject();
        root.addProperty("contract_version", CONTRACT_VERSION);
        JsonObject run = new JsonObject();
        run.addProperty("public_id", projection.runPublicId().toString());
        run.addProperty("revision", projection.revision());
        run.addProperty("status", projection.status());
        if (projection.outcome() == null) run.add("outcome", com.google.gson.JsonNull.INSTANCE); else run.addProperty("outcome", projection.outcome());
        run.addProperty("quest_definition_public_id", projection.questDefinitionPublicId().toString());
        run.addProperty("quest_version_public_id", projection.questVersionPublicId().toString());
        run.addProperty("quest_publication_public_id", projection.questPublicationPublicId().toString());
        nullableProperty(run, "quest_title", projection.questTitle());
        nullableProperty(run, "quest_summary", projection.questSummary());
        root.add("run", run);
        JsonObject position = new JsonObject();
        position.addProperty("node_public_id", projection.currentPosition().nodePublicId().toString());
        JsonArray groups = new JsonArray();
        for (QuestV2Models.ObjectiveGroup group : projection.currentPosition().objectiveGroups()) {
            JsonObject json = new JsonObject();
            json.addProperty("public_id", group.publicId().toString());
            json.addProperty("composition", group.composition());
            if (group.requiredCount() != null) json.addProperty("required_count", group.requiredCount());
            json.add("objectives", objectiveJson(group.objectives()));
            groups.add(json);
        }
        position.add("objective_groups", groups);
        position.add("objectives", objectiveJson(projection.currentPosition().objectives()));
        JsonArray choices = new JsonArray();
        for (QuestV2Models.Choice choice : projection.currentPosition().choices()) {
            JsonObject json = new JsonObject(); json.addProperty("key", choice.key()); json.addProperty("locked", choice.locked());
            nullableProperty(json, "label", choice.label()); choices.add(json);
        }
        position.add("choices", choices);
        root.add("current_position", position);
        return root;
    }

    private static JsonArray objectiveJson(List<QuestV2Models.Objective> objectives) {
        JsonArray result = new JsonArray();
        for (QuestV2Models.Objective objective : objectives) {
            JsonObject json = new JsonObject();
            json.addProperty("public_id", objective.publicId().toString()); json.addProperty("progress", objective.progress());
            json.addProperty("target", objective.target()); json.addProperty("complete", objective.complete());
            nullableProperty(json, "label", objective.label()); result.add(json);
        }
        return result;
    }

    private static void nullableProperty(JsonObject object, String name, String value) {
        if (value == null) object.add(name, com.google.gson.JsonNull.INSTANCE);
        else object.addProperty(name, value);
    }

    private static JsonObject object(byte[] body, String name) {
        if (body == null || body.length == 0 || body.length > MAX_BODY_BYTES) throw new IllegalArgumentException(name + " body size");
        JsonElement value = QuestV2StrictJson.read(body);
        if (!value.isJsonObject()) throw new IllegalArgumentException(name + " is not an object");
        return value.getAsJsonObject();
    }

    private static void exact(JsonObject object, Set<String> expected, String name) {
        if (!object.keySet().equals(expected)) throw new IllegalArgumentException(name + " field set " + object.keySet());
    }
    private static void version(JsonObject object) { if (integer(object, "contract_version") != CONTRACT_VERSION) throw new IllegalArgumentException("unsupported contract version"); }
    private static JsonArray array(JsonObject o, String k) { if (!o.has(k) || !o.get(k).isJsonArray()) throw new IllegalArgumentException(k); return o.getAsJsonArray(k); }
    private static String string(JsonObject o, String k) { if (!o.has(k) || !o.get(k).isJsonPrimitive() || !o.get(k).getAsJsonPrimitive().isString()) throw new IllegalArgumentException(k); return o.get(k).getAsString(); }
    private static String nullableString(JsonObject o, String k) { return o.has(k) && !o.get(k).isJsonNull() ? string(o, k) : null; }
    static int integer(JsonObject o, String k) {
        JsonPrimitive primitive = primitive(o, k);
        if (!primitive.isNumber()) throw new IllegalArgumentException(k);
        try {
            return primitive.getAsBigDecimal().intValueExact();
        } catch (ArithmeticException | NumberFormatException malformed) {
            throw new IllegalArgumentException(k, malformed);
        }
    }
    static long longValue(JsonObject o, String k) {
        JsonPrimitive primitive = primitive(o, k);
        if (!primitive.isNumber()) throw new IllegalArgumentException(k);
        try {
            return primitive.getAsBigDecimal().longValueExact();
        } catch (ArithmeticException | NumberFormatException malformed) {
            throw new IllegalArgumentException(k, malformed);
        }
    }
    private static double finiteNumber(JsonObject object, String key) {
        JsonPrimitive primitive = primitive(object, key);
        if (!primitive.isNumber()) throw new IllegalArgumentException(key);
        double value = primitive.getAsDouble();
        if (!Double.isFinite(value)) throw new IllegalArgumentException(key);
        return value;
    }
    private static boolean bool(JsonObject o, String k) { JsonPrimitive p=primitive(o,k); if(!p.isBoolean()) throw new IllegalArgumentException(k); return p.getAsBoolean(); }
    private static JsonPrimitive primitive(JsonObject o,String k){if(!o.has(k)||!o.get(k).isJsonPrimitive())throw new IllegalArgumentException(k);return o.getAsJsonPrimitive(k);}
    static UUID uuid(JsonObject o,String k){
        String canonical = string(o, k).toLowerCase(Locale.ROOT);
        if (!CANONICAL_UUID.matcher(canonical).matches()) throw new IllegalArgumentException(k);
        return UUID.fromString(canonical);
    }
    private static UUID nullableUuid(JsonObject o,String k){return o.get(k).isJsonNull()?null:uuid(o,k);}
}
