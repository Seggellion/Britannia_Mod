package com.seggellion.britannia_mod.appliance;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.HitResult;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;

public final class ApplianceEvents {
    /** Adventure clients skip ItemStack.useOn before Item.useOn. Send only the intent at the
     * native gesture boundary; the server still validates ray/hand/rights and owns every write. */
    @SubscribeEvent(priority=EventPriority.HIGH)
    public void clientDeed(PlayerInteractEvent.RightClickBlock event){
        if(!event.getLevel().isClientSide||!(event.getEntity().getItemInHand(event.getHand()).getItem() instanceof ApplianceDeedItem))return;
        boolean valid=!event.getEntity().isSpectator()&&event.getHand()==InteractionHand.MAIN_HAND&&event.getFace()==net.minecraft.core.Direction.UP;
        event.setCanceled(true);event.setCancellationResult(valid?InteractionResult.CONSUME:InteractionResult.FAIL);
        if(valid)net.neoforged.neoforge.network.PacketDistributor.sendToServer(new AppliancePlacePayload(event.getPos()));
    }
    public static final TagKey<Item> TINDER_WOOD=TagKey.create(Registries.ITEM,ResourceLocation.fromNamespaceAndPath("britannia_mod","tinder_wood"));
    static boolean isFuel(ItemStack stack) {
        return stack.is(ApplianceRegistry.TINDER.get())
                || stack.is(com.seggellion.britannia_mod.palm.PalmBlocks.PALM_WOOD_LOG.get());
    }
    public static boolean eligibleWood(ItemStack wood){
        if(!wood.is(TINDER_WOOD))return false;
        if(wood.getItem() instanceof com.seggellion.britannia_mod.item.WeightedWoodItem weighted){
            var type=com.seggellion.britannia_mod.item.WeightedWoodType.byId(weighted.getWoodType(wood));
            return type.isPresent()&&type.get()!=com.seggellion.britannia_mod.item.WeightedWoodType.CRIMSON&&type.get()!=com.seggellion.britannia_mod.item.WeightedWoodType.WARPED;
        }
        return true;
    }
    /** Control gestures own their native event, including sneak-use and refused ignition.
     * Returning ItemInteractionResult.FAIL alone would fall through to vanilla flint-and-steel. */
    @SubscribeEvent(priority=EventPriority.HIGH)
    public void controls(PlayerInteractEvent.RightClickBlock event){
        var state=event.getLevel().getBlockState(event.getPos());
        if(!(state.getBlock() instanceof AppliancePartBlock||state.getBlock() instanceof ApplianceChimneyBlock||state.getBlock() instanceof ApplianceFragmentBlock))return;
        Player player=event.getEntity();ItemStack held=player.getItemInHand(event.getHand());
        boolean control=held.getItem() instanceof AxeItem||isFuel(held)||held.is(net.minecraft.world.item.Items.FLINT_AND_STEEL);
        boolean empty=event.getHand()==InteractionHand.MAIN_HAND&&held.isEmpty()&&player.isShiftKeyDown();
        if(!control&&!empty)return;
        event.setCanceled(true);
        event.setCancellationResult(empty?ApplianceInteraction.empty(event.getLevel(),event.getPos(),player)
                :ApplianceInteraction.use(event.getLevel(),event.getPos(),player,event.getHand(),held).result());
    }
    @SubscribeEvent(priority=EventPriority.HIGH)
    public void tinder(PlayerInteractEvent.RightClickItem event){
        Player p=event.getEntity();
        if(p.isSpectator()||!(p.getMainHandItem().getItem() instanceof AxeItem)||!eligibleWood(p.getOffhandItem())
                ||p.pick(p.blockInteractionRange(),1,false).getType()!=HitResult.Type.MISS)return;
        event.setCanceled(true);event.setCancellationResult(InteractionResult.SUCCESS);
        if(event.getHand()!=InteractionHand.MAIN_HAND||!(p instanceof ServerPlayer server))return;
        if(!ApplianceService.give(server,new ItemStack(ApplianceRegistry.TINDER.get()))){
            ApplianceService.tell(server,"Kindling delivery is blocked; wood and axe were preserved.");return;
        }
        // Native RightClickItem is air-use; the ray guard also protects falling-through block use.
        if(!p.hasInfiniteMaterials())p.getOffhandItem().shrink(1);
        p.getMainHandItem().hurtAndBreak(1,server,Player.getSlotForHand(InteractionHand.MAIN_HAND));
    }
    @SubscribeEvent(priority=EventPriority.LOWEST)
    public void placed(BlockEvent.EntityPlaceEvent event){
        if(event.getLevel() instanceof ServerLevel level){
            if(event instanceof BlockEvent.EntityMultiPlaceEvent multi)multi.getReplacedBlockSnapshots().forEach(s->ApplianceService.dirtyNear(level,s.getPos()));
            else ApplianceService.dirtyNear(level,event.getPos());
        }
    }
    /** Native placement cancellation rolls back state/BE and preserves the held stack.
     * Checking only the target air cell misses roof geometry hosted on its support. */
    @SubscribeEvent(priority=EventPriority.HIGHEST)
    public void contentFit(BlockEvent.EntityPlaceEvent event){
        if(!(event.getLevel() instanceof ServerLevel level))return;
        var positions=new java.util.ArrayList<net.minecraft.core.BlockPos>();
        if(event instanceof BlockEvent.EntityMultiPlaceEvent multi)
            multi.getReplacedBlockSnapshots().forEach(s->positions.add(s.getPos()));
        else positions.add(event.getPos());
        for(var pos:positions){
            var e=ApplianceStructures.get(level).at(pos.below());
            if(e==null||e.geometryVersion<7||e.variant.kind()!=ApplianceKind.OVEN
                    ||!(pos.equals(ApplianceCorrectedGeometry.cavity(e.root,e.facing,e.geometryVersion))
                    ||pos.equals(ApplianceCorrectedGeometry.access(e.root,e.facing,e.geometryVersion))))continue;
            var state=level.getBlockState(pos);
            var prospective=net.minecraft.world.phys.shapes.Shapes.or(state.getShape(level,pos),state.getCollisionShape(level,pos));
            if(!ApplianceContentFit.fits(prospective,pos.subtract(e.root),e.facing,e.geometryVersion)){
                event.setCanceled(true);
                if(event.getEntity() instanceof ServerPlayer player)ApplianceService.tell(player,"This block is too large for the low oven vault.");
                return;
            }
        }
    }
    @SubscribeEvent(priority=EventPriority.LOWEST)
    public void breaking(BlockEvent.BreakEvent event){if(event.getLevel() instanceof ServerLevel l)ApplianceService.dirtyNear(l,event.getPos());}
    @SubscribeEvent
    public void neighbor(BlockEvent.NeighborNotifyEvent event){if(event.getLevel() instanceof ServerLevel l)ApplianceService.dirtyNear(l,event.getPos());}
    @SubscribeEvent
    public void unloaded(ChunkEvent.Unload event){
        if(event.getLevel() instanceof ServerLevel level)for(var e:ApplianceStructures.get(level).all())
            if(ApplianceStructures.allPositions(e).stream().anyMatch(p->(p.getX()>>4)==event.getChunk().getPos().x&&(p.getZ()>>4)==event.getChunk().getPos().z)){
                e.dirty=true;
                // Never call Level.getBlockState/getBlockEntity or publish block updates here:
                // during unload those APIs can re-ticket the draining chunk indefinitely.
                var rootChunk=event.getChunk().getPos().equals(new net.minecraft.world.level.ChunkPos(e.root))
                        ?event.getChunk() instanceof net.minecraft.world.level.chunk.LevelChunk chunk?chunk:null
                        :level.getChunkSource().getChunkNow(e.root.getX()>>4,e.root.getZ()>>4);
                if(rootChunk!=null && rootChunk.getBlockEntities().get(e.root) instanceof ApplianceBlockEntity root && e.id.equals(root.installationId)) {
                    root.fuel.extinguish();rootChunk.setUnsaved(true);
                }
                ApplianceRecovery.deferExtinguish(level,e.id);
            }
    }

    @SubscribeEvent public void loaded(ChunkEvent.Load event) {
        if(event.getLevel() instanceof ServerLevel level)for(var e:ApplianceStructures.get(level).all())
            if(e.cells.keySet().stream().anyMatch(p->(p.getX()>>4)==event.getChunk().getPos().x&&(p.getZ()>>4)==event.getChunk().getPos().z))ApplianceRecovery.schedule(level,e.id);
    }
    @SubscribeEvent public void reconcile(net.neoforged.neoforge.event.tick.LevelTickEvent.Post event) {
        if(event.getLevel() instanceof ServerLevel level)ApplianceRecovery.get(level).tick(level);
    }

}
