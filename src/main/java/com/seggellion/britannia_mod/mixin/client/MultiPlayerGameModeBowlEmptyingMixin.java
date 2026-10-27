package com.seggellion.britannia_mod.mixin.client;

import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalBooleanRef;
import com.seggellion.britannia_mod.bowlpreparation.BowlEmptyingInteractionGuard;
import com.seggellion.britannia_mod.bowlpreparation.BowlEmptyingPressState;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Mirrors the server interaction-result latch for client prediction and release signaling. */
@Mixin(MultiPlayerGameMode.class)
public abstract class MultiPlayerGameModeBowlEmptyingMixin {
    @Inject(method = "useItemOn", at = @At("HEAD"), cancellable = true, remap = false)
    private void britannia$captureBowlBeforeBlockInteraction(
            LocalPlayer player,
            InteractionHand hand,
            BlockHitResult hit,
            CallbackInfoReturnable<InteractionResult> callback,
            @Share("bowlChainHeldBeforeBlockUse") LocalBooleanRef heldBefore) {
        heldBefore.set(BowlEmptyingPressState.chainBowlIsHeld(player));
        if (BowlEmptyingInteractionGuard.reservesPress(player)) {
            callback.setReturnValue(InteractionResult.CONSUME);
        }
    }

    @Inject(method = "useItemOn", at = @At("RETURN"), remap = false)
    private void britannia$recordBowlBlockInteraction(
            LocalPlayer player,
            InteractionHand hand,
            BlockHitResult hit,
            CallbackInfoReturnable<InteractionResult> callback,
            @Share("bowlChainHeldBeforeBlockUse") LocalBooleanRef heldBefore) {
        BowlEmptyingPressState.recordInteractionResult(
                player, heldBefore.get(), callback.getReturnValue());
    }

    @Inject(method = "useItem", at = @At("HEAD"), remap = false)
    private void britannia$captureBowlBeforeItemInteraction(
            Player player,
            InteractionHand hand,
            CallbackInfoReturnable<InteractionResult> callback,
            @Share("bowlChainHeldBeforeItemUse") LocalBooleanRef heldBefore) {
        heldBefore.set(BowlEmptyingPressState.chainBowlIsHeld(player));
    }

    @Inject(method = "useItem", at = @At("RETURN"), remap = false)
    private void britannia$recordBowlItemInteraction(
            Player player,
            InteractionHand hand,
            CallbackInfoReturnable<InteractionResult> callback,
            @Share("bowlChainHeldBeforeItemUse") LocalBooleanRef heldBefore) {
        BowlEmptyingPressState.recordInteractionResult(
                player, heldBefore.get(), callback.getReturnValue());
    }
}
