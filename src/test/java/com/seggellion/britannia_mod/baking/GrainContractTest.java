package com.seggellion.britannia_mod.baking;

import com.seggellion.britannia_mod.farming.CropQualityCalculator;
import com.seggellion.britannia_mod.farming.CropRegistry;
import net.minecraft.SharedConstants;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class GrainContractTest {
    @BeforeAll static void bootstrap() { SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); }

    @Test void selectedSoilYieldsAreOneWithoutChangingOtherCropsOrSeedRates() {
        for (String id : new String[]{"barley", "oats", "rye", "corn", "wheat"}) {
            var crop = CropRegistry.byId(id).orElseThrow();
            assertEquals(1, crop.minYield(), id); assertEquals(1, crop.maxYield(), id);
        }
        assertEquals(.30f, CropRegistry.byId("barley").orElseThrow().seedReturnChance());
        assertEquals(.25f, CropRegistry.byId("corn").orElseThrow().seedReturnChance());
        assertEquals(.35f, CropRegistry.byId("wheat").orElseThrow().seedReturnChance());
        assertEquals(2, CropRegistry.byId("rice").orElseThrow().minYield());
        assertEquals(4, CropRegistry.byId("rice").orElseThrow().maxYield());
        assertEquals(6, CropRegistry.byId("mustard").orElseThrow().maxYield());
        for (String id : new String[]{"rice", "mustard", "beans", "flax", "nightshade"})
            assertFalse(Grain.includedSoilCrop(id), id);
    }

    @Test void bothWheatsKeepTheVanillaRegistryAndExistingSavedProvenance() {
        var plain = new ItemStack(Items.WHEAT, 9);
        assertEquals(Grain.WHEAT, Grain.fromSheaf(plain).orElseThrow());
        var marked = plain.copy();
        CompoundTag oldData = new CompoundTag();
        oldData.putString(CropQualityCalculator.CROP_ID_KEY, "wheat");
        oldData.putInt("QualityScore", 73); oldData.putString("FruitRegionName", "Britain");
        marked.set(DataComponents.CUSTOM_DATA, CustomData.of(oldData));
        assertEquals(Grain.BRITANNIA_WHEAT, Grain.fromSheaf(marked).orElseThrow());
        assertSame(plain.getItem(), marked.getItem());
        assertEquals(9, marked.getCount());
        assertEquals(oldData, marked.get(DataComponents.CUSTOM_DATA).copyTag());
        assertFalse(ItemStack.isSameItemSameComponents(plain, marked));
    }

    @Test void namesAndUnrelatedTagsCannotCreateCustomWheatOrGrain() {
        var wheat = new ItemStack(Items.WHEAT);
        wheat.set(DataComponents.CUSTOM_NAME, net.minecraft.network.chat.Component.literal("Britannia Wheat"));
        assertEquals(Grain.WHEAT, Grain.fromSheaf(wheat).orElseThrow());
        assertTrue(Grain.fromSheaf(new ItemStack(Items.WHEAT_SEEDS)).isEmpty());
        assertTrue(Grain.fromSheaf(ItemStack.EMPTY).isEmpty());
        assertEquals(6, Grain.values().length);
        assertNotEquals(Grain.WHEAT.flourId(), Grain.BRITANNIA_WHEAT.flourId());
    }
}
