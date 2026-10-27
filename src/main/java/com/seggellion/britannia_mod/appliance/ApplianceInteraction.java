package com.seggellion.britannia_mod.appliance;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;

/** Controls apply only to actual member blocks, never to genuine oven content/access cells. */
public final class ApplianceInteraction {
    private ApplianceInteraction() {}
    public static ItemInteractionResult use(Level level,BlockPos pos,Player actor,InteractionHand hand,ItemStack held){
        boolean axe=held.getItem() instanceof AxeItem;
        boolean tinder=held.is(ApplianceRegistry.TINDER.get()),flint=held.is(Items.FLINT_AND_STEEL);
        if(!axe&&!tinder&&!flint)return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if(hand!=InteractionHand.MAIN_HAND)return ItemInteractionResult.SUCCESS;
        if(level.isClientSide)return ItemInteractionResult.SUCCESS;
        if(!(actor instanceof ServerPlayer player)||!(level instanceof ServerLevel server)||!player.canInteractWithBlock(pos,0))return ItemInteractionResult.FAIL;
        ApplianceStructures.Installation e=ApplianceStructures.get(server).at(pos);
        if(e==null||!ApplianceService.canOperate(server,player,e)){ApplianceService.tell(player,"Only the house owner or current admin creator may use this.");return ItemInteractionResult.FAIL;}
        if(axe)return ApplianceConfirmation.request(server,player,pos)?ItemInteractionResult.SUCCESS:ItemInteractionResult.FAIL;
        if(!(server.getBlockEntity(e.root) instanceof ApplianceBlockEntity root)||root.invalidFuel)return ItemInteractionResult.FAIL;
        if(root.fuel.pendingTinder()>0)ApplianceService.tell(player,root.fuel.pendingTinder()+" excess legacy tinder are saved. Shift-use empty-handed to extinguish and claim them, or reclaim them on removal.");
        if(tinder){
            if(!root.fuel.addTinder()){ApplianceService.tell(player,"Not enough room for a whole two-minute tinder ("+ApplianceFuel.TICKS_PER_TINDER+" ticks): "+root.fuel.remainingActiveTicks()+" of "+ApplianceFuel.MAX_ACTIVE_TICKS+" active ticks remain. Held tinder preserved.");return ItemInteractionResult.FAIL;}
            if(!player.hasInfiniteMaterials())held.shrink(1);
        }else{
            if(!ApplianceService.validateWithBudget(server,e)){
                root.fuel.extinguish();root.synchronize();ApplianceService.refresh(server,e,false);
                ApplianceService.tell(player,"The flue is obstructed, unloaded or awaiting validation; fuel is preserved.");return ItemInteractionResult.FAIL;
            }
            if(!root.fuel.ignite()){ApplianceService.tell(player,root.fuel.hasWood()?"The fire is already lit.":"Add tinder before lighting the fire.");return ItemInteractionResult.FAIL;}
            held.hurtAndBreak(1,player,Player.getSlotForHand(hand));
            server.playSound(null,pos,SoundEvents.FLINTANDSTEEL_USE,SoundSource.BLOCKS,1,1);
        }
        root.synchronize();ApplianceService.refresh(server,e,root.fuel.ignited());player.containerMenu.broadcastChanges();
        return ItemInteractionResult.SUCCESS;
    }
    public static InteractionResult empty(Level level,BlockPos pos,Player actor){
        if(!actor.isShiftKeyDown()||!actor.getMainHandItem().isEmpty())return InteractionResult.PASS;
        if(level.isClientSide)return InteractionResult.SUCCESS;
        if(actor instanceof ServerPlayer player&&level instanceof ServerLevel server){
            ApplianceStructures.Installation e=ApplianceStructures.get(server).at(pos);
            if(e!=null&&ApplianceService.canOperate(server,player,e)&&server.getBlockEntity(e.root) instanceof ApplianceBlockEntity root){
                root.fuel.extinguish();
                if(root.fuel.pendingTinder()>0)ApplianceService.claimPending(server,player,e,root);
                root.synchronize();ApplianceService.refresh(server,e,false);return InteractionResult.CONSUME;
            }
        }
        return InteractionResult.FAIL;
    }
}
