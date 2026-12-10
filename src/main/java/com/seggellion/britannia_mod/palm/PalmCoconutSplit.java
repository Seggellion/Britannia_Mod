package com.seggellion.britannia_mod.palm;

import com.google.common.collect.MapMaker;
import com.seggellion.britannia_mod.quest.delivery.QuestRewardDeliveryInventoryInsertion;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;

import java.util.List;
import java.util.concurrent.ConcurrentMap;

public final class PalmCoconutSplit {
    // Player identity matters in an integrated world, where the client and server share entity IDs.
    private static final ConcurrentMap<Player, Boolean> CLAIMED_PRESSES = new MapMaker().weakKeys().makeMap();

    private PalmCoconutSplit() {}

    public static boolean matches(Player player) {
        return player.getMainHandItem().getItem() instanceof SwordItem
                && (player.getOffhandItem().is(PalmBlocks.WHOLE_COCONUT.get())
                        || player.getOffhandItem().is(PalmBlocks.DEHUSKED_COCONUT.get()));
    }

    public static InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        var held = player.getItemInHand(hand);
        if (!player.isAlive() || player.isSpectator() || !matches(player)
                || player.pick(player.blockInteractionRange(), 1.0F, false).getType() != HitResult.Type.MISS) {
            return InteractionResultHolder.pass(held);
        }
        if (!level.isClientSide && hand == InteractionHand.MAIN_HAND
                && CLAIMED_PRESSES.putIfAbsent(player, Boolean.TRUE) == null) {
            transform(player);
        }
        return InteractionResultHolder.sidedSuccess(held, level.isClientSide);
    }

    public static void release(Player player) {
        CLAIMED_PRESSES.remove(player);
    }

    private static void transform(Player player) {
        var input = player.getOffhandItem();
        boolean dehusk = input.is(PalmBlocks.WHOLE_COCONUT.get());
        var output = new ItemStack(dehusk ? PalmBlocks.DEHUSKED_COCONUT.get() : PalmBlocks.SPLIT_COCONUT.get());
        if (dehusk && input.getCount() == 1) {
            player.setItemInHand(InteractionHand.OFF_HAND, output);
        } else if (QuestRewardDeliveryInventoryInsertion.insertAll(player.getInventory(), List.of(output))) {
            input.shrink(1);
        } else {
            player.displayClientMessage(Component.literal("You need room for the coconut."), true);
            return;
        }
        player.containerMenu.broadcastChanges();
    }
}
