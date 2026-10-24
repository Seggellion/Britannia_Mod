package com.seggellion.britannia_mod.bowlpreparation;

import net.minecraft.world.entity.player.Player;

/** Production key-sample behavior shared by the client tick listener and regression coverage. */
public final class BowlEmptyingPressRelease {
    private BowlEmptyingPressRelease() {
    }

    public static boolean process(
            boolean useIsDown, Player player, Runnable sendReleasePayload) {
        if (useIsDown || player == null || !BowlEmptyingPressState.isRejected(player)) {
            return false;
        }
        BowlEmptyingPressState.release(player);
        sendReleasePayload.run();
        return true;
    }
}
