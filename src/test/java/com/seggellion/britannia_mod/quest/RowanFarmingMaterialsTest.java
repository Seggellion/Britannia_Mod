package com.seggellion.britannia_mod.quest;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * What stages four and five actually need, and what a player who already has some of it is told.
 *
 * <p>The subtraction is the whole point. "Existing carried materials may satisfy a requirement; do
 * not force extra collection when the player already has enough" is a rule about the guidance as
 * much as about the hand-in, and a message that sends someone to find what is in their own pack is
 * how people learn to stop reading messages.
 */
class RowanFarmingMaterialsTest {

    private static final UUID PLAYER = UUID.fromString("069a79f4-44e9-4726-a5be-fca90e38aaf5");

    @Test
    void onlyTheTwoStagesThatSpendMaterialsAskForAny() {
        assertTrue(RowanFarmingMaterials.requirementsFor("rowan_farming_1").isEmpty());
        assertTrue(RowanFarmingMaterials.requirementsFor("rowan_farming_2").isEmpty());
        assertTrue(RowanFarmingMaterials.requirementsFor("rowan_farming_3").isEmpty());
        assertFalse(RowanFarmingMaterials.requirementsFor(RowanQuestlineHooks.MIX_QUEST_KEY).isEmpty());
        assertFalse(RowanFarmingMaterials.requirementsFor(RowanQuestlineHooks.HARVEST_QUEST_KEY).isEmpty());
    }

    @Test
    void aQuestWithNoMaterialsAsksForNothingAndCannotBeToldOtherwise() {
        assertTrue(RowanFarmingMaterials.requirementsFor("some_other_quest").isEmpty());
        assertTrue(RowanFarmingMaterials.requirementsFor(null).isEmpty());
        assertTrue(RowanFarmingMaterials.outstanding("some_other_quest", Map.of()).isEmpty());
        assertFalse(RowanFarmingMaterials.needsDung("some_other_quest"));
    }

    @Test
    void bothRemixStagesNeedFreshDungAndDirt() {
        for (String stage : List.of(RowanQuestlineHooks.MIX_QUEST_KEY, RowanQuestlineHooks.HARVEST_QUEST_KEY)) {
            Map<String, Integer> tally = RowanFarmingMaterials.tally(stage);
            assertEquals(1, tally.get(RowanFarmingMaterials.DUNG), stage);
            assertEquals(1, tally.get(RowanFarmingMaterials.DIRT), stage);
            assertEquals(2, tally.get(RowanFarmingMaterials.EMPTY_BOWL), stage);
            assertEquals(3, tally.size(), stage + " asks for dung, dirt and bowls, and nothing else");
            assertTrue(RowanFarmingMaterials.needsDung(stage), stage);
        }
    }

    @Test
    void aPlayerCarryingEverythingIsToldNothing() {
        assertTrue(RowanFarmingMaterials.outstanding(RowanQuestlineHooks.MIX_QUEST_KEY, Map.of(
                RowanFarmingMaterials.DUNG, 1,
                RowanFarmingMaterials.DIRT, 1,
                RowanFarmingMaterials.EMPTY_BOWL, 2)).isEmpty());
    }

    /**
     * No bucket is ever asked for.
     *
     * <p>The fertilized-dirt chain fills a bowl at a water source and never touches one -- and stage
     * three's hand-in takes the player's bucket and returns nothing, so asking for it sent every
     * player looking for an item they neither need nor can still have.
     */
    @Test
    void noStageAsksForABucketTheChainNeverUses() {
        for (String stage : List.of(RowanQuestlineHooks.MIX_QUEST_KEY, RowanQuestlineHooks.HARVEST_QUEST_KEY)) {
            assertEquals(0, byId(RowanFarmingMaterials.outstanding(stage, Map.of()),
                    "minecraft:water_bucket"), stage);
            assertEquals(0, byId(RowanFarmingMaterials.outstanding(stage, Map.of()),
                    "minecraft:bucket"), stage);
            assertFalse(RowanFarmingMaterials.tally(stage).containsKey("minecraft:water_bucket"), stage);
        }
    }

    /** The finished good short-circuits the list: nothing to gather if it is already mixed. */
    @Test
    void aPlayerAlreadyHoldingFertilizedDirtIsToldNothing() {
        assertTrue(RowanFarmingMaterials.outstanding(RowanQuestlineHooks.HARVEST_QUEST_KEY,
                Map.of(RowanFarmingMaterials.FERTILIZED_DIRT, 1)).isEmpty(),
                "telling a player to find dung for a mix they are holding is telling them to redo it");
    }

