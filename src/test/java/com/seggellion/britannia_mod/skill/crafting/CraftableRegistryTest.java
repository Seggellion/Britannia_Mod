package com.seggellion.britannia_mod.skill.crafting;

import com.seggellion.britannia_mod.client.screen.BlacksmithyScreen;
import com.seggellion.britannia_mod.skill.BlacksmithCrafting;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

class CraftableRegistryTest {
    @Test void cannonCostsAndIronRestrictionMatchApprovedC02Rules() {
        var ball=CraftableRegistry.get("cannon_ball");
        assertEquals(12,BlacksmithCrafting.primaryMaterialCount(ball));assertEquals(10,ball.minimumBlacksmithy());
        assertEquals(1,ball.outputCount());assertFalse(ball.recyclable());
        for(var material:com.seggellion.britannia_mod.item.UOMetalToolMaterial.values()) {
            assertEquals(material==com.seggellion.britannia_mod.item.UOMetalToolMaterial.IRON,ball.acceptsMetal(material));
            assertTrue(CraftableRegistry.get("dagger").acceptsMetal(material));
        }
        var deed=CraftableRegistry.get("cannon_deed");assertEquals(64,BlacksmithCrafting.primaryMaterialCount(deed));
        assertTrue(deed.ingredients().stream().anyMatch(i->i.materialKey().equals("board")&&i.amount()==32));
        assertTrue(deed.skillRequirements().stream().anyMatch(s->s.skillKey().equals("carpentry")&&s.minValue()==65));
    }
    @Test
    void authoritativeCatalogueHasExpectedCoverage() {
        var all = CraftableRegistry.getAll();
        assertEquals(205, all.size());
        Map<String, Long> counts = all.stream().collect(Collectors.groupingBy(CraftableDef::category, Collectors.counting()));
        assertEquals(34, counts.get("Armor"));
        assertEquals(15, counts.get("Axes"));
        assertEquals(17, counts.get("Bashing"));
        assertEquals(70, counts.get("Bladed"));
        assertEquals(5, counts.get("Cannons"));
        assertEquals(17, counts.get("Helmets"));
        assertEquals(12, counts.get("Miscellaneous"));
        assertEquals(16, counts.get("Polearms"));
        assertEquals(16, counts.get("Shields"));
        assertEquals(3, counts.get("Throwing"));
        assertEquals(121, all.stream().filter(def -> CraftableDef.isWeaponCategory(def.category())).count());
    }

    @Test
    void compoundSkillsAndRecipeFlagsSurviveImport() {
        CraftableDef tessen = CraftableRegistry.get("tessen");
        assertEquals(2, tessen.skillRequirements().size());
        assertTrue(tessen.skillRequirements().stream().anyMatch(s -> s.skillKey().equals("tailoring") && s.minValue() == 50));
        CraftableDef shieldOrb = CraftableRegistry.get("shield_orb");
        assertTrue(shieldOrb.requiresLearnedRecipe());
        assertTrue(shieldOrb.skillRequirements().stream().anyMatch(s -> s.skillKey().equals("magery") && s.minValue() == 100));
        assertFalse(CraftableRegistry.get("shard_thrasher").retainsMaterialColor());
    }

    @Test
    void repairAndSmeltRoundingAreExact() {
        assertEquals(2, BlacksmithCrafting.repairCost(3));
        assertEquals(5, BlacksmithCrafting.repairCost(10));
        assertEquals(13, BlacksmithCrafting.repairCost(25));
        assertEquals(1, BlacksmithCrafting.smeltRecovery(3));
        assertEquals(5, BlacksmithCrafting.smeltRecovery(10));
        assertEquals(12, BlacksmithCrafting.smeltRecovery(25));
    }

    @Test
    void screenExposesExistingWorkflowsAndAmmunition() {
        assertEquals(java.util.List.of(BlacksmithyScreen.Workflow.REPAIR, BlacksmithyScreen.Workflow.SMELT,
                BlacksmithyScreen.Workflow.SHIELDS, BlacksmithyScreen.Workflow.ARMOR,
                BlacksmithyScreen.Workflow.WEAPONS, BlacksmithyScreen.Workflow.AMMUNITION), BlacksmithyScreen.WORKFLOWS);
    }

    @Test
    void everyCatalogueThumbnailHasAModelResource() {
        for (CraftableDef definition : CraftableRegistry.getAll()) {
            String path = "/assets/britannia_mod/models/item/" + definition.resultItem().getPath() + ".json";
            assertNotNull(getClass().getResource(path), () -> "Missing model " + path);
        }
    }
}
