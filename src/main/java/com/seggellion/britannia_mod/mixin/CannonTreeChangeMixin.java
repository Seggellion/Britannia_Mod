package com.seggellion.britannia_mod.mixin;

import com.seggellion.britannia_mod.cannon.tree.CannonTreeProvenance;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Includes administrative writes and piston movement; identity cannot be restored by replacing a log. */
@Mixin({LevelChunk.class,ProtoChunk.class})
public abstract class CannonTreeChangeMixin {
    @Inject(method="setBlockState",at=@At("HEAD"),remap=false)
    private void britannia$invalidate(BlockPos pos,BlockState state,boolean moving,CallbackInfoReturnable<BlockState> result){
        CannonTreeProvenance.changing((ChunkAccess)(Object)this,pos,state);
    }
}
