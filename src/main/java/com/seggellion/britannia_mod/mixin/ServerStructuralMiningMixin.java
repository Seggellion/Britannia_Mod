package com.seggellion.britannia_mod.mixin;

import com.seggellion.britannia_mod.appliance.StructuralMiningProtection;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayerGameMode;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value=ServerPlayerGameMode.class,remap=false)
public abstract class ServerStructuralMiningMixin {
    @Shadow protected ServerLevel level;
    @Inject(method="destroyBlock",at=@At("HEAD"),cancellable=true)
    private void britannia$protectStructure(BlockPos pos,CallbackInfoReturnable<Boolean> result) {
        if(StructuralMiningProtection.protects(level.getBlockState(pos))) result.setReturnValue(false);
    }
}
