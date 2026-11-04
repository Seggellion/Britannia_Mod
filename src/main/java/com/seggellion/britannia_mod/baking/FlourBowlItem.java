package com.seggellion.britannia_mod.baking;

import com.seggellion.britannia_mod.bowlpreparation.FilledPreparationBowlItem;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

public final class FlourBowlItem extends FilledPreparationBowlItem {
    public FlourBowlItem(Properties properties) { super(properties.stacksTo(1), Contents.FLOUR); }

    @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        super.appendHoverText(stack, context, lines, flag);
        BakingPortionItem.describe(stack, context, lines);
        lines.add(Component.translatable("tooltip.britannia_mod.dough_hands"));
    }
}
