package com.seggellion.britannia_mod.bowlpreparation;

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
}
