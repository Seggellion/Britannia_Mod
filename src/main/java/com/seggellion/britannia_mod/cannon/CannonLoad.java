package com.seggellion.britannia_mod.cannon;

import com.seggellion.britannia_mod.item.BlacksmithItemData;
import com.seggellion.britannia_mod.registry.ItemRegistry;
import java.util.*;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.*;
import net.minecraft.world.item.ItemStack;

/** Exact reserved stacks, with independent paid provenance. No shot is committed by C04. */
public final class CannonLoad {
    public enum Stage { EMPTY, POWDER, WADDED, LOADED }
    private final List<ItemStack> stacks;
    private final int paid;
    private CannonLoad(List<ItemStack> stacks,int paid){this.stacks=stacks.stream().map(ItemStack::copy).toList();this.paid=paid;}
    public static CannonLoad empty(){return new CannonLoad(List.of(),0);}
    public Stage stage(){return Stage.values()[stacks.size()];}
    public boolean isEmpty(){return stacks.isEmpty();}
    public boolean powderPaid(){return (paid&1)!=0;}
    public int charges(){return stacks.isEmpty()?0:PowderKegItem.charges(stacks.getFirst());}
    public List<ItemStack> reserved(){return stacks.stream().map(ItemStack::copy).toList();}
    public List<ItemStack> paidInputs(){var out=new ArrayList<ItemStack>();for(int i=0;i<stacks.size();i++)if((paid&(1<<i))!=0)out.add(stacks.get(i).copy());return List.copyOf(out);}
    public boolean accepts(ItemStack stack,HolderLookup.Provider registries){return stacks.size()<3&&valid(stacks.size(),stack,registries);}
    public Optional<CannonLoad> insert(ItemStack stack,boolean wasPaid,HolderLookup.Provider registries){
        if(!accepts(stack,registries))return Optional.empty();var next=new ArrayList<>(stacks);next.add(stack.copyWithCount(1));
        return Optional.of(new CannonLoad(next,paid|(wasPaid?1<<stacks.size():0)));
    }
    private static boolean valid(int slot,ItemStack s,HolderLookup.Provider registries){
        if(s.isEmpty())return false;
        if(slot==0)return s.getCount()==1&&PowderKegItem.afterOneCharge(s,registries).isPresent();
        if(slot==1)return s.is(ItemRegistry.COTTON.get());
        return slot==2&&isIronBall(s);
    }
    /** Shared canonical material rule for loading and placed piles; no legacy normalization. */
    public static boolean isIronBall(ItemStack s){
        if(s.isEmpty()||!BuiltInRegistries.ITEM.getKey(s.getItem()).toString().equals("britannia_mod:cannon_ball"))return false;
        String material=BlacksmithItemData.materialId(s);
        return material==null||material.equals("iron");
    }

    public CompoundTag save(HolderLookup.Provider registries){
        var tag=new CompoundTag();tag.putInt("Schema",1);tag.putInt("Paid",paid);var items=new ListTag();for(var s:stacks)items.add(s.save(registries));tag.put("Items",items);return tag;
    }
    public static CannonLoad load(CompoundTag tag,HolderLookup.Provider registries){
        if(tag.getInt("Schema")!=1||!tag.contains("Paid",Tag.TAG_INT)||!(tag.get("Items") instanceof ListTag list)
                ||!list.isEmpty()&&list.getElementType()!=Tag.TAG_COMPOUND||list.size()>3)throw new IllegalArgumentException("Cannon load schema");
        int paid=tag.getInt("Paid");if(paid<0||paid>=(1<<list.size()))throw new IllegalArgumentException("Cannon load provenance");
        var items=new ArrayList<ItemStack>();
        for(int i=0;i<list.size();i++){var s=ItemStack.parse(registries,list.getCompound(i)).orElseThrow();if(s.getCount()!=1||!valid(i,s,registries))throw new IllegalArgumentException("Invalid reserved cannon ingredient");items.add(s);}
        return new CannonLoad(items,paid);
    }
}
