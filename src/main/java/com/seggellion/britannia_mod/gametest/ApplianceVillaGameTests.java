package com.seggellion.britannia_mod.gametest;

import com.seggellion.britannia_mod.appliance.*;
import com.seggellion.britannia_mod.structure.StructureRecord;
import com.seggellion.britannia_mod.structure.StructureRegionManager;
import com.seggellion.britannia_mod.structure.SurvivalZoneHandler;
import java.io.DataInputStream;
import java.util.LinkedHashMap;
import java.util.UUID;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtIo;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Real shipped-house geometry, not a fabricated column claiming to stand in for the villa. */
@GameTestHolder("britannia_appliances")
@PrefixGameTestTemplate(false)
public final class ApplianceVillaGameTests {
    private ApplianceVillaGameTests() {}

    @GameTest(template="appliance_empty", timeoutTicks=200, skyAccess=true)
    public static void shippedTwoStoryVillaUpperFloorFlatAndStraightRoofRestore(GameTestHelper helper) throws Exception {
        var level=helper.getLevel();BlockPos origin=new BlockPos(143008,100,143008);
        StructureTemplate villa=new StructureTemplate();
        var resource=level.getServer().getResourceManager().getResource(ResourceLocation.fromNamespaceAndPath("britannia_mod","structures/two_story_villa.nbt")).orElseThrow();
        try(var stream=new DataInputStream(resource.open())){
            villa.load(level.registryAccess().lookupOrThrow(Registries.BLOCK),NbtIo.read(stream));
        }
        check(villa.getSize().getX()==13&&villa.getSize().getY()==10&&villa.getSize().getZ()==13,"Shipped villa changed; reselect actual compatible locations");
        for(int cx=(origin.getX()-2)>>4;cx<=(origin.getX()+15)>>4;cx++)for(int cz=(origin.getZ()-2)>>4;cz<=(origin.getZ()+15)>>4;cz++)level.getChunk(cx,cz);
        var originals=new LinkedHashMap<BlockPos,BlockState>();
        for(BlockPos mutable:BlockPos.betweenClosed(origin.offset(-1,-1,-1),origin.offset(14,12,14))){
            BlockPos p=mutable.immutable();check(level.getBlockState(p).isAir()&&level.getBlockEntity(p)==null,"Villa fixture refuses occupied remote space");originals.put(p,level.getBlockState(p));
        }
        ServerPlayer owner=ManagedResourceTestPlayers.survival(level,"appliance-villa");owner.setGameMode(GameType.ADVENTURE);
        var bounds=new AABB(Vec3.atLowerCornerOf(origin),Vec3.atLowerCornerOf(origin.offset(13,10,13)));
        var house=new StructureRecord(owner.getUUID(),bounds,bounds,UUID.randomUUID(),"large","TWO_STORY_VILLA",null,0,level.dimension());
        StructureRegionManager.registerStructure(house);
        try{
            check(villa.placeInWorld(level,origin,origin,new StructurePlaceSettings().setIgnoreEntities(true),level.getRandom(),Block.UPDATE_ALL),"Shipped villa placement failed");
            var before=new LinkedHashMap<BlockPos,BlockState>();for(BlockPos p:originals.keySet())before.put(p,level.getBlockState(p));
            for(int route=0;route<2;route++){
                // Four-block bodies fit selected upper-storey bays; low ground-floor ceilings do not.
                BlockPos root=origin.offset(9,4,route==0?8:9);Direction facing=Direction.NORTH;
                Vec3 front=Vec3.atCenterOf(root).relative(facing,1.75);owner.setPos(front.x,root.getY(),front.z);SurvivalZoneHandler.applyTo(owner);
                owner.lookAt(EntityAnchorArgument.Anchor.EYES,Vec3.atCenterOf(root.below()).relative(Direction.UP,.5));owner.setOldPosAndRot();
                var variant=route==0?ApplianceVariant.COBBLESTONE_FIREPLACE:ApplianceVariant.SANDSTONE_FIREPLACE;
                owner.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(ApplianceRegistry.DEEDS.get(variant).get()));
                var ray=owner.pick(owner.blockInteractionRange(),1,false);
                check(ApplianceService.requestPlacement(owner,root.below()),"Actual villa upper-storey route refused route="+route
                        +" ray="+ray.getType()+"/"+ray.getLocation()+(ray instanceof BlockHitResult hit?"/"+hit.getBlockPos()+"/"+hit.getDirection():"")
                        +" expected="+root.below()+" support="+level.getBlockState(root.below())+" eye="+owner.getEyePosition()+" facing="+owner.getDirection());
                var e=ApplianceStructures.get(level).at(root);check(e!=null&&e.terminal.getY()==origin.getY()+10,"Villa cap did not terminate beyond actual roof");
                BlockPos penetration=ApplianceGeometry.world(root,facing,new BlockPos(0,4,1));
                var expected=route==0?ApplianceChimneyBlock.Section.FLAT:ApplianceChimneyBlock.Section.SLOPE;
                check(level.getBlockState(penetration).getValue(ApplianceChimneyBlock.SECTION)==expected,"Actual villa roof was not replaced with correct transition");
                owner.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.IRON_AXE));
                owner.gameMode.useItemOn(owner,level,owner.getMainHandItem(),InteractionHand.MAIN_HAND,
                        new BlockHitResult(Vec3.atLowerCornerOf(root).add(.5,.125,.5).relative(facing,.5),facing,root,false));
                check(ApplianceStructures.get(level).byId(e.id)==null&&owner.getInventory().countItem(ApplianceRegistry.DEEDS.get(variant).get())==1,"Villa owner axe failed exact deed return");
                for(var row:before.entrySet())check(level.getBlockState(row.getKey()).equals(row.getValue()),"Villa or neighboring roof state changed at "+row.getKey());
                for(var row:e.cells.entrySet())check(ApplianceRoofAdapter.capture(level.getBlockEntity(row.getKey())).equals(row.getValue().roofData()),"Villa roof payload changed");
                owner.getInventory().clearContent();
            }
            System.out.println("APPLIANCE_VILLA shipped13x10x13 two_story_villa; upper-floor roots local(9,4,8)N and(9,4,9)N; flat+straightthatch; all neighbor states restored; native rendering pending");
        }finally{
            var data=ApplianceStructures.get(level);
            for(var e:new java.util.ArrayList<>(data.all()))if(e.creator.equals(owner.getUUID())){
                data.remove(e);for(var row:e.cells.entrySet())ApplianceRoofAdapter.restore(level,row.getKey(),row.getValue().original(),row.getValue().roofData());
            }
            StructureRegionManager.unregisterStructure(house);
            new SurvivalZoneHandler().onLogout(new PlayerEvent.PlayerLoggedOutEvent(owner));level.getServer().getPlayerList().remove(owner);
            for(var row:originals.entrySet())level.setBlock(row.getKey(),row.getValue(),Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE|Block.UPDATE_SUPPRESS_DROPS);
        }
        helper.succeed();
    }
    private static void check(boolean valid,String message){if(!valid)throw new GameTestAssertException(message);}
}
