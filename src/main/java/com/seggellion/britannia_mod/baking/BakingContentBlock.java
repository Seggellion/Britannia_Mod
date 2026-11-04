package com.seggellion.britannia_mod.baking;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** One ordinary, short physical occupant; no item form, tray, hidden extra slot or masonry change. */
public final class BakingContentBlock extends Block implements EntityBlock {
    public static final net.minecraft.world.level.block.state.properties.DirectionProperty FACING=net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING;
    public static final VoxelShape SHAPE=Block.box(3,0,4,13,4,12);
    public BakingContentBlock() {super(Properties.of().strength(.25f).noOcclusion().pushReaction(PushReaction.BLOCK));registerDefaultState(stateDefinition.any().setValue(FACING,Direction.NORTH));}
    @Override protected void createBlockStateDefinition(net.minecraft.world.level.block.state.StateDefinition.Builder<Block,BlockState> builder) {builder.add(FACING);}
    @Override public BlockEntity newBlockEntity(BlockPos pos,BlockState state) {return new BakingContentBlockEntity(pos,state);}
    @Override protected RenderShape getRenderShape(BlockState state) {return RenderShape.ENTITYBLOCK_ANIMATED;}
    @Override protected VoxelShape getShape(BlockState state,BlockGetter level,BlockPos pos,CollisionContext context) {var b=com.seggellion.britannia_mod.appliance.ApplianceCorrectedGeometry.rotate(SHAPE.bounds(),state.getValue(FACING));return net.minecraft.world.phys.shapes.Shapes.create(b);}
    @Override protected void tick(BlockState state,ServerLevel level,BlockPos pos,RandomSource random) {
        if(level.getBlockEntity(pos) instanceof BakingContentBlockEntity food) BakingOvenService.work(food);
    }
    @Override protected void neighborChanged(BlockState state,Level level,BlockPos pos,Block source,BlockPos neighbor,boolean moved) {
        if(level instanceof ServerLevel server) server.scheduleTick(pos,this,1);
    }
    @Override protected void onRemove(BlockState state,Level level,BlockPos pos,BlockState replacement,boolean moved) {
        if(!state.is(replacement.getBlock()) && level instanceof ServerLevel && level.getBlockEntity(pos) instanceof BakingContentBlockEntity food)
            BakingOvenService.refund(food);
        if(!com.seggellion.britannia_mod.appliance.ApplianceService.removeInertEntity(level,pos,state,replacement))super.onRemove(state,level,pos,replacement,moved);
    }
}
