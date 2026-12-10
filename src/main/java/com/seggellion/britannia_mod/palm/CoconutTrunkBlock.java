package com.seggellion.britannia_mod.palm;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

public final class CoconutTrunkBlock extends PalmVisualBlock {
    enum Segment implements StringRepresentable {
        VERTICAL, ENTER, EXIT;

        @Override
        public String getSerializedName() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    static final EnumProperty<Segment> SEGMENT = EnumProperty.create("segment", Segment.class);
    public static final IntegerProperty PROFILE = IntegerProperty.create("profile", 0, 56);

    CoconutTrunkBlock(Properties properties) {
        super("Coconut Palm Trunk", Block.box(4, 0, 4, 12, 16, 12), false, properties);
        registerDefaultState(defaultBlockState().setValue(SEGMENT, Segment.VERTICAL).setValue(PROFILE, 0));
    }

    BlockState bend(Direction direction, int material, Segment segment) {
        return form(direction, material).setValue(SEGMENT, segment);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(SEGMENT, PROFILE);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        Segment segment = state.getValue(SEGMENT);
        if (segment == Segment.VERTICAL) return super.getShape(state, level, pos, context);
        Direction edge = state.getValue(FACING);
        if (segment == Segment.EXIT) edge = edge.getOpposite();
        return switch (edge) {
            case NORTH -> Block.box(4, 0, 0, 12, 16, 12);
            case SOUTH -> Block.box(4, 0, 4, 12, 16, 16);
            case EAST -> Block.box(4, 0, 4, 16, 16, 12);
            default -> Block.box(0, 0, 4, 12, 16, 12);
        };
    }
}
