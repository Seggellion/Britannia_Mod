package com.seggellion.britannia_mod.appliance;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

public final class ApplianceRootBlock extends AppliancePartBlock implements EntityBlock {
    public static final net.minecraft.world.level.block.state.properties.IntegerProperty FIRE_LEVEL=net.minecraft.world.level.block.state.properties.IntegerProperty.create("fire_level",0,10);
    public ApplianceRootBlock(ApplianceVariant variant) { super(variant); }
    @Override protected void createBlockStateDefinition(net.minecraft.world.level.block.state.StateDefinition.Builder<net.minecraft.world.level.block.Block,BlockState> b){super.createBlockStateDefinition(b);b.add(FIRE_LEVEL);}
    @Override protected net.minecraft.world.phys.shapes.VoxelShape getShape(BlockState s,net.minecraft.world.level.BlockGetter l,BlockPos p,net.minecraft.world.phys.shapes.CollisionContext c){
        if(l.getBlockEntity(p) instanceof ApplianceBlockEntity a&&a.geometryVersion>=3)return ApplianceCorrectedGeometry.shape(java.util.List.of(a.geometryPiece==null?ApplianceCorrectedGeometry.rootPiece(variant.kind(),a.geometryVersion):a.geometryPiece),s.getValue(FACING));
        return super.getShape(s,l,p,c);
    }
    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new ApplianceBlockEntity(pos, state); }
    @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide || type != ApplianceRegistry.CONTROLLER.get() ? null
                : (l,p,s,be) -> { if (be instanceof ApplianceBlockEntity a) a.serverTick(); };
    }
}
