package com.seggellion.britannia_mod.mixin;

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

/** Latches a bowl press from the server's authoritative block-interaction result. */
@Mixin(ServerPlayerGameMode.class)
public abstract class ServerPlayerGameModeBowlEmptyingMixin {
    @Inject(method = "useItemOn", at = @At("RETURN"), remap = false)
    private void britannia$recordBowlBlockInteraction(
            ServerPlayer player,
            Level level,
            ItemStack stack,
            InteractionHand hand,
            BlockHitResult hit,
            CallbackInfoReturnable<InteractionResult> callback) {
        BowlEmptyingPressState.recordBlockInteractionResult(player, callback.getReturnValue());
    }
}
