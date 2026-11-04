package com.seggellion.britannia_mod.mill;

import com.seggellion.britannia_mod.baking.BakingState;
import com.seggellion.britannia_mod.farming.CropQualityCalculator;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/** Weighted quality without a bonus; differing provenance stays in passive, counted source evidence. */
public final class MillingProvenance {
    public static final String KEY="BritanniaMilling";
    private MillingProvenance() {}
    public static void apply(List<ItemStack> escrow,ItemStack result,HolderLookup.Provider registries) {
        if(escrow.isEmpty() || escrow.stream().anyMatch(ItemStack::isEmpty)
                || escrow.stream().mapToInt(ItemStack::getCount).sum()!=10 || result.isEmpty() || result.getCount()!=1)
            throw new IllegalArgumentException("Exactly ten paid mill inputs and one result");
        var common=escrow.getFirst().getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag();
        long quality=0;
        var groups=new ArrayList<ItemStack>();
        for(var source:escrow) {
            var data=source.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag();
            for(String key:List.copyOf(common.getAllKeys())) if(!java.util.Objects.equals(common.get(key),data.get(key))) common.remove(key);
            quality+=(long)CropQualityCalculator.getQuality(source)*source.getCount();
            var same=groups.stream().filter(s->ItemStack.isSameItemSameComponents(s,source)
                    && s.getCount()+source.getCount()<=s.getMaxStackSize()).findFirst();
            if(same.isPresent()) same.get().grow(source.getCount());else groups.add(source.copy());
        }
        common.remove(BakingState.KEY);common.remove(KEY);
        var output=result.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag();
        output.merge(common);
        int mean=(int)(quality/10); // Floor the count-weighted mean; never round up into a bonus.
        output.putInt(CropQualityCalculator.QUALITY_SCORE_KEY,mean);
        output.putInt(CropQualityCalculator.LEGACY_QUALITY_KEY,mean);
        output.putInt(CropQualityCalculator.COMMODITY_QUALITY_KEY,mean);
        output.putString("QualityLabel",CropQualityCalculator.qualityLabel(mean));
        var evidence=new CompoundTag();evidence.putInt("Schema",1);evidence.putInt("Units",10);
        evidence.putInt("QualityMean",mean);
        var sources=new ListTag();groups.forEach(s->sources.add(s.save(registries)));
        evidence.put("Sources",sources);output.put(KEY,evidence);
        result.set(DataComponents.CUSTOM_DATA,CustomData.of(output));
    }
}
