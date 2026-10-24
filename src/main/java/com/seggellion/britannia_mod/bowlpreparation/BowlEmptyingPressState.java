package com.seggellion.britannia_mod.bowlpreparation;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;

import java.util.Map;
import java.util.WeakHashMap;

/** Prevents a refused emptying attempt from restarting during the same use-key press. */
public final class BowlEmptyingPressState {
    private static final Map<Player, Boolean> REJECTED_PRESSES = new WeakHashMap<>();
    private static final Map<Player, BlockInteraction> PENDING_BLOCK_INTERACTIONS =
            new WeakHashMap<>();

    private BowlEmptyingPressState() {
    }

    public static void reject(Player player) {
        synchronized (REJECTED_PRESSES) {
            PENDING_BLOCK_INTERACTIONS.remove(player);
            REJECTED_PRESSES.put(player, Boolean.TRUE);
        }
    }

    /**
     * Remembers that block handling must either fall through to this bowl's item use now or
     * reject later retries from the same physical press.
     */
    public static void beginBlockInteraction(Player player, InteractionHand hand, long gameTime) {
        synchronized (REJECTED_PRESSES) {
            if (REJECTED_PRESSES.containsKey(player)) {
                return;
            }
            BlockInteraction pending = PENDING_BLOCK_INTERACTIONS.get(player);
            if (pending != null && pending.gameTime() != gameTime) {
                PENDING_BLOCK_INTERACTIONS.remove(player);
                REJECTED_PRESSES.put(player, Boolean.TRUE);
                return;
            }
            PENDING_BLOCK_INTERACTIONS.put(player, new BlockInteraction(hand, gameTime));
        }
    }

    /** Returns true only for the item-use fall-through belonging to the current block dispatch. */
    public static boolean consumeBlockFallThrough(
            Player player, InteractionHand hand, long gameTime) {
        synchronized (REJECTED_PRESSES) {
            BlockInteraction pending = PENDING_BLOCK_INTERACTIONS.remove(player);
            if (REJECTED_PRESSES.containsKey(player)) {
                return false;
            }
            if (pending != null && pending.hand() == hand && pending.gameTime() == gameTime) {
                return true;
            }
            if (pending != null) {
                REJECTED_PRESSES.put(player, Boolean.TRUE);
            }
            return false;
        }
    }

    public static boolean isRejected(Player player) {
        synchronized (REJECTED_PRESSES) {
            return REJECTED_PRESSES.containsKey(player)
                    || PENDING_BLOCK_INTERACTIONS.containsKey(player);
        }
    }

    public static boolean release(Player player) {
        synchronized (REJECTED_PRESSES) {
            boolean rejected = REJECTED_PRESSES.remove(player) != null;
            boolean pendingBlock = PENDING_BLOCK_INTERACTIONS.remove(player) != null;
            return rejected || pendingBlock;
        }
    }

    private record BlockInteraction(InteractionHand hand, long gameTime) {
    }
}
