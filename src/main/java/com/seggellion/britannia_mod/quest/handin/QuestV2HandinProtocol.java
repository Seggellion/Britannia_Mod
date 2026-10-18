package com.seggellion.britannia_mod.quest.handin;

import com.google.gson.*;
import com.seggellion.britannia_mod.quest.v2.QuestV2Protocol;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** D-0116 shard-only envelopes. None of these objects may be sent to a client. */
public final class QuestV2HandinProtocol {
    private QuestV2HandinProtocol() {}
    private static JsonObject base(QuestHandinLedgerEntry row) {
        Objects.requireNonNull(row.v2());
        JsonObject body = new JsonObject();
        body.addProperty("contract_version", 2);
        body.addProperty("request_uuid", row.requestUuid().toString());
        body.addProperty("player_uuid", row.playerUuid().toString());
        return body;
    }
    public static byte[] prepare(QuestHandinLedgerEntry row) {
        JsonObject body = base(row);
        body.addProperty("handin_uuid", row.handinUuid().toString());
        body.addProperty("run_public_id", row.v2().run().toString());
        body.addProperty("objective_public_id", row.v2().objective().toString());
        body.addProperty("recipient_key", row.v2().recipient().toString());
        return bytes(body);
    }
    public static byte[] result(QuestHandinLedgerEntry row) {
        if (row.proof().isEmpty()) throw new IllegalArgumentException("no saved evidence");
        JsonObject body = base(row);
        body.addProperty("handin_uuid", row.handinUuid().toString());
        body.addProperty("removed", true);
        body.add("removed_items", items(row.proof(), true));
        body.add("missing_items", new JsonArray());
        return bytes(body);
    }
    public static byte[] reconcile(QuestHandinLedgerEntry row) {
        JsonObject body = base(row);
        JsonArray ids = new JsonArray(); ids.add(row.handinUuid().toString());
        body.add("handin_uuids", ids);
        return bytes(body);
    }
    public static JsonArray items(List<QuestHandinRemoval> entries, boolean evidence) {
        JsonArray array = new JsonArray();
        for (var entry : entries) {
            JsonObject item = new JsonObject();
            item.addProperty("id", entry.itemId()); item.addProperty("count", entry.count());
            if (evidence) item.addProperty("requirement_index", entry.requirementIndex());
            array.add(item);
        }
        return array;
    }
    public static List<QuestHandinRemoval> items(JsonObject root, String field, boolean evidence) {
        if (!root.has(field) || !root.get(field).isJsonArray()) throw new IllegalArgumentException(field);
        JsonArray array = root.getAsJsonArray(field);
        // Empty remote evidence is a mismatch against a removal marker, not a transport retry.
        if ((!evidence && array.isEmpty()) || array.size() > 8) throw new IllegalArgumentException(field);
        List<QuestHandinRemoval> result = new ArrayList<>();
        for (var value : array) {
            JsonObject item = value.getAsJsonObject();
            if (!item.keySet().equals(evidence ? Set.of("id", "count", "requirement_index") : Set.of("id", "count")))
                throw new IllegalArgumentException(field);
            if (!item.getAsJsonPrimitive("id").isString()) throw new IllegalArgumentException("item id");
            var entry = QuestHandinRemoval.literal(evidence ? integer(item, "requirement_index") : result.size(),
                    item.get("id").getAsString(), integer(item, "count"));
            if (!entry.itemId().equals(item.get("id").getAsString())) throw new IllegalArgumentException("noncanonical item id");
            result.add(entry);
        }
        QuestV2HandinRecovery.reconcile(QuestV2HandinRecovery.Outcome.PENDING, result, List.of());
        return List.copyOf(result);
    }
    public static JsonObject answer(int status, byte[] bytes, QuestHandinLedgerEntry row, boolean reconcile) {
        JsonObject answer = QuestV2Protocol.parseEnvelope(bytes);
        equal(answer, "request_uuid", row.requestUuid());
        String result = answer.get("result").getAsString();
        if ("refused".equals(result)) {
            Set<String> fields = Set.of("contract_version", "request_uuid", "result", "reason");
            if (answer.has("run_public_id")) {
                fields = Set.of("contract_version", "request_uuid", "result", "reason", "run_public_id", "run_revision");
                equal(answer, "run_public_id", row.v2().run());
                revision(answer);
            }
            if (!answer.keySet().equals(fields) || !answer.getAsJsonPrimitive("reason").isString())
                throw new IllegalArgumentException("hand-in refusal fields");
            String reason = answer.get("reason").getAsString();
            boolean valid = switch (status) {
                case 400 -> Set.of("invalid_request", "unsupported_version", "invalid_identity").contains(reason);
                case 404 -> reason.equals("not_found");
                case 409 -> reason.equals("conflict");
                case 422 -> Set.of("evidence_rejected", "unsupported_capability").contains(reason);
                default -> false;
            };
            if (!valid) throw new IllegalArgumentException("hand-in refusal status");
            return answer;
        }
        if (status != 200 || (reconcile && !result.equals("reconciled")))
            throw new IllegalArgumentException("hand-in success status/result");
        if (reconcile && result.equals("reconciled")) {
            if (!answer.keySet().equals(Set.of("contract_version", "request_uuid", "result", "handins")))
                throw new IllegalArgumentException("reconcile fields");
        }
        if (reconcile) {
            if (!answer.get("handins").isJsonArray() || answer.getAsJsonArray("handins").size() != 1)
                throw new IllegalArgumentException("reconcile count/order");
            JsonObject entry = answer.getAsJsonArray("handins").get(0).getAsJsonObject();
            equal(entry, "handin_uuid", row.handinUuid());
            if (!entry.getAsJsonPrimitive("outcome").isString()) throw new IllegalArgumentException("outcome");
            String outcome = entry.get("outcome").getAsString();
            Set<String> fields = new HashSet<>(Set.of("handin_uuid", "outcome"));
            switch (outcome) {
                case "consumed" -> fields.addAll(Set.of("required_items", "removed_items"));
                case "cancelled_refunded" -> fields.addAll(Set.of("required_items", "removed_items", "cancelled_reason", "refund_delivery_uuid"));
                case "cancelled" -> fields.addAll(Set.of("required_items", "cancelled_reason"));
                case "pending" -> fields.add("required_items");
                case "unknown" -> { }
                default -> throw new IllegalArgumentException("reconcile outcome");
            }
            if (!entry.keySet().equals(fields)) throw new IllegalArgumentException("reconcile entry fields");
            if (entry.has("required_items") && !items(entry, "required_items", false).equals(row.v2().required()))
                throw new IllegalArgumentException("reconcile required_items");
            if (entry.has("removed_items")) {
                for (var item : items(entry, "removed_items", true))
                    if (item.requirementIndex() >= row.v2().required().size()) throw new IllegalArgumentException("reconcile requirement_index");
            }
            if (entry.has("refund_delivery_uuid")) canonicalUuid(entry, "refund_delivery_uuid");
            if (entry.has("cancelled_reason") && (!entry.getAsJsonPrimitive("cancelled_reason").isString()
                    || !Set.of("completed_elsewhere", "abandoned", "finalization_refused").contains(entry.get("cancelled_reason").getAsString())))
                throw new IllegalArgumentException("reconcile cancelled_reason");
        }
        if (!reconcile && !"refused".equals(result)) {
            Set<String> fields = new HashSet<>(Set.of("contract_version", "handin_uuid", "run_public_id",
                    "objective_public_id", "request_uuid", "result", "run_revision", "replayed"));
            switch (result) {
                case "prepared" -> { fields.add("activation_public_id"); fields.add("required_items"); }
                case "cancelled_refunded" -> { fields.add("refund_delivery_uuid"); canonicalUuid(answer, "refund_delivery_uuid"); }
                case "items_missing" -> fields.add("missing_items");
                case "consumed", "cancelled" -> { }
                default -> throw new IllegalArgumentException("hand-in result");
            }
            if (!answer.getAsJsonPrimitive("replayed").isBoolean()) throw new IllegalArgumentException("replayed");
            if (answer.get("replayed").getAsBoolean()) {
                fields.add("original_request_uuid"); canonicalUuid(answer, "original_request_uuid");
            }
            if (!answer.keySet().equals(fields))
                throw new IllegalArgumentException("hand-in fields");
            revision(answer);
            equal(answer, "handin_uuid", row.handinUuid());
            equal(answer, "run_public_id", row.v2().run());
            equal(answer, "objective_public_id", row.v2().objective());
            if (!answer.getAsJsonPrimitive("replayed").isBoolean()) throw new IllegalArgumentException("replayed");
        }
        return answer;
    }
    private static void revision(JsonObject answer) {
        if (!answer.getAsJsonPrimitive("run_revision").isNumber()
                || !answer.get("run_revision").getAsString().matches("[0-9]{1,18}"))
            throw new IllegalArgumentException("run_revision");
    }
    public static void equal(JsonObject object, String key, UUID expected) {
        if (!object.has(key) || !object.get(key).isJsonPrimitive() || !object.getAsJsonPrimitive(key).isString())
            throw new IllegalArgumentException(key);
        if (!expected.toString().equals(object.get(key).getAsString())) throw new IllegalArgumentException(key);
    }
    private static void canonicalUuid(JsonObject object, String key) {
        if (!object.has(key) || !object.get(key).isJsonPrimitive() || !object.getAsJsonPrimitive(key).isString())
            throw new IllegalArgumentException(key);
        String value = object.get(key).getAsString();
        if (!value.matches("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}"))
            throw new IllegalArgumentException(key);
    }
    private static int integer(JsonObject object, String key) {
        var value = object.getAsJsonPrimitive(key);
        if (!value.isNumber() || !value.getAsString().matches("[0-9]{1,9}")) throw new IllegalArgumentException(key);
        return value.getAsInt();
    }
    private static byte[] bytes(JsonObject body) { return body.toString().getBytes(StandardCharsets.UTF_8); }
}