    @Test
    void aSpareDungMeansOnlyTheRestIsAskedFor() {
        List<RowanFarmingMaterials.Requirement> outstanding = RowanFarmingMaterials.outstanding(
                RowanQuestlineHooks.HARVEST_QUEST_KEY, Map.of(
                        RowanFarmingMaterials.DUNG, 3,
                        RowanFarmingMaterials.EMPTY_BOWL, 2));

        assertEquals(1, outstanding.size());
        assertEquals(RowanFarmingMaterials.DIRT, outstanding.get(0).itemId());
        assertEquals(1, outstanding.get(0).count());
    }

    @Test
    void onlyTheShortfallIsReportedWhenAPlayerHasSomeOfWhatIsNeeded() {
        List<RowanFarmingMaterials.Requirement> outstanding = RowanFarmingMaterials.outstanding(
                RowanQuestlineHooks.MIX_QUEST_KEY, Map.of(RowanFarmingMaterials.EMPTY_BOWL, 1));

        assertEquals(1, byId(outstanding, RowanFarmingMaterials.EMPTY_BOWL),
                "one of the two bowls is already in the pack");
        assertEquals(1, byId(outstanding, RowanFarmingMaterials.DUNG));
        assertEquals(1, byId(outstanding, RowanFarmingMaterials.DIRT));
    }

    @Test
    void anEmptyPackIsToldTheWholeList() {
        assertEquals(3, RowanFarmingMaterials.outstanding(
                RowanQuestlineHooks.HARVEST_QUEST_KEY, Map.of()).size());
        assertEquals(3, RowanFarmingMaterials.outstanding(
                RowanQuestlineHooks.HARVEST_QUEST_KEY, null).size());
    }

    @Test
    void bothRemixStagesBringTheDungScheduleForwardAndTheOthersDoNot() {
        assertTrue(RowanQuestlineHooks.expeditesDung(RowanQuestlineHooks.DUNG_QUEST_KEY));
        assertTrue(RowanQuestlineHooks.expeditesDung(RowanQuestlineHooks.MIX_QUEST_KEY));
        assertTrue(RowanQuestlineHooks.expeditesDung(RowanQuestlineHooks.HARVEST_QUEST_KEY));
        assertFalse(RowanQuestlineHooks.expeditesDung("rowan_farming_2"));
        assertFalse(RowanQuestlineHooks.expeditesDung("rowan_farming_3"));
        assertFalse(RowanQuestlineHooks.expeditesDung(null));
    }

    @Test
    void recreatedV2TitlesMapOnlyTheFiveAuthoredStagesToLegacyBehaviorKeys() {
        List<String> titles = List.of(
                "From Soil to Supper (1 of 5): Shovel Dung",
                "From Soil to Supper (2 of 5): Shovel Dirt",
                "From Soil to Supper (3 of 5): Fill the Water Bucket",
                "From Soil to Supper (4 of 5): Mix Fertilized Dirt",
                "From Soil to Supper (5 of 5): Plant and Harvest");
        for (int stage = 1; stage <= titles.size(); stage++) {
            assertEquals("rowan_farming_" + stage, RowanQuestlineHooks.stageKeyFromV2Title(
                    titles.get(stage - 1)));
        }
        assertNull(RowanQuestlineHooks.stageKeyFromV2Title("From Soil to Supper"));
        assertNull(RowanQuestlineHooks.stageKeyFromV2Title(
                "Another quest (1 of 5): must not inherit Rowan behavior"));
        assertNull(RowanQuestlineHooks.stageKeyFromV2Title(
                "From Soil to Supper (6 of 5): impossible stage"));
        assertNull(RowanQuestlineHooks.stageKeyFromV2Title(null));
    }

    @Test
    void guidanceRepeatsAtMostOncePerStagePerWindow() {
        long start = 1_000_000L;
        assertTrue(RowanQuestlineHooks.due(PLAYER, RowanQuestlineHooks.MIX_QUEST_KEY, start));
        assertFalse(RowanQuestlineHooks.due(PLAYER, RowanQuestlineHooks.MIX_QUEST_KEY, start + 1_000L),
                "a journal refresh a second later must not repeat the line");
        // A different stage is its own conversation.
        assertTrue(RowanQuestlineHooks.due(PLAYER, RowanQuestlineHooks.HARVEST_QUEST_KEY, start + 1_000L));
        assertTrue(RowanQuestlineHooks.due(PLAYER, RowanQuestlineHooks.MIX_QUEST_KEY,
                start + RowanQuestlineHooks.GUIDANCE_INTERVAL_MILLIS + 1L));
        RowanQuestlineHooks.forgetPlayer(PLAYER);
        assertTrue(RowanQuestlineHooks.due(PLAYER, RowanQuestlineHooks.MIX_QUEST_KEY, start + 2_000L),
                "a player who logged out and back in starts the window fresh");
    }

    private static int byId(List<RowanFarmingMaterials.Requirement> outstanding, String itemId) {
        for (RowanFarmingMaterials.Requirement requirement : outstanding) {
            if (requirement.itemId().equals(itemId)) return requirement.count();
        }
        return 0;
    }
}
