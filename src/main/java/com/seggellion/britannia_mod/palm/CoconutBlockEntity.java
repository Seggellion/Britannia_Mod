package com.seggellion.britannia_mod.palm;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.util.UUID;

final class CoconutBlockEntity extends BlockEntity {
    private UUID fruitId;

    CoconutBlockEntity(BlockPos pos, BlockState state) {
        super(PalmBlocks.FRUIT_IDENTITY.get(), pos, state);
    }

    boolean represents(UUID id) {
        return id.equals(fruitId);
    }

    void identify(UUID id) {
        fruitId = id;
        setChanged();
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider provider) {
        super.loadAdditional(tag, provider);
        fruitId = tag.hasUUID("FruitId") ? tag.getUUID("FruitId") : null;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider provider) {
        super.saveAdditional(tag, provider);
        if (fruitId != null) tag.putUUID("FruitId", fruitId);
    }
}
