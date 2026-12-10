package com.seggellion.britannia_mod.palm;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;

public final class DwarfFanBlock extends PalmVisualBlock {
    static final IntegerProperty OUTLINE = IntegerProperty.create("outline", 0, 3);
    public static final IntegerProperty FOLDED = IntegerProperty.create("folded", 0, 2);

    DwarfFanBlock(Properties properties) {
        super("Dwarf Palmetto Fan", Block.box(1, 0, 1, 15, 13, 15), false, properties);
        registerDefaultState(defaultBlockState().setValue(OUTLINE, 0).setValue(FOLDED, 0));
    }

    BlockState leaf(Direction direction, int pitch, int outline) {
        return form(direction, pitch).setValue(OUTLINE, outline).setValue(FOLDED, 2);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(OUTLINE, FOLDED);
    }
}
