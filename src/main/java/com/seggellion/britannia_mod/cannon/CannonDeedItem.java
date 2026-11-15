package com.seggellion.britannia_mod.cannon;
import com.seggellion.britannia_mod.item.BlacksmithEquipmentItem;
import com.seggellion.britannia_mod.skill.crafting.CraftableDef;
import net.minecraft.core.Direction;
import net.minecraft.world.*;
import net.minecraft.world.item.context.UseOnContext;
import net.neoforged.neoforge.network.PacketDistributor;

/** Keeps C02's existing item ID, crafting metadata and tooltip; use is server intent only. */
public final class CannonDeedItem extends BlacksmithEquipmentItem {
    public CannonDeedItem(CraftableDef def,Properties properties){super(def,properties);}
    @Override public InteractionResult useOn(UseOnContext c){
        if(c.getHand()!=InteractionHand.MAIN_HAND||c.getClickedFace()!=Direction.UP)return InteractionResult.FAIL;
        if(c.getLevel().isClientSide)PacketDistributor.sendToServer(new CannonPlacePayload(c.getClickedPos()));return InteractionResult.CONSUME;
    }
}
