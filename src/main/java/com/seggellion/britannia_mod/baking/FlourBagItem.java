package com.seggellion.britannia_mod.baking;

import java.util.List;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

public final class FlourBagItem extends Item {
    private final Grain grain;
    private final boolean acceptsLegacy;

    public FlourBagItem(Properties properties, Grain grain, boolean acceptsLegacy) {
        super(properties.component(DataComponents.CUSTOM_DATA, BakingState.fullBagData(grain)));
        this.grain = grain; this.acceptsLegacy = acceptsLegacy;
    }
    public Grain grain() { return grain; }
    public boolean acceptsLegacy() { return acceptsLegacy; }

    @Override public int getMaxStackSize(ItemStack stack) {
        return BakingState.read(stack).filter(s -> s.portions() == BakingState.BAG_PORTIONS && !s.opened()).isPresent()
                ? stack.getOrDefault(DataComponents.MAX_STACK_SIZE, 64) : 1;
    }

    @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        super.appendHoverText(stack, context, lines, flag);
        var state = BakingState.read(stack);
        lines.add(state.isPresent() ? Component.translatable("tooltip.britannia_mod.flour_portions", state.orElseThrow().portions(), BakingState.BAG_PORTIONS)
                : Component.translatable("tooltip.britannia_mod.baking_invalid"));
        lines.add(Component.translatable("tooltip.britannia_mod.flour_scoop"));
        lines.add(Component.translatable("tooltip.britannia_mod.flour_grain",Component.translatable("grain.britannia_mod."+grain.id())));
        state.ifPresent(s -> lines.add(Component.translatable(s.opened()
                ? "tooltip.britannia_mod.flour_opened" : "tooltip.britannia_mod.flour_closed")));
        lines.add(Component.translatable("tooltip.britannia_mod.flour_world_controls"));
    }
}
