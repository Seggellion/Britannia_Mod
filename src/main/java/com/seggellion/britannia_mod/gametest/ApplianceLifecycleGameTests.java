package com.seggellion.britannia_mod.gametest;

import com.seggellion.britannia_mod.appliance.*;
import com.seggellion.britannia_mod.block.VariantTopOnlySlabBlock;
import com.seggellion.britannia_mod.block.entity.AdaptiveRoofBlockEntity;
import com.seggellion.britannia_mod.registry.BlockRegistry;
import com.seggellion.britannia_mod.structure.StructureRecord;
import com.seggellion.britannia_mod.structure.StructureRegionManager;
import com.seggellion.britannia_mod.structure.SurvivalZoneHandler;
import java.util.UUID;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Two real JVMs and actual Anvil/SavedData files; only explicitly selected disposable test worlds. */
@GameTestHolder("britannia_appliance_lifecycle")
@PrefixGameTestTemplate(false)
public final class ApplianceLifecycleGameTests {
    private ApplianceLifecycleGameTests() {}

    private static BlockPos position(int slot) { return new BlockPos(120015 + 32 * slot, 100, 120000); }

    @GameTest(template="appliance_empty", timeoutTicks=300, skyAccess=true)
    public static void actualSaveRestartPreservesFourInstallationsAndPartialFuel(GameTestHelper helper) {
        String phase=System.getProperty("britannia.applianceLifecyclePhase", "");
        check(phase.equals("write")||phase.equals("read"), "Use write then read phases against the same disposable run directory");
        ServerLevel level=helper.getLevel();
        ApplianceStructures data=ApplianceStructures.get(level);
        check(!data.quarantined(), "Journal is quarantined before lifecycle test");
        for(int slot=0;slot<ApplianceVariant.values().length;slot++) {
            BlockPos root=position(slot);
            int expectedQueue=new int[]{9,3,1,5}[slot], expectedTicks=new int[]{1729,1200,480,1234}[slot], expectedPending=new int[]{54,60,10,60}[slot];
            // Explicit fixture loading, never performed by the production planner/lifecycle logic.
            for(int dx=-1;dx<=1;dx++)for(int dz=-1;dz<=1;dz++)level.getChunk((root.getX()>>4)+dx,(root.getZ()>>4)+dz);
            ServerPlayer owner=ApplianceTestPlayers.survival(level,"appliance-restart-"+slot);
            owner.setGameMode(GameType.ADVENTURE);
            ApplianceStructures.Installation entry=data.at(root);
            if(phase.equals("write"))check(entry==null,"Write phase refuses to overwrite an existing fixture; use a fresh directory");
            else check(entry!=null&&entry.variant==ApplianceVariant.values()[slot]
                    &&entry.status==ApplianceStructures.Status.COMMITTED,"Restart lost committed variant/identity");
            AABB box=new AABB(root.getX()-3,root.getY()-1,root.getZ()-3,root.getX()+4,root.getY()+7,root.getZ()+4);
            UUID houseId=entry==null?UUID.randomUUID():entry.house;
            StructureRecord house=new StructureRecord(owner.getUUID(),box,box,houseId,"small","APPLIANCE_RESTART_TEST",null,0,level.dimension());
            StructureRegionManager.registerStructure(house);
            try {
                owner.setPos(root.getX()+.5,root.getY(),root.getZ()-2);
                SurvivalZoneHandler.applyTo(owner);
                if(phase.equals("write")) {
                    for(int x=-2;x<=2;x++)for(int z=-2;z<=2;z++)level.setBlock(root.offset(x,-1,z),Blocks.STONE.defaultBlockState(),Block.UPDATE_ALL);
                    BlockPos floor=root.offset(0,4,1),roof=root.offset(0,6,1);
                    level.setBlock(floor,BlockRegistry.WOODEN_PLANK_FLOOR_SLAB.get().defaultBlockState(),Block.UPDATE_ALL);
                    level.setBlock(roof,BlockRegistry.SLATE_ROOF_FLAT.get().defaultBlockState()
                            .setValue(VariantTopOnlySlabBlock.VARIATION,4),Block.UPDATE_ALL);
                    ((AdaptiveRoofBlockEntity)level.getBlockEntity(roof)).setBottomTexture(ResourceLocation.withDefaultNamespace("block/spruce_planks"));
                    ItemStack deed=new ItemStack(ApplianceRegistry.DEEDS.get(ApplianceVariant.values()[slot]).get());
                    owner.setItemInHand(InteractionHand.MAIN_HAND,deed);
                    owner.lookAt(EntityAnchorArgument.Anchor.EYES,Vec3.atCenterOf(root.below()).relative(Direction.UP,.5));owner.setOldPosAndRot();
                    check(ApplianceService.requestPlacement(owner,root.below()),"Restart fixture placement refused slot="+slot);
                    entry=data.at(root);check(entry!=null&&deed.isEmpty(),"Write did not consume exactly one deed");
                    ApplianceBlockEntity controller=(ApplianceBlockEntity)level.getBlockEntity(root);
                    var legacy=controller.saveWithoutMetadata(level.registryAccess());
                    legacy.remove("FuelSchema");legacy.remove("PendingTinder");
                    legacy.putInt("Queued",new int[]{63,3,1,5}[slot]);
                    legacy.putInt("CurrentTicks",new int[]{4321,3000,1200,1234}[slot]);legacy.putBoolean("Ignited",false);
                    if(slot>0){legacy.putInt("FuelSchema",slot==3?ApplianceFuel.SCHEMA:2);legacy.putInt("PendingTinder",expectedPending);}
                    controller.loadWithComponents(legacy,level.registryAccess());controller.serverTick();
                    check(!controller.invalidFuel&&controller.fuel.queuedTinder()==expectedQueue
                            &&controller.fuel.currentFuelTicks()==expectedTicks&&controller.fuel.pendingTinder()==expectedPending,
                            "Write phase did not migrate the legacy partial and persist excess whole kindling");
                    controller.synchronize();
                    ApplianceService.refresh(level,entry,false);
                    check(entry.cells.keySet().stream().anyMatch(p->(p.getX()>>4)!=(root.getX()>>4)),"Fixture does not cross a horizontal chunk boundary");
                    check(entry.terminal.getY()==root.getY()+8,"Exterior cap height changed");
                } else {
                    ApplianceBlockEntity controller=(ApplianceBlockEntity)level.getBlockEntity(root);
                    check(controller!=null&&entry.id.equals(controller.installationId),"Restart lost root UUID");
                    check(!controller.invalidFuel&&controller.fuel.queuedTinder()==expectedQueue&&controller.fuel.currentFuelTicks()==expectedTicks
                            &&controller.fuel.pendingTinder()==expectedPending
                            &&!controller.fuel.ignited(),"Real restart replenished/burned paused partial fuel");
                    check(ApplianceService.matchesAll(level,entry),"Reloaded members differ from saved installation");
                    check(!ApplianceService.smoking(level.getBlockState(entry.terminal)),"Paused restart has stale terminal smoke");
                    check(!entry.creator.equals(owner.getUUID()),"Read phase must exercise a different current owner");
                    owner.setShiftKeyDown(true);use(owner,root,ItemStack.EMPTY);owner.setShiftKeyDown(false);
                    check(controller.fuel.pendingTinder()==0&&controller.fuel.currentFuelTicks()==expectedTicks
                            &&owner.getInventory().countItem(ApplianceRegistry.TINDER.get())==expectedPending,
                            "Current owner did not claim the saved pending refund exactly once");
                    // The test gesture helper equips the main hand; preserve the actual delivered stack first.
                    owner.getInventory().setItem(1,owner.getMainHandItem().copy());
                    owner.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
                    var claimed=controller.saveWithoutMetadata(level.registryAccess());
                    controller.loadWithComponents(claimed,level.registryAccess());controller.serverTick();
                    owner.setShiftKeyDown(true);use(owner,root,ItemStack.EMPTY);owner.setShiftKeyDown(false);
                    check(controller.fuel.pendingTinder()==0&&owner.getInventory().countItem(ApplianceRegistry.TINDER.get())==expectedPending,
                            "Claim acknowledgment reload or repeat gesture duplicated the persisted refund");
                    ItemStack flint=new ItemStack(Items.FLINT_AND_STEEL);
                    use(owner,root,flint);
                    check(flint.getDamageValue()==1&&controller.fuel.ignited()&&controller.fuel.currentFuelTicks()==expectedTicks
                            &&controller.fuel.queuedTinder()==expectedQueue,"Current owner did not resume the exact saved partial unit");
                    for(int tick=0;tick<37;tick++)controller.serverTick();
                    check(controller.fuel.currentFuelTicks()==expectedTicks-37,"Post-restart ticks were not active-tick exact");
                    use(owner,root,new ItemStack(Items.IRON_AXE));
                    check(data.byId(entry.id)==null&&owner.getInventory().countItem(ApplianceRegistry.DEEDS.get(entry.variant).get())==1
                            &&owner.getInventory().countItem(ApplianceRegistry.TINDER.get())==expectedQueue+expectedPending,"Restart teardown duplicated the claimed refund or returned a partial unit");
                    for(var row:entry.cells.entrySet())check(level.getBlockState(row.getKey()).equals(row.getValue().original())
                            &&ApplianceRoofAdapter.capture(level.getBlockEntity(row.getKey())).equals(row.getValue().roofData())
                            &&data.at(row.getKey())==null,"Restart teardown changed original state/BottomTexture or retained membership");
                    use(owner,root,new ItemStack(Items.IRON_AXE));
                    check(owner.getInventory().countItem(ApplianceRegistry.DEEDS.get(entry.variant).get())==1
                            &&owner.getInventory().countItem(ApplianceRegistry.TINDER.get())==expectedQueue+expectedPending,"Repeated restarted teardown duplicated deed or kindling");
                }
            } finally {
                StructureRegionManager.unregisterStructure(house);
                new SurvivalZoneHandler().onLogout(new PlayerEvent.PlayerLoggedOutEvent(owner));
                level.getServer().getPlayerList().remove(owner);
            }
        }
        level.getServer().saveEverything(false,true,true);
        System.out.println("APPLIANCE_LIFECYCLE phase="+phase+" four actual Anvil + journal records; versioned pre-polish/schema2/schema3 fractions, unchanged queues and pending claims; current-owner claim once, relight37ticks, chunk-edge and exact roof payload checked");
        helper.succeed();
    }

