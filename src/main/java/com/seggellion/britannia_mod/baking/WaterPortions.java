package com.seggellion.britannia_mod.baking;

import java.util.OptionalInt;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/** Numeric data wins over legacy boolean, even when the legacy flag says full. */
public final class WaterPortions {
    public static final String KEY = "BritanniaWater";
    private WaterPortions() {}

    public static OptionalInt read(CompoundTag data) {
        if (data.contains(KEY)) {
            if (!data.contains(KEY, Tag.TAG_COMPOUND)) return OptionalInt.empty();
            var water = data.getCompound(KEY);
            if (!water.contains("Schema", Tag.TAG_INT) || water.getInt("Schema") != 1
                    || !water.contains("Units", Tag.TAG_INT)) return OptionalInt.empty();
            int units = water.getInt("Units");
            return units >= 0 && units <= 2 ? OptionalInt.of(units) : OptionalInt.empty();
        }
        if (!data.contains("FilledWithWater")) return OptionalInt.of(0);
        if (!data.contains("FilledWithWater", Tag.TAG_BYTE)) return OptionalInt.empty();
        byte old = data.getByte("FilledWithWater");
        return old == 0 || old == 1 ? OptionalInt.of(old == 1 ? 2 : 0) : OptionalInt.empty();
    }

    public static OptionalInt read(ItemStack stack) {
        return stack.getCount() == 1 ? read(stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag()) : OptionalInt.empty();
    }

    public static void write(ItemStack stack, int units) {
        if (units < 0 || units > 2 || stack.getCount() != 1) throw new IllegalArgumentException("Pitcher quantity");
        var data = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        var water = new CompoundTag(); water.putInt("Schema", 1); water.putInt("Units", units);
        data.put(KEY, water); data.putBoolean("FilledWithWater", units > 0);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(data));
    }

    public static boolean refill(ItemStack stack) {
        var units = read(stack);
        if (units.isEmpty() || units.getAsInt() == 2) return false;
        write(stack, 2); return true;
    }

    public static boolean consumeOne(ItemStack stack) {
        var units = read(stack);
        if (units.isEmpty() || units.getAsInt() == 0) return false;
        write(stack, units.getAsInt()-1); return true;
    }
}
