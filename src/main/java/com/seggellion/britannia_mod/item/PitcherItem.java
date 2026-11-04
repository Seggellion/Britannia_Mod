package com.seggellion.britannia_mod.item;

import com.seggellion.britannia_mod.baking.WaterPortions;
import java.util.List;
import java.util.OptionalInt;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;

/** Placeable empty pitcher that can carry water in its item data. */
public class PitcherItem extends BlockItem {
    public PitcherItem(Block block, Properties properties) {
        super(block, properties);
    }

    public boolean fillWithWater(ItemStack stack) { return WaterPortions.refill(stack); }

    public OptionalInt waterUnits(ItemStack stack) { return WaterPortions.read(stack); }
    public boolean isFilled(ItemStack stack) { return waterUnits(stack).orElse(0) > 0; }
    public boolean isEmptyPitcher(ItemStack stack) { return waterUnits(stack).orElse(-1) == 0; }

    @Override public InteractionResult place(BlockPlaceContext context) {
        // The old pitcher block has no payload storage. Never lose half/full water to placement.
        if (!isEmptyPitcher(context.getItemInHand())) {
            if (context.getPlayer() != null) context.getPlayer().displayClientMessage(
                    Component.translatable("message.britannia_mod.pitcher_placement_water"), true);
            return InteractionResult.FAIL;
        }
        return super.place(context);
    }

    @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        super.appendHoverText(stack, context, lines, flag);
        var units = waterUnits(stack);
        lines.add(units.isPresent() ? Component.translatable("tooltip.britannia_mod.water_portions", units.getAsInt(), 2)
                : Component.translatable("tooltip.britannia_mod.baking_invalid"));
    }
}
