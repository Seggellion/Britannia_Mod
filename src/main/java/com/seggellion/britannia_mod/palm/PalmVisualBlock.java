package com.seggellion.britannia_mod.palm;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

public class PalmVisualBlock extends Block {
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final IntegerProperty FORM = IntegerProperty.create("form", 0, 5);
    private final VoxelShape shape;
    private final boolean base;
    private final String name;

    PalmVisualBlock(String name, VoxelShape shape, boolean base, Properties properties) {
        super(properties);
        this.name = name;
        this.shape = shape;
        this.base = base;
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(FORM, 0));
    }

    public BlockState form(Direction facing, int form) {
        return defaultBlockState().setValue(FACING, facing).setValue(FORM, form);
    }

    boolean isBase() {
        return base;
    }

    @Override
    public MutableComponent getName() {
        return Component.translatableWithFallback(getDescriptionId(), name);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, FORM);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return shape;
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moving) {
        super.onPlace(state, level, pos, old, moving);
        if (base && level instanceof ServerLevel && !old.is(this)) level.scheduleTick(pos, this, PalmGrowth.SAMPLE_TICKS);
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (base) PalmGrowth.tick(level, pos);
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState replacement, boolean moving) {
        if (level instanceof ServerLevel server && !replacement.is(this)) PalmGrowth.removed(server, pos);
        super.onRemove(state, level, pos, replacement, moving);
    }
}
