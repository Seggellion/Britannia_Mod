package com.seggellion.britannia_mod.mixin.client;

import com.seggellion.britannia_mod.appliance.StructuralMiningProtection;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value=MultiPlayerGameMode.class,remap=false)
public abstract class ClientStructuralMiningMixin {
    private boolean britannia$protected(BlockPos pos) {
        var level=Minecraft.getInstance().level;
        return level!=null && StructuralMiningProtection.protects(level.getBlockState(pos));
    }
    @Inject(method={"startDestroyBlock","continueDestroyBlock"},at=@At("HEAD"),cancellable=true)
    private void britannia$noMining(BlockPos pos,Direction face,CallbackInfoReturnable<Boolean> result) {
        if(britannia$protected(pos)) {((MultiPlayerGameMode)(Object)this).stopDestroyBlock();result.setReturnValue(false);}
    }
    @Inject(method="destroyBlock",at=@At("HEAD"),cancellable=true)
    private void britannia$noPrediction(BlockPos pos,CallbackInfoReturnable<Boolean> result) {
        if(britannia$protected(pos)) result.setReturnValue(false);
    }
}
