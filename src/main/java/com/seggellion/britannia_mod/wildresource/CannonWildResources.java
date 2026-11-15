package com.seggellion.britannia_mod.wildresource;

import com.seggellion.britannia_mod.registry.BlockRegistry;
import com.seggellion.britannia_mod.registry.ItemRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/** Bounded loaded-section sampling; no new scheduler or chunk tickets. */
public final class CannonWildResources {
    public static final ResourceLocation SALTPETER=ResourceLocation.fromNamespaceAndPath("britannia_mod","saltpeter_patch");
    private CannonWildResources() {}
    static WildResourceEntry saltpeter() {
        return new WildResourceEntry(SALTPETER,1,2,
                new WildResourceTuning(20*60*3,20*60*6,20*60*20,20*60*40,4,8),
                CannonWildResources::wallCandidate,
                (l,p)->l.getBlockState(p).isAir()&&WildResourcePlacementRules.isSafeTarget(l,p),
                (l,p)->wallFacing(l,p)!=null,WildResourceEntry.PlacementRule.ALLOW,
                (l,p)->WildResourceProximity.caveWallStatus(l,p)==WildResourceProximity.QueryResult.FOUND,
                CannonWildResources::inspect,
                (l,p)->{var f=wallFacing(l,p);return f!=null&&l.setBlock(p,BlockRegistry.SALTPETER_PATCH.get().defaultBlockState()
                        .setValue(BlockStateProperties.HORIZONTAL_FACING,f),3);},
                (l,p,player,tool)->WildResourceHarvestService.harvestOne(l,p,player,BlockRegistry.SALTPETER_PATCH.get(),ItemRegistry.SALTPETER.get()),
                (l,p,player)->new ItemStack(ItemRegistry.SALTPETER.get()));
    }
    public static Direction wallFacing(ServerLevel level,BlockPos pos) {
        for(Direction outward:Direction.Plane.HORIZONTAL) {
            var support=pos.relative(outward.getOpposite());
            if(level.getChunkSource().getChunkNow(support.getX()>>4,support.getZ()>>4)==null)continue;
            BlockState state=level.getBlockState(support);
            if(state.is(BlockRegistry.CAVE.get()) || state.isFaceSturdy(level,support,outward)
                    && (state.is(Blocks.STONE)||state.is(Blocks.DEEPSLATE)||state.is(Blocks.TUFF)
                    ||state.is(Blocks.ANDESITE)||state.is(Blocks.DIORITE)||state.is(Blocks.GRANITE)))return outward;
        }
        return null;
    }
    private static WildResourceEntry.ExistingNodeState inspect(ServerLevel l,BlockPos p) {
        if(!l.getBlockState(p).is(BlockRegistry.SALTPETER_PATCH.get()))return WildResourceEntry.ExistingNodeState.MISSING_OR_REPLACED;
        var query=WildResourceProximity.caveWallStatus(l,p);
        if(query==WildResourceProximity.QueryResult.INCOMPLETE)return WildResourceEntry.ExistingNodeState.DEFER;
        Direction fixed=l.getBlockState(p).getValue(BlockStateProperties.HORIZONTAL_FACING);
        var support=p.relative(fixed.getOpposite());
        if(l.getChunkSource().getChunkNow(support.getX()>>4,support.getZ()>>4)==null)return WildResourceEntry.ExistingNodeState.DEFER;
        // The original supporting face must remain; a different nearby wall cannot float the node.
        var state=l.getBlockState(support);
        boolean supported=state.is(BlockRegistry.CAVE.get()) || state.isFaceSturdy(l,support,fixed)
                && (state.is(Blocks.STONE)||state.is(Blocks.DEEPSLATE)||state.is(Blocks.TUFF)
                ||state.is(Blocks.ANDESITE)||state.is(Blocks.DIORITE)||state.is(Blocks.GRANITE));
        return supported&&query==WildResourceProximity.QueryResult.FOUND?WildResourceEntry.ExistingNodeState.VALID:WildResourceEntry.ExistingNodeState.OWNED_INVALID;
    }
    public static BlockPos wallCandidate(ServerLevel l,ChunkPos chunk,RandomSource random) {
        return sample(l,chunk,random,false);
    }
    public static BlockPos ashCandidate(ServerLevel l,ChunkPos chunk,RandomSource random) {
        return random.nextBoolean()?WildResourcePlacementRules.surfaceCandidate(l,chunk,random):sample(l,chunk,random,true);
    }
    private static BlockPos sample(ServerLevel l,ChunkPos pos,RandomSource random,boolean lava) {
        var chunk=l.getChunkSource().getChunkNow(pos.x,pos.z);if(chunk==null)return null;
        var sections=chunk.getSections();int start=random.nextInt(sections.length),visited=0;
        for(int n=0;n<sections.length&&visited<8;n++) {
            int index=(start+n)%sections.length;var section=sections[index];
            if(!section.maybeHas(s->lava?WildResourceProximity.isLava(s):s.is(BlockRegistry.CAVE.get())||s.is(BlockRegistry.CAVE_FLOOR_BLOCK.get())))continue;
            visited++;
            for(int attempt=0;attempt<16;attempt++) {
                int x=random.nextInt(16),y=random.nextInt(16),z=random.nextInt(16);
                var state=section.getBlockState(x,y,z);
                if(!(lava?WildResourceProximity.isLava(state):state.is(BlockRegistry.CAVE.get())||state.is(BlockRegistry.CAVE_FLOOR_BLOCK.get())))continue;
                var anchor=new BlockPos(pos.getMinBlockX()+x,l.getMinBuildHeight()+index*16+y,pos.getMinBlockZ()+z);
                for(Direction side:Direction.Plane.HORIZONTAL) {
                    var target=lava?anchor.offset(random.nextInt(7)-3,random.nextInt(3),random.nextInt(7)-3):anchor.relative(side);
                    if(!new ChunkPos(target).equals(pos)||!l.getBlockState(target).isAir())continue;
                    if(lava?WildResourcePlacementRules.isAshSupport(l,target):wallFacing(l,target)!=null)return target;
                }
            }
        }
        return null;
    }
}
