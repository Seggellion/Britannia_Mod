package com.seggellion.britannia_mod.cannon;

import com.seggellion.britannia_mod.cannon.tree.*;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import static org.junit.jupiter.api.Assertions.*;

class CannonTreeTest {
    @BeforeAll static void bootstrap(){net.minecraft.SharedConstants.tryDetectVersion();net.minecraft.server.Bootstrap.bootStrap();}
    static CannonTree tree(){return new CannonTree(UUID.randomUUID(),BlockPos.ZERO,Map.of(BlockPos.ZERO,Blocks.OAK_LOG.defaultBlockState(),BlockPos.ZERO.above(),Blocks.OAK_LEAVES.defaultBlockState()));}
    @Test void roundTripPreservesExactPositiveMembership(){var t=tree();assertEquals(t,CannonTree.load(t.save()));assertEquals(1,t.yield());}
    @Test void chunkRoundTripPreservesIdentity(){var t=tree();var d=new CannonTreeData(Map.of(t.id(),t));assertEquals(d,CannonTreeData.load(d.save()));}
    @Test void futureAndMissingSchemasNeverBecomeProof(){var d=tree().save();assertEquals(CannonTreeData.EMPTY,CannonTreeData.load(d));d.putInt("Schema",9);assertEquals(CannonTreeData.EMPTY,CannonTreeData.load(d));}
    @Test void overlappingPersistedRecordsRefuseTheWholeTable(){var a=tree();var b=tree();var d=new CannonTreeData(Map.of(a.id(),a,b.id(),b));assertEquals(CannonTreeData.EMPTY,CannonTreeData.load(d.save()));}
    @Test void malformedRecordCannotDisappearIntoAValidTable(){var a=tree();var d=new CannonTreeData(Map.of(a.id(),a)).save();d.getList("Trees",Tag.TAG_COMPOUND).getCompound(0).remove("Id");assertEquals(CannonTreeData.EMPTY,CannonTreeData.load(d));}
    @Test void repeatedMemberIsRefused(){var d=tree().save();var a=d.getList("Members",Tag.TAG_COMPOUND);a.add(a.get(0).copy());assertThrows(IllegalArgumentException.class,()->CannonTree.load(d));}
    @ParameterizedTest @ValueSource(ints={1,2,3,4,7,8,15,16,255,256})
    void leafYieldRoundsDownPerTree(int count){
        var m=new HashMap<BlockPos,BlockState>();m.put(BlockPos.ZERO,Blocks.OAK_LOG.defaultBlockState());
        int[] q={0,1,-1,2,-2,3,-3,4};
        for(int i=0;i<count;i++)m.put(new BlockPos(q[i%8],1+i/64,q[(i/8)%8]),Blocks.OAK_LEAVES.defaultBlockState());
        var t=new CannonTree(UUID.randomUUID(),BlockPos.ZERO,m);assertEquals(1+count/4,t.yield());
    }
    @Test void boundsAreNotAnAreaHarvest(){var m=new HashMap<>(tree().members());m.put(new BlockPos(9,0,0),Blocks.OAK_LOG.defaultBlockState());assertThrows(IllegalArgumentException.class,()->new CannonTree(UUID.randomUUID(),BlockPos.ZERO,m));}
    @Test void disconnectedCrownRefuses(){var m=new HashMap<>(tree().members());m.put(new BlockPos(8,24,8),Blocks.OAK_LEAVES.defaultBlockState());assertThrows(IllegalArgumentException.class,()->new CannonTree(UUID.randomUUID(),BlockPos.ZERO,m));}
    @Test void mixedSpeciesRefuses(){var m=Map.of(BlockPos.ZERO,Blocks.OAK_LOG.defaultBlockState(),BlockPos.ZERO.above(),Blocks.BIRCH_LEAVES.defaultBlockState());assertThrows(IllegalArgumentException.class,()->new CannonTree(UUID.randomUUID(),BlockPos.ZERO,m));}
    @Test void playerLeavesStrippedWoodAndNetherStemsAreUnsupported(){assertFalse(CannonTree.leaf(Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT,true)));assertFalse(CannonTree.wood(Blocks.STRIPPED_OAK_LOG.defaultBlockState()));assertFalse(CannonTree.wood(Blocks.CRIMSON_STEM.defaultBlockState()));}
    @Test void onlyLeafDistanceCanRelax(){var s=Blocks.OAK_LEAVES.defaultBlockState();assertTrue(CannonTree.same(s,s.setValue(LeavesBlock.DISTANCE,1)));assertFalse(CannonTree.same(s,s.setValue(LeavesBlock.PERSISTENT,true)));assertFalse(CannonTree.same(Blocks.OAK_LOG.defaultBlockState(),Blocks.OAK_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS,net.minecraft.core.Direction.Axis.X)));}
    @Test void recordCannotExceedChunkBudget(){var m=new HashMap<UUID,CannonTree>();for(int i=0;i<129;i++){var t=tree();m.put(t.id(),t);}assertThrows(IllegalArgumentException.class,()->new CannonTreeData(m));}
    @Test void membershipIsImmutable(){var t=tree();assertThrows(UnsupportedOperationException.class,()->t.members().clear());}
    @Test void removingARecordDoesNotMutateAnOlderSnapshot(){var t=tree();var d=new CannonTreeData(Map.of(t.id(),t));assertTrue(d.without(t.id()).trees().isEmpty());assertEquals(t,d.at(BlockPos.ZERO));}
    @Test void maximumApprovedTreeYieldsExactlyTwoStacks(){
        var m=new HashMap<BlockPos,BlockState>();
        for(int x=0;x<4;x++)for(int y=0;y<4;y++)for(int z=0;z<4;z++)m.put(new BlockPos(x,y,z),Blocks.OAK_LOG.defaultBlockState());
        for(int x=-4;x<4;x++)for(int y=4;y<8;y++)for(int z=-4;z<4;z++)m.put(new BlockPos(x,y,z),Blocks.OAK_LEAVES.defaultBlockState());
        var t=new CannonTree(UUID.randomUUID(),BlockPos.ZERO,m);assertEquals(64,t.woodCount());assertEquals(256,t.leafCount());assertEquals(128,t.yield());
        m.put(new BlockPos(0,8,0),Blocks.OAK_LEAVES.defaultBlockState());assertThrows(IllegalArgumentException.class,()->new CannonTree(UUID.randomUUID(),BlockPos.ZERO,m));
    }
    @Test void sixtyFifthWoodRefusesEvenWhenGeometryFits(){var m=new HashMap<BlockPos,BlockState>();for(int x=0;x<5;x++)for(int y=0;y<5;y++)for(int z=0;z<3;z++)m.put(new BlockPos(x,y,z),Blocks.OAK_LOG.defaultBlockState());m.put(BlockPos.ZERO.above(5),Blocks.OAK_LEAVES.defaultBlockState());assertThrows(IllegalArgumentException.class,()->new CannonTree(UUID.randomUUID(),BlockPos.ZERO,m));}
}
