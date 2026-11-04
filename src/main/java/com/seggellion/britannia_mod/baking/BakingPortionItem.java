package com.seggellion.britannia_mod.baking;

import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/** Timed ingredients are individually paid, independently timed, non-stackable portions. */
public class BakingPortionItem extends Item implements BakingPortionIdentity {
    private final BakingState.Kind kind;
    public BakingPortionItem(Properties properties, BakingState.Kind kind) {
        super(properties.stacksTo(1)); this.kind = kind;
    }
    public BakingState.Kind kind() { return kind; }

    @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        super.appendHoverText(stack, context, lines, flag); describe(stack, context, lines);
    }

    static void describe(ItemStack stack, TooltipContext context, List<Component> lines) {
        var state = BakingState.read(stack);
        if (state.isEmpty()) { lines.add(Component.translatable("tooltip.britannia_mod.baking_invalid")); return; }
        var value = state.orElseThrow();
        lines.add(Component.translatable("tooltip.britannia_mod.baking_grain", Component.translatable("grain.britannia_mod." + value.grain().id())));
        if ((value.kind() == BakingState.Kind.DOUGH || value.kind() == BakingState.Kind.BARLEY_BOWL) && context.level() != null) {
            long now = context.level().getServer() != null ? context.level().getServer().overworld().getGameTime() : context.level().getGameTime();
            lines.add(value.ready(now) ? Component.translatable("tooltip.britannia_mod.rest_ready")
                    : Component.translatable("tooltip.britannia_mod.rest_remaining", (Math.max(0, value.restUntil()-now)+19)/20));
        }
    }
}
