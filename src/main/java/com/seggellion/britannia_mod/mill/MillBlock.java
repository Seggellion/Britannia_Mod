package com.seggellion.britannia_mod.mill;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Eighteen reserved members, one rendered controller; physics comes from the supplied model sweep. */
public final class MillBlock extends Block implements EntityBlock {
    public static final DirectionProperty FACING=BlockStateProperties.HORIZONTAL_FACING;
    public static final IntegerProperty PART=IntegerProperty.create("part",0,17);
    public MillBlock() {
        super(Properties.of().mapColor(MapColor.WOOD).strength(-1,15).sound(SoundType.WOOD)
                .noOcclusion().pushReaction(PushReaction.BLOCK));
        registerDefaultState(stateDefinition.any().setValue(FACING,Direction.NORTH).setValue(PART,0));
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder) {builder.add(FACING,PART);}
    @Override public BlockEntity newBlockEntity(BlockPos pos,BlockState state) {
        return state.getValue(PART)==0?new MillBlockEntity(pos,state):new MillMemberBlockEntity(pos,state);
    }
    @Override protected RenderShape getRenderShape(BlockState state) { return RenderShape.ENTITYBLOCK_ANIMATED; }
    @Override protected VoxelShape getShape(BlockState state,BlockGetter level,BlockPos pos,CollisionContext context) {
        return MillCollision.shape(state.getValue(FACING),state.getValue(PART));
    }
    @Override protected VoxelShape getCollisionShape(BlockState state,BlockGetter level,BlockPos pos,CollisionContext context) {
        return getShape(state,level,pos,context);
    }
    @Override protected void tick(BlockState state,ServerLevel level,BlockPos pos,RandomSource random) { MillService.scheduledTick(level,pos); }
    @Override protected void onRemove(BlockState state,Level level,BlockPos pos,BlockState replacement,boolean moved) {
        if(!state.is(replacement.getBlock()) && level instanceof ServerLevel server
                && level.getBlockEntity(pos) instanceof MillMemberBlockEntity member && member.installationId!=null)
            MillService.removed(server,member.installationId,pos);
        super.onRemove(state,level,pos,replacement,moved);
    }
}
