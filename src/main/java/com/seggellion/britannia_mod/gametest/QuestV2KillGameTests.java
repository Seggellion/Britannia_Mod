package com.seggellion.britannia_mod.gametest;

import com.google.gson.JsonArray;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import com.seggellion.britannia_mod.BritanniaMod;
import com.seggellion.britannia_mod.quest.authority.QuestAuthoritySnapshot;
import com.seggellion.britannia_mod.quest.delivery.QuestRewardDeliveryClient;
import com.seggellion.britannia_mod.quest.delivery.QuestRewardDeliveryParser;
import com.seggellion.britannia_mod.quest.delivery.QuestRewardDeliveryReconciler;
import com.seggellion.britannia_mod.quest.events.QuestEventHandlers;
import com.seggellion.britannia_mod.quest.network.QuestServerAPI;
import com.seggellion.britannia_mod.quest.v2.QuestV2Client;
import com.seggellion.britannia_mod.quest.v2.QuestV2Feature;
import com.seggellion.britannia_mod.quest.v2.QuestV2Loader;
import com.seggellion.britannia_mod.quest.v2.QuestV2Runtime;
import com.seggellion.britannia_mod.registry.EntityRegistry;
import com.seggellion.britannia_mod.server.auth.ServerAuthRegistry;
import com.seggellion.britannia_mod.server.auth.ServerCredentials;
import com.seggellion.britannia_mod.server.http.RailsApiUrlResolver.Endpoint;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/**
 * questv2-m17-246: release-1 kill capture through the real death event, in legacy-retired mode.
 *
 * <p>Rails is a fake that applies the frozen v2-r7 rules it needs (event replay, death identity,
 * activation fence, owner). Every test ends or begins with a kill that does count, so an assertion
 * that nothing was sent cannot pass merely because the detector was not armed.
 */
@GameTestHolder(BritanniaMod.MODID)
@PrefixGameTestTemplate(false)
public final class QuestV2KillGameTests {
    private static final String TEMPLATE = "service_npc_spawn_test_empty";
    private QuestV2KillGameTests() {}

    @GameTest(template = TEMPLATE, batch = "quest_v2_kill_melee", timeoutTicks = 400)
    public static void meleeKillIsReportedOnceForTheInstalledActivation(GameTestHelper helper) {
        run(helper, scenario -> {
            ServerPlayer player = scenario.player();
            Run run = scenario.accept(player);
            scenario.await(() -> scenario.installed(player), "the accepted run", () -> {
                scenario.melee(player, scenario.spawn(EntityType.ZOMBIE));
                scenario.assertNothingReported("a kill of another species");

                LivingEntity mongbat = scenario.mongbat();
                DamageSource blow = scenario.melee(player, mongbat);
                check(scenario.observations.size() == 1 && run.progress == 1, "the melee kill was not applied once");
                JsonObject sent = JsonParser.parseString(scenario.observations.getFirst()).getAsJsonObject();
                JsonObject kill = sent.getAsJsonObject("observation");
                check(kill.get("victim_uuid").getAsString().equals(mongbat.getStringUUID())
                        && kill.get("entity_type_id").getAsString().equals("britannia_mod:mongbat")
                        && kill.get("activation_public_id").getAsString().equals(run.activation.toString())
                        && kill.get("credited_player_uuid").getAsString().equals(player.getStringUUID())
                        && sent.get("objective_public_id").getAsString().equals(run.objective.toString()),
                        "the kill observation did not carry the captured facts");
                scenario.repeatDeath(mongbat, blow);
                scenario.await(() -> scenario.settled(player), "the kill to settle", () -> {
                    scenario.repeatDeath(mongbat, blow);
                    check(scenario.observations.size() == 1 && scenario.settled(player),
                            "a repeated death callback produced a second fact");
                    scenario.succeed();
                });
            });
        });
    }

