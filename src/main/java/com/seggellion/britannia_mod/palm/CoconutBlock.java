package com.seggellion.britannia_mod.palm;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

final class CoconutBlock extends PalmVisualBlock implements EntityBlock {
    static final BooleanProperty UPPER = BooleanProperty.create("upper");
    static final double RIPE_DIAMETER = 6.0 / 16;
    static final Vec3 RESTING_CENTER = new Vec3(.5, RIPE_DIAMETER / 2, .5);

    CoconutBlock(String name, VoxelShape shape, Properties properties) {
        super(name, shape, false, properties);
        registerDefaultState(defaultBlockState().setValue(UPPER, false));
    }

    static Vec3 attachedCenter(BlockPos pos, Direction side, boolean upper) {
        double inset = (upper ? 5.0 : 3.0) / 16;
        return Vec3.atBottomCenterOf(pos).add(-side.getStepX() * inset, (upper ? 10.0 : 11.0) / 16,
                -side.getStepZ() * inset);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(UPPER);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        if (!state.is(PalmBlocks.ATTACHED_COCONUT.get())) return Block.box(5, 0, 5, 11, 6, 11);
        Direction side = state.getValue(FACING);
        boolean upper = state.getValue(UPPER);
        int x = -(upper ? 5 : 3) * side.getStepX();
        int z = -(upper ? 5 : 3) * side.getStepZ();
        int y = upper ? 10 : 11;
        double radius = state.getValue(FORM) == 0 ? 2.25 : 3;
        return Block.box(8 + x - radius, y - radius, 8 + z - radius,
                8 + x + radius, y + radius, 8 + z + radius);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new CoconutBlockEntity(pos, state);
    }
}
