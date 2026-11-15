package com.seggellion.britannia_mod.baking;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/** Copies all ordinary inventory destinations, then validates them again before one server commit. */
public final class BakingInventoryPlan {
    public static final int OFF_HAND = 36;
    private final int selected;
    private final List<ItemStack> before;
    private final List<ItemStack> after;

    private BakingInventoryPlan(int selected, List<ItemStack> before, List<ItemStack> after) {
        this.selected = selected; this.before = copy(before); this.after = copy(after);
    }

    public static List<ItemStack> snapshot(ServerPlayer player) {
        var slots = new ArrayList<ItemStack>();
        for (int i = 0; i < 36; i++) slots.add(player.getInventory().getItem(i).copy());
        slots.add(player.getOffhandItem().copy());
        return List.copyOf(slots);
    }

    public static Optional<BakingInventoryPlan> plan(List<ItemStack> slots, int selected,
            ItemStack mainAfter, ItemStack offAfter, List<ItemStack> outputs) {
        if (slots.size() != 37 || selected < 0 || selected >= 9) return Optional.empty();
        var after = copy(slots);
        after.set(selected, mainAfter.copy()); after.set(OFF_HAND, offAfter.copy());
        for (ItemStack output : outputs) {
            if (output.isEmpty()) continue;
            var remaining = output.copy();
            // Free hands are real destinations, including the last consumed water/flour bowl.
            for (int slot : new int[]{selected, OFF_HAND}) if (after.get(slot).isEmpty()) insert(after, slot, remaining);
            for (int i = 0; i < 36 && !remaining.isEmpty(); i++) {
                if (!after.get(i).isEmpty() && ItemStack.isSameItemSameComponents(after.get(i), remaining)) insert(after, i, remaining);
            }
            for (int i = 0; i < 36 && !remaining.isEmpty(); i++) if (after.get(i).isEmpty()) insert(after, i, remaining);
            if (!remaining.isEmpty()) return Optional.empty(); // Never fall back to a cancelable item drop.
        }
        return Optional.of(new BakingInventoryPlan(selected, slots, after));
    }

    private static void insert(List<ItemStack> slots, int index, ItemStack remaining) {
        if (remaining.isEmpty()) return;
        var destination = slots.get(index);
        int limit = Math.min(64, remaining.getMaxStackSize());
        int amount = Math.min(remaining.getCount(), Math.max(0, limit - destination.getCount()));
        if (amount == 0) return;
        if (destination.isEmpty()) slots.set(index, remaining.copyWithCount(amount));
        else destination.grow(amount);
        remaining.shrink(amount);
    }

    public boolean apply(ServerPlayer player) {
        return apply(player,()->true);
    }

    /** The source claim may detach journal-owned contents only; it must not change player slots. */
    public boolean apply(ServerPlayer player,java.util.function.BooleanSupplier claimSource) {
        return apply(player,claimSource,()->{});
    }

    /** Journal-only notification after all slot writes, before fallible menu/network synchronization. */
    public boolean apply(ServerPlayer player,java.util.function.BooleanSupplier claimSource,Runnable inventoryCommitted) {
        if (!player.isAlive() || player.isSpectator() || player.getInventory().selected != selected
                || !matches(snapshot(player))) return false;
        if(!claimSource.getAsBoolean()) return false;
        for (int i = 0; i < 36; i++) if (!ItemStack.matches(before.get(i), after.get(i))) player.getInventory().setItem(i, after.get(i).copy());
        if (!ItemStack.matches(before.get(OFF_HAND), after.get(OFF_HAND))) player.getInventory().offhand.set(0, after.get(OFF_HAND).copy());
        player.getInventory().setChanged(); inventoryCommitted.run(); player.containerMenu.broadcastChanges();
        return true;
    }

    public boolean matches(List<ItemStack> live) {
        if (live.size() != before.size()) return false;
        for (int i = 0; i < before.size(); i++) if (!ItemStack.matches(before.get(i), live.get(i))) return false;
        return true;
    }

    public List<ItemStack> result() { return List.copyOf(copy(after)); }

    private static ArrayList<ItemStack> copy(List<ItemStack> slots) {
        var copy = new ArrayList<ItemStack>(slots.size()); slots.forEach(stack -> copy.add(stack.copy())); return copy;
    }
}
