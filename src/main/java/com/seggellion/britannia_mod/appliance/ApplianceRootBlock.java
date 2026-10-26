package com.seggellion.britannia_mod.appliance;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

public final class ApplianceRootBlock extends AppliancePartBlock implements EntityBlock {
    public ApplianceRootBlock(ApplianceVariant variant) { super(variant); }
    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new ApplianceBlockEntity(pos, state); }
    @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide || type != ApplianceRegistry.CONTROLLER.get() ? null
                : (l,p,s,be) -> { if (be instanceof ApplianceBlockEntity a) a.serverTick(); };
    }
}
