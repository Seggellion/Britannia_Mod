package com.seggellion.britannia_mod.gametest;
import com.seggellion.britannia_mod.cannon.*;
import com.seggellion.britannia_mod.item.*;
import com.seggellion.britannia_mod.structure.*;
import java.util.*;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.world.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.network.registration.*;

/** Existing real-player/house fixtures, scoped to explicitly empty disposable remote cells. */
public final class CannonTestWorld implements AutoCloseable {
    public final ServerLevel level;
    public final BlockPos root,support;
    public final Direction facing;
    public ServerPlayer owner;
    public StructureRecord house;
    public final ItemStack paid;
    private final Map<BlockPos,BlockState> originals=new LinkedHashMap<>();
    private final List<ServerPlayer> guests=new ArrayList<>();
    public CannonTestWorld(ServerLevel l,BlockPos root,Direction facing,ServerPlayer owner,boolean owned){
        this.level=l;this.root=root;this.facing=facing;this.owner=owner;support=CannonGeometry.rearSupport(root,facing);
        for(int x=-1;x<=1;x++)for(int z=-1;z<=1;z++)l.getChunk((root.getX()>>4)+x,(root.getZ()>>4)+z);
        for(var p:CannonGeometry.notificationCells(root,facing)){check(l.getBlockState(p).isAir()&&l.getBlockEntity(p)==null,"Fixture requires fresh remote sky");originals.put(p,l.getBlockState(p));}
        if(owned)house=registerHouse(l,owner.getUUID(),UUID.randomUUID(),root);
        for(var p:CannonGeometry.supports(root,facing))l.setBlock(p,Blocks.STONE.defaultBlockState(),3);
        var stand=Vec3.atCenterOf(support).relative(facing.getOpposite(),2.5);var under=BlockPos.containing(stand.x,root.getY()-1,stand.z);
        originals.putIfAbsent(under,l.getBlockState(under));l.setBlock(under,Blocks.STONE.defaultBlockState(),3);
        paid=deed("C03 "+facing.getName());stand(owner);owner.setItemInHand(InteractionHand.MAIN_HAND,paid.copy());owner.getInventory().setChanged();owner.containerMenu.broadcastChanges();
    }
    public static StructureRecord registerHouse(ServerLevel l,UUID owner,UUID id,BlockPos root){
        var box=new AABB(root.getX()-8,root.getY()-2,root.getZ()-8,root.getX()+9,root.getY()+6,root.getZ()+9);
        var h=new StructureRecord(owner,box,box,id,"large","CANNON_C03_FIXTURE",null,0,l.dimension());StructureRegionManager.registerStructure(h);return h;
    }
    public static ItemStack deed(String name){var s=new ItemStack(CannonRegistry.deed());BlacksmithItemData.apply(s,UOMetalToolMaterial.IRON,2,"c03","C03", "cannon_deed");s.set(DataComponents.CUSTOM_NAME,Component.literal(name));return s;}
    public static void negotiate(ServerPlayer p){var id=CannonPromptPayload.TYPE_ID;var unload=CannonUnloadPromptPayload.TYPE_ID;var open=net.neoforged.neoforge.network.payload.AdvancedOpenScreenPayload.TYPE.id();var data=net.neoforged.neoforge.network.payload.AdvancedContainerSetDataPayload.TYPE.id();ChannelAttributes.setPayloadSetup(p.connection.getConnection(),new NetworkPayloadSetup(Map.of(ConnectionProtocol.PLAY,Map.of(id,new NetworkChannel(id,"1"),unload,new NetworkChannel(unload,"1"),open,new NetworkChannel(open,"1"),data,new NetworkChannel(data,"1")))));}
    public void stand(ServerPlayer p){var stand=Vec3.atCenterOf(support).relative(facing.getOpposite(),2.5);p.teleportTo(stand.x,root.getY(),stand.z);p.lookAt(EntityAnchorArgument.Anchor.EYES,Vec3.atCenterOf(support).add(0,.5,0));p.setOldPosAndRot();SurvivalZoneHandler.applyTo(p);}
    public CannonStructures.Installation install(){
        var before=owner.getMainHandItem().copy();
        owner.gameMode.useItemOn(owner,level,owner.getMainHandItem(),InteractionHand.MAIN_HAND,new BlockHitResult(Vec3.atCenterOf(support).add(0,.5,0),Direction.UP,support,false));
        check(CannonStructures.get(level).at(root)==null&&ItemStack.matches(before,owner.getMainHandItem()),"Native Item.useOn mutated before the outer-safe intent");
        check(CannonService.requestPlacement(owner,support),"Validated cannon placement refused");
        var e=CannonStructures.get(level).at(root);check(e!=null&&e.status==CannonStructures.Status.ACTIVE&&CannonService.matchesAll(level,e),"Placement did not commit complete members");return e;
    }
    public ServerPlayer guest(String name){var p=ManagedResourceTestPlayers.survival(level,name);negotiate(p);stand(p);guests.add(p);return p;}
    public void transfer(ServerPlayer p){var id=house.getHouseUuid();StructureRegionManager.unregisterStructure(house);house=registerHouse(level,p.getUUID(),id,root);}
    public void axe(ServerPlayer p){stand(p);p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(com.seggellion.britannia_mod.registry.ItemRegistry.TWO_HANDED_AXE.get()));p.getInventory().setChanged();}
    public static void check(boolean b,String s){if(!b)throw new net.minecraft.gametest.framework.GameTestAssertException(s);}
    public void detachOwner(){if(level.getServer().getPlayerList().getPlayer(owner.getUUID())==owner)level.getServer().getPlayerList().remove(owner);}
    @Override public void close(){
        var data=CannonStructures.get(level);for(var e:List.copyOf(data.all()))if(e.root.equals(root))data.remove(e);
        for(var entry:originals.entrySet())if(level.getChunkSource().getChunkNow(entry.getKey().getX()>>4,entry.getKey().getZ()>>4)!=null)level.setBlock(entry.getKey(),entry.getValue(),Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE|Block.UPDATE_SUPPRESS_DROPS);
        if(house!=null)StructureRegionManager.unregisterStructure(house);
        for(var p:guests)if(level.getServer().getPlayerList().getPlayer(p.getUUID())==p)level.getServer().getPlayerList().remove(p);detachOwner();
    }
}
