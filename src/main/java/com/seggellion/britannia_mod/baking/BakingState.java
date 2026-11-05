package com.seggellion.britannia_mod.baking;

import java.util.Optional;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/** One paid portion's interpretation. Readers never repair malformed/unknown saved data. */
public record BakingState(Kind kind, Grain grain, int portions, long restUntil, int heatedTicks, boolean opened) {
    public static final String KEY = "BritanniaBaking";
    public static final int SCHEMA = 1;
    public static final int BAG_PORTIONS = 20;
    public static final int REST_TICKS = 6000;
    public static final int DRY_TICKS = 1200;
    public static final int TERMINAL_BREAD_TICKS = 4200;

    public enum Kind { BAG, FLOUR_BOWL, DOUGH, BARLEY_BOWL, LOAF }

    /** Old callers and old saves: only partial bags imply opening. Full bags stay closed. */
    public BakingState(Kind kind, Grain grain, int portions, long restUntil, int heatedTicks) {
        this(kind, grain, portions, restUntil, heatedTicks, kind == Kind.BAG && portions < BAG_PORTIONS);
    }

    public BakingState {
        if (kind == null || grain == null || portions < 1 || portions > BAG_PORTIONS
                || kind != Kind.BAG && portions != 1 || restUntil < 0 || heatedTicks < 0
                || kind != Kind.DOUGH && kind != Kind.BARLEY_BOWL && restUntil != 0
                || (kind == Kind.DOUGH || kind == Kind.BARLEY_BOWL) && restUntil < REST_TICKS
                || kind != Kind.LOAF && kind != Kind.BARLEY_BOWL && heatedTicks != 0
                || kind == Kind.BARLEY_BOWL && (grain != Grain.BARLEY || heatedTicks > DRY_TICKS)
                || kind == Kind.LOAF && heatedTicks > TERMINAL_BREAD_TICKS
                || opened && kind != Kind.BAG || kind == Kind.BAG && portions < BAG_PORTIONS && !opened) {
            throw new IllegalArgumentException("Invalid baking state");
        }
    }

    public static BakingState bag(Grain grain, int portions) {
        return new BakingState(Kind.BAG, grain, portions, 0, 0);
    }

    public static BakingState openedBag(Grain grain, int portions) {
        return new BakingState(Kind.BAG, grain, portions, 0, 0, true);
    }

    public static BakingState flourBowl(Grain grain) {
        return new BakingState(Kind.FLOUR_BOWL, grain, 1, 0, 0);
    }

    public static BakingState resting(Kind kind, Grain grain, long now) {
        if (kind != Kind.DOUGH && kind != Kind.BARLEY_BOWL || now < 0) throw new IllegalArgumentException("Rest kind/clock");
        return new BakingState(kind, grain, 1, Math.addExact(now, REST_TICKS), 0);
    }

    public boolean ready(long overworldGameTime) {
        return (kind == Kind.DOUGH || kind == Kind.BARLEY_BOWL)
                && overworldGameTime >= restUntil && overworldGameTime >= 0;
    }

    public int breadStage() { return kind == Kind.LOAF ? Math.min(7, heatedTicks / 600) : 0; }
    public boolean edible() { return kind == Kind.LOAF && breadStage() >= 3 && breadStage() <= 5; }

    public BakingState withHeat(int ticks) {
        return new BakingState(kind, grain, portions, restUntil, ticks, opened);
    }

    public CompoundTag encode() {
        var tag = new CompoundTag();
        tag.putInt("Schema", SCHEMA);
        tag.putString("Kind", kind.name());
        tag.putString("Grain", grain.id());
        tag.putInt("Portions", portions);
        tag.putLong("RestUntil", restUntil);
        tag.putInt("HeatedTicks", heatedTicks);
        if (kind == Kind.BAG) tag.putBoolean("Opened", opened);
        return tag;
    }

    public static Optional<BakingState> decode(CompoundTag tag) {
        if (!tag.contains("Schema", Tag.TAG_INT) || tag.getInt("Schema") != SCHEMA
                || !tag.contains("Kind", Tag.TAG_STRING) || !tag.contains("Grain", Tag.TAG_STRING)
                || !tag.contains("Portions", Tag.TAG_INT) || !tag.contains("RestUntil", Tag.TAG_LONG)
                || !tag.contains("HeatedTicks", Tag.TAG_INT)) return Optional.empty();
        var grain = Grain.byId(tag.getString("Grain"));
        if (grain.isEmpty()) return Optional.empty();
        try {
            var kind = Kind.valueOf(tag.getString("Kind"));
            if (tag.contains("Opened") && (!tag.contains("Opened", Tag.TAG_BYTE)
                    || tag.getByte("Opened") < 0 || tag.getByte("Opened") > 1)) return Optional.empty();
            boolean opened = tag.contains("Opened") ? tag.getBoolean("Opened")
                    : kind == Kind.BAG && tag.getInt("Portions") < BAG_PORTIONS;
            return Optional.of(new BakingState(kind, grain.orElseThrow(), tag.getInt("Portions"),
                    tag.getLong("RestUntil"), tag.getInt("HeatedTicks"), opened));
        } catch (IllegalArgumentException invalid) { return Optional.empty(); }
    }

    /** Missing data is legacy-full only for the three verified old flour identities. */
    public static Optional<BakingState> read(ItemStack stack) {
        if (stack.isEmpty() || stack.getCount() > 64) return Optional.empty();
        var data = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        Optional<BakingState> state;
        if (data.contains(KEY)) {
            if (!data.contains(KEY, Tag.TAG_COMPOUND)) return Optional.empty();
            state = decode(data.getCompound(KEY));
        } else if (stack.getItem() instanceof FlourBagItem bag && bag.acceptsLegacy()) {
            state = Optional.of(bag(bag.grain(), BAG_PORTIONS));
        } else return Optional.empty();
        return state.filter(value -> matchesIdentity(stack, value)
                && (value.kind == Kind.BAG && value.portions == BAG_PORTIONS && !value.opened || stack.getCount() == 1));
    }

    private static boolean matchesIdentity(ItemStack stack, BakingState state) {
        if (stack.getItem() instanceof FlourBagItem bag) return state.kind == Kind.BAG && state.grain == bag.grain();
        if (stack.getItem() instanceof FlourBowlItem) return state.kind == Kind.FLOUR_BOWL;
        return stack.getItem() instanceof BakingPortionIdentity portion && state.kind == portion.kind();
    }

    /** Call only on a newly produced stack or after a successful live-state revalidation. */
    public void write(ItemStack stack) {
        if (!matchesIdentity(stack, this) || stack.isEmpty()
                || (kind != Kind.BAG || portions != BAG_PORTIONS || opened) && stack.getCount() != 1) {
            throw new IllegalArgumentException("Baking state does not match stack");
        }
        var data = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        data.put(KEY, encode());
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(data));
        if (kind != Kind.BAG || portions < BAG_PORTIONS || opened) stack.set(DataComponents.MAX_STACK_SIZE, 1);
    }

    public static CustomData fullBagData(Grain grain) {
        var tag = new CompoundTag(); tag.put(KEY, bag(grain, BAG_PORTIONS).encode());
        return CustomData.of(tag);
    }
}