    @GameTest(template = TEMPLATE, batch = "quest_v2_kill_projectile", timeoutTicks = 400)
    public static void projectileKillCreditsOnlyThePlayerWhoOwnsTheProjectile(GameTestHelper helper) {
        run(helper, scenario -> {
            ServerPlayer player = scenario.player();
            Run run = scenario.accept(player);
            scenario.await(() -> scenario.installed(player), "the accepted run", () -> {
                Mob skeleton = scenario.spawn(EntityType.SKELETON);
                scenario.lethal(scenario.mongbat(),
                        helper.getLevel().damageSources().arrow(scenario.arrow(skeleton), skeleton));
                scenario.lethal(scenario.mongbat(),
                        helper.getLevel().damageSources().arrow(scenario.arrow(null), null));
                scenario.assertNothingReported("a projectile no player owns");
                skeleton.discard(); // It stands in the line of the real shot below.

                LivingEntity mongbat = scenario.mongbat();
                mongbat.setHealth(0.1F);
                Arrow flying = scenario.arrow(player);
                flying.setPos(mongbat.getX() - 1.5D, mongbat.getY(0.5D), mongbat.getZ());
                flying.shoot(1.0D, 0.0D, 0.0D, 2.0F, 0.0F);
                helper.getLevel().addFreshEntity(flying);
                scenario.await(() -> mongbat.isDeadOrDying() && scenario.settled(player), "the arrow kill", () -> {
                    check(scenario.observations.size() == 1 && run.progress == 1,
                            "the arrow kill was not credited to its shooter once");
                    scenario.succeed();
                });
            });
        });
    }

    @GameTest(template = TEMPLATE, batch = "quest_v2_kill_attribution", timeoutTicks = 400)
    public static void assistsPetsFakePlayersMobsAndCancelledDeathsEarnNothing(GameTestHelper helper) {
        run(helper, scenario -> {
            ServerPlayer player = scenario.player();
            ServerPlayer other = scenario.player();
            Run run = scenario.accept(player);
            scenario.login(other);
            scenario.await(() -> scenario.installed(player), "the accepted run", () -> {
                var sources = helper.getLevel().damageSources();
                LivingEntity finishedByWorld = scenario.wounded(player);
                check(finishedByWorld.getKillCredit() == player, "control: vanilla would credit this assist");
                scenario.lethal(finishedByWorld, sources.generic());
                scenario.assertNothingReported("an assist finished by the world");
                scenario.melee(other, scenario.wounded(player));
                scenario.assertNothingReported("an assist finished by another player");
                scenario.lethal(scenario.wounded(player), sources.mobAttack(scenario.spawn(EntityType.ZOMBIE)));
                scenario.assertNothingReported("an assist finished by a mob");

                Wolf wolf = scenario.spawn(EntityType.WOLF);
                wolf.tame(player);
                check(wolf.getOwner() == player, "control: the wolf was not tamed by the player");
                scenario.lethal(scenario.mongbat(), sources.mobAttack(wolf));
                scenario.assertNothingReported("a pet's kill");

                FakePlayer machine = new FakePlayer(helper.getLevel(),
                        new GameProfile(player.getUUID(), "[machine]"));
                scenario.lethal(scenario.mongbat(), sources.playerAttack(machine));
                scenario.assertNothingReported("a fake player's kill");

                LivingEntity spared = scenario.mongbat();
                AtomicInteger refused = new AtomicInteger();
                Consumer<LivingDeathEvent> refuse = event -> {
                    if (event.getEntity() != spared) return;
                    refused.incrementAndGet();
                    event.setCanceled(true);
                };
                NeoForge.EVENT_BUS.addListener(EventPriority.NORMAL, false, LivingDeathEvent.class, refuse);
                try {
                    spared.hurt(sources.playerAttack(player), 1000.0F);
                } finally {
                    NeoForge.EVENT_BUS.unregister(refuse);
                }
                spared.discard();
                check(refused.get() == 1, "control: the cancelled death was never posted");
                scenario.assertNothingReported("a cancelled death");

                scenario.melee(player, scenario.wounded(other));
                check(scenario.observations.size() == 1 && run.progress == 1,
                        "control: the lethal player was not credited");
                scenario.succeed();
            });
        });
    }

    @GameTest(template = TEMPLATE, batch = "quest_v2_kill_two_players", timeoutTicks = 400)
    public static void twoPlayersProgressOnlyTheirOwnRuns(GameTestHelper helper) {
        run(helper, scenario -> {
            ServerPlayer first = scenario.player();
            ServerPlayer second = scenario.player();
            Run firstRun = scenario.accept(first);
            Run secondRun = scenario.accept(second);
            scenario.await(() -> scenario.installed(first) && scenario.installed(second), "both runs", () -> {
                scenario.melee(first, scenario.mongbat());
                check(firstRun.progress == 1 && secondRun.progress == 0, "the first kill reached the wrong run");
                scenario.lethal(scenario.mongbat(),
                        helper.getLevel().damageSources().arrow(scenario.arrow(second), second));
                check(firstRun.progress == 1 && secondRun.progress == 1, "the second kill reached the wrong run");
                scenario.melee(first, scenario.mongbat());
                scenario.await(() -> scenario.settled(first) && scenario.settled(second), "the kills to settle", () -> {
                    check(firstRun.progress == 2 && secondRun.progress == 1,
                            "the players' runs did not stay independent");
                    check(scenario.observations.size() == 3, "one death produced more than one observation");
                    scenario.succeed();
                });
            });
        });
    }

