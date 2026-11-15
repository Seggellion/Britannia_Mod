package com.seggellion.britannia_mod.cannon.pile;

import com.seggellion.britannia_mod.cannon.CannonLoad;
import java.util.*;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.*;
import net.minecraft.world.item.ItemStack;

/** Individual opaque balls and independent paid bits; visible COUNT never authorizes output. */
public final class CannonPileContents {
    private final List<ItemStack> balls;private final int paid;
    private CannonPileContents(List<ItemStack> balls,int paid){
        if(balls.size()>4||paid<0||paid>=(1<<balls.size())||balls.stream().anyMatch(s->s.getCount()!=1||s.getMaxStackSize()!=1||!CannonLoad.isIronBall(s)))throw new IllegalArgumentException("Invalid cannonball pile");
        this.balls=balls.stream().map(ItemStack::copy).toList();this.paid=paid;
    }
    public static CannonPileContents empty(){return new CannonPileContents(List.of(),0);}
    public int count(){return balls.size();}
    public List<ItemStack> balls(){return balls.stream().map(ItemStack::copy).toList();}
    public List<ItemStack> paid(){var result=new ArrayList<ItemStack>();for(int i=0;i<balls.size();i++)if((paid&(1<<i))!=0)result.add(balls.get(i).copy());return List.copyOf(result);}
    public Optional<CannonPileContents> append(ItemStack ball,boolean wasPaid){
        if(balls.size()==4||ball.getCount()!=1||ball.getMaxStackSize()!=1||!CannonLoad.isIronBall(ball))return Optional.empty();var next=new ArrayList<>(balls);next.add(ball.copy());return Optional.of(new CannonPileContents(next,paid|(wasPaid?1<<balls.size():0)));
    }
    public boolean matches(CannonPileContents other){if(other==null||paid!=other.paid||balls.size()!=other.balls.size())return false;for(int i=0;i<balls.size();i++)if(!ItemStack.matches(balls.get(i),other.balls.get(i)))return false;return true;}
    public CompoundTag save(HolderLookup.Provider registries){var t=new CompoundTag();t.putInt("Schema",1);t.putInt("Paid",paid);var list=new ListTag();balls.forEach(s->list.add(s.save(registries)));t.put("Balls",list);return t;}
    public static CannonPileContents load(CompoundTag t,HolderLookup.Provider registries){
        if(t.getInt("Schema")!=1||!t.contains("Paid",Tag.TAG_INT)||!(t.get("Balls") instanceof ListTag list)||list.size()>4||!list.isEmpty()&&list.getElementType()!=Tag.TAG_COMPOUND)throw new IllegalArgumentException("Pile schema");
        var balls=new ArrayList<ItemStack>();for(var row:list)balls.add(ItemStack.parse(registries,row).orElseThrow());return new CannonPileContents(balls,t.getInt("Paid"));
    }
}
