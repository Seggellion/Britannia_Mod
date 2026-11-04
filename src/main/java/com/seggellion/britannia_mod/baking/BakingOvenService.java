package com.seggellion.britannia_mod.baking;

import com.seggellion.britannia_mod.appliance.*;
import com.seggellion.britannia_mod.registry.ItemRegistry;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.BlockSnapshot;
import net.neoforged.neoforge.event.level.BlockEvent;

public final class BakingOvenService {
    private BakingOvenService() {}
    private static void tell(ServerPlayer player,String key) {player.displayClientMessage(Component.translatable("message.britannia_mod.baking_"+key),true);}
    private static boolean physical(ServerPlayer player,BlockHitResult hit) {
        return player.isAlive() && !player.isSpectator() && player.canInteractWithBlock(hit.getBlockPos(),0)
            && player.pick(player.blockInteractionRange(),1,false) instanceof BlockHitResult actual
            && actual.getBlockPos().equals(hit.getBlockPos()) && actual.getLocation().distanceToSqr(hit.getLocation())<.25;
    }
    public static boolean use(ServerPlayer player,ApplianceStructures.Installation e,BlockHitResult hit) {
        var level=player.serverLevel();
        var cavity=ApplianceCorrectedGeometry.cavity(e.root,e.facing,e.geometryVersion);
        var access=ApplianceCorrectedGeometry.access(e.root,e.facing,e.geometryVersion);
        if(!player.getMainHandItem().isEmpty()) {
            for(var pos:List.of(cavity,access))if(!ApplianceService.available(level,pos) || !level.getBlockState(pos).isAir() || level.getBlockEntity(pos)!=null) {tell(player,"occupied");return false;}
            return insert(player,cavity,hit);
        }
        if(ApplianceService.available(level,cavity) && level.getBlockEntity(cavity) instanceof BakingContentBlockEntity food)return extract(player,food,hit);
        for(var pos:List.of(cavity,access))if(ApplianceService.available(level,pos)
                && level.getBlockEntity(pos) instanceof com.seggellion.britannia_mod.grabbyhands.blockentity.GrabbyPlacedItemBlockEntity host
                && host.grabbyState().grabbyManaged() && !host.grabbyPayload().isEmpty()) {
            if(!physical(player,hit) || BakingOvenTarget.resolve(level,hit)!=e || !ApplianceService.canOperate(level,player,e)
                    || !ApplianceService.authorizedEnvelope(level,player,e)) {tell(player,"unavailable");return false;}
            var paid=host.grabbyPayload().copy();
            var plan=BakingInventoryPlan.plan(BakingInventoryPlan.snapshot(player),player.getInventory().selected,player.getMainHandItem(),player.getOffhandItem(),List.of(paid));
            if(plan.isEmpty() || !plan.get().apply(player,()->{
                if(level.getBlockEntity(pos)!=host || !host.grabbyState().grabbyManaged() || !ItemStack.matches(host.grabbyPayload(),paid))return false;
                host.detachGrabbyPayload();return true;
            })) {tell(player,"inventory");return false;}
            level.setBlock(pos,Blocks.AIR.defaultBlockState(),Block.UPDATE_ALL);tell(player,"extracted");return true;
        }
        tell(player,"unavailable");return false;
    }
    public static boolean insert(ServerPlayer player,BlockPos cavity,BlockHitResult hit) {
        var level=player.serverLevel();var e=ApplianceStructures.get(level).ovenAtCavity(cavity);
        if(e==null || !physical(player,hit) || BakingOvenTarget.resolve(level,hit)!=e
                || !player.canInteractWithBlock(cavity,0) || !ApplianceService.canOperate(level,player,e)
                || !ApplianceService.authorizedEnvelope(level,player,e) || !ApplianceService.matchesAll(level,e)) {tell(player,"unavailable");return false;}
        if(!ApplianceService.available(level,cavity) || !level.getBlockState(cavity).isAir() || level.getBlockEntity(cavity)!=null) {tell(player,"occupied");return false;}
        if(!ApplianceContentFit.fits(BakingContentBlock.SHAPE,cavity.subtract(e.root),e.facing,e.geometryVersion)) {tell(player,"unavailable");return false;}
        var input=new OvenRecipeInput(player.getMainHandItem(),level.getServer().overworld().getGameTime());
        var recipe=level.getRecipeManager().getRecipeFor(BakingRegistry.RECIPE_TYPE.get(),input,level);
        if(recipe.isEmpty()) {tell(player,"not_ready");return false;}
        var paid=recipe.get().value().assemble(input,level.registryAccess());if(!BakingContentBlockEntity.valid(paid)) return false;
        var main=player.getMainHandItem().copy();main.shrink(1);
        var plan=BakingInventoryPlan.plan(BakingInventoryPlan.snapshot(player),player.getInventory().selected,main,player.getOffhandItem(),List.of());
        if(plan.isEmpty()) return false;
        var old=level.getBlockState(cavity);var snapshot=BlockSnapshot.create(level.dimension(),level,cavity);
        if(!level.setBlock(cavity,BakingRegistry.CONTENT.get().defaultBlockState().setValue(BakingContentBlock.FACING,e.facing),Block.UPDATE_ALL)
                || !(level.getBlockEntity(cavity) instanceof BakingContentBlockEntity food)) return false;
        var veto=new BlockEvent.EntityPlaceEvent(snapshot,level.getBlockState(hit.getBlockPos()),player);NeoForge.EVENT_BUS.post(veto);
        boolean committed=!veto.isCanceled() && level.getBlockEntity(cavity)==food && ApplianceService.canOperate(level,player,e)
                && ApplianceService.authorizedEnvelope(level,player,e) && ApplianceService.matchesAll(level,e)
                && plan.get().apply(player,()->food.initialize(e.id,player.getUUID(),paid));
        if(!committed) {
            if(level.getBlockEntity(cavity)==food && !food.hasPaidPayload()) level.setBlock(cavity,old,Block.UPDATE_ALL);
            tell(player,"unavailable");return false;
        }
        level.scheduleTick(cavity,BakingRegistry.CONTENT.get(),1);tell(player,"inserted");return true;
    }
    public static boolean extract(ServerPlayer player,BakingContentBlockEntity food,BlockHitResult hit) {
        var level=player.serverLevel();var e=ApplianceStructures.get(level).ovenAtCavity(food.getBlockPos());
        if(!player.getMainHandItem().isEmpty() || !physical(player,hit) || BakingOvenTarget.resolve(level,hit)!=e
                || !food.hasPaidPayload() || e==null || !e.id.equals(food.oven) || !ApplianceService.canOperate(level,player,e)
                || !ApplianceService.authorizedEnvelope(level,player,e)) {tell(player,"unavailable");return false;}
        settle(food);var paid=food.payload();var outputs=outputs(paid);
        var plan=BakingInventoryPlan.plan(BakingInventoryPlan.snapshot(player),player.getInventory().selected,player.getMainHandItem(),player.getOffhandItem(),outputs);
        if(plan.isEmpty() || !plan.get().apply(player,()->food.claim(paid))) {tell(player,"inventory");return false;}
        level.setBlock(food.getBlockPos(),Blocks.AIR.defaultBlockState(),Block.UPDATE_ALL);tell(player,"extracted");return true;
    }
    public static List<ItemStack> outputs(ItemStack paid) {
        var s=BakingState.read(paid).orElseThrow();
        if(s.kind()==BakingState.Kind.BARLEY_BOWL && s.heatedTicks()==1200) {
            var malt=new ItemStack(ItemRegistry.MALTED_BARLEY.get());BakingHandRecipes.copyProvenance(paid,malt);
            var tag=malt.getOrDefault(net.minecraft.core.component.DataComponents.CUSTOM_DATA,net.minecraft.world.item.component.CustomData.EMPTY).copyTag();
            tag.remove(BakingState.KEY);malt.set(net.minecraft.core.component.DataComponents.CUSTOM_DATA,net.minecraft.world.item.component.CustomData.of(tag));
            return List.of(malt,new ItemStack(ItemRegistry.EMPTY_BOWL.get()));
        }
        return List.of(paid.copy());
    }
    public static void settle(BakingContentBlockEntity food) {
        if(!(food.getLevel() instanceof ServerLevel level) || !food.hasPaidPayload() || food.lastHeatTick==level.getGameTime()) return;
        food.lastHeatTick=level.getGameTime();var e=ApplianceStructures.get(level).ovenAtCavity(food.getBlockPos());
        if(e==null || !e.id.equals(food.oven) || e.status!=ApplianceStructures.Status.COMMITTED || e.dirty || ApplianceStructures.get(level).quarantined()) return;
        var root=ApplianceService.controller(level,e);
        if(root!=null && e.id.equals(root.installationId) && !root.invalidFuel && root.effectsBurning() && root.heatOutput01()>0) food.heatOne();
    }
    public static void work(BakingContentBlockEntity food) {
        if(!(food.getLevel() instanceof ServerLevel level) || !food.hasPaidPayload()) return;
        var e=ApplianceStructures.get(level).ovenAtCavity(food.getBlockPos());
        if(e==null || !e.id.equals(food.oven) || e.status==ApplianceStructures.Status.DAMAGED || e.status==ApplianceStructures.Status.REMOVING) {
            refund(food);if(!food.hasPaidPayload()) level.setBlock(food.getBlockPos(),Blocks.AIR.defaultBlockState(),Block.UPDATE_ALL);return;
        }
        settle(food);var s=BakingState.read(food.payload()).orElseThrow();int max=s.kind()==BakingState.Kind.LOAF?4200:1200;
        var root=ApplianceService.controller(level,e);
        if(s.heatedTicks()<max && !e.dirty && root!=null && root.effectsBurning() && root.heatOutput01()>0) level.scheduleTick(food.getBlockPos(),BakingRegistry.CONTENT.get(),1);
        // Cold/complete content is unscheduled. Existing ignition/load notifications wake it.
    }
    public static void wake(ServerLevel level,ApplianceStructures.Installation e) {
        if(e.variant.kind()!=ApplianceKind.OVEN) return;var pos=ApplianceCorrectedGeometry.cavity(e.root,e.facing,e.geometryVersion);
        if(ApplianceService.available(level,pos) && level.getBlockEntity(pos) instanceof BakingContentBlockEntity) level.scheduleTick(pos,BakingRegistry.CONTENT.get(),1);
    }
    public static boolean recoverInstallation(BakingContentBlockEntity food,java.util.UUID oven) {
        if(!oven.equals(food.oven) || !food.hasPaidPayload())return false;
        refund(food);
        if(food.hasPaidPayload())return false;
        if(food.getLevel() instanceof ServerLevel level && level.getBlockEntity(food.getBlockPos())==food)level.setBlock(food.getBlockPos(),Blocks.AIR.defaultBlockState(),Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE|Block.UPDATE_SUPPRESS_DROPS);
        return true;
    }
    public static void refund(BakingContentBlockEntity food) {
        if(!(food.getLevel() instanceof ServerLevel level) || !food.hasPaidPayload()) return;
        settle(food);var paid=food.payload();
        var recovery=BakingRecovery.get(level);
        if(recovery.enqueue(food.id,food.getBlockPos(),food.owner,outputs(paid)) && food.claim(paid)) recovery.deliverLoaded(level);
    }
}
