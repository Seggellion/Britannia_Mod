package com.seggellion.britannia_mod.bowlpreparation;

import com.seggellion.britannia_mod.BritanniaMod;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import org.jetbrains.annotations.Nullable;

/** Reserves every interaction in a press once that press starts an emptying gesture. */
@EventBusSubscriber(modid = BritanniaMod.MODID, bus = EventBusSubscriber.Bus.GAME)
public final class BowlEmptyingInteractionGuard {
    private BowlEmptyingInteractionGuard() {
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        rememberOccupiedBowlPress(event.getEntity(), event.getHand());
        if (reservesPress(event.getEntity())) {
            event.setCanceled(true);
            event.setCancellationResult(reservedResult(InteractionKind.ITEM));
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        Player player = event.getEntity();
        if (reservesPress(player)) {
            event.setCanceled(true);
            event.setCancellationResult(reservedResult(InteractionKind.BLOCK));
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        if (reservesPress(event.getEntity())) {
            event.setCanceled(true);
            event.setCancellationResult(reservedResult(InteractionKind.ENTITY));
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onEntityInteractSpecific(
            PlayerInteractEvent.EntityInteractSpecific event) {
        if (reservesPress(event.getEntity())) {
            event.setCanceled(true);
            event.setCancellationResult(reservedResult(InteractionKind.ENTITY));
        }
    }

    /**
     * Shared pre-dispatch check used by the game-mode mixins as well as event listeners.
     * The mixins run before NeoForge posts {@code RightClickBlock}, so an earlier registered
     * HIGHEST listener cannot mutate the world or inventory for a reserved press.
     */
    public static boolean reservesPress(Player player) {
        return reserved(isEmptying(player), BowlEmptyingPressState.holdStartedThisPress(player));
    }

    static boolean reserved(boolean emptying, boolean holdStartedThisPress) {
        return emptying || holdStartedThisPress;
    }

    /** Result used before NeoForge posts an interaction event, or {@code null} to post normally. */
    @Nullable
    public static InteractionResult preDispatchResult(Player player, InteractionKind kind) {
        return preDispatchResult(reservesPress(player), kind);
    }

    @Nullable
    static InteractionResult preDispatchResult(boolean reserved, InteractionKind kind) {
        return reserved ? reservedResult(kind) : null;
    }

    static InteractionResult reservedResult(InteractionKind kind) {
        return kind == InteractionKind.ITEM
                ? InteractionResult.CONSUME
                : InteractionResult.PASS;
    }

    private static boolean isEmptying(Player player) {
        return player.isUsingItem() && BowlEmptyingService.supports(player.getUseItem());
    }

    public static void rememberOccupiedBowlPress(
            Player player, net.minecraft.world.InteractionHand hand) {
        if ((BowlEmptyingService.supports(player.getItemInHand(hand))
                        || BowlEmptyingService.supports(player.getItemInHand(opposite(hand))))
                && !player.getItemInHand(hand).isEmpty()
                && !player.getItemInHand(opposite(hand)).isEmpty()) {
            BowlEmptyingPressState.reject(player);
        }
    }

    private static net.minecraft.world.InteractionHand opposite(
            net.minecraft.world.InteractionHand hand) {
        return hand == net.minecraft.world.InteractionHand.MAIN_HAND
                ? net.minecraft.world.InteractionHand.OFF_HAND
                : net.minecraft.world.InteractionHand.MAIN_HAND;
    }

    public enum InteractionKind {
        BLOCK,
        ITEM,
        ENTITY
    }
}
