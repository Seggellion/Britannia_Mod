package com.seggellion.britannia_mod.bowlpreparation;

import net.minecraft.world.entity.player.Player;

import java.util.Map;
import com.google.common.collect.MapMaker;

/** Production key-sample behavior shared by the client tick listener and regression coverage. */
public final class BowlEmptyingPressRelease {
    private static final Map<Player, Boolean> USE_CLICKS = new MapMaker().weakKeys().makeMap();

    private BowlEmptyingPressRelease() {
    }

    static boolean useClickNeedsReleaseMarker(boolean isUseItem) {
        return isUseItem;
    }

    /** Applies the production decision for whether a use click needs a release marker. */
    public static void onUseClick(Player player) {
        if (player != null) {
            markUseClickSeen(player);
        }
    }

    public static void markUseClickSeen(Player player) {
        synchronized (USE_CLICKS) {
            USE_CLICKS.put(player, Boolean.TRUE);
        }
    }

    public static boolean process(
            boolean useIsDown, Player player, Runnable sendReleasePayload) {
        if (useIsDown || player == null) {
            return false;
        }

        boolean useClickSeen;
        synchronized (USE_CLICKS) {
            useClickSeen = USE_CLICKS.remove(player) != null;
        }
        if (!useClickSeen && !BowlEmptyingPressState.isRejected(player)) {
            return false;
        }

        BowlEmptyingPressState.release(player);
        sendReleasePayload.run();
        return true;
    }
}
