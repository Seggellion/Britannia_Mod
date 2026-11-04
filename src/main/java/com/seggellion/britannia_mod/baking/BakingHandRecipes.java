package com.seggellion.britannia_mod.baking;

import com.seggellion.britannia_mod.item.PitcherItem;
import com.seggellion.britannia_mod.registry.ItemRegistry;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/** Pure full-inventory plans; a deadline becomes paid only when the shared dispatcher commits. */
public final class BakingHandRecipes {
    private BakingHandRecipes() {}
    public enum Attempt { NONE, SCOOP, DOUGH, SOAK, SWAP }
    private static boolean water(ItemStack stack) {return stack.is(ItemRegistry.BOWL_OF_WATER.get()) || stack.getItem() instanceof PitcherItem;}
    public static Attempt attempt(ItemStack main,ItemStack off) {
        if(main.isEmpty() || off.isEmpty() || main==off) return Attempt.NONE;
        if(main.getItem() instanceof FlourBagItem && off.is(ItemRegistry.EMPTY_BOWL.get())
                || off.getItem() instanceof FlourBagItem && main.is(ItemRegistry.EMPTY_BOWL.get())) return Attempt.SCOOP;
        if(main.is(ItemRegistry.FLOUR_BOWL.get()) && water(off)) return Attempt.DOUGH;
        if(off.is(ItemRegistry.FLOUR_BOWL.get()) && water(main)) return Attempt.SWAP;
        if(Grain.fromSheaf(main).orElse(null)==Grain.BARLEY && off.is(ItemRegistry.BOWL_OF_WATER.get())
                || Grain.fromSheaf(off).orElse(null)==Grain.BARLEY && main.is(ItemRegistry.BOWL_OF_WATER.get())) return Attempt.SOAK;
        return Attempt.NONE;
    }
    public static Optional<BakingInventoryPlan> plan(ServerPlayer player) {
        return plan(BakingInventoryPlan.snapshot(player),player.getInventory().selected,player.server.overworld().getGameTime());
    }
    public static Optional<BakingInventoryPlan> plan(List<ItemStack> slots,int selected,long overworldGameTime) {
        if(slots.size()!=37 || selected<0 || selected>=9 || overworldGameTime<0
                || overworldGameTime>Long.MAX_VALUE-BakingState.REST_TICKS) return Optional.empty();
        var main=slots.get(selected);var off=slots.get(36);var kind=attempt(main,off);
        if(kind==Attempt.SCOOP) return FlourScoop.plan(slots,selected,ItemRegistry.EMPTY_BOWL.get(),ItemRegistry.FLOUR_BOWL.get());
        if(kind==Attempt.DOUGH) {
            var state=BakingState.read(main);
            if(state.isEmpty()) return Optional.empty();
            var flour=main.copy();flour.shrink(1);var water=off.copy();
            boolean bowl=water.is(ItemRegistry.BOWL_OF_WATER.get());
            if(bowl) water.shrink(1);
            else if(!WaterPortions.consumeOne(water)) return Optional.empty();
            var dough=new ItemStack(ItemRegistry.DOUGH.get());copyProvenance(main,dough);
            BakingState.resting(BakingState.Kind.DOUGH,state.get().grain(),overworldGameTime).write(dough);
            return BakingInventoryPlan.plan(slots,selected,flour,water,List.of(dough,new ItemStack(ItemRegistry.EMPTY_BOWL.get(),bowl?2:1)));
        }
        if(kind==Attempt.SOAK) {
            boolean mainBarley=Grain.fromSheaf(main).orElse(null)==Grain.BARLEY;
            var grain=(mainBarley?main:off).copy();var water=(mainBarley?off:main).copy();
            grain.shrink(1);water.shrink(1);
            var soaking=new ItemStack(ItemRegistry.SOAKING_BARLEY_BOWL.get());copyProvenance(mainBarley?main:off,soaking);
            BakingState.resting(BakingState.Kind.BARLEY_BOWL,Grain.BARLEY,overworldGameTime).write(soaking);
            return BakingInventoryPlan.plan(slots,selected,mainBarley?grain:water,mainBarley?water:grain,List.of(soaking));
        }
        return Optional.empty();
    }
    public static void copyProvenance(ItemStack source,ItemStack target) {
        target.set(DataComponents.CUSTOM_DATA,source.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY));
        if(source.has(DataComponents.CUSTOM_NAME)) target.set(DataComponents.CUSTOM_NAME,source.get(DataComponents.CUSTOM_NAME));
    }
}
