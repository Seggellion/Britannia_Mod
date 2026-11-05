package com.seggellion.britannia_mod.bowlpreparation;

import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.Map;
import com.google.common.collect.MapMaker;

/** Prevents one physical use-key press from starting more than one bowl action. */
public final class BowlEmptyingPressState {
    private static final Object STATE_LOCK = new Object();
    // Entity.equals compares numeric IDs. Integrated client/server players share an ID,
    // but each logical player must claim and release its own physical gesture independently.
    // Guava weak keys use object identity and retain no disconnected player references.
    private static final Map<Player, Boolean> REJECTED_PRESSES = new MapMaker().weakKeys().makeMap();
    private static final Map<Player, Boolean> HOLDS_STARTED = new MapMaker().weakKeys().makeMap();

    private BowlEmptyingPressState() {
    }

    public static void reject(Player player) {
        synchronized (STATE_LOCK) {
            REJECTED_PRESSES.put(player, Boolean.TRUE);
        }
    }

    /** Claims the one emptying hold allowed for this physical use-key press. */
    public static boolean tryStartHold(Player player) {
        synchronized (STATE_LOCK) {
            if (HOLDS_STARTED.containsKey(player)) {
                return false;
            }
            HOLDS_STARTED.put(player, Boolean.TRUE);
            return true;
        }
    }

    /** A baking preparation also reserves this physical press until the existing release packet. */
    public static boolean claimPreparationPress(Player player) {return tryStartHold(player);}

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
        synchronized (STATE_LOCK) {
            return REJECTED_PRESSES.containsKey(player);
        }
    }

    /** Whether this physical press has already started its one emptying hold. */
    public static boolean holdStartedThisPress(Player player) {
        synchronized (STATE_LOCK) {
            return HOLDS_STARTED.containsKey(player);
        }
    }

    public static boolean release(Player player) {
        synchronized (STATE_LOCK) {
            boolean rejected = REJECTED_PRESSES.remove(player) != null;
            boolean holdStarted = HOLDS_STARTED.remove(player) != null;
            return rejected || holdStarted;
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
