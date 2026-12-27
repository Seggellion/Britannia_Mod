package com.seggellion.britannia_mod.quest.v2;

import com.google.gson.JsonArray;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.seggellion.britannia_mod.network.payload.QuestV2HelloPayload;
import com.seggellion.britannia_mod.quest.authority.QuestAuthorityCapabilities;
import com.seggellion.britannia_mod.quest.authority.QuestAuthoritySnapshot;
import com.seggellion.britannia_mod.server.http.RailsApiUrlResolver.Endpoint;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.MinecraftServer;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.*;

/** questv2-m17-246: the v2-r7 kill:1 consumer and producer, without a world. */
class QuestV2KillsTest {
    private static final UUID RUN = UUID.fromString("40000000-0000-4000-8000-000000000101");
    private static final UUID PLAYER = UUID.fromString("14000000-0000-4000-8000-000000000101");
    private static final String ZOMBIE = "minecraft:zombie";
    @TempDir Path temp;

    @BeforeAll static void bootstrap() { SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); }

    // --- requirements ---------------------------------------------------------------------------

    @Test
    void releasedKillRequirementParsesWithEveryPinnedField() throws Exception {
        QuestV2Models.Requirement row = parse(killRow()).objectives().getFirst();
        assertEquals("slay", row.objectiveType());
        assertEquals(10, row.quantity());
        QuestV2Models.KillRequirement kill = row.killRequirement();
        assertEquals("britannia_mod:mongbat", kill.entityTypeId());
        assertEquals(new QuestV2Models.AuthoritySelector(UUID.fromString("11000000-0000-4000-8000-000000000101"), 7,
                "468c66d0cedc738196186e40ded5f687729e6b392421043b14513c25f0e01dc1",
                UUID.fromString("12000000-0000-4000-8000-000000000101"), "neoforge",
                "release1-fixture-build", "release1-fixture-content"), kill.authoritySelector());
        assertEquals(kill.authoritySelector().sha256(),
                QuestAuthoritySnapshot.entities(List.of("britannia_mod:mongbat")).digest(),
                "this loader's own snapshot construction must reproduce the frozen selector digest");
    }

    @Test
    void closedKillRowArmsNoDetectorAndMayNotCarryOne() throws Exception {
        JsonObject closed = killRow();
        closed.add("activation_public_id", JsonNull.INSTANCE);
        closed.addProperty("complete", true);
        assertThrows(IllegalArgumentException.class, () -> parse(closed));
        closed.remove("observation_requirement");
        assertNull(parse(closed).objectives().getFirst().killRequirement());
    }

    @Test
    void anyUnknownMissingOrDisagreeingKillFieldRefusesTheWholeRead() throws Exception {
        List<Consumer<JsonObject>> mutations = List.of(
                row -> row.remove("observation_requirement"),
                row -> row.add("observation_requirement", JsonNull.INSTANCE),
                row -> requirement(row).addProperty("assist_credit", true),
                row -> requirement(row).remove("entity_type_id"),
                row -> requirement(row).addProperty("schema", "kill:2"),
                row -> requirement(row).addProperty("schema", "destroy:1"),
                row -> requirement(row).addProperty("activation_public_id", UUID.randomUUID().toString()),
                row -> requirement(row).addProperty("entity_type_id", ZOMBIE),
                row -> selector(row).addProperty("server_hint", "x"),
                row -> selector(row).addProperty("kind", "location_manifest"),
                row -> selector(row).addProperty("revision", 0),
                row -> selector(row).addProperty("revision", "7"),
                row -> selector(row).addProperty("sha256", "468C66D0"),
                row -> selector(row).getAsJsonObject("applicability").addProperty("extra", "x"),
                row -> selector(row).getAsJsonObject("applicability").addProperty("loader", ""),
                row -> selector(row).getAsJsonObject("applicability").remove("content_fingerprint"),
                row -> row.addProperty("complete", true),
                row -> {
                    row.add("activation_public_id", JsonNull.INSTANCE);
                    row.remove("observation_requirement");
                },
                row -> row.addProperty("quantity", 0),
                row -> row.addProperty("comparator", "exactly"),
                row -> row.addProperty("comparator", "at_most"),
                row -> row.addProperty("progress_policy", "current_possession"),
                row -> row.addProperty("reference_type", "npc"),
                row -> row.addProperty("objective_type", "action"));
        for (int index = 0; index < mutations.size(); index++) {
            JsonObject row = killRow();
            mutations.get(index).accept(row);
            assertThrows(IllegalArgumentException.class, () -> parse(row), "mutation " + index);
        }
    }

    @Test
    void theOtherReleaseOneAndDeferredFamiliesStayRefused() throws Exception {
        JsonArray cases = fixture("observation_requirements.json").getAsJsonArray("cases");
        for (int index = 1; index < cases.size(); index++) {
            JsonObject row = cases.get(index).getAsJsonObject().getAsJsonObject("objective");
            assertThrows(IllegalArgumentException.class, () -> parse(row), row.get("objective_type").getAsString());
        }
        for (String family : List.of("pickup", "obtain", "location", "arrive", "craft", "escort", "destroy")) {
            JsonObject row = killRow();
            row.addProperty("objective_type", family);
            assertThrows(IllegalArgumentException.class, () -> parse(row), family);
        }
    }

    @Test
    void noReleaseOneTokenIsNewlyAdvertised() throws Exception {
        String advertised = QuestAuthorityCapabilities.capabilities().toString();
        for (var token : fixture("capability_delta.json").getAsJsonArray("proposed_tokens")) {
            // The entity snapshot attestation predates this delta; every other token must be absent.
            if (token.getAsString().equals(QuestAuthorityCapabilities.ENTITY)) continue;
            assertFalse(advertised.contains(token.getAsString()), token.getAsString());
        }
    }

    // --- wire -----------------------------------------------------------------------------------

    @Test
    void encodedKillIsTheReleasedRequestAndTheReleasedReceiptsSettleIt() throws Exception {
        JsonObject released = fixture("observations.json").getAsJsonArray("cases").get(0).getAsJsonObject();
        JsonObject request = released.getAsJsonObject("original_request");
        QuestV2KillOutbox.Kill kill = QuestV2KillOutbox.Kill.decode(request.toString());
        assertEquals(request.toString(), kill.encode());
        assertEquals("applied", QuestV2Protocol.killAnswer(kill, 200, bytes(released.get("original_response"))));
        QuestV2KillOutbox.Kill retraced = QuestV2KillOutbox.Kill.decode(released.get("replay_request").toString());
        assertEquals("applied", QuestV2Protocol.killAnswer(retraced, 200, bytes(released.get("replay_response"))));
        assertThrows(IllegalArgumentException.class,
                () -> QuestV2Protocol.killAnswer(kill, 200, bytes(released.get("replay_response"))));
        JsonObject assisted = request.deepCopy();
        assisted.getAsJsonObject("observation").addProperty("assist_player_uuid", UUID.randomUUID().toString());
        assertThrows(IllegalArgumentException.class, () -> QuestV2KillOutbox.Kill.decode(assisted.toString()));
    }

    @Test
    void evidenceRejectedSettlesAKillButIsStillUnknownToActionObservations() {
        QuestV2KillOutbox.Kill kill = kill(UUID.randomUUID());
        for (var row : Map.of(400, "invalid_request", 404, "not_found", 409, "conflict", 422, "evidence_rejected")
                .entrySet()) {
            byte[] body = refusal(kill.encode(), row.getValue()).getBytes(StandardCharsets.UTF_8);
            assertEquals(row.getValue(), QuestV2Protocol.killAnswer(kill, row.getKey(), body));
        }
        byte[] rejected = refusal(kill.encode(), "evidence_rejected").getBytes(StandardCharsets.UTF_8);
        assertThrows(IllegalArgumentException.class, () -> QuestV2Protocol.observationRefusal(
                kill.runPublicId(), kill.requestUuid(), 422, rejected));
        assertThrows(IllegalArgumentException.class, () -> QuestV2Protocol.killAnswer(kill, 409, rejected));
        byte[] escort = refusal(kill.encode(), "escort_not_bound").getBytes(StandardCharsets.UTF_8);
        assertThrows(IllegalArgumentException.class, () -> QuestV2Protocol.killAnswer(kill, 409, escort));
    }

    // --- durable store --------------------------------------------------------------------------

    @Test
    void outboxKeepsExactBytesOrderAndScheduleAcrossRestart() throws Exception {
        QuestV2KillOutbox outbox = outbox();
        QuestV2KillOutbox.Kill first = kill(UUID.randomUUID()), second = kill(UUID.randomUUID());
        assertTrue(outbox.enqueue(first)); assertTrue(outbox.enqueue(second));
        outbox.update(outbox.nextDue(PLAYER, 0).afterFailure(1_000L));

        QuestV2KillOutbox restarted = outbox();
        assertEquals(List.of(first, second), restarted.forPlayer(PLAYER).stream()
                .map(QuestV2KillOutbox.Pending::kill).toList());
        assertEquals(first.encode(), restarted.forPlayer(PLAYER).getFirst().body());
        assertEquals(second, restarted.nextDue(PLAYER, 10_999L).kill(), "a backed-off row does not block the next");
        assertEquals(first, restarted.nextDue(PLAYER, 11_000L).kill());
        restarted.retire(first.eventUuid());
        assertEquals(1, outbox().forPlayer(PLAYER).size());
    }

    @Test
    void outboxRefusesRatherThanEvictsAndAnotherPlayerIsUnaffected() throws Exception {
        QuestV2KillOutbox outbox = outbox();
        QuestV2KillOutbox.Kill oldest = kill(UUID.randomUUID());
        assertTrue(outbox.enqueue(oldest));
        for (int i = 1; i < QuestV2KillOutbox.MAX_PENDING_PER_PLAYER; i++) {
            assertTrue(outbox.enqueue(kill(UUID.randomUUID())));
        }
        assertFalse(outbox.enqueue(kill(UUID.randomUUID())));
        assertEquals(oldest, outbox().forPlayer(PLAYER).getFirst().kill());
        assertTrue(outbox.enqueue(new QuestV2KillOutbox.Kill(UUID.randomUUID(), UUID.randomUUID(), RUN,
                UUID.randomUUID(), "2026-12-15T14:00:00Z", UUID.randomUUID(), UUID.randomUUID(), ZOMBIE,
                UUID.randomUUID(), UUID.randomUUID())));
    }

    @Test
    void anUnreadableRowIsQuarantinedUnchangedWhileTheOthersKeepWorking() throws Exception {
        QuestV2KillOutbox.Kill damaged = kill(UUID.randomUUID()), good = kill(UUID.randomUUID());
        QuestV2KillOutbox first = outbox();
        assertTrue(first.enqueue(damaged)); assertTrue(first.enqueue(good));
        Path file = temp.resolve("kills/pending.json");
        JsonArray original = JsonParser.parseString(Files.readString(file)).getAsJsonArray();
        List<Consumer<JsonObject>> damages = List.of(row -> row.addProperty("state", "lost"),
                row -> row.addProperty("attempts", -1), row -> row.remove("malformed_answers"),
                row -> row.addProperty("extra", 1), row -> row.addProperty("body", "{"),
                row -> row.add("body", original.get(1).getAsJsonObject().get("body")));
        for (int index = 0; index < damages.size(); index++) {
            JsonArray rows = original.deepCopy();
            // The last case duplicates the good row, so it must follow it to be the one set aside.
            JsonObject broken = rows.remove(0).getAsJsonObject();
            damages.get(index).accept(broken);
            rows.add(broken);
            Files.writeString(file, rows.toString());
            QuestV2KillOutbox outbox = outbox();
            assertEquals(List.of(good), outbox.forPlayer(PLAYER).stream().map(QuestV2KillOutbox.Pending::kill).toList(),
                    "damage " + index);
            QuestV2KillOutbox.Kill added = kill(UUID.randomUUID());
            assertTrue(outbox.enqueue(added));
            outbox.retire(good.eventUuid());
            JsonArray saved = JsonParser.parseString(Files.readString(file)).getAsJsonArray();
            assertEquals(2, saved.size());
            assertEquals(broken, saved.get(1), "the damaged row must be kept exactly as it was found");
            assertEquals(added.encode(), saved.get(0).getAsJsonObject().get("body").getAsString());
        }
    }

    @Test
    void maximumPersistedMalformedCountSaturatesAndHoldsInsteadOfOverflowing() throws Exception {
        QuestV2KillOutbox.Kill saved = kill(UUID.randomUUID());
        assertTrue(outbox().enqueue(saved));
        Path file = temp.resolve("kills/pending.json");
        JsonArray rows = JsonParser.parseString(Files.readString(file)).getAsJsonArray();
        rows.get(0).getAsJsonObject().addProperty("malformed_answers", Integer.MAX_VALUE);
        Files.writeString(file, rows.toString());

        QuestV2KillOutbox reloaded = outbox();
        QuestV2KillOutbox.Pending later = reloaded.nextDue(PLAYER, 0L).afterMalformedAnswer(1_000L);
        reloaded.update(later);

        assertEquals(Integer.MAX_VALUE, later.malformedAnswers());
        assertEquals(QuestV2KillOutbox.State.HELD, later.state());
        assertNull(reloaded.nextDue(PLAYER, Long.MAX_VALUE), "the crafted row must not stay immediately due");
        QuestV2KillOutbox.Pending durable = outbox().forPlayer(PLAYER).getFirst();
        assertEquals(Integer.MAX_VALUE, durable.malformedAnswers());
        assertEquals(QuestV2KillOutbox.State.HELD, durable.state());
    }

    @Test
    void anUnboundedOrUnreadableFileIsLeftUntouchedAndOnlyStopsKills() throws Exception {
        Path file = temp.resolve("kills/pending.json");
        Files.createDirectories(file.getParent());
        for (String bad : List.of("{}", "[", "[" + "0,".repeat(QuestV2KillOutbox.MAX_ROWS) + "0]",
                "[]" + " ".repeat(QuestV2KillOutbox.MAX_FILE_BYTES))) {
            Files.writeString(file, bad);
            Rig rig = new Rig();
            assertNotNull(rig.loader.journal(PLAYER), "the rest of QuestV2 must stay available");
            assertFalse(rig.kill(UUID.randomUUID()));
            assertEquals(List.of(QuestV2Kills.NOT_RECORDED), rig.messages);
            assertTrue(rig.observations.isEmpty());
            assertEquals(bad, Files.readString(file));
        }
    }

    @Test
    void theRowBoundTheLoaderAcceptsIsAlsoTheBoundItWrites() throws Exception {
        Path file = temp.resolve("kills/pending.json");
        Files.createDirectories(file.getParent());
        Files.writeString(file, "[" + "0,".repeat(QuestV2KillOutbox.MAX_ROWS - 2) + "0]");
        QuestV2KillOutbox outbox = outbox();
        assertTrue(outbox.enqueue(kill(UUID.randomUUID())));
        assertFalse(outbox.enqueue(kill(UUID.randomUUID())));
        assertEquals(1, outbox().forPlayer(PLAYER).size());
    }

    // --- producer -------------------------------------------------------------------------------

    @Test
    void killIsSavedBeforeItIsSentAndEveryRetryCarriesTheSameBytes() throws Exception {
        Rig rig = new Rig();
        List<Integer> savedAtSend = new ArrayList<>();
        rig.onObservation = body -> {
            try { savedAtSend.add(outbox().forPlayer(PLAYER).size()); }
            catch (IOException failure) { throw new AssertionError(failure); }
        };
        rig.answers.add(body -> null);                                            // response lost
        rig.answers.add(body -> new QuestV2Client.Response(503, new byte[0], null));
        rig.answers.add(body -> new QuestV2Client.Response(429, new byte[0], null));
        rig.answers.add(body -> new QuestV2Client.Response(401,
                "{\"error\":\"unauthorized\"}".getBytes(StandardCharsets.UTF_8), null));
        UUID victim = UUID.randomUUID();
        assertTrue(rig.kill(victim));
        assertEquals(List.of(1), savedAtSend, "the first send must find its row already on disk");
        for (int attempt = 0; attempt < 3; attempt++) {
            rig.loader.maintain(null, PLAYER);
            assertEquals(attempt + 1, rig.observations.size(), "backoff must delay the retry");
            rig.clock.millis += 300_000L;
            rig.loader.maintain(null, PLAYER);
            assertEquals(attempt + 2, rig.observations.size());
        }
        rig.restart();
        assertEquals(5, rig.observations.size(), "login after a restart resends the saved row at once");
        assertEquals(1, Set.copyOf(rig.observations).size(), "a retry changed the request body");
        assertEquals(0, rig.loader.pendingKills(PLAYER));
        assertTrue(outbox().forPlayer(PLAYER).isEmpty());

        JsonObject sent = JsonParser.parseString(rig.observations.getFirst()).getAsJsonObject();
        JsonObject observation = sent.getAsJsonObject("observation");
        assertEquals(RUN.toString(), sent.get("run_public_id").getAsString());
        assertEquals(rig.activation.toString(), observation.get("activation_public_id").getAsString());
        assertEquals(victim.toString(), observation.get("victim_uuid").getAsString());
        assertEquals(PLAYER.toString(), observation.get("credited_player_uuid").getAsString());
        assertNotEquals(sent.get("event_uuid"), observation.get("death_uuid"));
    }

    @Test
    void unsavedKillIsNeitherSentNorCreditedAndDetectionResumesWhenSavingWorks() throws Exception {
        Rig rig = new Rig();
        Path obstruction = temp.resolve("kills/pending.json.tmp");
        Files.createDirectories(obstruction.resolve("busy"));
        UUID victim = UUID.randomUUID();
        assertFalse(rig.kill(victim));
        assertTrue(rig.observations.isEmpty());
        assertEquals(List.of(QuestV2Kills.NOT_RECORDED), rig.messages);
        assertEquals(0, rig.loader.pendingKills(PLAYER));
        Files.delete(obstruction.resolve("busy")); Files.delete(obstruction);
        assertTrue(rig.kill(UUID.randomUUID()));
        assertEquals(1, rig.observations.size());
    }

    @Test
    void repeatedCallbackForOneDeathMakesOneFactBeforeAndAfterItSettles() throws Exception {
        Rig rig = new Rig();
        CompletableFuture<QuestV2Client.Response> held = new CompletableFuture<>();
        rig.held = held;
        UUID victim = UUID.randomUUID();
        assertTrue(rig.kill(victim));
        assertFalse(rig.kill(victim), "duplicate while pending");
        held.complete(rig.applied(rig.observations.getFirst()));
        assertEquals(0, rig.loader.pendingKills(PLAYER));
        assertFalse(rig.kill(victim), "duplicate after settlement");
        assertEquals(1, rig.observations.size());
        assertEquals(QuestV2Kills.deathIdentity(victim), QuestV2Kills.deathIdentity(victim));
        assertNotEquals(QuestV2Kills.deathIdentity(victim), QuestV2Kills.deathIdentity(UUID.randomUUID()));
    }

    @Test
    void onlyAnInstalledOpenMatchingActivationIsATarget() throws Exception {
        Rig rig = new Rig();
        assertFalse(rig.loader.playerKilled(null, PLAYER, UUID.randomUUID(), "minecraft:skeleton"), "wrong species");
        assertFalse(rig.loader.playerKilled(null, UUID.randomUUID(), UUID.randomUUID(), ZOMBIE), "another player");
        rig.loader.logout(PLAYER);
        assertFalse(rig.kill(UUID.randomUUID()), "no compatible session");

        rig.rows = List.of();
        rig.login();
        assertFalse(rig.kill(UUID.randomUUID()), "a run with no installed slay requirement");
        rig.rows = List.of(rig.row(ZOMBIE, 5));
        rig.refresh();
        assertTrue(rig.observations.isEmpty(), "a kill before the requirement was installed must never be sent");
        assertTrue(rig.kill(UUID.randomUUID()), "control: the same detector records once installed");

        JsonObject complete = rig.row(ZOMBIE, 5);
        complete.add("activation_public_id", JsonNull.INSTANCE);
        complete.remove("observation_requirement");
        complete.addProperty("complete", true);
        rig.rows = List.of(complete);
        rig.refresh();
        assertFalse(rig.kill(UUID.randomUUID()), "a complete objective");
        assertEquals(1, rig.observations.size());
    }

    @Test
    void severalOpenActivationsForOneSpeciesAreNotFannedOut() throws Exception {
        Rig rig = new Rig();
        rig.rows = List.of(rig.row(ZOMBIE, 5), rig.row(ZOMBIE, 3));
        rig.refresh();
        assertFalse(rig.kill(UUID.randomUUID()));
        assertFalse(rig.kill(UUID.randomUUID()));
        assertTrue(rig.observations.isEmpty());
        assertEquals(List.of(QuestV2Kills.NOT_COUNTED), rig.messages, "reported once, not per kill");
    }

    @Test
    void anAcceptedRunKeepsCountingWhenUnrelatedEntitiesChangedTheSnapshot() throws Exception {
        Rig rig = new Rig();
        JsonObject row = rig.row(ZOMBIE, 5);
        selector(row).addProperty("sha256", QuestAuthoritySnapshot.entities(List.of("minecraft:pig", ZOMBIE)).digest());
        assertNotEquals(QuestV2Kills.liveEntityDigest(), selector(row).get("sha256").getAsString());
        rig.rows = List.of(row);
        rig.refresh();
        assertTrue(rig.kill(UUID.randomUUID()));
        assertEquals(1, rig.observations.size());
        assertTrue(rig.messages.isEmpty(), "a digest difference is a log diagnostic, not a player problem");
    }

    @Test
    void anEntityMissingFromThisBuildOrAnotherLoadersPinSuspendsTheDetector() throws Exception {
        Rig absent = new Rig();
        absent.rows = List.of(absent.row("britannia_mod:mongbat", 5)); // not registered in a vanilla bootstrap
        absent.refresh();
        assertFalse(absent.loader.playerKilled(null, PLAYER, UUID.randomUUID(), "britannia_mod:mongbat"));
        assertEquals(List.of(QuestV2Kills.NOT_COUNTED), absent.messages);
        assertTrue(absent.observations.isEmpty());

        Rig foreign = new Rig();
        JsonObject row = foreign.row(ZOMBIE, 5);
        selector(row).getAsJsonObject("applicability").addProperty("loader", "fabric");
        foreign.rows = List.of(row);
        foreign.refresh();
        assertFalse(foreign.kill(UUID.randomUUID()));
        assertFalse(foreign.kill(UUID.randomUUID()));
        assertEquals(List.of(QuestV2Kills.NOT_COUNTED), foreign.messages, "told once per login");
        foreign.loader.logout(PLAYER);
        foreign.login();
        assertFalse(foreign.kill(UUID.randomUUID()));
        assertEquals(2, foreign.messages.size(), "a still suspended player is told again after login");
        assertTrue(foreign.observations.isEmpty());
    }

    @Test
    void everyOtherContractRefusalSettlesTheRowAndLeavesTheDetectorArmed() throws Exception {
        Rig rig = new Rig();
        Map<Integer, String> refusals = new java.util.TreeMap<>(Map.of(400, "invalid_request", 404, "not_found",
                409, "conflict", 422, "evidence_rejected"));
        for (var refusal : refusals.entrySet()) {
            int before = rig.observations.size();
            rig.answers.add(body -> answer(refusal.getKey(), refusal(body, refusal.getValue())));
            assertTrue(rig.kill(UUID.randomUUID()), refusal.getValue());
            assertEquals(before + 1, rig.observations.size());
            assertTrue(outbox().forPlayer(PLAYER).isEmpty(), refusal.getValue() + " must retire the row on disk");
        }
        assertTrue(rig.messages.isEmpty());
        rig.restart();
        assertEquals(refusals.size(), rig.observations.size(), "a refused kill was resent after a restart");
    }

    @Test
    void semanticRefusalWithoutRunIsRetriedAndDoesNotRetireTheDurableRow() throws Exception {
        Rig rig = new Rig();
        rig.answers.add(body -> {
            JsonObject malformed = JsonParser.parseString(refusal(body, "not_found")).getAsJsonObject();
            malformed.remove("run_public_id");
            return answer(404, malformed.toString());
        });

        assertTrue(rig.kill(UUID.randomUUID()));
        List<QuestV2KillOutbox.Pending> pending = outbox().forPlayer(PLAYER);
        assertEquals(1, pending.size(), "the malformed refusal must not settle the observation");
        assertEquals(1, pending.getFirst().malformedAnswers());

        rig.clock.millis += 300_000L;
        rig.loader.maintain(null, PLAYER);
        assertEquals(2, rig.observations.size());
        assertEquals(rig.observations.getFirst(), rig.observations.getLast(), "the retry must keep the same body");
        assertTrue(outbox().forPlayer(PLAYER).isEmpty());
    }

    @Test
    void forbiddenServerKeepsTheRowAndSendsTheSameBytesLater() throws Exception {
        Rig rig = new Rig();
        rig.answers.add(body -> answer(403, "{\"error\":\"server_not_authorized\"}"));
        assertTrue(rig.kill(UUID.randomUUID()));
        assertEquals(1, outbox().forPlayer(PLAYER).size());
        rig.clock.millis += 10_000L;
        rig.loader.maintain(null, PLAYER);
        assertEquals(2, rig.observations.size());
        assertEquals(1, Set.copyOf(rig.observations).size());
        assertTrue(outbox().forPlayer(PLAYER).isEmpty());
    }

    @Test
    void unsupportedCapabilityKeepsTheWholeBacklogAndProbesWithOneRowAcrossRestart() throws Exception {
        Rig rig = new Rig();
        CompletableFuture<QuestV2Client.Response> held = new CompletableFuture<>();
        rig.held = held;
        for (int i = 0; i < 4; i++) assertTrue(rig.kill(UUID.randomUUID()));
        List<String> saved = outbox().forPlayer(PLAYER).stream().map(QuestV2KillOutbox.Pending::body).toList();
        assertEquals(4, saved.size());
        rig.unsupported = true;
        held.complete(answer(422, refusal(rig.observations.getFirst(), "unsupported_capability")));

        assertEquals(1, rig.observations.size(), "the rest of the activation was sent into the refusal");
        assertEquals(saved, outbox().forPlayer(PLAYER).stream().map(QuestV2KillOutbox.Pending::body).toList());
        assertFalse(rig.kill(UUID.randomUUID()), "the detector stays suspended");
        assertEquals(List.of(QuestV2Kills.NOT_COUNTED), rig.messages);
        rig.clock.millis += 299_999L;
        rig.loader.maintain(null, PLAYER);
        assertEquals(1, rig.observations.size(), "the probe must wait");
        rig.clock.millis += 1L;
        rig.loader.maintain(null, PLAYER);
        assertEquals(2, rig.observations.size(), "exactly one probe");

        rig.restart();
        assertEquals(3, rig.observations.size(), "one probe at login after a restart");
        assertEquals(Set.of(saved.getFirst()), Set.copyOf(rig.observations), "a probe must be the same bytes");
        assertFalse(rig.kill(UUID.randomUUID()), "the suspension must survive a restart");
        assertEquals(saved, outbox().forPlayer(PLAYER).stream().map(QuestV2KillOutbox.Pending::body).toList());

        rig.unsupported = false;
        rig.restart();
        assertEquals(saved, rig.observations.subList(3, 7), "an accepted probe releases the rest in order");
        assertTrue(outbox().forPlayer(PLAYER).isEmpty());
        assertTrue(rig.kill(UUID.randomUUID()), "the detector resumes");
    }

    @Test
    void malformedAnswersHoldASuspendedProbeWithoutReleasingItsActivation() throws Exception {
        Rig rig = new Rig();
        CompletableFuture<QuestV2Client.Response> first = new CompletableFuture<>();
        rig.held = first;
        for (int i = 0; i < 3; i++) assertTrue(rig.kill(UUID.randomUUID()));
        first.complete(answer(422, refusal(rig.observations.getFirst(), "unsupported_capability")));
        for (int i = 0; i < QuestV2KillOutbox.MAX_MALFORMED_ANSWERS; i++) {
            rig.answers.add(body -> answer(404, "<html>no route</html>"));
            rig.clock.millis += 300_000L;
            rig.loader.maintain(null, PLAYER);
        }

        assertEquals(1 + QuestV2KillOutbox.MAX_MALFORMED_ANSWERS, rig.observations.size(),
                "holding the probe must not drain another row");
        QuestV2KillOutbox durable = outbox();
        assertTrue(durable.isSuspended(rig.activation));
        assertEquals(QuestV2KillOutbox.State.SUSPENDED_HELD,
                durable.forPlayer(PLAYER).getFirst().state());
        assertEquals(List.of(QuestV2Kills.NOT_COUNTED, QuestV2Kills.HELD), rig.messages);
        assertFalse(rig.kill(UUID.randomUUID()), "a held probe must leave detection suspended");
        assertEquals(List.of(QuestV2Kills.NOT_COUNTED, QuestV2Kills.HELD), rig.messages,
                "the existing suspension notice remains once per login");

        rig.restart();
        assertEquals(1 + QuestV2KillOutbox.MAX_MALFORMED_ANSWERS, rig.observations.size(),
                "the held suspension must survive login and restart");
        assertEquals(3, outbox().forPlayer(PLAYER).size());
    }

    @Test
    void suspendedBacklogIsDroppedOnlyOnceItsActivationIsKnownClosed() throws Exception {
        Rig rig = new Rig();
        JsonObject open = rig.rows.getFirst();
        CompletableFuture<QuestV2Client.Response> held = new CompletableFuture<>();
        rig.held = held;
        for (int i = 0; i < 3; i++) assertTrue(rig.kill(UUID.randomUUID()));
        rig.unsupported = true;
        held.complete(answer(422, refusal(rig.observations.getFirst(), "unsupported_capability")));
        rig.requirementsStatus = 503;
        rig.refresh();
        assertEquals(3, outbox().forPlayer(PLAYER).size(), "a failed read proves nothing");
        rig.requirementsStatus = 200;
        rig.refresh();
        assertEquals(3, outbox().forPlayer(PLAYER).size(), "the activation is still open");
        JsonObject closed = open.deepCopy();
        closed.add("activation_public_id", JsonNull.INSTANCE);
        closed.remove("observation_requirement");
        closed.addProperty("complete", true);
        rig.rows = List.of(closed);
        rig.refresh();
        assertTrue(outbox().forPlayer(PLAYER).isEmpty());
        assertEquals(1, rig.observations.size());
    }

    @Test
    void suspendingOneActivationLeavesAnotherSpeciesWorking() throws Exception {
        Rig rig = new Rig();
        rig.rows = List.of(rig.row(ZOMBIE, 5), rig.row("minecraft:skeleton", 5));
        rig.refresh();
        rig.answers.add(body -> answer(422, refusal(body, "unsupported_capability")));
        assertTrue(rig.kill(UUID.randomUUID()));
        assertTrue(rig.loader.playerKilled(null, PLAYER, UUID.randomUUID(), "minecraft:skeleton"));
        assertEquals(2, rig.observations.size());
        assertEquals(1, rig.loader.pendingKills(PLAYER));
    }

    @Test
    void nonContractAnswerIsRetriedWithTheSameBytesAndThenHeldDurably() throws Exception {
        Rig rig = new Rig();
        for (int i = 0; i < QuestV2KillOutbox.MAX_MALFORMED_ANSWERS; i++) {
            rig.answers.add(body -> answer(404, "<html>no route</html>"));
        }
        assertTrue(rig.kill(UUID.randomUUID()));
        for (int sent = 1; sent < QuestV2KillOutbox.MAX_MALFORMED_ANSWERS; sent++) {
            assertEquals(sent, rig.observations.size());
            assertTrue(rig.messages.isEmpty(), "not held yet");
            if (sent == 4) { rig.restart(); continue; }
            rig.clock.millis += 300_000L;
            rig.loader.maintain(null, PLAYER);
        }
        assertEquals(QuestV2KillOutbox.MAX_MALFORMED_ANSWERS, rig.observations.size());
        assertEquals(1, Set.copyOf(rig.observations).size());
        assertEquals(List.of(QuestV2Kills.HELD), rig.messages);
        rig.restart();
        assertEquals(QuestV2KillOutbox.MAX_MALFORMED_ANSWERS, rig.observations.size(), "a held row is not resent");
        assertEquals(QuestV2KillOutbox.State.HELD, outbox().forPlayer(PLAYER).getFirst().state());
        assertTrue(rig.kill(UUID.randomUUID()), "a held row does not block later kills");
        assertEquals(1, rig.loader.pendingKills(PLAYER));

        // The documented operator release: edit the stopped server's file.
        Path file = temp.resolve("kills/pending.json");
        Files.writeString(file, Files.readString(file).replace("\"state\":\"held\"", "\"state\":\"queued\"")
                .replace("\"malformed_answers\":8", "\"malformed_answers\":0"));
        rig.restart();
        assertEquals(rig.observations.getFirst(), rig.observations.getLast());
        assertEquals(0, rig.loader.pendingKills(PLAYER));
    }

    @Test
    void aProxyPageThatClearsUpCostsNothing() throws Exception {
        Rig rig = new Rig();
        rig.answers.add(body -> answer(404, "<html>no route</html>"));
        assertTrue(rig.kill(UUID.randomUUID()));
        rig.clock.millis += 10_000L;
        rig.loader.maintain(null, PLAYER);
        assertEquals(2, rig.observations.size());
        assertEquals(0, rig.loader.pendingKills(PLAYER));
        assertTrue(rig.messages.isEmpty());
    }

    @Test
    void aFullOutboxTellsThePlayerAndAcceptsAgainOnceItDrains() throws Exception {
        Rig rig = new Rig();
        CompletableFuture<QuestV2Client.Response> held = new CompletableFuture<>();
        rig.held = held;
        for (int i = 0; i < QuestV2KillOutbox.MAX_PENDING_PER_PLAYER; i++) assertTrue(rig.kill(UUID.randomUUID()));
        assertTrue(rig.messages.isEmpty());
        assertFalse(rig.kill(UUID.randomUUID()));
        assertEquals(List.of(QuestV2Kills.NOT_RECORDED), rig.messages);
        held.complete(rig.applied(rig.observations.getFirst()));
        assertEquals(QuestV2KillOutbox.MAX_PENDING_PER_PLAYER, rig.observations.size());
        assertTrue(rig.kill(UUID.randomUUID()));
        assertEquals(1, rig.messages.size());
    }

    @Test
    void oneVictimKeepsItsDeathIdentityAcrossRestartAndAnotherVictimGetsItsOwn() throws Exception {
        Rig rig = new Rig();
        UUID victim = UUID.randomUUID();
        rig.answers.add(body -> null);
        assertTrue(rig.kill(victim));
        rig.answers.add(body -> null);
        rig.restart();
        assertFalse(rig.kill(victim), "still pending after the restart");
        rig.restart();
        assertEquals(0, rig.loader.pendingKills(PLAYER));
        rig.restart();
        // A crash can bring the settled victim back. Rails recognises the death by its identity.
        assertTrue(rig.kill(victim));
        assertTrue(rig.kill(UUID.randomUUID()));
        List<JsonObject> sent = rig.observations.stream().map(body -> JsonParser.parseString(body).getAsJsonObject())
                .toList();
        assertEquals(5, sent.size());
        assertEquals(death(sent.get(0)), death(sent.get(3)));
        assertNotEquals(sent.get(0).get("event_uuid"), sent.get(3).get("event_uuid"));
        assertNotEquals(death(sent.get(3)), death(sent.get(4)));
    }

    private static String death(JsonObject request) {
        return request.getAsJsonObject("observation").get("death_uuid").getAsString();
    }

    @Test
    void backlogDrainsOneRequestAtATimeInOrder() throws Exception {
        Rig rig = new Rig();
        CompletableFuture<QuestV2Client.Response> held = new CompletableFuture<>();
        rig.held = held;
        List<UUID> victims = List.of(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID());
        victims.forEach(rig::kill);
        assertEquals(1, rig.observations.size());
        assertEquals(3, rig.loader.pendingKills(PLAYER));
        held.complete(rig.applied(rig.observations.getFirst()));
        assertEquals(victims.stream().map(UUID::toString).toList(), rig.observations.stream()
                .map(body -> JsonParser.parseString(body).getAsJsonObject().getAsJsonObject("observation")
                        .get("victim_uuid").getAsString()).toList());
        assertEquals(0, rig.loader.pendingKills(PLAYER));
    }

    @Test
    void pendingKillKeepsItsPlayerInTheDurableCohort() throws Exception {
        assertTrue(outbox().enqueue(kill(UUID.randomUUID())));
        QuestV2Loader loader = new QuestV2Loader(temp, new QuestV2Client(new Rig.Silent()), new Sink(new ArrayList<>()),
                Clock.systemUTC(), (pending, status, reason) -> {}, Set.of(), QuestV2Feature.ServerState.ENABLED);
        assertTrue(loader.durablePlayers().contains(PLAYER));
        assertTrue(loader.hasPendingRequests(PLAYER));
        assertEquals(QuestV2Feature.Cohort.RETAINED, loader.cohort(PLAYER));
    }

    @Test
    void clientJournalNeverCarriesTheKillRequirement() throws Exception {
        Rig rig = new Rig();
        String projected = String.join("", rig.journals);
        assertFalse(projected.isEmpty());
        for (String secret : List.of("activation", "authority", "sha256", "entity_type_id", "observation_requirement",
                rig.activation.toString())) assertFalse(projected.contains(secret), secret);
    }

    // --- support --------------------------------------------------------------------------------

    private final class Rig implements QuestV2Client.Exchange {
        static final class Silent implements QuestV2Client.Exchange {
            @Override public CompletableFuture<QuestV2Client.Response> exchange(MinecraftServer server,
                    Endpoint endpoint, Map<String, String> query, byte[] body) { return new CompletableFuture<>(); }
        }
        final Path durable = temp;
        final MutableClock clock = new MutableClock();
        final List<String> observations = new ArrayList<>(), messages = new ArrayList<>(), journals = new ArrayList<>();
        final ArrayDeque<Function<String, QuestV2Client.Response>> answers = new ArrayDeque<>();
        final UUID activation = UUID.randomUUID();
        List<JsonObject> rows = List.of(row(ZOMBIE, 5));
        Consumer<String> onObservation = body -> {};
        CompletableFuture<QuestV2Client.Response> held;
        boolean unsupported;
        int requirementsStatus = 200;
        QuestV2Loader loader;

        Rig() throws Exception { restart(); }

        void restart() throws Exception {
            loader = new QuestV2Loader(durable, new QuestV2Client(this), new Sink(messages, journals), clock,
                    (pending, status, reason) -> {}, Set.of(PLAYER), QuestV2Feature.ServerState.ENABLED);
            login();
        }
        void login() {
            loader.login(null, PLAYER, true);
            loader.confirmHello(null, PLAYER, QuestV2HelloPayload.PROTOCOL);
        }
        void refresh() { loader.refresh(null, PLAYER); }
        boolean kill(UUID victim) { return loader.playerKilled(null, PLAYER, victim, ZOMBIE); }

        JsonObject row(String entity, int quantity) {
            try {
                JsonObject row = killRow();
                UUID id = rows == null ? activation : UUID.randomUUID();
                row.addProperty("public_id", UUID.randomUUID().toString());
                row.addProperty("reference_key", entity);
                row.addProperty("quantity", quantity);
                row.addProperty("activation_public_id", id.toString());
                requirement(row).addProperty("activation_public_id", id.toString());
                requirement(row).addProperty("entity_type_id", entity);
                selector(row).addProperty("sha256", QuestV2Kills.liveEntityDigest());
                return row;
            } catch (IOException failure) {
                throw new AssertionError(failure);
            }
        }

        QuestV2Client.Response applied(String body) {
            JsonObject request = JsonParser.parseString(body).getAsJsonObject();
            JsonObject receipt = new JsonObject();
            receipt.addProperty("contract_version", 2);
            for (String key : List.of("run_public_id", "event_uuid", "request_uuid")) receipt.add(key, request.get(key));
            receipt.addProperty("result", "applied"); receipt.addProperty("run_revision", 5);
            receipt.addProperty("replayed", false);
            return answer(200, receipt.toString());
        }

        @Override public CompletableFuture<QuestV2Client.Response> exchange(MinecraftServer server, Endpoint endpoint,
                                                                            Map<String, String> query, byte[] body) {
            if (endpoint == Endpoint.QUEST_V2_JOURNAL) {
                return done(QuestV2TestJson.journal(null, false).replace(QuestV2TestJson.RUN.toString(), RUN.toString()));
            }
            if (endpoint == Endpoint.QUEST_V2_REQUIREMENTS) {
                return CompletableFuture.completedFuture(answer(requirementsStatus,
                        requirementsStatus == 200 ? requirements(rows) : ""));
            }
            assertEquals(Endpoint.QUEST_V2_OBSERVATIONS, endpoint);
            String text = new String(body, StandardCharsets.UTF_8);
            observations.add(text);
            onObservation.accept(text);
            if (held != null) { var waiting = held; held = null; return waiting; }
            if (unsupported) return done(422, refusal(text, "unsupported_capability"));
            if (answers.isEmpty()) return CompletableFuture.completedFuture(applied(text));
            QuestV2Client.Response next = answers.removeFirst().apply(text);
            return next == null ? CompletableFuture.failedFuture(new IOException("response lost"))
                    : CompletableFuture.completedFuture(next);
        }
        private CompletableFuture<QuestV2Client.Response> done(String body) { return done(200, body); }
        private CompletableFuture<QuestV2Client.Response> done(int status, String body) {
            return CompletableFuture.completedFuture(answer(status, body));
        }
    }

    private record Sink(List<String> messages, List<String> journals) implements QuestV2Loader.ClientSink {
        Sink(List<String> messages) { this(messages, new ArrayList<>()); }
        @Override public void journal(UUID player, byte[] projection) {
            journals.add(new String(projection, StandardCharsets.UTF_8));
        }
        @Override public boolean terminalNotice(UUID player, byte[] notice) { return true; }
        @Override public void message(UUID player, String message) { messages.add(message); }
    }

    private static final class MutableClock extends Clock {
        private long millis = 1_800_000_000_000L;
        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return Instant.ofEpochMilli(millis); }
    }

    private QuestV2KillOutbox outbox() throws IOException {
        return new QuestV2KillOutbox(temp.resolve("kills"), true, QuestV2DurablePaths.realOperations());
    }

    private static QuestV2KillOutbox.Kill kill(UUID victim) {
        return new QuestV2KillOutbox.Kill(UUID.randomUUID(), UUID.randomUUID(), RUN, UUID.randomUUID(),
                "2026-12-15T14:00:00Z", UUID.randomUUID(), victim, ZOMBIE, PLAYER, QuestV2Kills.deathIdentity(victim));
    }

    private static QuestV2Client.Response answer(int status, String body) {
        return new QuestV2Client.Response(status, body.getBytes(StandardCharsets.UTF_8), null);
    }

    private static String refusal(String requestBody, String reason) {
        JsonObject request = JsonParser.parseString(requestBody).getAsJsonObject();
        JsonObject root = new JsonObject();
        root.addProperty("contract_version", 2);
        root.add("run_public_id", request.get("run_public_id")); root.add("request_uuid", request.get("request_uuid"));
        root.addProperty("result", "refused"); root.addProperty("reason", reason);
        root.addProperty("run_revision", 4);
        return root.toString();
    }

    private static JsonObject killRow() throws IOException {
        return fixture("observation_requirements.json").getAsJsonArray("cases").get(0).getAsJsonObject()
                .getAsJsonObject("objective");
    }
    private static JsonObject requirement(JsonObject row) { return row.getAsJsonObject("observation_requirement"); }
    private static JsonObject selector(JsonObject row) {
        return requirement(row).getAsJsonObject("authority_selector");
    }

    private static QuestV2Models.Requirements parse(JsonObject row) {
        return QuestV2Protocol.parseRequirements(requirements(List.of(row)).getBytes(StandardCharsets.UTF_8));
    }

    private static String requirements(List<JsonObject> rows) {
        JsonObject root = new JsonObject();
        root.addProperty("contract_version", 2); root.addProperty("run_public_id", RUN.toString());
        root.addProperty("run_revision", 4); root.addProperty("run_status", "active");
        root.add("run_outcome", JsonNull.INSTANCE); root.addProperty("node_public_id", QuestV2TestJson.NODE.toString());
        JsonArray objectives = new JsonArray(); rows.forEach(objectives::add);
        root.add("objectives", objectives); root.add("terminal_notice", JsonNull.INSTANCE);
        return root.toString();
    }

    private static byte[] bytes(Object json) { return json.toString().getBytes(StandardCharsets.UTF_8); }

    private static JsonObject fixture(String name) throws IOException {
        try (var stream = QuestV2KillsTest.class.getResourceAsStream("/quest_platform_contract/v2-r7/" + name)) {
            return JsonParser.parseString(new String(Objects.requireNonNull(stream).readAllBytes(),
                    StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }
}
