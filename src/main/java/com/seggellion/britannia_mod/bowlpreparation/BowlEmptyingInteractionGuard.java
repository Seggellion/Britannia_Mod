package com.seggellion.britannia_mod.bowlpreparation;

import com.seggellion.britannia_mod.BritanniaMod;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/** Keeps later item and block interactions from interrupting an active emptying gesture. */
@EventBusSubscriber(modid = BritanniaMod.MODID, bus = EventBusSubscriber.Bus.GAME)
public final class BowlEmptyingInteractionGuard {
    private BowlEmptyingInteractionGuard() {
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        rememberOccupiedBowlPress(event.getEntity(), event.getHand());
        if (isEmptying(event.getEntity())) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.CONSUME);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        Player player = event.getEntity();
        boolean emptying = isEmptying(player);
        if (!emptying && bowlIsHeld(player)) {
            BowlEmptyingPressState.beginBlockInteraction(
                    player, event.getHand(), event.getLevel().getGameTime());
        }
        if (emptying) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.CONSUME);
        }
    }

    private static boolean isEmptying(Player player) {
        return player.isUsingItem() && BowlEmptyingService.supports(player.getUseItem());
    }

    private static void rememberOccupiedBowlPress(Player player, net.minecraft.world.InteractionHand hand) {
        if ((BowlEmptyingService.supports(player.getItemInHand(hand))
                        || BowlEmptyingService.supports(player.getItemInHand(opposite(hand))))
                && !player.getItemInHand(hand).isEmpty()
                && !player.getItemInHand(opposite(hand)).isEmpty()) {
            BowlEmptyingPressState.reject(player);
        }
    }

    private static boolean bowlIsHeld(Player player) {
        return BowlEmptyingService.supports(player.getMainHandItem())
                || BowlEmptyingService.supports(player.getOffhandItem());
    }

    private static net.minecraft.world.InteractionHand opposite(
            net.minecraft.world.InteractionHand hand) {
        return hand == net.minecraft.world.InteractionHand.MAIN_HAND
                ? net.minecraft.world.InteractionHand.OFF_HAND
                : net.minecraft.world.InteractionHand.MAIN_HAND;
    }
}
