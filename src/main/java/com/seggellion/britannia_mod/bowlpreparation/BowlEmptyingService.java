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
        return isAllowlistedIdentity(
                stack.getItem(),
                ItemRegistry.BOWL_OF_DIRT.get(),
                ItemRegistry.BOWL_OF_FERTILE_DIRT.get(),
                ItemRegistry.BOWL_OF_WATER.get())
                || (stack.is(ItemRegistry.FLOUR_BOWL.get()) || stack.is(ItemRegistry.SOAKING_BARLEY_BOWL.get()))
                    && com.seggellion.britannia_mod.baking.BakingState.read(stack).isPresent();
    }

    static boolean isAllowlistedIdentity(
            Object candidate, Object dirtBowl, Object fertileDirtBowl, Object waterBowl) {
        return candidate == dirtBowl || candidate == fertileDirtBowl || candidate == waterBowl;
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
                || BowlEmptyingPressState.isRejected(player)
                || !FilledPreparationBowlItem.oppositeHandIsEmpty(player, hand)
                || !supports(startedStack)) {
            return player.getItemInHand(hand);
        }

        boolean water = ((FilledPreparationBowlItem) startedStack.getItem()).containsWater();
        startedStack.shrink(1);
        ItemStack emptyBowl = new ItemStack(ItemRegistry.EMPTY_BOWL.get());
        if (startedStack.isEmpty()) {
            player.setItemInHand(hand, emptyBowl);
        } else {
            BowlPreparationOutput.giveOrDrop(player, emptyBowl, hand);
        }
        BowlEmptyingPressState.reject(player);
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
