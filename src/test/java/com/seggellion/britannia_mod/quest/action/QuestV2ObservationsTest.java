package com.seggellion.britannia_mod.quest.action;

import com.seggellion.britannia_mod.quest.v2.*;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;
import java.nio.charset.StandardCharsets;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class QuestV2ObservationsTest {
    @Test void releasedRequirementsSubscribeOnlyToOpenActionAndReferenceKey() throws Exception {
        try (var stream = getClass().getResourceAsStream("/quest_platform_contract/v2-r2/requirements.json")) {
            var fixture = com.google.gson.JsonParser.parseString(new String(Objects.requireNonNull(stream).readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
            var requirements = QuestV2Protocol.parseRequirements(fixture.get("open").toString().getBytes(StandardCharsets.UTF_8));
            assertEquals(1, requirements.objectives().stream().filter(r -> QuestV2Observations.subscribes(r, QuestAction.CROP_HARVEST)).count());
            assertEquals(0, requirements.objectives().stream().filter(r -> QuestV2Observations.subscribes(r, QuestAction.CROP_PLANT)).count());
            var open = requirements.objectives().getFirst();
            var closed = new QuestV2Models.Requirement(open.publicId(), open.objectiveType(), open.referenceType(), open.referenceKey(),
                    open.quantity(), open.comparator(), open.progressPolicy(), null, false, null);
            assertFalse(QuestV2Observations.subscribes(closed, QuestAction.CROP_HARVEST));
        }
    }

    @Test void persistentOutboxKeepsIdentityActivationAndBytesAcrossRetryAndNeverEvictsV2Rows() {
        var store = new QuestActionOutboxStore(); UUID player = UUID.randomUUID();
        var first = row(player); store.record(first);
        for (int i = 1; i < 64; i++) assertEquals(QuestActionOutboxStore.RecordOutcome.CREATED, store.record(row(player)));
        assertEquals(QuestActionOutboxStore.RecordOutcome.FULL, store.record(row(player)));
        var legacy = new QuestActionOutboxEntry(row(player).event(), 0, 1, 0, "");
        assertEquals(QuestActionOutboxStore.RecordOutcome.FULL, store.record(legacy));
        var reloaded = QuestActionOutboxStore.load(store.save(new CompoundTag(), null), null);
        assertEquals(first, reloaded.find(first.eventUuid()).orElseThrow());
        var retry = reloaded.find(first.eventUuid()).orElseThrow().withFailure("timeout", 100).dueNow();
        assertArrayEquals(QuestV2Observations.encode(first), QuestV2Observations.encode(retry));
        assertEquals(first.v2().activation(), retry.v2().activation());
        assertTrue(reloaded.entriesFor(UUID.randomUUID()).isEmpty());
        assertEquals(64, reloaded.entriesFor(player).size());
    }

    private static QuestActionOutboxEntry row(UUID player) {
        var event = new QuestActionEvent(UUID.randomUUID(), player, QuestAction.DIRT_GATHER,
                "2026-10-18T00:00:00Z", "minecraft:overworld", 0, 0, 0,
                QuestActionSubject.builder().text("item_id", "minecraft:dirt").build(), null);
        return new QuestActionOutboxEntry(event, 0, 1, 0, "", new QuestActionOutboxEntry.V2Target(
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID()));
    }
}
