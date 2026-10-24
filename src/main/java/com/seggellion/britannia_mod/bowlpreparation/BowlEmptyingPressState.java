package com.seggellion.britannia_mod.bowlpreparation;

import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.Map;
import java.util.WeakHashMap;

/** Prevents one physical use-key press from starting more than one bowl action. */
public final class BowlEmptyingPressState {
    private static final Map<Player, Boolean> REJECTED_PRESSES = new WeakHashMap<>();

    private BowlEmptyingPressState() {
    }

    public static void reject(Player player) {
        synchronized (REJECTED_PRESSES) {
            REJECTED_PRESSES.put(player, Boolean.TRUE);
        }
    }

    /** Records a bowl-relevant gesture from the actual vanilla interaction result. */
    public static void recordInteractionResult(
            Player player, boolean heldChainBowlBefore, InteractionResult result) {
        if (!isEmptying(player)
                && (heldChainBowlBefore || chainBowlIsHeld(player))
                && (result.consumesAction() || result == InteractionResult.FAIL)) {
            reject(player);
        }
    }

    public static boolean isRejected(Player player) {
        synchronized (REJECTED_PRESSES) {
            return REJECTED_PRESSES.containsKey(player);
        }
    }

    public static boolean release(Player player) {
        synchronized (REJECTED_PRESSES) {
            return REJECTED_PRESSES.remove(player) != null;
        }
    }

    private static boolean isEmptying(Player player) {
        return player.isUsingItem() && BowlEmptyingService.supports(player.getUseItem());
    }

    public static boolean chainBowlIsHeld(Player player) {
        return isChainBowl(player.getMainHandItem()) || isChainBowl(player.getOffhandItem());
    }

    private static boolean isChainBowl(ItemStack stack) {
        return BowlEmptyingService.supports(stack) || BowlWaterFillingService.supports(stack);
    }
}
