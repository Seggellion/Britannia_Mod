package com.seggellion.britannia_mod.gametest;

import com.seggellion.britannia_mod.BritanniaMod;
import com.seggellion.britannia_mod.player.PlayerDataStore;
import com.seggellion.britannia_mod.quest.QuestCleanupService;
import com.seggellion.britannia_mod.quest.QuestItemStamp;
import com.seggellion.britannia_mod.quest.delivery.*;
import com.seggellion.britannia_mod.quest.equipment.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.CustomData;
import net.neoforged.neoforge.gametest.*;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;

/** Regression coverage for the existing equipment and cleanup paths retained by the v2 bridge. */
@GameTestHolder(BritanniaMod.MODID)
@PrefixGameTestTemplate(false)
public final class QuestV2PreservationGameTests {
    @GameTest(template = "service_npc_spawn_test_empty", batch = "quest_v2_preserve_reissue")
    public static void equipmentReissueHonorsCarriedCheckAndRailsTwoGrantLimit(GameTestHelper helper) {
        var player = helper.makeMockServerPlayerInLevel();
        var deliveries = new ArrayList<UUID>();
        AtomicInteger calls = new AtomicInteger();
        QuestRewardDeliveryService.installAcknowledger((server, request) ->
                CompletableFuture.completedFuture(new QuestRewardDeliveryClient.Failure("test_answer_lost")));
        QuestEquipmentReissueService.installTransport((actor, quest, item, carried, request) -> {
            check(actor == player && !carried, "reissue request did not use the server player's inventory");
            if (calls.incrementAndGet() > 2) return QuestEquipmentReissueService.Answer.unavailable("limit_reached");
            UUID id = UUID.randomUUID(); deliveries.add(id);
            return new QuestEquipmentReissueService.Answer(true, "", new QuestRewardDelivery(id, 0, "", "reissue",
                    List.of(new QuestRewardDeliveryItem(item, 1, false)), "pending", ""));
        });
        try {
            player.getInventory().clearContent();
            for (int i = 0; i < 2; i++) {
                check(QuestEquipmentReissueService.request(player, "rowan_farming_1", "britannia_mod:britannia_shovel")
                        == QuestEquipmentReissuePolicy.Outcome.GRANTED, "replacement was not granted");
                check(PlayerDataStore.hasDeliveryProof(player, deliveries.get(i)), "replacement bypassed permanent delivery proof");
                check(QuestEquipmentReissueService.request(player, "rowan_farming_1", "britannia_mod:britannia_shovel")
                        == QuestEquipmentReissuePolicy.Outcome.ALREADY_CARRIED, "carried tool spent another allowance");
                player.getInventory().clearContent();
            }
            check(QuestEquipmentReissueService.request(player, "rowan_farming_1", "britannia_mod:britannia_shovel")
                    == QuestEquipmentReissuePolicy.Outcome.LIMIT_REACHED, "third replacement ignored Rails limit");
            check(calls.get() == 3 && deliveries.size() == 2, "reissue count changed");
        } catch (GameTestAssertException failure) { throw failure;
        } catch (Throwable failure) { throw new GameTestAssertException("equipment preservation: " + failure.getMessage());
        } finally {
            QuestEquipmentReissueService.resetTransport(); QuestRewardDeliveryService.resetAcknowledger();
            for (UUID id : deliveries) {
                QuestRewardDeliveryLedgerStore.get(player.server).removeForTesting(id);
                QuestRewardDeliveryService.forgetScheduleForTesting(id);
            }
            player.server.getPlayerList().remove(player);
        }
        helper.succeed();
    }

    @GameTest(template = "service_npc_spawn_test_empty", batch = "quest_v2_preserve_cleanup")
    public static void cleanupRemovesOnlyExpiredTemporaryItemsAndPreservesPermanentRewards(GameTestHelper helper) {
        var player = helper.makeMockServerPlayerInLevel();
        try {
            player.getInventory().clearContent();
            player.getInventory().add(new ItemStack(Items.DIAMOND, 2));
            ItemStack temporary = new ItemStack(Items.STICK);
            CompoundTag stamp = new CompoundTag();
            stamp.putBoolean(QuestItemStamp.ITEM, true);
            stamp.putString(QuestItemStamp.OWNER_UUID, player.getStringUUID());
            stamp.putString(QuestItemStamp.QUEST_STATE_ID, "temporary-test");
            stamp.putString(QuestItemStamp.TRIGGER_KEY, "deliver");
            temporary.set(DataComponents.CUSTOM_DATA, CustomData.of(stamp));
            player.getInventory().add(temporary);
            QuestCleanupService.cleanupStaleLocalQuestState(player, List.of());
            check(player.getInventory().countItem(Items.STICK) == 0, "expired temporary item survived cleanup");
            check(player.getInventory().countItem(Items.DIAMOND) == 2, "cleanup removed permanent rewards");
        } catch (GameTestAssertException failure) { throw failure;
        } catch (Throwable failure) { throw new GameTestAssertException("cleanup preservation: " + failure.getMessage());
        } finally { player.server.getPlayerList().remove(player); }
        helper.succeed();
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new GameTestAssertException(message);
    }
}
