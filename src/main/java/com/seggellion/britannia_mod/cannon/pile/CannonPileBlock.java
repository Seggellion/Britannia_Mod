package com.seggellion.britannia_mod.cannon.pile;

import net.minecraft.core.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.shapes.*;

public final class CannonPileBlock extends Block implements EntityBlock {
    public static final IntegerProperty COUNT=IntegerProperty.create("count",1,4);
    public static final DirectionProperty FACING=BlockStateProperties.HORIZONTAL_FACING;
    public CannonPileBlock(){super(Properties.of().strength(.8f,3600000).noOcclusion().noLootTable().pushReaction(PushReaction.BLOCK));registerDefaultState(stateDefinition.any().setValue(COUNT,1).setValue(FACING,Direction.NORTH));}
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b){b.add(COUNT,FACING);}
    @Override public BlockEntity newBlockEntity(BlockPos p,BlockState s){return new CannonPileBlockEntity(p,s);}
    @Override protected VoxelShape getShape(BlockState s,BlockGetter l,BlockPos p,CollisionContext c){return CannonPileGeometry.shape(s.getValue(COUNT),s.getValue(FACING));}
    @Override protected VoxelShape getCollisionShape(BlockState s,BlockGetter l,BlockPos p,CollisionContext c){return getShape(s,l,p,c);}
    @Override protected BlockState updateShape(BlockState s,Direction d,BlockState neighbor,LevelAccessor l,BlockPos p,BlockPos q){if(l instanceof ServerLevel server)server.scheduleTick(p,this,1);return s;}
    @Override protected void tick(BlockState s,ServerLevel l,BlockPos p,RandomSource r){CannonPileService.supportChanged(l,p);}
    @Override protected void onRemove(BlockState s,Level l,BlockPos p,BlockState next,boolean moved){
        if(!s.is(next.getBlock())&&l instanceof ServerLevel server&&server.getBlockEntity(p) instanceof CannonPileBlockEntity be)CannonPileService.recover(be);
        super.onRemove(s,l,p,next,moved);
    }
    @Override public ItemStack getCloneItemStack(LevelReader l,BlockPos p,BlockState s){return new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("britannia_mod","cannon_ball")));}
}
