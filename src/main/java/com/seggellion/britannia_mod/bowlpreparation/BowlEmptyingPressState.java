package com.seggellion.britannia_mod.bowlpreparation;

import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;

import java.util.Map;
import java.util.WeakHashMap;

/** Prevents a refused emptying attempt from restarting during the same use-key press. */
public final class BowlEmptyingPressState {
    private static final Map<Player, Boolean> REJECTED_PRESSES = new WeakHashMap<>();

    private BowlEmptyingPressState() {
    }

    public static void reject(Player player) {
        synchronized (REJECTED_PRESSES) {
            REJECTED_PRESSES.put(player, Boolean.TRUE);
        }
    }

    /** Records a block-use refusal from the actual vanilla interaction result. */
    public static void recordBlockInteractionResult(Player player, InteractionResult result) {
        if (!isEmptying(player)
                && bowlIsHeld(player)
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

    private static boolean bowlIsHeld(Player player) {
        return BowlEmptyingService.supports(player.getMainHandItem())
                || BowlEmptyingService.supports(player.getOffhandItem());
    }
}
