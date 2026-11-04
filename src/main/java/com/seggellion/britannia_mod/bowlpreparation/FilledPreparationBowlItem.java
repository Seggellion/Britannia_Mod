package com.seggellion.britannia_mod.bowlpreparation;

import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;

import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/** Shared vanilla item-use lifecycle for filled preparation bowls. */
public class FilledPreparationBowlItem extends Item {
    public enum Contents {
        EMPTY,
        DIRT,
        FERTILE_DIRT,
        WATER,
        FLOUR,
        BARLEY
    }

    public static final int EMPTYING_TICKS = 60;
    public static final String EMPTYING_TOOLTIP = "tooltip.britannia_mod.empty_filled_bowl";
    private static final Map<LivingEntity, UseSnapshot> ACTIVE_USES = new WeakHashMap<>();
    private final Contents contents;

    public FilledPreparationBowlItem(Properties properties, Contents contents) {
        super(properties);
        this.contents = contents;
    }

    final boolean containsWater() {
        return contents == Contents.WATER || contents == Contents.BARLEY;
    }

    static boolean sameStackInstance(Object oldStack, Object newStack) {
        return oldStack == newStack;
    }

    static boolean matchesStartingState(
            Object startedStack, Object liveStack, int startingCount, int liveCount) {
        return sameStackInstance(startedStack, liveStack) && startingCount == liveCount;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack held = player.getItemInHand(hand);
        if (!BowlEmptyingService.supports(held) || player.isSpectator()) {
            return InteractionResultHolder.pass(held);
        }
        if (player.isSecondaryUseActive() || !oppositeHandIsEmpty(player, hand)) {
            BowlEmptyingPressState.reject(player);
            return InteractionResultHolder.pass(held);
        }
        if (BowlEmptyingPressState.isRejected(player)
                || !BowlEmptyingPressState.tryStartHold(player)) {
            return InteractionResultHolder.pass(held);
        }
        rememberUse(player, held, hand);
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(held);
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        return EMPTYING_TICKS;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.DRINK;
    }

    @Override
    public boolean canContinueUsing(ItemStack oldStack, ItemStack newStack) {
        return sameStackInstance(oldStack, newStack);
    }

    @Override
    public void onUseTick(Level level, LivingEntity entity, ItemStack stack, int remainingUseDuration) {
        if (!matchesRememberedUse(entity, stack)
                || entity.getItemInHand(entity.getUsedItemHand()) != stack
                || !BowlEmptyingService.supports(stack)) {
            entity.releaseUsingItem();
            return;
        }
        if (entity instanceof Player player && BowlEmptyingPressState.isRejected(player)) {
            entity.releaseUsingItem();
            return;
        }
        if (!oppositeHandIsEmpty(entity, entity.getUsedItemHand())) {
            if (entity instanceof Player player) {
                BowlEmptyingPressState.reject(player);
            }
            entity.releaseUsingItem();
            return;
        }
        if (!(level instanceof ServerLevel serverLevel)
                || !(entity instanceof ServerPlayer player)
                || remainingUseDuration % 10 != 0) {
            return;
        }

        ParticleOptions particle = containsWater()
                ? ParticleTypes.SPLASH
                : contents == Contents.FLOUR ? ParticleTypes.POOF
                : new BlockParticleOption(ParticleTypes.BLOCK, Blocks.DIRT.defaultBlockState());
        serverLevel.sendParticles(
                particle,
                player.getX(),
                player.getY() + 1.0D,
                player.getZ(),
                2,
                0.18D,
                0.08D,
                0.18D,
                0.02D);
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity entity) {
        boolean unchangedSinceStart = forgetUse(entity, stack);
        if (!unchangedSinceStart) {
            return stack;
        }
        if (level.isClientSide) {
            if (entity instanceof Player player) {
                BowlEmptyingPressState.reject(player);
            }
            return stack;
        }
        if (!(entity instanceof ServerPlayer player)) {
            return stack;
        }
        return BowlEmptyingService.finish(player, player.getUsedItemHand(), stack);
    }

    @Override
    public void releaseUsing(
            ItemStack stack, Level level, LivingEntity entity, int timeLeft) {
        forgetUse(entity, stack);
    }

    @Override
    public void appendHoverText(
            ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        if (BowlEmptyingService.supports(stack)) {
            tooltip.add(Component.translatable(EMPTYING_TOOLTIP).withStyle(ChatFormatting.GRAY));
        }
    }

    private static void rememberUse(Player player, ItemStack stack, InteractionHand hand) {
        synchronized (ACTIVE_USES) {
            ACTIVE_USES.put(player, new UseSnapshot(
                    stack, stack.getCount(), hand, player.getInventory().selected));
        }
    }

    static boolean oppositeHandIsEmpty(LivingEntity entity, InteractionHand hand) {
        InteractionHand opposite = hand == InteractionHand.MAIN_HAND
                ? InteractionHand.OFF_HAND
                : InteractionHand.MAIN_HAND;
        return entity.getItemInHand(opposite).isEmpty();
    }

    private static boolean matchesRememberedUse(LivingEntity entity, ItemStack stack) {
        synchronized (ACTIVE_USES) {
            UseSnapshot snapshot = ACTIVE_USES.get(entity);
            return snapshot != null && snapshot.matches(entity, stack);
        }
    }

    private static boolean forgetUse(LivingEntity entity, ItemStack stack) {
        synchronized (ACTIVE_USES) {
            UseSnapshot snapshot = ACTIVE_USES.remove(entity);
            return snapshot != null && snapshot.matches(entity, stack);
        }
    }

    private record UseSnapshot(
            ItemStack stack, int count, InteractionHand hand, int selectedSlot) {
        boolean matches(LivingEntity entity, ItemStack liveStack) {
            return matchesStartingState(stack, liveStack, count, liveStack.getCount())
                    && entity.getUsedItemHand() == hand
                    && (!(entity instanceof Player player)
                            || player.getInventory().selected == selectedSlot);
        }
    }
}
