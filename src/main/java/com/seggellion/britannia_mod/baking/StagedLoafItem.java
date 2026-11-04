package com.seggellion.britannia_mod.baking;

import com.seggellion.britannia_mod.item.WeightedCookedFoodItem;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/** Same existing grain-food values; only the three paid baked stages may be eaten. */
public final class StagedLoafItem extends WeightedCookedFoodItem implements BakingPortionIdentity {
    public StagedLoafItem(Properties properties) {super(properties.stacksTo(1),"grain",GRAIN_MULTIPLIER);}
    @Override public BakingState.Kind kind() {return BakingState.Kind.LOAF;}
    @Override public InteractionResultHolder<ItemStack> use(Level level,Player player,InteractionHand hand) {
        var held=player.getItemInHand(hand);
        if(BakingState.read(held).map(BakingState::edible).orElse(false)) return super.use(level,player,hand);
        if(!level.isClientSide) player.displayClientMessage(Component.translatable("message.britannia_mod.loaf_inedible"),true);
        return InteractionResultHolder.fail(held);
    }
    @Override public ItemStack finishUsingItem(ItemStack stack,Level level,LivingEntity actor) {
        return BakingState.read(stack).map(BakingState::edible).orElse(false)?super.finishUsingItem(stack,level,actor):stack;
    }
    @Override public void appendHoverText(ItemStack stack,TooltipContext context,List<Component> lines,TooltipFlag flag) {
        super.appendHoverText(stack,context,lines,flag);BakingPortionItem.describe(stack,context,lines);
        BakingState.read(stack).ifPresent(s->{
            lines.add(Component.translatable("tooltip.britannia_mod.loaf_stage",Component.translatable("bread_stage.britannia_mod."+s.breadStage()),s.heatedTicks()));
            if(!s.edible()) lines.add(Component.translatable("message.britannia_mod.loaf_inedible"));
        });
    }
}
