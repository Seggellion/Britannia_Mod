package com.seggellion.britannia_mod.mixin.client;

import com.seggellion.britannia_mod.appliance.StructuralMiningProtection;
import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Defence in depth for direct engine calls; ordinary food, terrain and milling effects are unaffected. */
@Mixin(value=ParticleEngine.class,remap=false)
public abstract class StructuralParticleMixin {
    private boolean britannia$protected(BlockPos pos){var level=Minecraft.getInstance().level;return level!=null&&StructuralMiningProtection.protects(level.getBlockState(pos));}
    @Inject(method="destroy",at=@At("HEAD"),cancellable=true)
    private void britannia$noDestruction(BlockPos pos,BlockState state,CallbackInfo ci){if(StructuralMiningProtection.protects(state))ci.cancel();}
    @Inject(method="crack",at=@At("HEAD"),cancellable=true)
    private void britannia$noCrack(BlockPos pos,Direction side,CallbackInfo ci){if(britannia$protected(pos))ci.cancel();}
    @Inject(method="addBlockHitEffects",at=@At("HEAD"),cancellable=true)
    private void britannia$noHit(BlockPos pos,BlockHitResult hit,CallbackInfo ci){if(britannia$protected(pos))ci.cancel();}
}
