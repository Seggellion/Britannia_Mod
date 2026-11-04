package com.seggellion.britannia_mod.gametest;

import com.seggellion.britannia_mod.baking.*;
import com.seggellion.britannia_mod.economy.CommodityMappings;
import com.seggellion.britannia_mod.economy.ServerEconomyService;
import com.seggellion.britannia_mod.network.payload.SellItemsC2SPayload;
import com.seggellion.britannia_mod.quest.handin.*;
import com.seggellion.britannia_mod.registry.ItemRegistry;
import java.util.List;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("britannia_grain")
@PrefixGameTestTemplate(false)
public final class BakingTradeGameTests {
    private BakingTradeGameTests() {}
    @GameTest(template="service_npc_spawn_test_empty")
    public static void lossySalesAndQuestCountsAcceptOnlyFullFlourUnitsAndRecheckLivePortions(GameTestHelper h) throws ReflectiveOperationException {
        var player=ManagedResourceTestPlayers.survival(h.getLevel(),"baking-trade-policy");
        try {
            var matcher=ServerEconomyService.class.getDeclaredMethod("matchesRequest",net.minecraft.server.level.ServerPlayer.class,ItemStack.class,SellItemsC2SPayload.ItemRequest.class);matcher.setAccessible(true);
            for(var grain:Grain.values()) {
                var full=new ItemStack(ItemRegistry.flourFor(grain));var id=net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(full.getItem()).toString();
                var request=new SellItemsC2SPayload.ItemRequest(id,"",1,null);h.assertTrue((boolean)matcher.invoke(null,player,full,request),"full flour sale refused");
                var requirements=List.of(QuestHandinRemoval.literal(0,id,1));player.getInventory().clearContent();player.getInventory().setItem(0,full.copy());
                var carried=QuestHandinInventory.carried(player.getInventory());var plan=QuestHandinInventory.plan(carried,requirements);
                h.assertTrue(plan instanceof QuestHandinInventory.Planned,"full flour quest refused");
                var partial=full.copy();BakingState.bag(grain,19).write(partial);player.getInventory().setItem(0,partial);
                h.assertTrue(!(boolean)matcher.invoke(null,player,partial,request) && CommodityMappings.forStack(partial).isEmpty(),"partial flour listed/sold as full");
                h.assertTrue(QuestHandinInventory.plan(QuestHandinInventory.carried(player.getInventory()),requirements) instanceof QuestHandinInventory.Insufficient,"partial counted as full quest unit");
                h.assertTrue(!QuestHandinInventory.removeAll(player.getInventory(),carried,((QuestHandinInventory.Planned)plan).takes()) && BakingState.read(player.getInventory().getItem(0)).orElseThrow().portions()==19,"asynchronous full→partial hand-in lost contents");
            }
            var loaf=new ItemStack(ItemRegistry.STAGED_LOAF.get());new BakingState(BakingState.Kind.LOAF,Grain.RYE,1,0,2400).write(loaf);
            var id=net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(loaf.getItem()).toString();
            h.assertTrue(!BakingTradePolicy.wholeUnit(loaf) && !(boolean)matcher.invoke(null,player,loaf,new SellItemsC2SPayload.ItemRequest(id,"",1,null)),"staged loaf lost state through sale");
            var pitcher=new ItemStack(ItemRegistry.PITCHER_EMPTY.get());WaterPortions.write(pitcher,1);h.assertTrue(!BakingTradePolicy.wholeUnit(pitcher),"half pitcher is empty sale unit");
            WaterPortions.write(pitcher,0);h.assertTrue(BakingTradePolicy.wholeUnit(pitcher),"empty pitcher compatibility");
            h.assertTrue(BakingTradePolicy.wholeUnit(new ItemStack(ItemRegistry.BREAD.get())) && BakingTradePolicy.wholeUnit(new ItemStack(Items.WHEAT)),"old ready bread/plain wheat changed");
            h.assertTrue(com.seggellion.britannia_mod.economy.MerchantRecipes.baker().size()==4,"old NPC manufacture recipes changed");
        } finally {h.getLevel().getServer().getPlayerList().remove(player);}
        h.succeed();
    }
}