    @GameTest(template = TEMPLATE, batch = "quest_v2_kill_restart", timeoutTicks = 600)
    public static void lostResponseAndRestartResendTheSameBodyAndCountOnce(GameTestHelper helper) {
        run(helper, scenario -> {
            ServerPlayer player = scenario.player();
            Run run = scenario.accept(player);
            scenario.await(() -> scenario.installed(player), "the accepted run", () -> {
                scenario.loseResponses = true;
                scenario.melee(player, scenario.mongbat());
                check(run.progress == 1 && !scenario.settled(player),
                        "control: Rails applied the kill but its answer was not lost");
                helper.runAfterDelay(5, () -> scenario.guard(() -> {
                    scenario.loader.maintain(scenario.server, player.getUUID());
                    check(scenario.observations.size() == 1, "the retry ignored its backoff");
                    scenario.clock.millis += 10_000L;
                    scenario.loader.maintain(scenario.server, player.getUUID());
                    check(scenario.observations.size() == 2, "the due retry was not sent");
                    helper.runAfterDelay(5, () -> scenario.guard(() -> scenario.resendAfterRestart(player, run)));
                }));
            });
        });
    }

    @GameTest(template = TEMPLATE, batch = "quest_v2_kill_before_acceptance", timeoutTicks = 400)
    public static void killsBeforeTheAcceptedRequirementIsInstalledAreNeverCredited(GameTestHelper helper) {
        run(helper, scenario -> {
            ServerPlayer player = scenario.player();
            scenario.login(player);
            scenario.await(() -> scenario.loader.journal(player.getUUID()) != null, "the empty journal", () -> {
                scenario.melee(player, scenario.mongbat());
                scenario.assertNothingReported("a kill before acceptance");
                scenario.heldRequirements = new CompletableFuture<>();
                Run run = scenario.accept(player);
                scenario.await(() -> scenario.requirementReads > 0, "the requirements read", () -> {
                    check(!scenario.installed(player), "control: the requirements read was not held");
                    scenario.melee(player, scenario.mongbat());
                    CompletableFuture<Void> release = scenario.heldRequirements;
                    scenario.heldRequirements = null;
                    release.complete(null);
                    scenario.await(() -> scenario.installed(player), "the accepted run", () -> {
                        scenario.loader.maintain(scenario.server, player.getUUID());
                        scenario.assertNothingReported("a kill from before the requirement was installed");
                        check(run.progress == 0, "an earlier kill was counted");
                        scenario.melee(player, scenario.mongbat());
                        check(scenario.observations.size() == 1 && run.progress == 1,
                                "control: a kill after acceptance was not credited");
                        scenario.succeed();
                    });
                });
            });
        });
    }

    @GameTest(template = TEMPLATE, batch = "quest_v2_kill_unsaved", timeoutTicks = 400)
    public static void killThatCannotBeSavedIsNotSent(GameTestHelper helper) {
        run(helper, scenario -> {
            ServerPlayer player = scenario.player();
            Run run = scenario.accept(player);
            scenario.await(() -> scenario.installed(player), "the accepted run", () -> {
                Path obstruction = scenario.durable.resolve("kills").resolve("pending.json.tmp");
                Files.createDirectories(obstruction);
                scenario.melee(player, scenario.mongbat());
                scenario.assertNothingReported("an unsaved kill");
                Files.delete(obstruction);
                scenario.melee(player, scenario.mongbat());
                check(run.progress == 1, "control: detection did not resume once saving worked");
                scenario.succeed();
            });
        });
    }

