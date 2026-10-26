package com.seggellion.britannia_mod.appliance;

import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.neoforged.neoforge.network.PacketDistributor;

/** Sends intent only; block/index/item mutation happens beyond CommonHooks' useOn snapshot scope. */
public final class ApplianceDeedItem extends Item {
    public final ApplianceVariant variant;
    public ApplianceDeedItem(ApplianceVariant variant) {super(new Properties().stacksTo(1));this.variant=variant;}
    @Override public InteractionResult useOn(UseOnContext c) {
        if(c.getHand()!=InteractionHand.MAIN_HAND||c.getClickedFace()!=Direction.UP)return InteractionResult.FAIL;
        if(c.getLevel().isClientSide)PacketDistributor.sendToServer(new AppliancePlacePayload(c.getClickedPos()));
        return InteractionResult.CONSUME;
    }
}
