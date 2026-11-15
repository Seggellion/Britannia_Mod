package com.seggellion.britannia_mod.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Tracked wall deposit; harvesting/ownership are owned by the existing wild-resource service. */
public final class SaltpeterBlock extends Block implements AdventureHarvestableBlock {
    public SaltpeterBlock(Properties p) { super(p);registerDefaultState(stateDefinition.any().setValue(BlockStateProperties.HORIZONTAL_FACING,Direction.NORTH)); }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b) { b.add(BlockStateProperties.HORIZONTAL_FACING); }
    @Override protected VoxelShape getShape(BlockState s,BlockGetter l,BlockPos p,CollisionContext c) {
        return switch(s.getValue(BlockStateProperties.HORIZONTAL_FACING)) {
            case NORTH -> Block.box(2,2,14,14,13,16);
            case SOUTH -> Block.box(2,2,0,14,13,2);
            case EAST -> Block.box(0,2,2,2,13,14);
            case WEST -> Block.box(14,2,2,16,13,14);
            default -> throw new IllegalStateException();
        };
    }
    @Override public boolean allowsAdventureHarvest(ItemStack tool) { return true; }
}
