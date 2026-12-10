package com.seggellion.britannia_mod.palm;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;

final class ChineseFanLeafBlock extends PalmVisualBlock {
    static final BooleanProperty DRAPED = BooleanProperty.create("draped");

    ChineseFanLeafBlock(Properties properties) {
        super("Chinese Fan Palm Frond", Block.box(1, 0, 1, 15, 15, 15), false, properties);
        registerDefaultState(defaultBlockState().setValue(DRAPED, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(DRAPED);
    }
}