    @GameTest(template = TEMPLATE, batch = "quest_v2_kill_victims", timeoutTicks = 400)
    public static void playerVictimsAndTotemRescuesAreNotKills(GameTestHelper helper) {
        run(helper, scenario -> {
            ServerPlayer player = scenario.player();
            ServerPlayer victim = scenario.player();
            scenario.species = "minecraft:player";
            Run run = scenario.accept(player);
            scenario.await(() -> scenario.installed(player), "the accepted run", () -> {
                victim.die(helper.getLevel().damageSources().playerAttack(player));
                scenario.assertNothingReported("a player's death");
                check(scenario.loader.playerKilled(scenario.server, player.getUUID(), UUID.randomUUID(),
                        "minecraft:player"), "control: the detector was not armed for players");
                scenario.await(() -> scenario.settled(player), "the control kill to settle", () -> {
                    scenario.species = "britannia_mod:mongbat";
                    scenario.loader.refresh(scenario.server, player.getUUID());
                    scenario.await(() -> scenario.loader.activeRequirements(player.getUUID()).getFirst().objectives()
                            .getFirst().referenceKey().equals(scenario.species), "the mongbat objective", () -> {
                        LivingEntity rescued = scenario.mongbat();
                        rescued.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.TOTEM_OF_UNDYING));
                        rescued.hurt(helper.getLevel().damageSources().playerAttack(player), 1000.0F);
                        check(rescued.isAlive() && rescued.getOffhandItem().isEmpty(),
                                "control: the totem did not rescue the mongbat");
                        check(scenario.observations.size() == 1, "a totem rescue was reported as a kill");
                        // End what the totem granted, so the next ordinary blow is lethal.
                        rescued.removeAllEffects();
                        rescued.setAbsorptionAmount(0.0F);
                        rescued.invulnerableTime = 0;
                        rescued.setHealth(1.0F);
                        scenario.melee(player, rescued);
                        check(scenario.observations.size() == 2 && run.progress == 2,
                                "control: the real death after the rescue was not credited");
                        scenario.succeed();
                    });
                });
            });
        });
    }

    @GameTest(template = TEMPLATE, batch = "quest_v2_kill_killer_moves", timeoutTicks = 600)
    public static void killerDeathAndDimensionChangeMidSendKeepTheCredit(GameTestHelper helper) {
        run(helper, scenario -> {
            ServerPlayer player = scenario.player();
            Run run = scenario.accept(player);
            scenario.await(() -> scenario.installed(player), "the accepted run", () -> {
                scenario.heldAnswer = new CompletableFuture<>();
                scenario.melee(player, scenario.mongbat());
                player.setHealth(0.0F);
                player.die(helper.getLevel().damageSources().generic());
                check(player.isDeadOrDying() && !scenario.settled(player), "control: the kill was not mid-send");
                ServerPlayer respawned = scenario.server.getPlayerList().respawn(player, false,
                        Entity.RemovalReason.KILLED);
                scenario.players.set(0, respawned);
                scenario.releaseAnswer();
                scenario.await(() -> scenario.settled(respawned), "the kill made before dying", () -> {
                    check(run.progress == 1 && scenario.observations.size() == 1, "the killer's death lost the credit");
                    scenario.heldAnswer = new CompletableFuture<>();
                    BlockPos home = helper.absolutePos(new BlockPos(1, 1, 1));
                    respawned.teleportTo(helper.getLevel(), home.getX() + 0.5D, home.getY(), home.getZ() + 0.5D,
                            Set.of(), 0.0F, 0.0F);
                    scenario.melee(respawned, scenario.mongbat());
                    ServerLevel nether = scenario.server.getLevel(Level.NETHER);
                    nether.getChunk(0, 0);
                    respawned.teleportTo(nether, 0.5D, 80.0D, 0.5D, Set.of(), 0.0F, 0.0F);
                    check(respawned.level() == nether && !scenario.settled(respawned),
                            "control: the killer did not change dimension mid-send");
                    scenario.releaseAnswer();
                    scenario.await(() -> scenario.settled(respawned), "the kill made before travelling", () -> {
                        check(run.progress == 2 && scenario.observations.size() == 2,
                                "the dimension change lost or repeated the credit");
                        scenario.succeed();
                    });
                });
            });
        });
    }

    @GameTest(template = TEMPLATE, batch = "quest_v2_kill_killer_leaves", timeoutTicks = 600)
    public static void killerLogoutMidSendSettlesOrResendsTheSameKill(GameTestHelper helper) {
        run(helper, scenario -> {
            ServerPlayer player = scenario.player();
            Run run = scenario.accept(player);
            scenario.await(() -> scenario.installed(player), "the accepted run", () -> {
                scenario.heldAnswer = new CompletableFuture<>();
                scenario.melee(player, scenario.mongbat());
                scenario.logout(player);
                check(!scenario.settled(player), "control: the kill was not mid-send");
                scenario.releaseAnswer();
                scenario.await(() -> scenario.settled(player), "the answer after logout", () -> {
                    scenario.login(player);
                    scenario.await(() -> scenario.installed(player), "the second login", () -> {
                        check(run.progress == 1 && scenario.observations.size() == 1, "a settled kill was resent");
                        scenario.heldAnswer = new CompletableFuture<>();
                        scenario.melee(player, scenario.mongbat());
                        scenario.logout(player);
                        CompletableFuture<Void> lost = scenario.heldAnswer;
                        scenario.heldAnswer = null;
                        lost.completeExceptionally(new IOException("response lost"));
                        helper.runAfterDelay(5, () -> scenario.guard(() -> {
                            check(!scenario.settled(player), "control: the lost answer settled the kill");
                            scenario.login(player);
                            scenario.await(() -> scenario.settled(player), "the resend at login", () -> {
                                check(run.progress == 2 && scenario.observations.size() == 3
                                                && scenario.replays == 1
                                                && scenario.observations.get(1).equals(scenario.observations.get(2)),
                                        "login did not resend the same kill once");
                                scenario.succeed();
                            });
                        }));
                    });
                });
            });
        });
    }

    @GameTest(template = TEMPLATE, batch = "quest_v2_kill_legacy_control", timeoutTicks = 200)
    public static void unretiredLegacyPlayerStillUsesOnlyTheV1Call(GameTestHelper helper) {
        run(helper, scenario -> {
            ServerPlayer player = scenario.player();
            scenario.retired = false;
            scenario.install();
            scenario.melee(player, scenario.mongbat());
            check(scenario.legacyCalls.get() == 1,
                    "control: the observer the other tests rely on did not see the v1 kill call");
            scenario.assertNothingReported("a legacy player's kill");
            scenario.legacyCalls.set(0);
            scenario.succeed();
        });
    }

    // --- scenario -------------------------------------------------------------------------------

    @FunctionalInterface private interface Body { void run(Scenario scenario) throws Exception; }

    private static void run(GameTestHelper helper, Body body) {
        Scenario scenario = new Scenario(helper);
        scenario.guard(() -> { scenario.install(); body.run(scenario); });
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new GameTestAssertException(message);
    }

    private static final class Run {
        final UUID id = UUID.randomUUID(), objective = UUID.randomUUID(), activation = UUID.randomUUID(),
                node = UUID.randomUUID();
        final UUID owner;
        final Set<String> deaths = new HashSet<>();
        int progress;
        int revision = 1;
        Run(UUID owner) { this.owner = owner; }
    }

    private static final class Scenario {
        @FunctionalInterface private interface Step { void run() throws Exception; }

        final GameTestHelper helper;
        final MinecraftServer server;
        final Path durable;
        final MutableClock clock = new MutableClock();
        final List<String> observations = new ArrayList<>();
        final AtomicInteger legacyCalls = new AtomicInteger();
        final List<ServerPlayer> players = new ArrayList<>();
        final List<Entity> spawned = new ArrayList<>();
        final Map<UUID, Run> runs = new HashMap<>();
        final Map<String, String> receipts = new HashMap<>(), receivedBodies = new HashMap<>();
        final Optional<ServerCredentials> previousCredentials;
        final QuestV2Client client = new QuestV2Client(this::exchange);
        boolean retired = true;
        boolean loseResponses;
        int replays;
        String species = "britannia_mod:mongbat";
        CompletableFuture<Void> heldAnswer;
        int requirementReads;
        int pendingAtRestart;
        CompletableFuture<Void> heldRequirements;
        QuestV2Loader loader;
        private boolean cleaned;

        Scenario(GameTestHelper helper) {
            this.helper = helper;
            this.server = helper.getLevel().getServer();
            this.previousCredentials = ServerAuthRegistry.credentials(server);
            try {
                this.durable = Files.createTempDirectory("quest-v2-kill-");
            } catch (IOException failure) {
                throw new GameTestAssertException("no scenario directory: " + failure.getMessage());
            }
        }

        void guard(Step step) {
            try {
                step.run();
            } catch (GameTestAssertException failure) {
                cleanup();
                throw failure;
            } catch (Throwable failure) {
                cleanup();
                throw new GameTestAssertException("QuestV2 kill scenario failed: " + failure);
            }
        }

        void install() throws IOException {
            ServerAuthRegistry.installForGameTesting(server, ServerCredentials.forGameTesting(
                    URI.create("http://127.0.0.1:1"), UUID.randomUUID(), "kill-v2-gametest", false, Set.of(), retired));
            QuestServerAPI.installInvocationObserverForTesting((endpoint, player) -> legacyCalls.incrementAndGet());
            QuestRewardDeliveryReconciler.installPendingFetcher((ignored, owner) -> CompletableFuture.completedFuture(
                    new QuestRewardDeliveryClient.PendingFetched(
                            new QuestRewardDeliveryParser.PendingListing(owner, List.of()))));
            loader = QuestV2Loader.forGameTesting(durable, client, new SilentSink(), (pending, status, reason) -> {},
                    Set.of(), QuestV2Feature.ServerState.ENABLED, retired, clock);
            QuestV2Runtime.installForGameTesting(server, loader);
            players.forEach(player ->
                    QuestV2Runtime.setChannelSupportForGameTesting(server, player.getUUID(), true));
        }

        /** A new loader over the same files, as after a process restart, then every player logs in. */
        void restart() throws IOException {
            players.forEach(player -> loader.logout(player.getUUID()));
            install();
            pendingAtRestart = players.stream().mapToInt(player -> loader.pendingKills(player.getUUID())).sum();
            players.forEach(this::login);
        }

        ServerPlayer player() {
            ServerPlayer player = helper.makeMockServerPlayerInLevel();
            players.add(player);
            BlockPos at = helper.absolutePos(new BlockPos(1, 1, 1));
            player.teleportTo(at.getX() + 0.5D, at.getY(), at.getZ() + 0.5D);
            QuestV2Runtime.setChannelSupportForGameTesting(server, player.getUUID(), true);
            return player;
        }

        void releaseAnswer() {
            CompletableFuture<Void> release = heldAnswer;
            heldAnswer = null;
            release.complete(null);
        }

        void logout(ServerPlayer player) {
            QuestEventHandlers.onQuestV2Logout(new PlayerEvent.PlayerLoggedOutEvent(player));
        }

        void login(ServerPlayer player) { QuestV2ConsumerGameTests.productionLogin(player); }

        Run accept(ServerPlayer player) {
            Run run = new Run(player.getUUID());
            runs.put(run.id, run);
            // Joining the level already opened an unconfirmed session, so only a journal proves a login.
            if (loader.journal(player.getUUID()) != null) loader.refresh(server, player.getUUID());
            else login(player);
            return run;
        }

        boolean installed(ServerPlayer player) { return loader.activeRequirements(player.getUUID()).size() == 1; }
        boolean settled(ServerPlayer player) { return loader.pendingKills(player.getUUID()) == 0; }

        void assertNothingReported(String what) {
            check(observations.isEmpty() && players.stream().allMatch(this::settled), what + " was reported");
        }

        void repeatDeath(LivingEntity victim, DamageSource source) {
            NeoForge.EVENT_BUS.post(new LivingDeathEvent(victim, source));
            victim.die(source);
        }

        void resendAfterRestart(ServerPlayer player, Run run) throws IOException {
            loseResponses = false;
            restart();
            check(pendingAtRestart == 1, "control: the unanswered kill did not survive the restart");
            await(() -> settled(player) && installed(player), "the resent kill to settle", () -> {
                check(observations.size() == 3, "the kill was not resent once after the restart");
                check(Set.copyOf(observations).size() == 1, "a retry changed the request body");
                check(run.progress == 1 && replays == 2, "the resent kill was not answered as a replay");
                restart();
                await(() -> installed(player), "the second restart", () -> {
                    check(observations.size() == 3, "a settled kill was resent after another restart");
                    melee(player, mongbat());
                    check(run.progress == 2, "control: the detector did not survive the restart");
                    succeed();
                });
            });
        }

        <T extends Mob> T spawn(EntityType<T> type) {
            T mob = helper.spawn(type, new BlockPos(2, 1, 1));
            mob.setNoAi(true);
            mob.setNoGravity(true);
            spawned.add(mob);
            return mob;
        }

        LivingEntity mongbat() { return spawn(EntityRegistry.MONGBAT_ENTITY.get()); }

        /** A mongbat the player has already hurt but not killed. */
        LivingEntity wounded(ServerPlayer attacker) {
            LivingEntity victim = mongbat();
            check(victim.hurt(helper.getLevel().damageSources().playerAttack(attacker), 1.0F) && victim.isAlive(),
                    "control: the first blow did not wound the mongbat");
            victim.invulnerableTime = 0;
            return victim;
        }

        Arrow arrow(LivingEntity owner) {
            Arrow arrow = owner == null
                    ? new Arrow(helper.getLevel(), 0.0D, 0.0D, 0.0D, new ItemStack(Items.ARROW), null)
                    : new Arrow(helper.getLevel(), owner, new ItemStack(Items.ARROW), null);
            spawned.add(arrow);
            return arrow;
        }

        /** The player's own attack path, against a victim any blow will finish. */
        DamageSource melee(ServerPlayer player, LivingEntity victim) {
            victim.setHealth(0.1F);
            victim.invulnerableTime = 0;
            player.attack(victim);
            check(victim.isDeadOrDying(), "control: the melee attack did not kill");
            return player.damageSources().playerAttack(player);
        }

        void lethal(LivingEntity victim, DamageSource source) {
            victim.invulnerableTime = 0;
            victim.hurt(source, 1000.0F);
            check(victim.isDeadOrDying(), "control: " + source.getMsgId() + " did not kill");
        }

        void await(BooleanSupplier ready, String waitingFor, Step next) { await(ready, waitingFor, next, 100); }

        private void await(BooleanSupplier ready, String waitingFor, Step next, int attempts) {
            helper.runAfterDelay(1, () -> guard(() -> {
                if (ready.getAsBoolean()) next.run();
                else if (attempts == 0) throw new GameTestAssertException("timed out waiting for " + waitingFor);
                else await(ready, waitingFor, next, attempts - 1);
            }));
        }

        void succeed() {
            check(legacyCalls.get() == 0, "a QuestV1 API call was made in legacy-retired mode");
            cleanup();
            helper.succeed();
        }

        private void cleanup() {
            if (cleaned) return;
            cleaned = true;
            QuestServerAPI.resetInvocationObserverForTesting();
            QuestRewardDeliveryReconciler.resetPendingFetcher();
            QuestRewardDeliveryReconciler.clear(server);
            if (loader != null) players.forEach(player -> loader.logout(player.getUUID()));
            QuestV2Runtime.remove(server);
            if (previousCredentials.isPresent()) {
                ServerAuthRegistry.installForGameTesting(server, previousCredentials.get());
            } else {
                ServerAuthRegistry.clear(server);
            }
            QuestV2ConsumerGameTests.removePlayers(server, players.toArray(ServerPlayer[]::new));
            spawned.forEach(Entity::discard);
            try (var files = Files.walk(durable)) {
                for (Path path : files.sorted(java.util.Comparator.reverseOrder()).toList()) Files.delete(path);
            } catch (IOException leftover) {
                // Only a temporary directory; the scenario's own result stands.
            }
        }

        // --- fake Rails ---------------------------------------------------------------------------

        private CompletableFuture<QuestV2Client.Response> exchange(MinecraftServer ignored, Endpoint endpoint,
                                                                  Map<String, String> query, byte[] body) {
            return switch (endpoint) {
                case QUEST_V2_JOURNAL -> answer(200, journal(UUID.fromString(query.get("player_uuid"))));
                case QUEST_V2_REQUIREMENTS -> {
                    requirementReads++;
                    String requirements = requirements(runs.get(UUID.fromString(query.get("run_public_id"))));
                    yield heldRequirements == null ? answer(200, requirements)
                            : heldRequirements.thenCompose(released -> answer(200, requirements));
                }
                case QUEST_V2_OBSERVATIONS -> observe(new String(body, StandardCharsets.UTF_8));
                default -> CompletableFuture.failedFuture(new IllegalStateException("unexpected " + endpoint));
            };
        }

        private CompletableFuture<QuestV2Client.Response> observe(String body) {
            observations.add(body);
            JsonObject request = JsonParser.parseString(body).getAsJsonObject();
            String event = request.get("event_uuid").getAsString();
            JsonObject receipt;
            if (receipts.containsKey(event)) {
                check(receivedBodies.get(event).equals(body), "an event was resent with a different body");
                replays++;
                receipt = JsonParser.parseString(receipts.get(event)).getAsJsonObject();
                receipt.addProperty("replayed", true);
                receipt.add("original_request_uuid", receipt.get("request_uuid"));
            } else {
                JsonObject kill = request.getAsJsonObject("observation");
                Run run = runs.get(UUID.fromString(request.get("run_public_id").getAsString()));
                check(run != null && run.owner.toString().equals(kill.get("credited_player_uuid").getAsString()),
                        "the credited player does not own the addressed run");
                String result = !run.activation.toString().equals(kill.get("activation_public_id").getAsString())
                        ? "stale" : run.deaths.add(kill.get("death_uuid").getAsString()) ? "applied" : "irrelevant";
                if (result.equals("applied")) { run.progress++; run.revision++; }
                receipt = new JsonObject();
                receipt.addProperty("contract_version", 2);
                for (String key : List.of("run_public_id", "event_uuid", "request_uuid")) {
                    receipt.add(key, request.get(key));
                }
                receipt.addProperty("result", result);
                receipt.addProperty("run_revision", run.revision);
                receipt.addProperty("replayed", false);
                receipts.put(event, receipt.toString());
                receivedBodies.put(event, body);
            }
            String answered = receipt.toString();
            if (heldAnswer != null) return heldAnswer.thenCompose(released -> answer(200, answered));
            return loseResponses ? CompletableFuture.failedFuture(new IOException("response lost"))
                    : answer(200, receipt.toString());
        }

        private String journal(UUID player) {
            JsonArray projections = new JsonArray();
            for (Run run : runs.values()) {
                if (!run.owner.equals(player)) continue;
                JsonObject header = new JsonObject();
                header.addProperty("public_id", run.id.toString());
                header.addProperty("revision", run.revision);
                header.addProperty("status", "active");
                header.add("outcome", JsonNull.INSTANCE);
                for (String key : List.of("quest_definition_public_id", "quest_version_public_id",
                        "quest_publication_public_id")) header.addProperty(key, UUID.randomUUID().toString());
                header.addProperty("quest_title", "Doughty's Hunt");
                header.addProperty("quest_summary", "Slay mongbats.");
                JsonObject objective = new JsonObject();
                objective.addProperty("public_id", run.objective.toString());
                objective.addProperty("progress", run.progress);
                objective.addProperty("target", 10);
                objective.addProperty("complete", false);
                objective.addProperty("label", "Slay 10 mongbats");
                JsonArray objectives = new JsonArray();
                objectives.add(objective);
                JsonObject position = new JsonObject();
                position.addProperty("node_public_id", run.node.toString());
                position.add("objective_groups", new JsonArray());
                position.add("objectives", objectives);
                position.add("choices", new JsonArray());
                JsonObject projection = new JsonObject();
                projection.addProperty("contract_version", 2);
                projection.add("run", header);
                projection.add("current_position", position);
                projections.add(projection);
            }
            JsonObject root = new JsonObject();
            root.addProperty("contract_version", 2);
            root.add("runs", projections);
            root.add("next_cursor", JsonNull.INSTANCE);
            return root.toString();
        }

        /** The released kill:1 row, re-addressed to this run and pinned to this build's snapshot. */
        private String requirements(Run run) {
            JsonObject row = QuestV2ConsumerGameTests.fixture("v2-r7", "observation_requirements.json")
                    .getAsJsonArray("cases").get(0).getAsJsonObject().getAsJsonObject("objective");
            row.addProperty("public_id", run.objective.toString());
            row.addProperty("activation_public_id", run.activation.toString());
            JsonObject detector = row.getAsJsonObject("observation_requirement");
            detector.addProperty("activation_public_id", run.activation.toString());
            row.addProperty("reference_key", species);
            detector.addProperty("entity_type_id", species);
            detector.getAsJsonObject("authority_selector").addProperty("sha256",
                    QuestAuthoritySnapshot.entitiesFromRegistry().digest());
            JsonArray objectives = new JsonArray();
            objectives.add(row);
            JsonObject root = new JsonObject();
            root.addProperty("contract_version", 2);
            root.addProperty("run_public_id", run.id.toString());
            root.addProperty("run_revision", run.revision);
            root.addProperty("run_status", "active");
            root.add("run_outcome", JsonNull.INSTANCE);
            root.addProperty("node_public_id", run.node.toString());
            root.add("objectives", objectives);
            root.add("terminal_notice", JsonNull.INSTANCE);
            return root.toString();
        }

        private static CompletableFuture<QuestV2Client.Response> answer(int status, String body) {
            return CompletableFuture.completedFuture(
                    new QuestV2Client.Response(status, body.getBytes(StandardCharsets.UTF_8), null));
        }
    }

    private static final class SilentSink implements QuestV2Loader.ClientSink {
        @Override public void journal(UUID player, byte[] projection) {}
        @Override public boolean terminalNotice(UUID player, byte[] notice) { return false; }
        @Override public void message(UUID player, String message) {}
    }

    private static final class MutableClock extends Clock {
        private long millis = System.currentTimeMillis();
        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return Instant.ofEpochMilli(millis); }
        @Override public long millis() { return millis; }
    }
}
