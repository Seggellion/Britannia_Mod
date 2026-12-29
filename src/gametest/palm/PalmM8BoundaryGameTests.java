package com.seggellion.britannia_mod.palm;

import com.seggellion.britannia_mod.client.RegionCache;
import com.seggellion.britannia_mod.gametest.ManagedResourceTestPlayers;
import com.seggellion.britannia_mod.registry.ItemRegistry;
import com.seggellion.britannia_mod.resource.extraction.ExtractionToolPredicates;
import com.seggellion.britannia_mod.structure.StructureRecord;
import com.seggellion.britannia_mod.structure.StructureRegionManager;
import com.seggellion.britannia_mod.util.RegionData;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.advancements.critereon.BlockPredicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.AdventureModePredicate;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("britannia_palm_tier1")
@PrefixGameTestTemplate(false)
public class PalmM8BoundaryGameTests {
    @GameTest(template="appliance_empty",timeoutTicks=200,skyAccess=true,batch="m8-mixed")
    public static void mixedPlantingAndCutAcrossChunk(GameTestHelper h) {
        var level=h.getLevel();
        var world=PalmWorld.get(level);
        var owner=ManagedResourceTestPlayers.survival(level,"M8SawOwner");
        var neighbor=ManagedResourceTestPlayers.survival(level,"M8NeedleOwner");
        owner.setGameMode(GameType.ADVENTURE);
        neighbor.setGameMode(GameType.ADVENTURE);
        var anchor=h.absolutePos(new BlockPos(3,3,4)).atY(157);
        var root=anchor.east(15-Math.floorMod(anchor.getX(),16));
        var adjacent=root.west(3);
        for(var p:BlockPos.betweenClosed(root.offset(-6,-1,-4),root.offset(5,-1,4))) {
            level.getChunk(p);
            level.setBlock(p,Blocks.DIRT.defaultBlockState(),Block.UPDATE_ALL);
        }
        level.setBlock(root.below().south(2),Blocks.WATER.defaultBlockState(),Block.UPDATE_ALL);
        level.setBlock(adjacent.below().south(2),Blocks.WATER.defaultBlockState(),Block.UPDATE_ALL);
        var previous=RegionCache.all();
        RegionCache.update(List.of(new RegionData("M8 natural substrate","Temperate",root.getX()-6,root.getX()+5,156,160,
                root.getZ()-5,root.getZ()+6,List.of())));
        try {
            long east=0;
            while (PalmGeometry.Shape.forPlanting(PalmSpecies.SAW_PALMETTO,RandomSource.create(east).nextLong()).facing()!=Direction.EAST) east++;
            level.getRandom().setSeed(east);
            var saw=plant(owner,world,root,PalmSpecies.SAW_PALMETTO);
            h.assertTrue(saw.shape.facing()==Direction.EAST,"saved Saw runner must lead into the next chunk");
            var needle=plant(neighbor,world,adjacent,PalmSpecies.NEEDLE);
            var next=PalmGeometry.plan(saw.species,root,saw.shape,5);
            var nextNeedle=PalmGeometry.plan(needle.species,adjacent,needle.shape,5);
            next.keySet().forEach(level::getChunk);
            nextNeedle.keySet().forEach(level::getChunk);
            var eastClaim=next.keySet().stream().filter(pos -> pos.getX()>root.getX() && pos.getY()>=root.getY())
                    .filter(pos->!next.containsKey(pos.north())).findFirst().orElseThrow();
            var clip=new AABB(eastClaim);
            var property=new StructureRecord(neighbor.getUUID(),clip,clip,UUID.randomUUID(),"fixture","M8Boundary",null,0,level.dimension());
            StructureRegionManager.registerStructure(property);
            try {
                var before=Map.copyOf(saw.cells);
                h.assertTrue(!PalmGrowth.change(level,world,saw,next) && saw.cells.equals(before),"another player's cross-chunk claim blocked expansion");
            } finally { StructureRegionManager.unregisterStructure(property); }
            for (int f=1;f<=5;f++) {
                advance(level,saw,f);
                advance(level,needle,f);
                h.assertTrue(saw.form==f && needle.form==f,"eligible growth must advance on both plants");
            }
            var neighborCells=Map.copyOf(needle.cells);
            var needleId=needle.id;
            h.assertTrue(world.owner(eastClaim)==saw,"cross-chunk block belongs to Saw");
            h.assertTrue((eastClaim.getX()>>4)!=(root.getX()>>4),"the replacement must be in the next chunk");
            level.removeBlock(eastClaim,false);
            var support=eastClaim.north();
            level.setBlock(support,Blocks.SMOOTH_STONE.defaultBlockState(),Block.UPDATE_ALL);
            var stone=new ItemStack(Items.STONE);
            stone.set(DataComponents.CAN_PLACE_ON,new AdventureModePredicate(
                    List.of(BlockPredicate.Builder.block().of(Blocks.SMOOTH_STONE).build()),true));
            neighbor.teleportTo(level,eastClaim.getX()+.5,eastClaim.getY()-.8,eastClaim.getZ()+1.3,180,0);
            neighbor.setItemInHand(InteractionHand.MAIN_HAND,stone);
            neighbor.gameMode.useItemOn(neighbor,level,stone,InteractionHand.MAIN_HAND,
                    new BlockHitResult(Vec3.atCenterOf(eastClaim).add(0,0,-.5),Direction.SOUTH,support,false));
            h.assertTrue(stone.isEmpty() && level.getBlockState(eastClaim).is(Blocks.STONE),"other Adventure player placed stone in old claim");
            level.removeBlock(support,false);
            var axe=new ItemStack(ItemRegistry.TWO_HANDED_AXE.get());
            axe.set(DataComponents.CAN_BREAK,ExtractionToolPredicates.predicateFor(axe));
            owner.setItemInHand(InteractionHand.MAIN_HAND,axe);
            owner.teleportTo(level,root.getX()+.5,root.getY(),root.getZ()-2.5,0,21);
            owner.gameMode.destroyBlock(root);
            PalmFelling.settle(level,world);
            h.assertTrue(axe.getDamageValue()==1 && world.root(root)==null && world.root(adjacent).id.equals(needleId),
                    "completed axe must fell only the harvested Saw");
            for (var state:neighborCells.entrySet()) h.assertTrue(world.owner(state.getKey())==needle
                    && level.getBlockState(state.getKey()).equals(state.getValue()),"Needle exact claim survives");
            h.assertTrue(level.getBlockState(eastClaim).is(Blocks.STONE),"player-replaced stone survives felling");
            var items=level.getEntitiesOfClass(ItemEntity.class,new AABB(root).inflate(2));
            int same=items.stream().filter(e -> e.getItem().is(PalmBlocks.sapling(saw.species)))
                    .mapToInt(e->e.getItem().getCount()).sum();
            h.assertTrue(same>=1 && same<=3 && items.stream().noneMatch(e -> e.getItem().is(PalmBlocks.PALM_WOOD_LOG.get())),
                    "Saw has matching physical saplings and no log yield");
            System.out.println("M8MIXED saw="+saw.id+" needle="+needleId+" root="+root+" playerPlaced="+eastClaim
                    +" neighborClaims="+neighborCells.size()+" matchingSaplings="+same+" logs=0");
            h.succeed();
        } finally { RegionCache.update(previous); }
    }

    private static PalmWorld.Planting plant(ServerPlayer player,PalmWorld world,BlockPos root,PalmSpecies species) {
        var level=player.serverLevel();
        player.teleportTo(level,root.getX()+.5,root.getY(),root.getZ()-2.1,0,28);
        var item=new ItemStack(PalmBlocks.sapling(species));
        player.setItemInHand(InteractionHand.MAIN_HAND,item);
        player.gameMode.useItemOn(player,level,item,InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atBottomCenterOf(root),Direction.UP,root.below(),false));
        var t=world.root(root);
        if (t==null || !item.isEmpty() || !player.getUUID().equals(t.planter)) throw new IllegalStateException("Planting action "+species);
        return t;
    }

    private static void advance(ServerLevel level,PalmWorld.Planting planting,int form) {
        planting.eligibleTicks=planting.species.ticksForForm(form)-PalmGrowth.SAMPLE_TICKS;
        PalmGrowth.tick(level,planting.root);
    }
}
