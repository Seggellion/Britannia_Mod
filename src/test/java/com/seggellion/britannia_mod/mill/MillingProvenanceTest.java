package com.seggellion.britannia_mod.mill;

import com.seggellion.britannia_mod.baking.BakingState;
import com.seggellion.britannia_mod.baking.Grain;
import com.seggellion.britannia_mod.farming.CropQualityCalculator;
import com.seggellion.britannia_mod.farming.FruitProvenance;
import java.util.List;
import java.util.stream.IntStream;
import net.minecraft.SharedConstants;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class MillingProvenanceTest {
    @BeforeAll static void bootstrap() {SharedConstants.tryDetectVersion();Bootstrap.bootStrap();}
    private static RegistryAccess registries() {return RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);}
    private static ItemStack source(int count,int quality,String region) {
        var stack=new ItemStack(Items.WHEAT,count);CropQualityCalculator.setQuality(stack,quality);FruitProvenance.setRegionName(stack,region);return stack;
    }
    @Test void weightedMeanFloorsWithoutBonusAndCommonSourceFieldsAndCanonicalSchemaSurvive() {
        var a=source(3,24,"Yew");var b=source(7,87,"Yew");var out=new ItemStack(Items.PAPER);
        var data=new CompoundTag();data.put(BakingState.KEY,BakingState.bag(Grain.WHEAT,20).encode());out.set(DataComponents.CUSTOM_DATA,CustomData.of(data));
        MillingProvenance.apply(List.of(a,b),out,registries());
        assertEquals(68,CropQualityCalculator.getQuality(out));assertEquals("Yew",FruitProvenance.getRegionName(out));
        var saved=out.get(DataComponents.CUSTOM_DATA).copyTag();assertEquals(68,saved.getInt("CommodityQuality"));
        assertEquals(data.getCompound(BakingState.KEY),saved.getCompound(BakingState.KEY));
        var evidence=saved.getCompound(MillingProvenance.KEY);assertEquals(10,evidence.getInt("Units"));
        var sources=evidence.getList("Sources",10);assertEquals(2,sources.size());
        assertTrue(ItemStack.matches(a,ItemStack.parse(registries(),sources.getCompound(0)).orElseThrow()));
        assertTrue(ItemStack.matches(b,ItemStack.parse(registries(),sources.getCompound(1)).orElseThrow()));
    }
    @Test void differingRegionsDoNotMintOneCityAndOriginalCountedDataRemainsReadable() {
        var a=source(5,50,"Yew");var b=source(5,50,"Britain");var out=new ItemStack(Items.PAPER);
        MillingProvenance.apply(List.of(a,b),out,registries());assertFalse(FruitProvenance.hasRegionName(out));
        var sources=out.get(DataComponents.CUSTOM_DATA).copyTag().getCompound(MillingProvenance.KEY).getList("Sources",10);
        assertTrue(ItemStack.matches(a,ItemStack.parse(registries(),sources.getCompound(0)).orElseThrow()));
        assertTrue(ItemStack.matches(b,ItemStack.parse(registries(),sources.getCompound(1)).orElseThrow()));
    }
    @Test void sourceStackLimitsArePreservedAndAnIncompleteBatchCannotMutateTheResult() {
        var single=source(1,72,"Yew");single.set(DataComponents.MAX_STACK_SIZE,1);
        var paid=IntStream.range(0,10).mapToObj(i->single.copy()).toList();var out=new ItemStack(Items.PAPER);
        MillingProvenance.apply(paid,out,registries());
        var sources=out.get(DataComponents.CUSTOM_DATA).copyTag().getCompound(MillingProvenance.KEY).getList("Sources",10);
        assertEquals(10,sources.size());for(int i=0;i<10;i++) assertTrue(ItemStack.matches(single,ItemStack.parse(registries(),sources.getCompound(i)).orElseThrow()));
        var original=out.copy();assertThrows(IllegalArgumentException.class,()->MillingProvenance.apply(paid.subList(0,9),out,registries()));
        assertTrue(ItemStack.matches(original,out));
    }
}
