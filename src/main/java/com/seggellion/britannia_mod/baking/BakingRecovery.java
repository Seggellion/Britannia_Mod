package com.seggellion.britannia_mod.baking;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.SavedData;

/** Only detached owed items live here. A canceled drop remains owed; no inventory fallback can lose it. */
public final class BakingRecovery extends SavedData {
    private record Debt(BlockPos pos,UUID owner,List<ItemStack> items) {}
    private final LinkedHashMap<UUID,Debt> debts=new LinkedHashMap<>();
    private final ListTag rejected=new ListTag();private CompoundTag unknown;private boolean delivering;
    public static BakingRecovery get(ServerLevel level) {return level.getDataStorage().computeIfAbsent(new Factory<>(BakingRecovery::new,BakingRecovery::load),"britannia_baking_recovery");}
    public boolean enqueue(UUID id,BlockPos pos,UUID owner,List<ItemStack> items) {
        if(id==null || debts.containsKey(id) || items.isEmpty() || items.size()>3
                || items.size()==3 && items.stream().anyMatch(s->!(s.getItem() instanceof FlourBagItem) || s.getCount()!=1)) return false;
        var copies=new ArrayList<ItemStack>();for(var item:items) {
            // Corrupt legacy bag counters are recovery evidence, never freshly interpreted flour.
            if(item.isEmpty() || item.getCount()>64 || item.getCount()>item.getMaxStackSize() && !(item.getItem() instanceof FlourBagItem))return false;
            copies.add(item.copy());
        }
        debts.put(id,new Debt(pos.immutable(),owner,copies));setDirty();return true;
    }
    public int owedCount() {return debts.values().stream().flatMap(d->d.items.stream()).mapToInt(ItemStack::getCount).sum();}
    public void tick(ServerLevel level) {
        if(debts.isEmpty() || level.getGameTime()%100!=0) return;
        deliverLoaded(level);
    }
    public void deliverLoaded(ServerLevel level) {
        if(delivering)return;delivering=true;
        try {for(var id:List.copyOf(debts.keySet())) {
            var debt=debts.get(id);if(!com.seggellion.britannia_mod.appliance.ApplianceService.available(level,debt.pos)) continue;
            while(!debt.items.isEmpty()) {
                var paid=debt.items.removeFirst();
                var item=new ItemEntity(level,debt.pos.getX()+.5,debt.pos.getY()+.2,debt.pos.getZ()+.5,paid.copy());
                item.setDefaultPickUpDelay();
                if(!(paid.getItem() instanceof FlourBagItem))item.setTarget(debt.owner);
                setDirty();
                if(!level.addFreshEntity(item)) {debt.items.addFirst(paid);setDirty();break;}
            }
            if(debt.items.isEmpty()) {debts.remove(id);setDirty();}
        }} finally {delivering=false;}
    }
    static BakingRecovery load(CompoundTag tag,HolderLookup.Provider registries) {
        var result=new BakingRecovery();
        if(!tag.contains("Schema",Tag.TAG_INT) || tag.getInt("Schema")!=1 || !(tag.get("Debts") instanceof ListTag encoded)
                || !encoded.isEmpty() && encoded.getElementType()!=Tag.TAG_COMPOUND) {result.unknown=tag.copy();return result;}
        if(tag.contains("UnknownOriginal",Tag.TAG_COMPOUND)) result.unknown=tag.getCompound("UnknownOriginal").copy();
        result.rejected.addAll(tag.getList("Rejected",Tag.TAG_COMPOUND).copy());
        var rows=tag.getList("Debts",Tag.TAG_COMPOUND);if(rows.size()>10000) {result.unknown=tag.copy();return result;}
        for(var raw:rows) {
            var row=(CompoundTag)raw;
            try {
                if(!row.hasUUID("Id") || !row.hasUUID("Owner") || !row.contains("Pos",Tag.TAG_LONG) || !(row.get("Items") instanceof ListTag encodedItems)
                        || !encodedItems.isEmpty() && encodedItems.getElementType()!=Tag.TAG_COMPOUND) throw new IllegalArgumentException();
                var items=new ArrayList<ItemStack>();for(var item:row.getList("Items",Tag.TAG_COMPOUND)) items.add(ItemStack.parse(registries,item).orElseThrow());
                if(!result.enqueue(row.getUUID("Id"),BlockPos.of(row.getLong("Pos")),row.getUUID("Owner"),items)) throw new IllegalArgumentException();
            } catch(RuntimeException invalid) {result.rejected.add(row.copy());}
        }
        return result;
    }
    @Override public CompoundTag save(CompoundTag tag,HolderLookup.Provider registries) {
        if(unknown!=null) tag.put("UnknownOriginal",unknown.copy());tag.putInt("Schema",1);tag.put("Rejected",rejected.copy());var rows=new ListTag();
        debts.forEach((id,debt)->{var row=new CompoundTag();row.putUUID("Id",id);row.putUUID("Owner",debt.owner);row.putLong("Pos",debt.pos.asLong());
            var items=new ListTag();debt.items.forEach(s->items.add(s.save(registries)));row.put("Items",items);rows.add(row);});tag.put("Debts",rows);return tag;
    }
}
