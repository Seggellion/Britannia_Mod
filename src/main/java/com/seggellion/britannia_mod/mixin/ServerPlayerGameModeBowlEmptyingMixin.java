package com.seggellion.britannia_mod.mixin;

import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalBooleanRef;
import com.seggellion.britannia_mod.bowlpreparation.BowlEmptyingInteractionGuard;
import com.seggellion.britannia_mod.bowlpreparation.BowlEmptyingPressState;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Latches a bowl press from the server's authoritative interaction results. */
@Mixin(ServerPlayerGameMode.class)
public abstract class ServerPlayerGameModeBowlEmptyingMixin {
    @Inject(method = "useItemOn", at = @At("HEAD"), cancellable = true, remap = false)
    private void britannia$captureBowlBeforeBlockInteraction(
            ServerPlayer player,
            Level level,
            ItemStack stack,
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
            ServerPlayer player,
            Level level,
            ItemStack stack,
            InteractionHand hand,
            BlockHitResult hit,
            CallbackInfoReturnable<InteractionResult> callback,
            @Share("bowlChainHeldBeforeBlockUse") LocalBooleanRef heldBefore) {
        BowlEmptyingPressState.recordInteractionResult(
                player, heldBefore.get(), callback.getReturnValue());
    }

    @Inject(method = "useItem", at = @At("HEAD"), remap = false)
    private void britannia$captureBowlBeforeItemInteraction(
            ServerPlayer player,
            Level level,
            ItemStack stack,
            InteractionHand hand,
            CallbackInfoReturnable<InteractionResult> callback,
            @Share("bowlChainHeldBeforeItemUse") LocalBooleanRef heldBefore) {
        heldBefore.set(BowlEmptyingPressState.chainBowlIsHeld(player));
    }

    @Inject(method = "useItem", at = @At("RETURN"), remap = false)
    private void britannia$recordBowlItemInteraction(
            ServerPlayer player,
            Level level,
            ItemStack stack,
            InteractionHand hand,
            CallbackInfoReturnable<InteractionResult> callback,
            @Share("bowlChainHeldBeforeItemUse") LocalBooleanRef heldBefore) {
        BowlEmptyingPressState.recordInteractionResult(
                player, heldBefore.get(), callback.getReturnValue());
    }
}
