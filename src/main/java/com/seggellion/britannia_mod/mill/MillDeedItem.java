package com.seggellion.britannia_mod.mill;

import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;
import net.neoforged.neoforge.network.PacketDistributor;

/** Intent only; the server places the complete installation outside the Item.useOn snapshot. */
public final class MillDeedItem extends Item {
    public MillDeedItem() { super(new Properties().stacksTo(1)); }
    @Override public InteractionResult useOn(UseOnContext context) {
        if(context.getHand()!=InteractionHand.MAIN_HAND || context.getClickedFace()!=Direction.UP) return InteractionResult.FAIL;
        if(context.getLevel().isClientSide) PacketDistributor.sendToServer(new MillPlacePayload(context.getClickedPos()));
        return InteractionResult.CONSUME;
    }
}
