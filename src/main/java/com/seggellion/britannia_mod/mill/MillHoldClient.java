package com.seggellion.britannia_mod.mill;

import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** Empty-hand use has no vanilla continuous-use state. Physical release always rearms this latch. */
@EventBusSubscriber(modid="britannia_mod",value=Dist.CLIENT)
public final class MillHoldClient {
    private static boolean latched;private static MillHoldPayload active;private static int sequence,slot;
    private static ItemStack offhand=ItemStack.EMPTY;
    private static net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dimension;
    private MillHoldClient(){}
    /** Capture the edge as well as the tick snapshot: a lost/gained pair can occur between ticks. */
    public static void focusLost(){
        if(active==null)return;
        var mc=Minecraft.getInstance();
        if(mc.getConnection()!=null)PacketDistributor.sendToServer(new MillHoldPayload(active.root(),active.installation(),active.gesture(),sequence,MillHoldPayload.ABORT));
        active=null;latched=true;mc.options.keyUse.setDown(false);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new FocusLost());
    }
    public static final class FocusLost extends net.neoforged.bus.api.Event {}
    @SubscribeEvent(priority=EventPriority.HIGHEST)
    public static void use(InputEvent.InteractionKeyMappingTriggered event){
        var mc=Minecraft.getInstance();
        if(event.isUseItem()&&event.getHand()==InteractionHand.MAIN_HAND&&mc.hitResult instanceof BlockHitResult hit&&eligible(mc,hit)){
            event.setCanceled(true);event.setSwingHand(false);begin(hit);
        }
    }
    @SubscribeEvent(priority=EventPriority.HIGHEST)
    public static void blockUse(PlayerInteractEvent.RightClickBlock event){
        if(!event.getLevel().isClientSide||event.getHand()!=InteractionHand.MAIN_HAND)return;
        var mc=Minecraft.getInstance();
        if(eligible(mc,event.getHitVec())){event.setCanceled(true);event.setCancellationResult(net.minecraft.world.InteractionResult.CONSUME);begin(event.getHitVec());}
    }
    private static boolean eligible(Minecraft mc,BlockHitResult hit){return mc.player!=null&&mc.level!=null
            &&mc.player.getMainHandItem().isEmpty()&&hit.getType()==HitResult.Type.BLOCK
            &&mc.level.getBlockState(hit.getBlockPos()).getBlock() instanceof MillBlock;}
    private static BlockPos root(Minecraft mc,BlockHitResult hit){
        var state=mc.level.getBlockState(hit.getBlockPos());var local=MillGeometry.cell(BlockPos.ZERO,state.getValue(MillBlock.FACING),state.getValue(MillBlock.PART));
        return hit.getBlockPos().subtract(local);
    }
    private static void begin(BlockHitResult hit){
        var mc=Minecraft.getInstance();if(latched||mc.screen!=null||!mc.isWindowActive())return;latched=true;
        var pos=root(mc,hit);
        if(!(mc.level.getBlockEntity(pos) instanceof MillBlockEntity be)||be.visibleInstallation()==null)return;
        boolean lever=MillGeometry.LEVER.contains(MillGeometry.inverse(pos,mc.level.getBlockState(pos).getValue(MillBlock.FACING),hit.getLocation()));
        var request=new MillHoldPayload(pos,be.visibleInstallation(),UUID.randomUUID(),0,lever?MillHoldPayload.LEVER:MillHoldPayload.START);
        PacketDistributor.sendToServer(request);
        if(!lever){active=request;sequence=0;slot=mc.player.getInventory().selected;offhand=mc.player.getOffhandItem().copy();dimension=mc.level.dimension();}
    }
    @SubscribeEvent public static void tick(ClientTickEvent.Post event){
        var mc=Minecraft.getInstance();boolean down=mc.options.keyUse.isDown();
        if(active!=null){
            boolean valid=mc.player!=null&&mc.level!=null&&mc.getConnection()!=null&&mc.screen==null&&mc.isWindowActive()
                    &&dimension==mc.level.dimension()&&mc.player.isAlive()&&mc.player.getMainHandItem().isEmpty()
                    &&slot==mc.player.getInventory().selected&&ItemStack.matches(offhand,mc.player.getOffhandItem())
                    &&mc.level.getBlockState(active.root()).getBlock() instanceof MillBlock
                    &&mc.level.getBlockEntity(active.root()) instanceof MillBlockEntity controller
                    &&active.installation().equals(controller.visibleInstallation())
                    &&mc.hitResult instanceof BlockHitResult hit&&eligible(mc,hit)&&root(mc,hit).equals(active.root())
                    &&!MillGeometry.LEVER.contains(MillGeometry.inverse(active.root(),mc.level.getBlockState(active.root()).getValue(MillBlock.FACING),hit.getLocation()));
            if(!down||!valid){
                if(mc.getConnection()!=null)PacketDistributor.sendToServer(new MillHoldPayload(active.root(),active.installation(),active.gesture(),sequence,valid?MillHoldPayload.RELEASE:MillHoldPayload.ABORT));
                active=null;
            }else if(sequence<Integer.MAX_VALUE)PacketDistributor.sendToServer(new MillHoldPayload(active.root(),active.installation(),active.gesture(),++sequence,MillHoldPayload.PULSE));
        }
        if(!down){latched=false;active=null;}
    }
}
