package com.seggellion.britannia_mod.mixin.client;

import com.seggellion.britannia_mod.bowlpreparation.BowlEmptyingPressState;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Mirrors the server block-result latch for client prediction and release signaling. */
@Mixin(MultiPlayerGameMode.class)
public abstract class MultiPlayerGameModeBowlEmptyingMixin {
    @Inject(method = "useItemOn", at = @At("RETURN"), remap = false)
    private void britannia$recordBowlBlockInteraction(
            LocalPlayer player,
            InteractionHand hand,
            BlockHitResult hit,
            CallbackInfoReturnable<InteractionResult> callback) {
        BowlEmptyingPressState.recordBlockInteractionResult(player, callback.getReturnValue());
    }
}
