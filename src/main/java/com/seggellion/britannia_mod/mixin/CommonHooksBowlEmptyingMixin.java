package com.seggellion.britannia_mod.mixin;

import com.seggellion.britannia_mod.bowlpreparation.BowlEmptyingInteractionGuard;
import com.seggellion.britannia_mod.bowlpreparation.BowlEmptyingInteractionGuard.InteractionKind;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Refuses a reserved bowl press before NeoForge posts any interaction event. */
@Mixin(value = CommonHooks.class, remap = false)
public abstract class CommonHooksBowlEmptyingMixin {
    @Inject(method = "onRightClickBlock", at = @At("HEAD"), cancellable = true)
    private static void britannia$reserveBlockInteraction(
            Player player,
            InteractionHand hand,
            BlockPos position,
            BlockHitResult hit,
            CallbackInfoReturnable<PlayerInteractEvent.RightClickBlock> callback) {
        InteractionResult result = BowlEmptyingInteractionGuard.preDispatchResult(
                player, InteractionKind.BLOCK);
        if (result == null) {
            return;
        }
        PlayerInteractEvent.RightClickBlock event =
                new PlayerInteractEvent.RightClickBlock(player, hand, position, hit);
        event.setCanceled(true);
        event.setCancellationResult(result);
        callback.setReturnValue(event);
    }

    @Inject(method = "onItemRightClick", at = @At("HEAD"), cancellable = true)
    private static void britannia$reserveItemInteraction(
            Player player,
            InteractionHand hand,
            CallbackInfoReturnable<InteractionResult> callback) {
        BowlEmptyingInteractionGuard.rememberOccupiedBowlPress(player, hand);
        InteractionResult result = BowlEmptyingInteractionGuard.preDispatchResult(
                player, InteractionKind.ITEM);
        if (result != null) {
            callback.setReturnValue(result);
        }
    }

    @Inject(method = "onInteractEntity", at = @At("HEAD"), cancellable = true)
    private static void britannia$reserveEntityInteraction(
            Player player,
            Entity entity,
            InteractionHand hand,
            CallbackInfoReturnable<InteractionResult> callback) {
        InteractionResult result = BowlEmptyingInteractionGuard.preDispatchResult(
                player, InteractionKind.ENTITY);
        if (result != null) {
            callback.setReturnValue(result);
        }
    }

    @Inject(
            method = "onInteractEntityAt(Lnet/minecraft/world/entity/player/Player;"
                    + "Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/Vec3;"
                    + "Lnet/minecraft/world/InteractionHand;)Lnet/minecraft/world/InteractionResult;",
            at = @At("HEAD"),
            cancellable = true)
    private static void britannia$reserveSpecificEntityInteraction(
            Player player,
            Entity entity,
            Vec3 location,
            InteractionHand hand,
            CallbackInfoReturnable<InteractionResult> callback) {
        InteractionResult result = BowlEmptyingInteractionGuard.preDispatchResult(
                player, InteractionKind.ENTITY);
        if (result != null) {
            callback.setReturnValue(result);
        }
    }
}
