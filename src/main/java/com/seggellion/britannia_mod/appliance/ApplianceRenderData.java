package com.seggellion.britannia_mod.appliance;

import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.data.ModelProperty;

/** Immutable handoff from loaded fragment/controller data to chunk mesh workers. */
public record ApplianceRenderData(List<String> pieces, Direction facing, BlockState underlay, CompoundTag roofData) {
    public static final ModelProperty<ApplianceRenderData> PROPERTY = new ModelProperty<>();
    public ApplianceRenderData { pieces=List.copyOf(pieces);roofData=roofData.copy(); }
    @Override public CompoundTag roofData(){return roofData.copy();}
}