    @GameTest(template="appliance_empty", timeoutTicks=300, skyAccess=true)
    public static void worldAdminCreatorSurvivesActualRestartWithoutHouse(GameTestHelper helper) {
        String phase=System.getProperty("britannia.applianceLifecyclePhase", "");
        check(phase.equals("write")||phase.equals("read"),"Select lifecycle write/read");
        ServerLevel level=helper.getLevel();BlockPos root=new BlockPos(120200,100,120000);
        for(int dx=-1;dx<=1;dx++)for(int dz=-1;dz<=1;dz++)level.getChunk((root.getX()>>4)+dx,(root.getZ()>>4)+dz);
        var data=ApplianceStructures.get(level);var entry=data.at(root);
        UUID creator=entry==null?UUID.randomUUID():entry.creator;
        ServerPlayer actor=ApplianceTestPlayers.survival(level,"appliance-world-restart",creator);
        actor.setGameMode(GameType.ADVENTURE);actor.setPos(root.getX()+.5,root.getY(),root.getZ()-2);
        var ops=level.getServer().getPlayerList().getOps();
        ops.add(new net.minecraft.server.players.ServerOpListEntry(actor.getGameProfile(),2,false));
        try {
            if(phase.equals("write")) {
                check(entry==null,"World write refuses existing installation");
                for(int x=-2;x<=2;x++)for(int z=-2;z<=2;z++)level.setBlock(root.offset(x,-1,z),Blocks.STONE.defaultBlockState(),Block.UPDATE_ALL);
                actor.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(ApplianceRegistry.DEEDS.get(ApplianceVariant.SANDSTONE_OVEN).get()));
                check(ApplianceService.place(actor,root.below(),Direction.NORTH,ApplianceVariant.SANDSTONE_OVEN),"Adventure admin wilderness placement failed");
                entry=data.at(root);var controller=(ApplianceBlockEntity)level.getBlockEntity(root);
                controller.fuel=ApplianceFuel.restore(new ApplianceFuel.Snapshot(2,1234,false,0));controller.synchronize();
            } else {
                check(entry!=null&&entry.house==null&&entry.creator.equals(creator)&&entry.status==ApplianceStructures.Status.COMMITTED,
                        "Restart lost null-house creator journal");
                var controller=(ApplianceBlockEntity)level.getBlockEntity(root);
                check(controller.fuel.currentFuelTicks()==1234&&controller.fuel.queuedTinder()==2&&!controller.fuel.ignited(),"World restart changed paused fuel");
                ops.remove(actor.getGameProfile());check(!ApplianceService.canOperate(level,actor,entry),"Demoted world creator can operate");
                ops.add(new net.minecraft.server.players.ServerOpListEntry(actor.getGameProfile(),2,false));
                check(ApplianceService.canOperate(level,actor,entry),"Current admin creator cannot operate after restart");
                use(actor,root,new ItemStack(Items.IRON_AXE));
                check(data.at(root)==null&&actor.getInventory().countItem(ApplianceRegistry.DEEDS.get(entry.variant).get())==1
                        &&actor.getInventory().countItem(ApplianceRegistry.TINDER.get())==2,"World confirmed removal/payout failed");
            }
            check(entry.house==null,"World entry fabricated House UUID");
        } finally {
            ops.remove(actor.getGameProfile());level.getServer().getPlayerList().remove(actor);
        }
        level.getServer().saveEverything(false,true,true);
        System.out.println("APPLIANCE_WORLD_LIFECYCLE phase="+phase+" creator="+creator+" null House, permission2 Adventure, partial1234/queue2");
        helper.succeed();
    }

    private static void use(ServerPlayer player,BlockPos root,ItemStack held){
        player.setItemInHand(InteractionHand.MAIN_HAND,held);
        player.gameMode.useItemOn(player,player.serverLevel(),held,InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atLowerCornerOf(root).add(.5,.125,0),Direction.NORTH,root,false));
        if(held.getItem() instanceof net.minecraft.world.item.AxeItem)
            com.seggellion.britannia_mod.grabbyhands.destruction.GrabbyDestructionSessions.pending(player.getUUID())
                    .ifPresent(session->com.seggellion.britannia_mod.grabbyhands.destruction.GrabbyDestructionService.confirm(player,session.sessionId()));
    }
    private static void check(boolean valid,String message){if(!valid)throw new GameTestAssertException(message);}
}
