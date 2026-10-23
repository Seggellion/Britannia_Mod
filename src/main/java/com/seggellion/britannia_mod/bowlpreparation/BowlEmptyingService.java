package com.seggellion.britannia_mod.bowlpreparation;

import com.seggellion.britannia_mod.registry.ItemRegistry;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;

/** Server-authoritative conservation transaction for discarding a preparation bowl's contents. */
public final class BowlEmptyingService {
    private BowlEmptyingService() {
    }

    /** The complete and deliberately narrow list of preparation bowls that may be emptied. */
    public static boolean supports(ItemStack stack) {
        return stack.getItem() instanceof FilledPreparationBowlItem bowl
                && bowl.isFilledPreparationBowl();
    }

    /**
     * Converts one bowl only when the live hand still contains the exact stack that began use.
     *
     * <p>Identity, rather than item equality, prevents a replacement stack of the same item from
     * inheriting elapsed use time. Creative follows the same conservation rule as Survival.
     */
    public static ItemStack finish(ServerPlayer player, InteractionHand hand, ItemStack startedStack) {
        if (!player.isAlive()
                || player.getItemInHand(hand) != startedStack
                || !supports(startedStack)) {
            return player.getItemInHand(hand);
        }

        boolean water = ((FilledPreparationBowlItem) startedStack.getItem()).containsWater();
        startedStack.shrink(1);
        BowlPreparationOutput.giveOrDrop(
                player, new ItemStack(ItemRegistry.EMPTY_BOWL.get()), hand);
        player.level().playSound(
                null,
                player.blockPosition(),
                water ? SoundEvents.BUCKET_EMPTY : SoundEvents.COMPOSTER_EMPTY,
                SoundSource.PLAYERS,
                0.7F,
                1.0F);
        player.containerMenu.broadcastChanges();
        return player.getItemInHand(hand);
    }
}
