package com.seggellion.britannia_mod.baking;

import com.seggellion.britannia_mod.bowlpreparation.FilledPreparationBowlItem;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/** The original water bowl stays with its paid barley through rest, drying and discard. */
public final class SoakingBarleyBowlItem extends FilledPreparationBowlItem implements BakingPortionIdentity {
    public SoakingBarleyBowlItem(Properties properties) {super(properties.stacksTo(1),Contents.BARLEY);}
    @Override public BakingState.Kind kind() {return BakingState.Kind.BARLEY_BOWL;}
    @Override public void appendHoverText(ItemStack stack,TooltipContext context,List<Component> lines,TooltipFlag flag) {
        super.appendHoverText(stack,context,lines,flag);BakingPortionItem.describe(stack,context,lines);
        BakingState.read(stack).ifPresent(s->lines.add(Component.translatable("tooltip.britannia_mod.barley_drying",s.heatedTicks(),BakingState.DRY_TICKS)));
    }
}
