package com.seggellion.britannia_mod.gametest;

import com.seggellion.britannia_mod.appliance.ApplianceBlockEntity;
import com.seggellion.britannia_mod.appliance.ApplianceAuthorization;
import com.seggellion.britannia_mod.grabbyhands.destruction.GrabbyDestructionSessions;
import com.seggellion.britannia_mod.grabbyhands.destruction.GrabbyDestructionService;
import com.seggellion.britannia_mod.appliance.ApplianceChimneyBlock;
import com.seggellion.britannia_mod.appliance.ApplianceFuel;
import com.seggellion.britannia_mod.appliance.ApplianceGeometry;
import com.seggellion.britannia_mod.appliance.ApplianceCorrectedGeometry;
import com.seggellion.britannia_mod.appliance.ApplianceKind;
import com.seggellion.britannia_mod.appliance.AppliancePartBlock;
import com.seggellion.britannia_mod.appliance.ApplianceRegistry;
import com.seggellion.britannia_mod.appliance.ApplianceRoofAdapter;
import com.seggellion.britannia_mod.appliance.ApplianceService;
import com.seggellion.britannia_mod.appliance.ApplianceStructures;
import com.seggellion.britannia_mod.appliance.ApplianceVariant;
import com.seggellion.britannia_mod.appliance.ApplianceVisual;
import com.seggellion.britannia_mod.block.VariantTopOnlySlabBlock;
import com.seggellion.britannia_mod.block.entity.AdaptiveRoofBlockEntity;
import com.seggellion.britannia_mod.registry.BlockRegistry;
import com.seggellion.britannia_mod.structure.StructureRecord;
import com.seggellion.britannia_mod.structure.StructureRegionManager;
import com.seggellion.britannia_mod.structure.SurvivalZoneHandler;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Registered-world appliance checks using native ServerPlayerGameMode item/block controls.
 * Placement invokes the validated server intent entry point bound by the registered payload;
 * these tests do not claim a client wire roundtrip or visual qualification.
 */
@GameTestHolder("britannia_appliances")
@PrefixGameTestTemplate(false)
public final class ApplianceGameTests {
    private static final String TEMPLATE = "appliance_empty";
    private static final Direction[] FACINGS = {
            Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};

    private ApplianceGameTests() {}

    @GameTest(template = TEMPLATE, timeoutTicks = 100, skyAccess = true)
    public static void everyVariantFacingUsesValidatedIntentAndNativeOwnerAxe(GameTestHelper helper) {
        try (Fixture f = new Fixture(helper)) {
            for (ApplianceVariant variant : ApplianceVariant.values()) {
                for (Direction facing : FACINGS) {
                    f.owner.getInventory().clearContent();
                    ApplianceStructures.Installation e = f.install(variant, facing);
                    check(e.variant == variant && e.facing == facing, "kind/material/facing changed");
                    check(f.owner.getMainHandItem().isEmpty(), "successful owner deed was not consumed");
                    check(ApplianceService.matchesAll(f.level, e), "not every registered part matches");
                    check(f.level.getBlockState(e.terminal).is(
                                    ApplianceRegistry.FRAGMENTS.get(variant.material()).get()),
                            "terminal uses a different material from the deed");
                    if (variant.kind() == ApplianceKind.OVEN) {
                        check(f.data().at(ApplianceCorrectedGeometry.cavity(e.root,facing,e.geometryVersion)) == null,
                                "oven content cell is hidden multiblock membership");
                        check(f.data().at(ApplianceCorrectedGeometry.access(e.root,facing,e.geometryVersion)) == null,
                                "oven access cell is reserved as an invisible part");
                    }
                    f.click(f.owner, e.root, new ItemStack(Items.IRON_AXE));
                    check(f.data().byId(e.id) == null, "native owner axe left the installation indexed");
                    check(count(f.owner, ApplianceRegistry.DEEDS.get(variant).get()) == 1,
                            "owner axe did not return exactly one matching deed");
                    assertRestored(f, e);
                    // A second native action at the old root cannot pay a second deed.
                    f.click(f.owner, e.root, f.owner.getMainHandItem());
                    check(count(f.owner, ApplianceRegistry.DEEDS.get(variant).get()) == 1,
                            "repeat axe action duplicated the deed");
                }
            }
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 100, skyAccess = true)
    public static void adaptiveRoofVariationAndBottomTextureAndThinFloorRestoreExactly(GameTestHelper helper) {
        try (Fixture f = new Fixture(helper)) {
            BlockPos shaft = f.shaft(Direction.NORTH);
            BlockPos floor = new BlockPos(shaft.getX(), f.root.getY() + 4, shaft.getZ());
            BlockPos roof = new BlockPos(shaft.getX(), f.root.getY() + 6, shaft.getZ());
            BlockState thinFloor = BlockRegistry.WOODEN_PLANK_FLOOR_SLAB.get().defaultBlockState();
            f.level.setBlock(floor, thinFloor, Block.UPDATE_ALL);
            f.level.setBlock(roof, BlockRegistry.SLATE_ROOF_FLAT.get().defaultBlockState()
                    .setValue(VariantTopOnlySlabBlock.VARIATION, 5), Block.UPDATE_ALL);
            check(f.level.getBlockEntity(roof) instanceof AdaptiveRoofBlockEntity,
                    "registered flat roof did not create its known payload owner");
            ((AdaptiveRoofBlockEntity) f.level.getBlockEntity(roof)).setBottomTexture(
                    ResourceLocation.withDefaultNamespace("block/oak_planks"));
            BlockState originalRoof = f.level.getBlockState(roof);
            CompoundTag originalPayload = ApplianceRoofAdapter.capture(f.level.getBlockEntity(roof));

            ApplianceStructures.Installation e = f.install(ApplianceVariant.SANDSTONE_OVEN, Direction.NORTH);
            check(e.terminal.getY() == roof.getY() + 2, "cap is not highest obstruction plus two");
            check(e.terminal.getY() + .5 > f.house.getFullBox().maxY,
                    "fixture did not exercise the authorized exterior above the original house region");
            check(f.level.getBlockState(roof).getBlock() instanceof com.seggellion.britannia_mod.appliance.ApplianceFragmentBlock,
                    "roof stayed solid underneath a visual-only chimney");
            f.click(f.owner, f.root, new ItemStack(Items.IRON_AXE));
            check(f.data().byId(e.id) == null, "successful restored teardown retained identity");
            check(f.level.getBlockState(floor).equals(thinFloor), "thin floor state did not restore");
            check(f.level.getBlockState(roof).equals(originalRoof), "roof state/variation/support changed");
            check(ApplianceRoofAdapter.capture(f.level.getBlockEntity(roof)).equals(originalPayload),
                    "recognized BottomTexture payload did not restore exactly");
            check(count(f.owner, ApplianceRegistry.DEEDS.get(ApplianceVariant.SANDSTONE_OVEN).get()) == 1,
                    "restoration did not return one sandstone oven deed");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 100, skyAccess = true)
    public static void aggregateOuterVetoRestoresBlocksPayloadDeedAndIndex(GameTestHelper helper) {
        try (Fixture f = new Fixture(helper)) {
            BlockPos roof = f.shaft(Direction.NORTH).above(2);
            f.level.setBlock(roof, BlockRegistry.CEDAR_ROOF_FLAT.get().defaultBlockState(), Block.UPDATE_ALL);
            ((AdaptiveRoofBlockEntity) f.level.getBlockEntity(roof)).setBottomTexture(
                    ResourceLocation.withDefaultNamespace("block/stone"));
            BlockState original = f.level.getBlockState(roof);
            CompoundTag payload = ApplianceRoofAdapter.capture(f.level.getBlockEntity(roof));
            int indexedBefore = f.data().all().size();
            var veto = new PlacementVeto(f.level, f.root);
            NeoForge.EVENT_BUS.register(veto);
            try {
                f.prepareDeed(ApplianceVariant.COBBLESTONE_FIREPLACE, Direction.NORTH);
                check(!ApplianceService.requestPlacement(f.owner, f.root.below()),
                        "outer aggregate veto reported a successful installation");
            } finally {
                NeoForge.EVENT_BUS.unregister(veto);
            }
            check(veto.calls == 1, "placement did not emit exactly one aggregate outer event");
            check(f.owner.getMainHandItem().is(ApplianceRegistry.DEEDS.get(
                            ApplianceVariant.COBBLESTONE_FIREPLACE).get())
                            && f.owner.getMainHandItem().getCount() == 1,
                    "outer veto lost or duplicated held deed");
            check(f.data().all().size() == indexedBefore && f.data().at(f.root) == null,
                    "outer veto left ghost membership or a committed index");
            check(f.level.getBlockState(f.root).isAir() && f.level.getBlockEntity(f.root) == null,
                    "outer veto left a root/controller");
            check(f.level.getBlockState(roof).equals(original)
                            && ApplianceRoofAdapter.capture(f.level.getBlockEntity(roof)).equals(payload),
                    "outer veto did not restore roof state/payload");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 100, skyAccess = true, batch="appliance-fuel-controls")
    public static void nativeFuelIgnitionAndAxeConserveQueuedTinderOnce(GameTestHelper helper) {
        try (Fixture f = new Fixture(helper)) {
            var e = f.install(ApplianceVariant.COBBLESTONE_FIREPLACE, Direction.NORTH);
            var root = controller(f, e);
            ItemStack flint = new ItemStack(Items.FLINT_AND_STEEL);
            f.click(f.owner, f.root, flint);
            check(flint.getDamageValue() == 0 && !root.fuel.ignited() && !root.fuel.hasWood(),
                    "unfueled ignition damaged its tool or created fuel/fire");
            assertNoVanillaFire(f);
            f.owner.setShiftKeyDown(true);
            try {
                f.click(f.owner, f.root, flint);
                check(flint.getDamageValue() == 0 && !root.fuel.ignited() && !root.fuel.hasWood(),
                        "sneaking unfueled ignition fell through to vanilla flint and steel");
                assertNoVanillaFire(f);
            } finally {
                f.owner.setShiftKeyDown(false);
            }
            ServerPlayer stranger = f.stranger();
            try {
                ItemStack foreignFlint = new ItemStack(Items.FLINT_AND_STEEL);
                f.click(stranger, f.root, foreignFlint);
                check(foreignFlint.getDamageValue() == 0 && !root.fuel.ignited() && !root.fuel.hasWood(),
                        "refused stranger ignition fell through to vanilla item action");
                assertNoVanillaFire(f);
            } finally {
                f.disconnect(stranger);
            }
            ItemStack tinder = new ItemStack(ApplianceRegistry.TINDER.get(), 3);
            f.click(f.owner, f.root, tinder);
            check(tinder.getCount() == 2 && root.fuel.queuedTinder() == 1,
                    "native loading did not consume precisely one kindling");
            check(f.level.getBlockState(f.root).getValue(AppliancePartBlock.VISUAL) == ApplianceVisual.LOADED,
                    "loaded wood state did not synchronize before ignition");
            ItemStack offhandTinder = new ItemStack(ApplianceRegistry.TINDER.get(), 2);
            f.owner.setItemInHand(InteractionHand.OFF_HAND, offhandTinder);
            BlockHitResult offhandHit = new BlockHitResult(
                    Vec3.atLowerCornerOf(f.root).add(.5, .125, 0), Direction.NORTH, f.root, false);
            for (int callback = 0; callback < 2; callback++) {
                f.owner.gameMode.useItemOn(f.owner, f.level, offhandTinder,
                        InteractionHand.OFF_HAND, offhandHit);
            }
            check(offhandTinder.getCount() == 2 && tinder.getCount() == 2 && root.fuel.queuedTinder() == 1,
                    "repeated offhand callbacks added fuel or consumed either held stack");
            f.click(f.owner, f.root, tinder);
            f.click(f.owner, f.root, tinder);
            check(tinder.isEmpty() && root.fuel.queuedTinder() == 3, "three loads changed fuel accounting");
            f.click(f.owner, f.root, flint);
            check(flint.getDamageValue() == 1 && root.fuel.ignited()
                            && root.fuel.currentFuelTicks() == ApplianceFuel.TICKS_PER_TINDER
                            && root.fuel.queuedTinder() == 2,
                    "ignition did not transfer one queue unit with one durability use");
            check(ApplianceService.smoking(f.level.getBlockState(e.terminal)),
                    "identified exterior terminal did not enter smoking state");
            f.click(f.owner, f.root, flint);
            check(flint.getDamageValue() == 1, "repeat ignition damaged the tool or refreshed fire");
            f.click(f.owner, f.root, new ItemStack(Items.IRON_AXE));
            check(count(f.owner, ApplianceRegistry.TINDER.get()) == 4,
                    "axe must retain two untouched offhand units and return exactly two queued units");
            check(count(f.owner, ApplianceRegistry.DEEDS.get(ApplianceVariant.COBBLESTONE_FIREPLACE).get()) == 1,
                    "axe did not return the matching single deed");
            check(f.level.getBlockState(e.terminal).isAir(), "terminal survived re-deeding");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 100, skyAccess = true, batch="appliance-palm-fuel")
    public static void palmLogsLoadAndBurnThroughBothControllers(GameTestHelper helper) {
        for (var variant : List.of(ApplianceVariant.COBBLESTONE_FIREPLACE, ApplianceVariant.COBBLESTONE_OVEN)) {
            try (Fixture f = new Fixture(helper)) {
                var e = f.install(variant, Direction.NORTH);
                var root = controller(f, e);
                var log = new ItemStack(com.seggellion.britannia_mod.palm.PalmBlocks.PALM_WOOD_LOG.get(), 2);
                check(com.seggellion.britannia_mod.appliance.ApplianceEvents.eligibleWood(log), "palm wood must join the normal tinder wood tag");
                f.click(f.owner, e.root, log);
                check(log.getCount() == 1 && root.fuel.queuedTinder() == 1, variant + " must consume one palm log");
                f.click(f.owner, e.root, new ItemStack(Items.FLINT_AND_STEEL));
                check(root.fuel.ignited() && root.fuel.queuedTinder() == 0
                        && root.fuel.currentFuelTicks() == ApplianceFuel.TICKS_PER_TINDER, variant + " must ignite the palm fuel unit");
                root.fuel.tick(true);
                check(root.fuel.currentFuelTicks() == ApplianceFuel.TICKS_PER_TINDER - 1, variant + " must burn the unit");
            }
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 100, skyAccess = true, batch="appliance-lit-content")
    public static void realOvenCavityKeepsDistinctPlayerPlacedBlocksAndRefusesOccupiedTeardown(GameTestHelper helper) {
        for(var variant:List.of(ApplianceVariant.COBBLESTONE_OVEN,ApplianceVariant.SANDSTONE_OVEN))
            for(Direction facing:FACINGS)try (Fixture f = new Fixture(helper)) {
            var e = f.install(variant, facing);
            BlockPos cavity = ApplianceCorrectedGeometry.cavity(e.root,e.facing,e.geometryVersion);
            BlockPos access = ApplianceCorrectedGeometry.access(e.root,e.facing,e.geometryVersion);
            check(f.data().at(cavity) == null && f.level.getBlockState(cavity).isAir(),
                    "cavity is not a genuine initially empty world position");
            check(f.data().at(access) == null && f.level.getBlockState(access).isAir(),
                    "front access is obstructed by an invisible multiblock cell");
            f.click(f.owner,e.root,new ItemStack(ApplianceRegistry.TINDER.get()));
            f.click(f.owner,e.root,new ItemStack(Items.FLINT_AND_STEEL));
            check(controller(f,e).fuel.ignited(),"Lit content fixture did not ignite");
            for (Block content : List.of(Blocks.CAKE, Blocks.FLOWER_POT, Blocks.SMOOTH_STONE_SLAB, Blocks.BLUE_CARPET)) {
                // Stand one step higher to look onto the supported upper chamber floor.
                f.stand(f.owner, e.facing, 1);
                ItemStack held = new ItemStack(content);
                clickFace(f, f.owner, cavity.below(), Direction.UP, held);
                check(f.level.getBlockState(cavity).is(content) && held.isEmpty(),
                        "normal content block did not place with its own registered state: " + content);
                if(content==Blocks.SMOOTH_STONE_SLAB){
                    var roofState=f.level.getBlockState(cavity.above());
                    check(!roofState.isAir(),"Thickened vault has no real owned roof cell");
                    ItemStack conflict=new ItemStack(Items.STONE);
                    clickFace(f,f.owner,cavity,Direction.UP,conflict);
                    check(conflict.getCount()==1&&f.level.getBlockState(cavity.above()).equals(roofState),
                            "Ordinary placement replaced solid vault masonry");
                }
                check(controller(f,e).fuel.ignited()&&!e.dirty
                                &&ApplianceService.smoking(f.level.getBlockState(e.terminal)),
                        "Ordinary oven content was incorrectly treated as a flue obstruction");
                f.click(f.owner, e.root, new ItemStack(Items.IRON_AXE));
                check(f.data().byId(e.id) != null && f.level.getBlockState(cavity).is(content),
                        "occupied teardown erased/packaged content or removed installation");
                check(count(f.owner, ApplianceRegistry.DEEDS.get(e.variant).get()) == 0,
                        "occupied teardown paid out a deed");
                check(f.owner.gameMode.destroyBlock(cavity), "normal owner content removal failed");
                check(f.level.getBlockState(cavity).isAir(), "content removal left an invisible substitute");
                check(controller(f,e).fuel.ignited()&&!e.dirty,"Normal content removal invalidated the independent flue");
            }
            f.stand(f.owner,e.facing,1);
            ItemStack oversized=new ItemStack(Items.RED_WOOL,3);
            clickFace(f,f.owner,cavity.below(),Direction.UP,oversized);
            check(f.level.getBlockState(cavity).isAir()&&oversized.getCount()==3,
                    "Oversized cube was not cleanly refused without item loss");
            f.stand(f.owner, e.facing, 0);
            f.click(f.owner, e.root, new ItemStack(Items.IRON_AXE));
            check(f.data().byId(e.id) == null, "empty real cavity still prevented clean teardown");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 100, skyAccess = true)
    public static void strangersCannotPlaceRefuelOrRedeedOwnedInstallation(GameTestHelper helper) {
        try (Fixture f = new Fixture(helper)) {
            ServerPlayer stranger = f.stranger();
            try {
                stranger.setItemInHand(InteractionHand.MAIN_HAND,
                        new ItemStack(ApplianceRegistry.DEEDS.get(ApplianceVariant.COBBLESTONE_OVEN).get()));
                f.stand(stranger, Direction.NORTH, 0);
                f.aimAtSupport(stranger);
                check(!ApplianceService.requestPlacement(stranger, f.root.below()),
                        "non-owner placed inside the registered house");
                check(stranger.getMainHandItem().getCount() == 1 && f.data().at(f.root) == null,
                        "failed foreign placement changed deed/index");
                var e = f.install(ApplianceVariant.COBBLESTONE_OVEN, Direction.NORTH);
                var fuelBefore = controller(f, e).fuel.snapshot();
                ItemStack tinder = new ItemStack(ApplianceRegistry.TINDER.get(), 2);
                f.click(stranger, e.root, tinder);
                check(tinder.getCount() == 2 && controller(f, e).fuel.snapshot().equals(fuelBefore),
                        "stranger refueling changed items or runtime fuel");
                f.click(f.owner, e.root, new ItemStack(ApplianceRegistry.TINDER.get()));
                var loadedFuel = controller(f, e).fuel.snapshot();
                ItemStack foreignFlint = new ItemStack(Items.FLINT_AND_STEEL);
                f.click(stranger, e.root, foreignFlint);
                check(foreignFlint.getDamageValue() == 0 && controller(f, e).fuel.snapshot().equals(loadedFuel),
                        "stranger ignited a fueled installation or damaged the refused ignition tool");
                assertNoVanillaFire(f);
                ItemStack axe = new ItemStack(Items.IRON_AXE);
                f.click(stranger, e.root, axe);
                check(f.data().byId(e.id) != null && axe.getDamageValue() == 0,
                        "stranger axe changed the installation or tool");
                check(count(stranger, ApplianceRegistry.DEEDS.get(e.variant).get()) == 0,
                        "unauthorized axe received an economic payout");
            } finally {
                f.disconnect(stranger);
            }
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 100, skyAccess = true)
    public static void higherRoofCrossesIndoorAirAndForeignVerticalClaimDeniesPlacement(GameTestHelper helper) {
        try (Fixture f = new Fixture(helper, 17)) {
            BlockPos shaft = f.shaft(Direction.NORTH);
            BlockPos lower = shaft;
            BlockPos upper = shaft.above(12);
            f.level.setBlock(lower, Blocks.OAK_PLANKS.defaultBlockState(), Block.UPDATE_ALL);
            f.level.setBlock(upper, Blocks.OAK_PLANKS.defaultBlockState(), Block.UPDATE_ALL);
            StructureRecord foreign = new StructureRecord(UUID.randomUUID(),
                    new AABB(upper.above()), new AABB(upper.above()), UUID.randomUUID(),
                    "test", "TEST", null, 0, f.level.dimension());
            StructureRegionManager.registerStructure(foreign);
            try {
                f.prepareDeed(ApplianceVariant.COBBLESTONE_FIREPLACE, Direction.NORTH);
                check(!ApplianceService.requestPlacement(f.owner, f.root.below()),
                        "exterior permit crossed a foreign vertical claim");
                check(f.owner.getMainHandItem().getCount() == 1 && f.data().at(f.root) == null,
                        "foreign route refusal lost a deed or indexed parts");
            } finally {
                StructureRegionManager.unregisterStructure(foreign);
            }
            var e = f.install(ApplianceVariant.COBBLESTONE_FIREPLACE, Direction.NORTH);
            check(e.terminal.getY() == upper.getY() + 2,
                    "a ten-cell indoor air run incorrectly terminated below the upper roof");
            check(f.level.getBlockState(lower).getBlock() instanceof com.seggellion.britannia_mod.appliance.ApplianceFragmentBlock
                            && f.level.getBlockState(upper).getBlock() instanceof com.seggellion.britannia_mod.appliance.ApplianceFragmentBlock,
                    "one of the two genuine floor/roof obstructions was not traversed");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 100, skyAccess = true, batch="appliance-invalidation")
    public static void nativeSkyObstructionStopsConnectedOutletWithoutBurningFuel(GameTestHelper helper) {
        try (Fixture f = new Fixture(helper)) {
            var e = f.install(ApplianceVariant.COBBLESTONE_FIREPLACE, Direction.NORTH);
            f.click(f.owner, e.root, new ItemStack(ApplianceRegistry.TINDER.get()));
            f.click(f.owner, e.root, new ItemStack(Items.FLINT_AND_STEEL));
            var root = controller(f, e);
            int remaining = root.fuel.currentFuelTicks();
            check(root.fuel.ignited()
                            && ApplianceService.smoking(f.level.getBlockState(e.terminal)),
                    "fixture did not begin with a burning identified outlet");
            ServerPlayer builder = f.stranger();
            try {
                builder.setGameMode(GameType.CREATIVE);
                builder.setPos(e.terminal.getX() + 2.5, e.terminal.getY(), e.terminal.getZ() + .5);
                clickFace(f, builder, e.terminal, Direction.UP, new ItemStack(Items.GLASS));
                check(f.level.getBlockState(e.terminal.above()).is(Blocks.GLASS),
                        "native obstruction action did not actually place glass above outlet");
                check(!root.fuel.ignited() && root.fuel.currentFuelTicks() == remaining,
                        "signaled invalidation failed to extinguish or consumed a paused fuel tick");
                check(!ApplianceService.smoking(f.level.getBlockState(e.terminal)),
                        "connected terminal retained smoke after sky obstruction");
            } finally {
                f.disconnect(builder);
            }
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 100, skyAccess = true)
    public static void nativeAirTinderActionConservesHandsAndDoesNotReplaceAxeStripping(GameTestHelper helper) {
        try (Fixture f = new Fixture(helper)) {
            ItemStack axe = new ItemStack(Items.IRON_AXE);
            f.owner.setItemInHand(InteractionHand.MAIN_HAND, axe);
            f.owner.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.OAK_LOG, 3));
            f.owner.setXRot(-90);
            f.owner.setOldPosAndRot();
            String beforeRay = rayDescription(f.owner);
            boolean eligibleBefore = com.seggellion.britannia_mod.appliance.ApplianceEvents.eligibleWood(f.owner.getOffhandItem());
            InteractionResult offBefore = f.owner.gameMode.useItem(
                    f.owner, f.level, f.owner.getOffhandItem(), InteractionHand.OFF_HAND);
            check(count(f.owner, ApplianceRegistry.TINDER.get()) == 0,
                    "offhand air callback crafted before the main-hand action");
            InteractionResult main = f.owner.gameMode.useItem(
                    f.owner, f.level, axe, InteractionHand.MAIN_HAND);
            InteractionResult offAfter = f.owner.gameMode.useItem(
                    f.owner, f.level, f.owner.getOffhandItem(), InteractionHand.OFF_HAND);
            check(f.owner.getOffhandItem().getCount() == 2
                            && count(f.owner, ApplianceRegistry.TINDER.get()) == 1
                            && axe.getDamageValue() == 1,
                    "wood+axe main/offhand sequence did not create exactly one kindling/durability use"
                            + "; eligibleBefore=" + eligibleBefore
                            + "; tag=" + f.owner.getOffhandItem().is(com.seggellion.britannia_mod.appliance.ApplianceEvents.TINDER_WOOD)
                            + "; wood=" + f.owner.getOffhandItem().getCount()
                            + "; axeDamage=" + axe.getDamageValue()
                            + "; currentAxeDamage=" + f.owner.getMainHandItem().getDamageValue()
                            + "; kindling=" + count(f.owner, ApplianceRegistry.TINDER.get())
                            + "; beforeRay=" + beforeRay + "; currentRay=" + rayDescription(f.owner)
                            + "; mode=" + f.owner.gameMode.getGameModeForPlayer()
                            + "; creative=" + f.owner.isCreative()
                            + "; instabuild=" + f.owner.getAbilities().instabuild
                            + "; results=" + offBefore + "/" + main + "/" + offAfter);

            BlockPos log = f.root.offset(2, 0, -1);
            f.level.setBlock(log, Blocks.OAK_LOG.defaultBlockState(), Block.UPDATE_ALL);
            f.owner.lookAt(EntityAnchorArgument.Anchor.EYES, Vec3.atCenterOf(log));
            f.owner.setOldPosAndRot();
            clickFace(f, f.owner, log, Direction.NORTH, axe);
            check(f.level.getBlockState(log).is(Blocks.STRIPPED_OAK_LOG),
                    "kindling input handler intercepted ordinary native axe stripping");
            check(f.owner.getOffhandItem().getCount() == 2
                            && count(f.owner, ApplianceRegistry.TINDER.get()) == 1,
                    "block stripping also consumed wood or created kindling");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 100, skyAccess = true, batch="appliance-journal")
    public static void journalAndFuelRoundtripPreserveDataAndLaterEditReconcilesWithoutOverwriting(GameTestHelper helper) {
        try (Fixture f = new Fixture(helper)) {
            BlockPos roof = f.shaft(Direction.NORTH).above(2);
            f.level.setBlock(roof, BlockRegistry.SLATE_ROOF_FLAT.get().defaultBlockState()
                    .setValue(VariantTopOnlySlabBlock.VARIATION, 4), Block.UPDATE_ALL);
            ((AdaptiveRoofBlockEntity) f.level.getBlockEntity(roof)).setBottomTexture(
                    ResourceLocation.withDefaultNamespace("block/oak_planks"));
            var e = f.install(ApplianceVariant.SANDSTONE_FIREPLACE, Direction.NORTH);
            f.click(f.owner, f.root, new ItemStack(ApplianceRegistry.TINDER.get(), 2));
            f.click(f.owner, f.root, f.owner.getMainHandItem());
            f.click(f.owner, f.root, new ItemStack(Items.FLINT_AND_STEEL));
            var root = controller(f, e);
            for (int tick = 0; tick < 37; tick++) root.serverTick();
            var fuel = root.fuel.snapshot();
            check(fuel.queuedTinder() == 1 && fuel.currentFuelTicks() == ApplianceFuel.TICKS_PER_TINDER - 37 && fuel.ignited(),
                    "fixture did not establish conserved queued plus partial burning fuel");

            var registries = f.level.registryAccess();
            CompoundTag savedJournal = f.data().save(new CompoundTag(), registries);
            ApplianceStructures journalCopy = ApplianceStructures.load(savedJournal, registries);
            var entryCopy = journalCopy.byId(e.id);
            check(!journalCopy.quarantined() && entryCopy != null
                            && entryCopy.variant == e.variant && entryCopy.facing == e.facing
                            && entryCopy.root.equals(e.root) && entryCopy.terminal.equals(e.terminal)
                            && entryCopy.status == ApplianceStructures.Status.COMMITTED
                            && entryCopy.cells.equals(e.cells),
                    "journal NBT roundtrip changed identity, structure cells, originals or recognized roof data");
            var rootCopy = net.minecraft.world.level.block.entity.BlockEntity.loadStatic(
                    e.root, root.getBlockState(), root.saveWithFullMetadata(registries), registries);
            check(rootCopy instanceof ApplianceBlockEntity
                            && ((ApplianceBlockEntity) rootCopy).fuel.snapshot().equals(fuel)
                            && e.id.equals(((ApplianceBlockEntity) rootCopy).installationId),
                    "controller NBT roundtrip reset partial fuel, queue or identity");
            // These are decoded detached copies, never replacement live-world indexes/controllers.
            check(f.data().byId(e.id) == e && f.level.getBlockEntity(e.root) == root,
                    "serialization test replaced live state with a detached test copy");

            f.level.setBlock(roof, Blocks.BLUE_WOOL.defaultBlockState(), Block.UPDATE_ALL);
            check(e.dirty && !root.fuel.ignited() && !ApplianceService.validateWithBudget(f.level,e),
                    "later unrelated edit was not recorded as damage and extinguished");
            check(root.fuel.currentFuelTicks() == fuel.currentFuelTicks()
                            && root.fuel.queuedTinder() == fuel.queuedTinder(),
                    "damage consumed/replenished fuel or silently refunded its queue");
            f.click(f.owner, e.root, new ItemStack(Items.IRON_AXE));
            check(f.data().byId(e.id) == e
                            && f.level.getBlockState(roof).is(Blocks.BLUE_WOOL),
                    "unreconciled axe teardown overwrote later edit or declared clean success");
            check(count(f.owner, ApplianceRegistry.DEEDS.get(e.variant).get()) == 0
                            && count(f.owner, ApplianceRegistry.TINDER.get()) == 0,
                    "damage/recovery case awarded a speculative deed or fuel refund");
            var damagedCopy = ApplianceStructures.load(f.data().save(new CompoundTag(), registries), registries);
            check(damagedCopy.byId(e.id) != null
                            && damagedCopy.byId(e.id).cells.get(roof).roofData()
                                    .equals(e.cells.get(roof).roofData()),
                    "recovery journal lost status or displaced original roof payload");
            var recovery=com.seggellion.britannia_mod.appliance.ApplianceRecovery.get(f.level);
            recovery.tick(f.level);
            check(f.data().byId(e.id)==null && f.level.getBlockState(roof).is(Blocks.BLUE_WOOL),
                    "confirmed recovery left remnants or overwrote the foreign roof replacement");
            check(count(f.owner,ApplianceRegistry.DEEDS.get(e.variant).get())==1
                            && count(f.owner,ApplianceRegistry.TINDER.get())==1,
                    "explicit paid receipts did not return exactly one deed and the one queued unit");
            CompoundTag archived=null;
            for(var raw:recovery.save(new CompoundTag(),registries).getList("Archive",net.minecraft.nbt.Tag.TAG_COMPOUND)){
                var row=(CompoundTag)raw;if(row.getUUID("Id").equals(e.id))archived=row.getCompound("Original");
            }
            check(archived!=null && archived.getCompound("Installation").getList("Cells",net.minecraft.nbt.Tag.TAG_COMPOUND)
                            .equals(savedJournal.getList("Installations",net.minecraft.nbt.Tag.TAG_COMPOUND).getCompound(0).getList("Cells",net.minecraft.nbt.Tag.TAG_COMPOUND))
                            && archived.getCompound("Controller").getInt("CurrentTicks")==fuel.currentFuelTicks(),
                    "recovery archive lost displaced roof metadata or spent partial fuel state");
            recovery.tick(f.level);
            check(count(f.owner,ApplianceRegistry.DEEDS.get(e.variant).get())==1
                            && count(f.owner,ApplianceRegistry.TINDER.get())==1,"repeated reconciliation duplicated refunds");
        }
        helper.succeed();
    }

    @GameTest(template=TEMPLATE,timeoutTicks=100,skyAccess=true,batch="appliance-budget")
    public static void busyValidationBudgetPreservesFuelAndToolThenAcceptsNextTick(GameTestHelper helper){
        Fixture f=new Fixture(helper);
        try{
            var e=f.install(ApplianceVariant.COBBLESTONE_FIREPLACE,Direction.NORTH);
            f.click(f.owner,f.root,new ItemStack(ApplianceRegistry.TINDER.get()));
            int accepted=0;while(accepted<128&&ApplianceService.validateWithBudget(f.level,e))accepted++;
            check(accepted>0&&accepted<128,"Global validation budget did not apply within bounded calls");
            var before=controller(f,e).fuel.snapshot();var flint=new ItemStack(Items.FLINT_AND_STEEL);
            f.click(f.owner,f.root,flint);
            check(flint.getDamageValue()==0&&controller(f,e).fuel.snapshot().equals(before),"Busy-budget refusal consumed fuel or ignition durability");
            helper.runAfterDelay(1,()->{
                try{
                    f.click(f.owner,f.root,flint);
                    check(flint.getDamageValue()==1&&controller(f,e).fuel.ignited()
                            &&controller(f,e).fuel.currentFuelTicks()>=ApplianceFuel.TICKS_PER_TINDER-1,"Fresh tick did not permit a normal conserved ignition");
                    helper.succeed();
                }finally{f.close();}
            });
        }catch(RuntimeException ex){f.close();throw ex;}
    }

    private static void assertNoVanillaFire(Fixture f) {
        for (BlockPos p : BlockPos.betweenClosed(f.root.offset(-2, -1, -2), f.root.offset(2, 5, 3))) {
            check(!f.level.getBlockState(p).is(Blocks.FIRE) && !f.level.getBlockState(p).is(Blocks.SOUL_FIRE),
                    "appliance control leaked vanilla world fire at " + p);
        }
    }

    @GameTest(template=TEMPLATE, timeoutTicks=100, skyAccess=true, batch="appliance-corruption")
    public static void missingControllerIdentityAndMalformedFuelExtinguishWithoutEconomicSuccess(GameTestHelper helper){
        for(int fault=0;fault<4;fault++)try(Fixture f=new Fixture(helper)){
            var e=f.install(ApplianceVariant.COBBLESTONE_FIREPLACE,Direction.NORTH);
            f.click(f.owner,f.root,new ItemStack(ApplianceRegistry.TINDER.get(),2));
            f.click(f.owner,f.root,f.owner.getMainHandItem());
            f.click(f.owner,f.root,new ItemStack(Items.FLINT_AND_STEEL));
            var root=controller(f,e);var raw=root.saveWithoutMetadata(f.level.registryAccess());
            if(fault==0)raw.remove("Installation");
            else if(fault==1)raw.putString("Queued","corrupt queue retained");
            else if(fault==2)raw.putString("Installation","malformed identity retained");
            else raw.putString("FuelRecovery","malformed older recovery retained");
            root.loadWithComponents(raw,f.level.registryAccess());root.serverTick();
            check(!root.fuel.ignited()&&!ApplianceService.validateWithBudget(f.level,e),"Corrupt root stayed operable/lit");
            for(var row:e.cells.entrySet()){
                var state=f.level.getBlockState(row.getKey());
                if(state.hasProperty(AppliancePartBlock.VISUAL))check(state.getValue(AppliancePartBlock.VISUAL)!=ApplianceVisual.LIT,"Corrupt root left lit body part");
                if(state.hasProperty(ApplianceChimneyBlock.SMOKING))check(!state.getValue(ApplianceChimneyBlock.SMOKING),"Corrupt root left smoking terminal");
            }
            if(fault>0){
                var retained=root.saveWithoutMetadata(f.level.registryAccess()).getCompound("FuelRecovery");
                check(retained.equals(raw),"Malformed runtime payload was not preserved exactly");
            }
            ItemStack refused=new ItemStack(ApplianceRegistry.TINDER.get(),2);f.click(f.owner,f.root,refused);
            f.click(f.owner,f.root,new ItemStack(Items.IRON_AXE));
            check(refused.getCount()==2&&f.data().byId(e.id)==e&&count(f.owner,ApplianceRegistry.DEEDS.get(e.variant).get())==0,"Corrupt recovery accepted fuel or paid a deed");
        }
        helper.succeed();
    }

    @GameTest(template=TEMPLATE, timeoutTicks=100, skyAccess=true)
    public static void canceledFullInventoryPayoutRollsBackThenReturnsOwnedDropsOnce(GameTestHelper helper){
        try(Fixture f=new Fixture(helper)){
            var e=f.install(ApplianceVariant.SANDSTONE_FIREPLACE,Direction.NORTH);
            var root=controller(f,e);root.fuel=ApplianceFuel.migrateLegacy(62,5900,false);root.synchronize();ApplianceService.refresh(f.level,e,false);
            for(int slot=0;slot<36;slot++)f.owner.getInventory().setItem(slot,new ItemStack(Items.STONE,64));
            var refusal=new PayoutRefusal(f.level,f.root);
            NeoForge.EVENT_BUS.register(refusal);
            try{f.click(f.owner,f.root,new ItemStack(Items.IRON_AXE));}
            finally{NeoForge.EVENT_BUS.unregister(refusal);}
            check(refusal.calls==1,"Payout refusal did not reach native item-entity spawn boundary");
            check(f.data().byId(e.id)==e&&e.status==ApplianceStructures.Status.COMMITTED&&ApplianceService.matchesAll(f.level,e),"Refused payout lost installation/index or claimed incomplete rollback as success");
            check(controller(f,e).fuel.currentFuelTicks()==2360&&controller(f,e).fuel.queuedTinder()==9&&controller(f,e).fuel.pendingTinder()==53,"Refused payout lost partial/queued/pending migrated fuel");
            check(payoutDrops(f).isEmpty(),"Refused second drop left a partial deed payout");
            f.click(f.owner,f.root,new ItemStack(Items.IRON_AXE));
            check(f.data().byId(e.id)==null,"Retry after canceled payout failed clean teardown");
            int deeds=0,tinder=0;
            for(var drop:payoutDrops(f)){
                if(drop.getItem().is(ApplianceRegistry.DEEDS.get(e.variant).get()))deeds+=drop.getItem().getCount();
                if(drop.getItem().is(ApplianceRegistry.TINDER.get()))tinder+=drop.getItem().getCount();
            }
            check(deeds==1&&tinder==62,"Full inventory did not receive exactly one deed and queued plus migrated pending kindling as controlled drops");
            f.click(f.owner,f.root,new ItemStack(Items.IRON_AXE));
            check(payoutDrops(f).size()==2,"Repeated full-inventory teardown duplicated drops");
            payoutDrops(f).forEach(net.minecraft.world.entity.item.ItemEntity::discard);
        }
        helper.succeed();
    }

    private static List<net.minecraft.world.entity.item.ItemEntity> payoutDrops(Fixture f){
        return f.level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,new AABB(f.root).inflate(6),
                item->item.isAlive()&&(item.getItem().getItem() instanceof com.seggellion.britannia_mod.appliance.ApplianceDeedItem||item.getItem().is(ApplianceRegistry.TINDER.get())));
    }

    @GameTest(template=TEMPLATE, timeoutTicks=200, skyAccess=true)
    public static void everyBodyRouteAndCollarColumnRejectsForeignClaimsWithoutDeedLoss(GameTestHelper helper){
        try(Fixture f=new Fixture(helper)){
            BlockPos roof=f.shaft(Direction.NORTH).above(2);
            f.level.setBlock(roof,BlockRegistry.SLATE_ROOF_FLAT.get().defaultBlockState(),Block.UPDATE_ALL);
            var baseline=f.install(ApplianceVariant.COBBLESTONE_FIREPLACE,Direction.NORTH);
            java.util.Set<BlockPos> targets=new java.util.LinkedHashSet<>(baseline.cells.keySet());
            baseline.cells.forEach((p,c)->{
                if(c.placed().hasProperty(ApplianceChimneyBlock.SECTION)&&c.placed().getValue(ApplianceChimneyBlock.SECTION)!=ApplianceChimneyBlock.Section.SHAFT)
                    for(int x=-1;x<=1;x++)for(int z=-1;z<=1;z++){
                        targets.add(p.offset(x,0,z));
                        if(c.placed().getValue(ApplianceChimneyBlock.SECTION)!=ApplianceChimneyBlock.Section.CAP){targets.add(p.offset(x,-1,z));targets.add(p.offset(x,1,z));}
                    }
            });
            f.click(f.owner,f.root,new ItemStack(Items.IRON_AXE));
            check(f.data().at(f.root)==null,"Baseline teardown failed");
            int denied=0;
            for(BlockPos target:targets){
                AABB box=new AABB(target);var foreign=new StructureRecord(UUID.randomUUID(),box,box,UUID.randomUUID(),"small","FOREIGN_APPLIANCE_TEST",null,0,f.level.dimension());
                StructureRegionManager.registerStructure(foreign);
                try{
                    f.prepareDeed(ApplianceVariant.COBBLESTONE_FIREPLACE,Direction.NORTH);
                    check(!ApplianceService.requestPlacement(f.owner,f.root.below()),"Foreign column authorized at "+target);
                    check(f.owner.getMainHandItem().getCount()==1&&f.data().at(f.root)==null&&f.level.getBlockState(f.root).isAir(),"Foreign-column refusal changed deed/root/index at "+target);
                    denied++;
                }finally{StructureRegionManager.unregisterStructure(foreign);}
            }
            System.out.println("APPLIANCE_AUTHORIZATION denied="+denied+" body/route/collar/cap positions with foreign projected claims");
        }
        helper.succeed();
    }

    @GameTest(template=TEMPLATE, timeoutTicks=100, skyAccess=true)
    public static void outerCallbackMissingControllerRollsBackAndUnrelatedReplacementIsRetained(GameTestHelper helper){
        for(boolean replace:new boolean[]{false,true})try(Fixture f=new Fixture(helper)){
            var callback=new PlacementMutation(f.level,f.root,replace);
            NeoForge.EVENT_BUS.register(callback);
            try{
                f.prepareDeed(ApplianceVariant.SANDSTONE_OVEN,Direction.NORTH);
                check(!ApplianceService.requestPlacement(f.owner,f.root.below()),"Mutated outer callback committed placement");
            }finally{NeoForge.EVENT_BUS.unregister(callback);}
            check(callback.calls==1&&f.owner.getMainHandItem().getCount()==1,"Callback duplication or deed loss");
            if(replace){
                var retained=f.data().at(f.root);check(retained!=null&&retained.status==ApplianceStructures.Status.DAMAGED,"Unrelated callback edit lost recovery record");
                check(f.level.getBlockState(callback.changed).is(Blocks.BLUE_WOOL),"Rollback overwrote unrelated callback edit");
                check(f.level.getBlockState(f.root).isAir(),"Owned root was not rolled back around unrelated edit");
            }else check(f.data().at(f.root)==null&&f.level.getBlockState(f.root).isAir()&&f.level.getBlockEntity(f.root)==null,"Missing controller prevented pending root rollback");
        }
        helper.succeed();
    }

    @GameTest(template=TEMPLATE,timeoutTicks=200,skyAccess=true,batch="appliance-corrective-hearth")
    public static void projectingHearthOwnsRealHalfBlockAndRequiresSupportInEveryFacing(GameTestHelper helper){
        for(ApplianceVariant variant:List.of(ApplianceVariant.COBBLESTONE_FIREPLACE,ApplianceVariant.SANDSTONE_FIREPLACE))for(Direction facing:FACINGS)try(Fixture f=new Fixture(helper)){
            BlockPos hearth=ApplianceGeometry.world(f.root,facing,new BlockPos(0,0,-1));
            var e=f.install(variant,facing);
            check(e.geometryVersion>=3&&e.cells.containsKey(hearth),"Projected hearth is not owned");
            var shape=f.level.getBlockState(hearth).getCollisionShape(f.level,hearth);
            check(!shape.isEmpty()&&shape.bounds().getYsize()==.25,"Hearth thickness/collision missing");
            check(Math.abs((facing.getAxis()==Direction.Axis.Z?shape.bounds().getZsize():shape.bounds().getXsize())-.5)<1e-6,"Hearth is not a real half-block projection");
            f.click(f.owner,hearth,new ItemStack(Items.IRON_AXE));assertRestored(f,e);
            f.level.setBlock(hearth.below(),Blocks.AIR.defaultBlockState(),Block.UPDATE_ALL);
            f.prepareDeed(variant,facing);check(!ApplianceService.requestPlacement(f.owner,f.root.below())&&f.owner.getMainHandItem().getCount()==1&&f.data().at(f.root)==null,"Unsupported projected hearth was accepted or consumed a deed");
            f.level.setBlock(hearth.below(),Blocks.STONE.defaultBlockState(),Block.UPDATE_ALL);
            f.level.setBlock(hearth,Blocks.GLASS.defaultBlockState(),Block.UPDATE_ALL);
            check(!ApplianceService.requestPlacement(f.owner,f.root.below())&&f.level.getBlockState(hearth).is(Blocks.GLASS)&&f.owner.getMainHandItem().getCount()==1,"Occupied projected hearth was overwritten");
            f.level.setBlock(hearth,Blocks.AIR.defaultBlockState(),Block.UPDATE_ALL);
        }helper.succeed();
    }

    @GameTest(template=TEMPLATE,timeoutTicks=200,skyAccess=true,batch="appliance-corrective-contact")
    public static void enlargedShaftRetainsApprovedWallAndRestoresCompositeFloorEveryFacing(GameTestHelper helper){
        for(Direction facing:FACINGS)try(Fixture f=new Fixture(helper)){
            BlockPos anchor=f.shaft(facing),wall=ApplianceGeometry.world(anchor.above(1),facing,new BlockPos(-1,0,0));
            BlockPos floor=ApplianceGeometry.world(anchor.above(2),facing,new BlockPos(1,0,0));
            f.level.setBlock(wall,Blocks.COBBLESTONE.defaultBlockState(),Block.UPDATE_ALL);
            var floorState=BlockRegistry.WOODEN_PLANK_FLOOR_SLAB.get().defaultBlockState();f.level.setBlock(floor,floorState,Block.UPDATE_ALL);
            var e=f.install(ApplianceVariant.COBBLESTONE_FIREPLACE,facing);
            check(e.retained.containsKey(wall)&&!e.cells.containsKey(wall)&&f.data().at(wall)==null&&f.data().claims(wall)&&f.level.getBlockState(wall).is(Blocks.COBBLESTONE),"Approved quarter wall contact was replaced or lost its indexed claim");
            check(e.cells.containsKey(floor)&&f.level.getBlockEntity(floor) instanceof com.seggellion.britannia_mod.appliance.ApplianceFragmentBlockEntity,"Partial floor has no real owned composite");
            check(ApplianceService.matchesAll(f.level,e),"Expanded placement descriptor mismatch");
            CompoundTag saved=f.data().save(new CompoundTag(),f.level.registryAccess());var copy=ApplianceStructures.load(saved,f.level.registryAccess());
            check(!copy.quarantined()&&copy.byId(e.id)!=null&&copy.byId(e.id).retained.keySet().equals(e.retained.keySet())&&copy.byId(e.id).geometryVersion>=3&&copy.claims(wall),"Expanded journal/contact roundtrip failed");
            CompoundTag corrupt=saved.copy();for(var tag:corrupt.getList("Installations",net.minecraft.nbt.Tag.TAG_COMPOUND)){CompoundTag row=(CompoundTag)tag;if(row.hasUUID("Id")&&row.getUUID("Id").equals(e.id))row.getList("Retained",net.minecraft.nbt.Tag.TAG_COMPOUND).getCompound(0).putString("Roof","wrong type");}
            check(ApplianceStructures.load(corrupt,f.level.registryAccess()).quarantined(),"Wrong-typed retained roof data was silently normalized");
            f.click(f.owner,e.root,new ItemStack(Items.IRON_AXE));assertRestored(f,e);
            check(f.level.getBlockState(wall).is(Blocks.COBBLESTONE)&&f.level.getBlockState(floor).equals(floorState),"Wall/composite originals changed on owner removal");
            f.level.setBlock(wall,Blocks.AIR.defaultBlockState(),Block.UPDATE_ALL);f.level.setBlock(floor,Blocks.AIR.defaultBlockState(),Block.UPDATE_ALL);
        }helper.succeed();
    }

    @GameTest(template=TEMPLATE,timeoutTicks=100,skyAccess=true,batch="appliance-corrective-heat")
    public static void realStokingAndExactExhaustionDriveAuthoritativeLevelAndHeat(GameTestHelper helper){
        try(Fixture f=new Fixture(helper)){
            var e=f.install(ApplianceVariant.SANDSTONE_OVEN,Direction.NORTH);var root=controller(f,e);
            f.click(f.owner,e.root,new ItemStack(ApplianceRegistry.TINDER.get()));check(root.fireLevel()==0&&root.fuel.hasWood()&&!ApplianceService.smoking(f.level.getBlockState(e.terminal)),"Cold kindling produced heat/smoke");
            f.click(f.owner,e.root,new ItemStack(Items.FLINT_AND_STEEL));check(root.fireLevel()==1&&root.fuel.currentFuelTicks()==2400,"First unit lost its exact initial duration");
            for(int i=0;i<4;i++)f.click(f.owner,e.root,new ItemStack(ApplianceRegistry.TINDER.get()));
            check(root.fireLevel()==5&&Math.abs(root.heatOutput01()-.5)<1e-9,"Stoking did not reach fuel-derived5");
            for(int i=0;i<5;i++)f.click(f.owner,e.root,new ItemStack(ApplianceRegistry.TINDER.get()));
            check(root.fuel.queuedTinder()==9&&root.fireLevel()==10&&root.heatOutput01()==1,"Reserve lost fuel or exceeded safe10");
            ItemStack excess=new ItemStack(ApplianceRegistry.TINDER.get());f.click(f.owner,e.root,excess);check(excess.getCount()==1&&root.fuel.queuedTinder()==9,"Capacity refusal consumed kindling");
            root.fuel=ApplianceFuel.restore(0,1,true);root.synchronize();ApplianceService.refresh(f.level,e,true);
            check(root.fireLevel()==1&&ApplianceService.smoking(f.level.getBlockState(e.terminal)),"Last live tick extinguished early");
            root.serverTick();check(root.fireLevel()==0&&root.heatOutput01()==0&&!root.fuel.hasWood()&&!ApplianceService.smoking(f.level.getBlockState(e.terminal))&&f.level.getBlockState(e.root).getValue(com.seggellion.britannia_mod.appliance.ApplianceRootBlock.FIRE_LEVEL)==0,"Exact exhaustion left effects or spent wood");
            f.click(f.owner,e.root,new ItemStack(ApplianceRegistry.TINDER.get()));check(!root.fuel.ignited()&&root.fireLevel()==0,"Adding after exhaustion relit automatically");
        }helper.succeed();
    }

    @GameTest(template=TEMPLATE,timeoutTicks=100,skyAccess=true,batch="appliance-corrective-identity")
    public static void foreignTerminalPayloadIsPreservedAndMalformedEmptyContactsAreQuarantined(GameTestHelper helper){
        try(Fixture f=new Fixture(helper)){
            var e=f.install(ApplianceVariant.COBBLESTONE_FIREPLACE,Direction.NORTH);
            CompoundTag corrupt=f.data().save(new CompoundTag(),f.level.registryAccess());CompoundTag rejectedRow=null;
            for(var tag:corrupt.getList("Installations",net.minecraft.nbt.Tag.TAG_COMPOUND)){
                CompoundTag row=(CompoundTag)tag;if(row.hasUUID("Id")&&row.getUUID("Id").equals(e.id)){
                    var wrong=new net.minecraft.nbt.ListTag();wrong.add(net.minecraft.nbt.StringTag.valueOf("must retain raw corruption"));row.put("Retained",wrong);rejectedRow=row.copy();
                }
            }
            var decoded=ApplianceStructures.load(corrupt,f.level.registryAccess());
            check(decoded.quarantined()&&decoded.byId(e.id)==null&&decoded.save(new CompoundTag(),f.level.registryAccess()).getList("Rejected",net.minecraft.nbt.Tag.TAG_COMPOUND).contains(rejectedRow),"Wrong-typed nonempty retained list was erased rather than quarantined");
            var terminal=(com.seggellion.britannia_mod.appliance.ApplianceFragmentBlockEntity)f.level.getBlockEntity(e.terminal);
            UUID foreign=UUID.randomUUID();terminal.installationId=foreign;terminal.smokeUnits=7.25;terminal.fuelSyncGameTime=123;terminal.burning=true;terminal.kind=ApplianceKind.OVEN;
            ApplianceService.refresh(f.level,e,false);
            check(terminal.installationId.equals(foreign)&&terminal.smokeUnits==7.25&&terminal.fuelSyncGameTime==123&&terminal.burning&&terminal.kind==ApplianceKind.OVEN,"Failed identity check overwrote foreign terminal effect payload");
            check(!ApplianceService.matchesAll(f.level,e),"Foreign terminal identity was accepted as installation-owned");
        }helper.succeed();
    }

    private static final class PlacementMutation{
        private final ServerLevel level;private final BlockPos root;private final boolean replace;private int calls;private BlockPos changed;
        PlacementMutation(ServerLevel level,BlockPos root,boolean replace){this.level=level;this.root=root;this.replace=replace;}
        @SubscribeEvent(priority=EventPriority.HIGHEST)
        public void mutate(BlockEvent.EntityMultiPlaceEvent event){
            if(event.getLevel()!=level||event.getReplacedBlockSnapshots().stream().noneMatch(s->s.getPos().equals(root)))return;
            calls++;
            if(replace){changed=event.getReplacedBlockSnapshots().stream().map(s->s.getPos()).filter(p->!p.equals(root)).findFirst().orElseThrow();level.setBlock(changed,Blocks.BLUE_WOOL.defaultBlockState(),Block.UPDATE_ALL);}
            else level.removeBlockEntity(root);
        }
    }
    private static final class PayoutRefusal{
        private final ServerLevel level;private final BlockPos root;private int calls;
        PayoutRefusal(ServerLevel level,BlockPos root){this.level=level;this.root=root;}
        @SubscribeEvent(priority=EventPriority.HIGHEST)
        public void cancel(net.neoforged.neoforge.event.entity.EntityJoinLevelEvent event){
            if(event.getLevel()==level&&event.getEntity() instanceof net.minecraft.world.entity.item.ItemEntity item
                    &&item.getItem().is(ApplianceRegistry.TINDER.get())&&item.position().distanceToSqr(Vec3.atCenterOf(root))<64){calls++;event.setCanceled(true);}
        }
    }

    private static void assertRestored(Fixture f, ApplianceStructures.Installation e) {
        for (var row : e.cells.entrySet()) {
            check(f.level.getBlockState(row.getKey()).equals(row.getValue().original()),
                    "teardown original state differs at " + row.getKey());
            check(ApplianceRoofAdapter.capture(f.level.getBlockEntity(row.getKey()))
                            .equals(row.getValue().roofData()),
                    "teardown original roof data differs at " + row.getKey());
            check(f.data().at(row.getKey()) == null, "teardown retained part membership");
        }
    }

    private static ApplianceBlockEntity controller(Fixture f, ApplianceStructures.Installation e) {
        check(f.level.getBlockEntity(e.root) instanceof ApplianceBlockEntity, "root has no controller");
        return (ApplianceBlockEntity) f.level.getBlockEntity(e.root);
    }

    private static int count(ServerPlayer player, Item item) {
        return player.getInventory().countItem(item);
    }

    private static void clickFace(
            Fixture f, ServerPlayer player, BlockPos pos, Direction face, ItemStack stack) {
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        Vec3 hit = Vec3.atCenterOf(pos).relative(face, .5);
        if (f.level.getBlockState(pos).getBlock() instanceof AppliancePartBlock && pos.equals(f.root)) {
            // The root fireplace hearth is only 1/4 block high; aim at actual stone, not empty air.
            hit = new Vec3(hit.x, pos.getY() + .125, hit.z);
        } else if ((f.level.getBlockState(pos).getBlock() instanceof ApplianceChimneyBlock || f.level.getBlockState(pos).getBlock() instanceof com.seggellion.britannia_mod.appliance.ApplianceFragmentBlock)
                && face == Direction.UP) {
            // The cap has a real central outlet: its lip, rather than its hole, is the support hit.
            hit = Vec3.atLowerCornerOf(pos).add(.125, 1, .5);
        }
        player.gameMode.useItemOn(player, f.level, player.getMainHandItem(), InteractionHand.MAIN_HAND,
                new BlockHitResult(hit, face, pos, false));
    }

    private static String rayDescription(ServerPlayer player) {
        var hit = player.pick(player.blockInteractionRange(), 1, false);
        return hit.getType() + ":" + hit.getLocation()
                + (hit instanceof BlockHitResult block
                        ? ":" + block.getBlockPos() + "/" + block.getDirection() : "");
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new GameTestAssertException(message);
    }

    private static final class PlacementVeto {
        private final ServerLevel level;
        private final BlockPos root;
        private int calls;

        PlacementVeto(ServerLevel level, BlockPos root) {
            this.level = level;
            this.root = root;
        }

        @SubscribeEvent(priority = EventPriority.HIGHEST)
        public void cancel(BlockEvent.EntityMultiPlaceEvent event) {
            if (event.getLevel() == level
                    && event.getReplacedBlockSnapshots().stream().anyMatch(s -> s.getPos().equals(root))) {
                calls++;
                event.setCanceled(true);
            }
        }
    }

    @GameTest(template=TEMPLATE,timeoutTicks=100,skyAccess=true,batch="appliance-polish-migration")
    public static void legacyFuelMigrationReloadOwnerClaimAndRemovalAreConserved(GameTestHelper helper){
        for(var variant:ApplianceVariant.values())try(Fixture f=new Fixture(helper)){
            var e=f.install(variant,Direction.NORTH);var root=controller(f,e);
            var terminal=(com.seggellion.britannia_mod.appliance.ApplianceFragmentBlockEntity)f.level.getBlockEntity(e.terminal);
            var oldTerminal=terminal.saveWithoutMetadata(f.level.registryAccess());
            oldTerminal.putDouble("SmokeUnits",63+4321/6000.0);oldTerminal.putBoolean("Burning",true);
            terminal.loadWithComponents(oldTerminal,f.level.registryAccess());
            check(e.id.equals(terminal.installationId)&&terminal.smokeUnits==ApplianceFuel.MAX_UNITS,
                    "Legacy derived smoke cache destroyed terminal identity or exceeded corrected cap");
            var legacy=root.saveWithoutMetadata(f.level.registryAccess());legacy.remove("FuelSchema");legacy.remove("PendingTinder");
            legacy.putInt("Queued",63);legacy.putInt("CurrentTicks",4321);legacy.putBoolean("Ignited",false);
            root.loadWithComponents(legacy,f.level.registryAccess());root.serverTick();
            check(!root.invalidFuel&&root.fuel.queuedTinder()==9&&root.fuel.currentFuelTicks()==1729&&root.fuel.pendingTinder()==54,"Legacy migration lost partial or excess queue");
            var saved=root.saveWithoutMetadata(f.level.registryAccess());
            check(saved.getInt("FuelSchema")==ApplianceFuel.SCHEMA&&saved.getInt("PendingTinder")==54,"Migration claim did not persist");
            root.loadWithComponents(saved,f.level.registryAccess());root.serverTick();
            var stranger=f.stranger();stranger.setShiftKeyDown(true);f.click(stranger,f.root,ItemStack.EMPTY);
            check(root.fuel.pendingTinder()==54&&count(stranger,ApplianceRegistry.TINDER.get())==0,"Foreign owner claimed pending kindling");
            f.owner.setShiftKeyDown(true);f.click(f.owner,f.root,ItemStack.EMPTY);f.owner.setShiftKeyDown(false);
            check(root.fuel.pendingTinder()==0&&count(f.owner,ApplianceRegistry.TINDER.get())==54&&root.fuel.currentFuelTicks()==1729,"Owner claim changed active fuel or paid wrong amount");
            f.owner.getInventory().setItem(1,f.owner.getMainHandItem().copy());f.owner.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
            saved=root.saveWithoutMetadata(f.level.registryAccess());root.loadWithComponents(saved,f.level.registryAccess());root.serverTick();
            f.owner.setShiftKeyDown(true);f.click(f.owner,f.root,ItemStack.EMPTY);f.owner.setShiftKeyDown(false);
            check(count(f.owner,ApplianceRegistry.TINDER.get())==54&&root.fuel.pendingTinder()==0,"Reload/repeated interaction duplicated claim");
            f.click(f.owner,f.root,new ItemStack(Items.IRON_AXE));
            check(f.data().byId(e.id)==null&&count(f.owner,ApplianceRegistry.TINDER.get())==63&&count(f.owner,ApplianceRegistry.DEEDS.get(variant).get())==1,"Removal duplicated pending claim or refunded partial unit");
            for(var row:e.cells.entrySet())check(f.level.getBlockState(row.getKey()).equals(row.getValue().original())&&ApplianceRoofAdapter.capture(f.level.getBlockEntity(row.getKey())).equals(row.getValue().roofData()),"Polish removal changed construction");
        }helper.succeed();
    }

    @GameTest(template=TEMPLATE,timeoutTicks=100,skyAccess=true,batch="appliance-polish-migration")
    public static void creativeRemovalPaysOnlyPersistedLegacyClaimOnce(GameTestHelper helper){
        try(Fixture f=new Fixture(helper)){
            var e=f.install(ApplianceVariant.COBBLESTONE_FIREPLACE,Direction.NORTH);
            var root=controller(f,e);root.fuel=ApplianceFuel.migratePolish(3,4321,false,60);root.synchronize();
            f.owner.setGameMode(GameType.CREATIVE);f.click(f.owner,f.root,new ItemStack(Items.IRON_AXE));
            check(f.data().byId(e.id)==null&&count(f.owner,ApplianceRegistry.TINDER.get())==60
                    &&count(f.owner,ApplianceRegistry.DEEDS.get(e.variant).get())==0,"Creative removal lost pending claim or created extra queue/deed payout");
            f.click(f.owner,f.root,new ItemStack(Items.IRON_AXE));
            check(count(f.owner,ApplianceRegistry.TINDER.get())==60,"Repeated creative removal duplicated migration refund");
        }helper.succeed();
    }

    @GameTest(template=TEMPLATE,timeoutTicks=100,skyAccess=true,batch="appliance-polish-clearance")
    public static void projectingMantelRequiresNewHeightClearanceInEveryFacing(GameTestHelper helper){
        for(var variant:List.of(ApplianceVariant.COBBLESTONE_FIREPLACE,ApplianceVariant.SANDSTONE_FIREPLACE))for(Direction facing:Direction.Plane.HORIZONTAL)try(Fixture f=new Fixture(helper)){
            BlockPos front=f.root.relative(facing).above();f.level.setBlock(front,Blocks.CHEST.defaultBlockState(),Block.UPDATE_ALL);
            f.prepareDeed(variant,facing);
            check(!ApplianceService.requestPlacement(f.owner,f.root.below())&&f.level.getBlockState(front).is(Blocks.CHEST)&&f.owner.getMainHandItem().getCount()==1,"Mantel overwrote occupied front neighbor or consumed refused deed");
            f.level.setBlock(front,Blocks.AIR.defaultBlockState(),Block.UPDATE_ALL);
            Vec3 center=Vec3.atCenterOf(f.root.relative(facing)).relative(facing.getOpposite(),.05);
            var stand=new net.minecraft.world.entity.decoration.ArmorStand(f.level,center.x,f.root.getY()+1.7,center.z);
            check(f.level.addFreshEntity(stand),"Mantel entity fixture did not spawn");f.prepareDeed(variant,facing);
            check(!ApplianceService.requestPlacement(f.owner,f.root.below())&&f.owner.getMainHandItem().getCount()==1,"Mantel ignored an entity in its new projecting slice");stand.discard();
            var e=f.install(variant,facing);check(e.geometryVersion==ApplianceCorrectedGeometry.VERSION&&e.cells.containsKey(front),"New mantel cell was not owned");
            f.click(f.owner,f.root,new ItemStack(Items.IRON_AXE));check(f.data().byId(e.id)==null&&f.level.getBlockState(front).isAir(),"Mantel fragment survived owner teardown");
        }helper.succeed();
    }

    @GameTest(template=TEMPLATE,timeoutTicks=100,skyAccess=true,batch="appliance-fuel-correction")
    public static void tenColdUnitsBothHandsAndVersionedPartials(GameTestHelper helper){
        for(var variant:ApplianceVariant.values())try(Fixture f=new Fixture(helper)){
            var e=f.install(variant,Direction.NORTH);var root=controller(f,e);
            ItemStack held=new ItemStack(ApplianceRegistry.TINDER.get(),12);
            for(int n=0;n<10;n++)f.click(f.owner,e.root,held);
            check(held.getCount()==2&&root.fuel.remainingActiveTicks()==24000&&root.fireLevel()==0
                    &&!ApplianceService.smoking(f.level.getBlockState(e.terminal)),"Ten cold units did not fit exactly");
            f.click(f.owner,e.root,held);f.click(f.owner,e.root,held);
            check(held.getCount()==2&&root.fuel.queuedTinder()==10,"Repeated excess main-hand action consumed kindling");
            f.owner.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
            ItemStack off=new ItemStack(ApplianceRegistry.TINDER.get(),2);f.owner.setItemInHand(InteractionHand.OFF_HAND,off);
            f.owner.gameMode.useItemOn(f.owner,f.level,off,InteractionHand.OFF_HAND,
                    new BlockHitResult(Vec3.atLowerCornerOf(e.root).add(.5,.125,0),Direction.NORTH,e.root,false));
            check(off.getCount()==2&&root.fuel.remainingActiveTicks()==24000,"Off-hand excess consumed kindling");
            var saved=root.saveWithoutMetadata(f.level.registryAccess());
            saved.putInt("FuelSchema",2);saved.putInt("Queued",3);saved.putInt("CurrentTicks",3000);
            saved.putInt("PendingTinder",60);saved.putBoolean("Ignited",false);
            root.loadWithComponents(saved,f.level.registryAccess());root.serverTick();
            check(!root.invalidFuel&&root.fuel.queuedTinder()==3&&root.fuel.currentFuelTicks()==1200
                    &&root.fuel.pendingTinder()==60,"Schema2 did not preserve physical items and half-unit fraction");
            saved=root.saveWithoutMetadata(f.level.registryAccess());
            check(saved.getInt("FuelSchema")==ApplianceFuel.SCHEMA,"Corrected schema marker missing");
            root.loadWithComponents(saved,f.level.registryAccess());root.serverTick();
            check(root.fuel.currentFuelTicks()==1200&&root.fuel.pendingTinder()==60,"Corrected save was scaled again");
            saved.putInt("FuelSchema",2);saved.putInt("CurrentTicks",1200);
            root.loadWithComponents(saved,f.level.registryAccess());root.serverTick();
            check(root.fuel.currentFuelTicks()==480,"Old partial below2400 was guessed as already corrected");
            saved.putInt("FuelSchema",99);root.loadWithComponents(saved,f.level.registryAccess());root.serverTick();
            check(root.invalidFuel&&!root.fuel.hasWood()&&root.saveWithoutMetadata(f.level.registryAccess()).contains("FuelRecovery"),"Unknown schema granted fuel");
        }helper.succeed();
    }

    /** A disposable owner-house fixture inside this test's seven-by-seven horizontal template. */
    private static void confirmPending(ServerPlayer player) {
        GrabbyDestructionSessions.pending(player.getUUID()).ifPresent(session -> {
            check(ApplianceStructures.get(player.serverLevel()).byId(session.appliance().installationId())!=null,
                    "Axe request removed installation before confirmation");
            GrabbyDestructionService.confirm(player,session.sessionId());
        });
    }

    @GameTest(template=TEMPLATE,timeoutTicks=300,skyAccess=true,batch="appliance-confirmation")
    public static void everyMemberRequestsSharedWarningAndCancelIsReadOnly(GameTestHelper helper) {
        try(Fixture f=new Fixture(helper)) {
            for(var variant:ApplianceVariant.values())for(Direction facing:Direction.Plane.HORIZONTAL) {
                BlockPos profileRoof=f.shaft(facing).above(2);
                f.level.setBlock(profileRoof,BlockRegistry.SLATE_ROOF_FLAT.get().defaultBlockState(),Block.UPDATE_ALL);
                var e=f.install(variant,facing);
                ItemStack axe=new ItemStack(Items.IRON_AXE);
                int before=count(f.owner,ApplianceRegistry.DEEDS.get(variant).get());
                for(BlockPos member:e.cells.keySet()) {
                    f.owner.setPos(member.getX()+.5,member.getY(),member.getZ()-2);
                    clickFace(f,f.owner,member,Direction.NORTH,axe);
                    var session=GrabbyDestructionSessions.pending(f.owner.getUUID()).orElseThrow();
                    check(session.appliance()!=null&&session.appliance().installationId().equals(e.id)
                            &&session.position().equals(member),"Member did not request typed whole-installation warning");
                    check(e.status==ApplianceStructures.Status.COMMITTED&&ApplianceService.matchesAll(f.level,e)
                            &&axe.getDamageValue()==0&&count(f.owner,ApplianceRegistry.DEEDS.get(variant).get())==before,
                            "Request mutated installation/economy/tool");
                    check(GrabbyDestructionSessions.cancelAppliance(f.owner.getUUID(),session.sessionId()),"Cancel not accepted");
                    GrabbyDestructionService.confirm(f.owner,session.sessionId());
                    check(f.data().byId(e.id)==e,"Canceled action still removed installation");
                }
                f.stand(f.owner,facing,0);
                clickFace(f,f.owner,e.root,facing,axe);
                var first=GrabbyDestructionSessions.pending(f.owner.getUUID()).orElseThrow();
                clickFace(f,f.owner,e.root,facing,axe);
                var current=GrabbyDestructionSessions.pending(f.owner.getUUID()).orElseThrow();
                check(!GrabbyDestructionSessions.cancelAppliance(f.owner.getUUID(),first.sessionId()),"Old close revoked new session");
                var root=controller(f,e);root.fuel.addTinder();root.fuel.ignite();root.serverTick();
                check(f.data().byId(e.id)==e,"Ordinary fire progression triggered teardown");
                GrabbyDestructionService.confirm(f.owner,current.sessionId());
                assertRestored(f,e);
                GrabbyDestructionService.confirm(f.owner,current.sessionId());
                check(count(f.owner,ApplianceRegistry.DEEDS.get(variant).get())==before+1&&axe.getDamageValue()==0,
                        "Confirm/replay paid twice or damaged axe");
                f.level.setBlock(profileRoof,Blocks.AIR.defaultBlockState(),Block.UPDATE_ALL);
            }
        }
        helper.succeed();
    }

    @GameTest(template=TEMPLATE,timeoutTicks=100,skyAccess=true,batch="appliance-confirmation")
    public static void pendingConfirmationRevalidatesToolReachCavityAndIncarnation(GameTestHelper helper) {
        try(Fixture f=new Fixture(helper)) {
            var e=f.install(ApplianceVariant.COBBLESTONE_OVEN,Direction.NORTH);
            ItemStack axe=new ItemStack(Items.IRON_AXE);
            var connection=f.owner.connection.getConnection();
            var negotiated=net.neoforged.neoforge.network.registration.ChannelAttributes.getPayloadSetup(connection);
            net.neoforged.neoforge.network.registration.ChannelAttributes.setPayloadSetup(connection,
                    net.neoforged.neoforge.network.registration.NetworkPayloadSetup.empty());
            try {
                clickFace(f,f.owner,e.root,Direction.NORTH,axe);
                check(GrabbyDestructionSessions.pending(f.owner.getUUID()).isEmpty()&&f.data().byId(e.id)==e,
                        "Unsupported peer issued a pending action or mutated installation");
            } finally { net.neoforged.neoforge.network.registration.ChannelAttributes.setPayloadSetup(connection,negotiated); }
            for(int scenario=0;scenario<5;scenario++) {
                f.stand(f.owner,Direction.NORTH,0);clickFace(f,f.owner,e.root,Direction.NORTH,axe);
                var session=GrabbyDestructionSessions.pending(f.owner.getUUID()).orElseThrow();
                BlockPos cavity=ApplianceCorrectedGeometry.cavity(e.root,e.facing,e.geometryVersion);
                if(scenario==0)f.owner.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.DIAMOND_AXE));
                if(scenario==1)f.owner.setPos(e.root.getX()+30,e.root.getY(),e.root.getZ());
                if(scenario==2)f.level.setBlock(cavity,Blocks.CAKE.defaultBlockState(),Block.UPDATE_ALL);
                if(scenario==3)StructureRegionManager.unregisterStructure(f.house);
                if(scenario==4)session=new com.seggellion.britannia_mod.grabbyhands.destruction.GrabbyDestructionSession(
                        session.sessionId(),session.playerId(),session.position(),session.expectedState(),session.expectedTool(),
                        session.createdAtMillis(),session.expiresAtMillis(),
                        new com.seggellion.britannia_mod.grabbyhands.destruction.GrabbyDestructionSession.ApplianceTarget(
                                f.level.dimension(),UUID.randomUUID(),e.root));
                if(scenario==4)check(!com.seggellion.britannia_mod.appliance.ApplianceConfirmation.confirm(f.owner,session),"Wrong installation incarnation accepted");
                else GrabbyDestructionService.confirm(f.owner,session.sessionId());
                check(f.data().byId(e.id)==e&&count(f.owner,ApplianceRegistry.DEEDS.get(e.variant).get())==0,
                        "Stale confirmation removed or paid");
                if(scenario==2)f.level.setBlock(cavity,Blocks.AIR.defaultBlockState(),Block.UPDATE_ALL);
                if(scenario==3)StructureRegionManager.registerStructure(f.house);
                GrabbyDestructionSessions.invalidate(f.owner.getUUID());
            }
            f.stand(f.owner,Direction.NORTH,0);f.click(f.owner,e.root,axe);assertRestored(f,e);
        }
        helper.succeed();
    }

    @GameTest(template=TEMPLATE,timeoutTicks=100,skyAccess=true,batch="appliance-confirmation")
    public static void permissionTwoAdventureAdminPlacesWorldAndForeignHouseWithoutCreative(GameTestHelper helper) {
        try(Fixture f=new Fixture(helper)) {
            StructureRegionManager.unregisterStructure(f.house);
            for(GameType mode:List.of(GameType.ADVENTURE,GameType.CREATIVE)) {
                f.owner.setGameMode(mode);f.prepareDeed(ApplianceVariant.SANDSTONE_FIREPLACE,Direction.NORTH);
                check(!ApplianceAuthorization.isAdmin(f.owner),"Non-admin fixture unexpectedly privileged");
                check(!ApplianceService.requestPlacement(f.owner,f.root.below())&&f.owner.getMainHandItem().getCount()==1,
                        "Creative/build abilities authorized wilderness");
            }
            var ops=f.level.getServer().getPlayerList().getOps();
            ops.add(new net.minecraft.server.players.ServerOpListEntry(f.owner.getGameProfile(),2,false));
            try {
                f.owner.setGameMode(GameType.ADVENTURE);
                check(ApplianceAuthorization.isAdmin(f.owner)&&!f.owner.isCreative(),"Actual permission-2 Adventure admin missing");
                BlockPos blocked=f.shaft(Direction.NORTH).above(2);
                f.level.setBlock(blocked,Blocks.CHEST.defaultBlockState(),Block.UPDATE_ALL);
                ((net.minecraft.world.Container)f.level.getBlockEntity(blocked)).setItem(0,new ItemStack(Items.DIAMOND,3));
                f.prepareDeed(ApplianceVariant.SANDSTONE_FIREPLACE,Direction.NORTH);
                check(!ApplianceService.requestPlacement(f.owner,f.root.below())&&f.owner.getMainHandItem().getCount()==1
                        &&((net.minecraft.world.Container)f.level.getBlockEntity(blocked)).getItem(0).getCount()==3,
                        "Admin replaced inventory or lost deed on technical refusal");
                f.level.setBlock(blocked,Blocks.AIR.defaultBlockState(),Block.UPDATE_ALL);
                var veto=new PlacementVeto(f.level,f.root);NeoForge.EVENT_BUS.register(veto);
                try { check(!ApplianceService.requestPlacement(f.owner,f.root.below()),"Admin bypassed aggregate veto"); }
                finally { NeoForge.EVENT_BUS.unregister(veto); }
                check(veto.calls==1&&f.data().at(f.root)==null&&f.owner.getMainHandItem().getCount()==1,
                        "Admin veto did not restore deed/index");
                var e=f.install(ApplianceVariant.SANDSTONE_FIREPLACE,Direction.NORTH);
                check(e.house==null&&e.creator.equals(f.owner.getUUID()),"World entry invented house/creator");
                ops.remove(f.owner.getGameProfile());
                check(!ApplianceService.canOperate(f.level,f.owner,e),"Demoted world creator remained authorized");
                ops.add(new net.minecraft.server.players.ServerOpListEntry(f.owner.getGameProfile(),2,false));
                f.click(f.owner,e.root,new ItemStack(Items.IRON_AXE));assertRestored(f,e);
                var foreign=new StructureRecord(UUID.randomUUID(),f.house.getStructureBox(),f.house.getFullBox(),
                        f.house.getHouseUuid(),"small","FOREIGN_TEST",null,0,f.level.dimension());
                StructureRegionManager.registerStructure(foreign);
                BlockPos roof=f.root.offset(0,6,1);
                f.level.setBlock(roof,BlockRegistry.HOUSE_LOT_BLOCK.get().defaultBlockState(),Block.UPDATE_ALL);
                check(com.seggellion.britannia_mod.structure.HouseBuildRights.evaluateBreak(f.level,roof,f.owner,true)
                        ==com.seggellion.britannia_mod.structure.HouseBuildRights.Decision.DENIED_HOUSE_INFRASTRUCTURE,
                        "Admin geographic break exception bypassed house infrastructure");
                f.level.setBlock(roof,BlockRegistry.COBBLESTONE_FOUNDATION.get().defaultBlockState(),Block.UPDATE_ALL);
                check(com.seggellion.britannia_mod.structure.HouseBuildRights.evaluateBreak(f.level,roof,f.owner,true)
                        ==com.seggellion.britannia_mod.structure.HouseBuildRights.Decision.DENIED_PERIMETER_FOUNDATION,
                        "Admin geographic break exception bypassed foundation");
                f.level.setBlock(roof,BlockRegistry.SLATE_ROOF_FLAT.get().defaultBlockState(),Block.UPDATE_ALL);
                e=f.install(ApplianceVariant.COBBLESTONE_OVEN,Direction.NORTH);
                check(e.house.equals(foreign.getHouseUuid())&&ApplianceService.canOperate(f.level,f.owner,e),"Admin foreign-house creator not operable");
                f.click(f.owner,e.root,new ItemStack(Items.IRON_AXE));assertRestored(f,e);
                f.level.setBlock(roof,Blocks.AIR.defaultBlockState(),Block.UPDATE_ALL);
                StructureRegionManager.unregisterStructure(foreign);
                f.owner.setGameMode(GameType.CREATIVE);
                int before=count(f.owner,ApplianceRegistry.DEEDS.get(ApplianceVariant.SANDSTONE_OVEN).get());
                e=f.install(ApplianceVariant.SANDSTONE_OVEN,Direction.NORTH);
                check(e.house==null&&ApplianceAuthorization.isAdmin(f.owner),"Creative permission-2 admin wilderness placement failed");
                f.click(f.owner,e.root,new ItemStack(Items.IRON_AXE));assertRestored(f,e);
                check(count(f.owner,ApplianceRegistry.DEEDS.get(ApplianceVariant.SANDSTONE_OVEN).get())==before,
                        "Infinite-materials admin minted a world deed refund");
            } finally { ops.remove(f.owner.getGameProfile()); }
        }
        helper.succeed();
    }

    @GameTest(template=TEMPLATE,timeoutTicks=100,skyAccess=true,batch="appliance-confirmation")
    public static void bodyCannotBePlacedAboveOwnedHouseHeight(GameTestHelper helper) {
        try(Fixture f=new Fixture(helper,3)) {
            f.prepareDeed(ApplianceVariant.COBBLESTONE_FIREPLACE,Direction.NORTH);
            check(!ApplianceService.requestPlacement(f.owner,f.root.below())&&f.data().at(f.root)==null
                    &&f.owner.getMainHandItem().getCount()==1,"Body used exterior chimney permission above full box");
        }
        helper.succeed();
    }

    @GameTest(template=TEMPLATE,timeoutTicks=100,skyAccess=true,batch="appliance-confirmation")
    public static void exactAggregateContextRejectsActorLevelPositionAndClearsAfterVeto(GameTestHelper helper) {
        try(Fixture f=new Fixture(helper)) {
            ServerPlayer guest=f.stranger();
            class Probe {
                int calls; BlockEvent.EntityPlaceEvent seen;
                @SubscribeEvent(priority=EventPriority.HIGHEST)
                public void onPlace(BlockEvent.EntityMultiPlaceEvent event) {
                    if(event.getEntity()!=f.owner)return;
                    calls++;seen=event;
                    check(com.seggellion.britannia_mod.appliance.AppliancePlacementAuthorization.permits(event,f.owner),"Exact plan context not recognized");
                    check(!com.seggellion.britannia_mod.appliance.AppliancePlacementAuthorization.permits(event,guest),"Actor mismatch inherited authorization");
                    var snapshots=event.getReplacedBlockSnapshots();
                    var subset=new BlockEvent.EntityMultiPlaceEvent(snapshots.subList(0,1),Blocks.AIR.defaultBlockState(),f.owner);
                    check(!com.seggellion.britannia_mod.appliance.AppliancePlacementAuthorization.permits(subset,f.owner),"Subset/unrelated event inherited authority");
                    var wrongLevel=new BlockEvent.EntityMultiPlaceEvent(snapshots,Blocks.AIR.defaultBlockState(),f.owner) {
                        @Override public net.minecraft.world.level.LevelAccessor getLevel() { return f.level.getServer().getLevel(net.minecraft.world.level.Level.NETHER); }
                    };
                    check(!com.seggellion.britannia_mod.appliance.AppliancePlacementAuthorization.permits(wrongLevel,f.owner),"Level mismatch inherited authority");
                    var outside=net.neoforged.neoforge.common.util.BlockSnapshot.create(f.level.dimension(),f.level,f.root.offset(6,0,0),Block.UPDATE_ALL);
                    var displaced=new BlockEvent.EntityMultiPlaceEvent(List.of(outside),Blocks.AIR.defaultBlockState(),f.owner);
                    check(!com.seggellion.britannia_mod.appliance.AppliancePlacementAuthorization.permits(displaced,f.owner),"Position mismatch inherited authority");
                    event.setCanceled(true);
                }
            }
            Probe probe=new Probe();NeoForge.EVENT_BUS.register(probe);
            try {
                f.prepareDeed(ApplianceVariant.COBBLESTONE_FIREPLACE,Direction.NORTH);
                check(!ApplianceService.requestPlacement(f.owner,f.root.below()),"External veto was bypassed");
            } finally { NeoForge.EVENT_BUS.unregister(probe); }
            check(probe.calls==1&&probe.seen!=null&&!com.seggellion.britannia_mod.appliance.AppliancePlacementAuthorization.permits(probe.seen,f.owner),"Context leaked after event/veto");
            check(f.data().at(f.root)==null&&f.owner.getMainHandItem().getCount()==1,"Veto lost deed or retained index");
        }
        helper.succeed();
    }

    @GameTest(template=TEMPLATE,timeoutTicks=100,skyAccess=true,batch="appliance-confirmation")
    public static void incarnationTwoActorsOwnershipAndPendingDemotionCannotDuplicatePayout(GameTestHelper helper) {
        try(Fixture f=new Fixture(helper)) {
            var e=f.install(ApplianceVariant.COBBLESTONE_FIREPLACE,Direction.NORTH);
            ServerPlayer buyer=f.stranger();
            var ops=f.level.getServer().getPlayerList().getOps();
            ops.add(new net.minecraft.server.players.ServerOpListEntry(f.owner.getGameProfile(),2,false));
            try {
                StructureRegionManager.registerStructure(new StructureRecord(buyer.getUUID(),f.house.getStructureBox(),
                        f.house.getFullBox(),f.house.getHouseUuid(),"small","TRANSFER_TEST",null,0,f.level.dimension()));
                ItemStack axe=new ItemStack(Items.IRON_AXE);
                clickFace(f,f.owner,e.root,Direction.NORTH,axe);
                var creatorAction=GrabbyDestructionSessions.pending(f.owner.getUUID()).orElseThrow();
                clickFace(f,buyer,e.root,Direction.NORTH,new ItemStack(Items.IRON_AXE));
                var buyerAction=GrabbyDestructionSessions.pending(buyer.getUUID()).orElseThrow();
                GrabbyDestructionService.confirm(f.owner,creatorAction.sessionId());
                GrabbyDestructionService.confirm(buyer,buyerAction.sessionId());
                check(f.data().byId(e.id)==null&&count(f.owner,ApplianceRegistry.DEEDS.get(e.variant).get())==1
                        &&count(buyer,ApplianceRegistry.DEEDS.get(e.variant).get())==0,"Two actors duplicated payout");
                e=f.install(ApplianceVariant.COBBLESTONE_FIREPLACE,Direction.NORTH);
                clickFace(f,f.owner,e.root,Direction.NORTH,axe);
                var obsolete=GrabbyDestructionSessions.pending(f.owner.getUUID()).orElseThrow();
                check(ApplianceService.redeed(f.level,f.owner,e),"Replacement setup could not remove old installation");
                var replacement=f.install(ApplianceVariant.COBBLESTONE_FIREPLACE,Direction.NORTH);
                int deeds=count(f.owner,ApplianceRegistry.DEEDS.get(e.variant).get());
                check(!e.id.equals(replacement.id),"Replacement reused incarnation UUID");
                f.owner.setItemInHand(InteractionHand.MAIN_HAND,axe);
                GrabbyDestructionService.confirm(f.owner,obsolete.sessionId());
                check(f.data().byId(replacement.id)==replacement&&count(f.owner,ApplianceRegistry.DEEDS.get(e.variant).get())==deeds,
                        "Old UUID confirmation removed same-state replacement or paid");
                clickFace(f,f.owner,replacement.root,Direction.NORTH,axe);
                var demoted=GrabbyDestructionSessions.pending(f.owner.getUUID()).orElseThrow();
                ops.remove(f.owner.getGameProfile());
                GrabbyDestructionService.confirm(f.owner,demoted.sessionId());
                check(f.data().byId(replacement.id)==replacement,"Pending demoted creator removed foreign-house installation");
                ops.add(new net.minecraft.server.players.ServerOpListEntry(f.owner.getGameProfile(),2,false));
                f.click(f.owner,replacement.root,axe);assertRestored(f,replacement);
            } finally { ops.remove(f.owner.getGameProfile()); }
        }
        helper.succeed();
    }

    @GameTest(template=TEMPLATE,timeoutTicks=100,skyAccess=true,batch="appliance-confirmation")
    public static void legacyBodyShaftAndTerminalForwardToSharedConfirmation(GameTestHelper helper) throws ReflectiveOperationException {
        var place=ApplianceService.class.getDeclaredMethod("placeLegacy",ServerPlayer.class,BlockPos.class,Direction.class,ApplianceVariant.class);
        place.setAccessible(true);
        for(var variant:ApplianceVariant.values())try(Fixture f=new Fixture(helper)) {
            f.prepareDeed(variant,Direction.NORTH);
            check((boolean)place.invoke(null,f.owner,f.root.below(),Direction.NORTH,variant),"Legacy fixture placement failed");
            var e=f.data().at(f.root);check(e.geometryVersion==2,"Legacy fixture did not use actual geometry2 members");
            ItemStack axe=new ItemStack(Items.IRON_AXE);
            for(BlockPos member:e.cells.keySet()) {
                f.owner.setGameMode(GameType.CREATIVE);
                check(!f.owner.gameMode.destroyBlock(member)&&ApplianceService.matchesAll(f.level,e),"Legacy structural member allowed Creative destruction");
                f.owner.setGameMode(GameType.ADVENTURE);
                f.owner.setPos(member.getX()+.5,member.getY(),member.getZ()-2);
                clickFace(f,f.owner,member,Direction.NORTH,axe);
                var session=GrabbyDestructionSessions.pending(f.owner.getUUID()).orElseThrow();
                check(session.appliance()!=null&&session.appliance().installationId().equals(e.id)&&f.data().byId(e.id)==e,
                        "Legacy member bypassed confirmation or resolved wrong installation");
                check(GrabbyDestructionSessions.cancelAppliance(f.owner.getUUID(),session.sessionId()),"Legacy prompt cancellation failed");
            }
            f.stand(f.owner,Direction.NORTH,0);f.click(f.owner,e.root,axe);assertRestored(f,e);
        }
        helper.succeed();
    }

    @GameTest(template=TEMPLATE,timeoutTicks=200,skyAccess=true,batch="appliance-compact-compatibility")
    public static void savedGeometryFourAndFiveOvensKeepTheirVoidAndRedeedIntoCurrentOvens(GameTestHelper helper) throws ReflectiveOperationException {
        var apply=ApplianceService.class.getDeclaredMethod("applyPlacement",ServerLevel.class,ServerPlayer.class,
                ItemStack.class,ApplianceStructures.Installation.class,ApplianceStructures.class,StructureRecord.class);
        var mutation=ApplianceService.class.getDeclaredMethod("mutation",java.util.function.Supplier.class);
        apply.setAccessible(true);mutation.setAccessible(true);
        for(int legacyVersion:new int[]{4,5,6})for(var variant:List.of(ApplianceVariant.COBBLESTONE_OVEN,ApplianceVariant.SANDSTONE_OVEN))
            for(Direction facing:Direction.Plane.HORIZONTAL)try(Fixture f=new Fixture(helper)){
                f.prepareDeed(variant,facing);
                BlockPos shaft=f.shaft(facing),terminal=shaft.above();
                var pieces=new java.util.LinkedHashMap<BlockPos,String>();
                for(var row:ApplianceCorrectedGeometry.body(ApplianceKind.OVEN,legacyVersion))pieces.put(ApplianceGeometry.world(f.root,facing,row.offset()),row.piece());
                for(int y=shaft.getY();y<=terminal.getY();y++)for(var row:ApplianceCorrectedGeometry.shaft(y==terminal.getY(),legacyVersion))
                    pieces.put(ApplianceGeometry.world(new BlockPos(shaft.getX(),y,shaft.getZ()),facing,row.offset()),row.piece());
                var cells=new java.util.LinkedHashMap<BlockPos,ApplianceStructures.Cell>();
                for(var row:pieces.entrySet()){
                    BlockPos p=row.getKey();var original=f.level.getBlockState(p);check(original.isAir(),"Legacy compatibility fixture not empty");
                    var placed=p.equals(f.root)?ApplianceRegistry.ROOTS.get(variant).get().defaultBlockState()
                            .setValue(AppliancePartBlock.FACING,facing).setValue(AppliancePartBlock.PART,1)
                            :(p.equals(ApplianceCorrectedGeometry.bakingSupport(f.root,facing,legacyVersion))?ApplianceRegistry.BAKING_FLOORS:ApplianceRegistry.FRAGMENTS)
                            .get(variant.material()).get().defaultBlockState()
                            .setValue(com.seggellion.britannia_mod.appliance.ApplianceFragmentBlock.TERMINAL,p.equals(terminal));
                    cells.put(p,new ApplianceStructures.Cell(original,new CompoundTag(),placed,
                            com.seggellion.britannia_mod.appliance.ApplianceFragmentBlockEntity.descriptor(row.getValue(),facing)));
                }
                var old=new ApplianceStructures.Installation(UUID.randomUUID(),f.owner.getUUID(),f.house.getHouseUuid(),variant,f.root,facing,terminal,cells,
                        ApplianceStructures.Status.PREPARING,legacyVersion,java.util.Map.of(),Integer.MIN_VALUE,null);
                check((boolean)mutation.invoke(null,(java.util.function.Supplier<Boolean>)()->{
                    try{return (boolean)apply.invoke(null,f.level,f.owner,f.owner.getMainHandItem(),old,f.data(),f.house);}
                    catch(ReflectiveOperationException ex){throw new RuntimeException(ex);}
                }),"Legacy legacy geometry transaction failed");
                var saved=ApplianceStructures.load(f.data().save(new CompoundTag(),f.level.registryAccess()),f.level.registryAccess());
                check(!saved.quarantined()&&saved.byId(old.id).geometryVersion==legacyVersion,"Old journal rejected or silently resized");
                BlockPos oldContent=ApplianceCorrectedGeometry.cavity(old.root,facing,legacyVersion);
                f.level.setBlock(oldContent,Blocks.CAKE.defaultBlockState(),Block.UPDATE_ALL);
                check(ApplianceService.redeedRefusal(f.level,f.owner,old).isPresent(),"Old raised content was ignored during removal");
                f.level.setBlock(oldContent,Blocks.AIR.defaultBlockState(),Block.UPDATE_ALL);
                f.stand(f.owner,facing,0);f.click(f.owner,old.root,new ItemStack(Items.IRON_AXE));assertRestored(f,old);
                var compact=f.install(variant,facing);
                check(compact.geometryVersion==ApplianceCorrectedGeometry.VERSION&&ApplianceCorrectedGeometry.cavity(compact.root,facing,5).getY()==compact.root.getY()+1,"Replacement did not lower the baking floor");
                var copy=ApplianceStructures.load(f.data().save(new CompoundTag(),f.level.registryAccess()),f.level.registryAccess());
                check(!copy.quarantined()&&copy.byId(compact.id).geometryVersion==ApplianceCorrectedGeometry.VERSION,"Compact journal did not roundtrip");
            }
        helper.succeed();
    }

    static final class Fixture implements AutoCloseable {
        final GameTestHelper helper;
        final ServerLevel level;
        final BlockPos root;
        final ServerPlayer owner;
        final StructureRecord house;
        private final List<ServerPlayer> guests = new ArrayList<>();

        Fixture(GameTestHelper helper) {
            this(helper, 7);
        }

        Fixture(GameTestHelper helper, int houseHeight) {
            this.helper = helper;
            level = helper.getLevel();
            root = helper.absolutePos(new BlockPos(3, 2, 3));
            owner = ApplianceTestPlayers.survival(level, "appliance-owner");
            check(!owner.isCreative(), "fixture owner incorrectly reports creative despite its game mode");
            AABB box = new AABB(root.getX() - 3, root.getY() - 1, root.getZ() - 3,
                    root.getX() + 4, root.getY() + houseHeight, root.getZ() + 4);
            house = new StructureRecord(owner.getUUID(), box, box, UUID.randomUUID(),
                    "small", "APPLIANCE_TEST", null, 0, level.dimension());
            StructureRegionManager.registerStructure(house);
            for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) {
                level.setBlock(root.offset(x, -1, z), Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
            }
            owner.setGameMode(GameType.ADVENTURE);
            stand(owner, Direction.NORTH, 0);
            SurvivalZoneHandler.applyTo(owner);
        }

        ApplianceStructures data() {
            return ApplianceStructures.get(level);
        }

        BlockPos shaft(Direction facing) {
            return ApplianceGeometry.world(root, facing, new BlockPos(0, 4, 1));
        }

        void stand(ServerPlayer player, Direction facing, int rise) {
            Vec3 front = Vec3.atCenterOf(root).relative(facing, 2.5);
            player.setPos(front.x, root.getY() + rise, front.z);
        }

        void aimAtSupport(ServerPlayer player) {
            player.lookAt(EntityAnchorArgument.Anchor.EYES,
                    Vec3.atCenterOf(root.below()).relative(Direction.UP, .5));
            // Use a settled position and view for the validated server intent.
            player.setOldPosAndRot();
        }

        void prepareDeed(ApplianceVariant variant, Direction facing) {
            stand(owner, facing, 0);
            aimAtSupport(owner);
            owner.setItemInHand(InteractionHand.MAIN_HAND,
                    new ItemStack(ApplianceRegistry.DEEDS.get(variant).get()));
        }

        ApplianceStructures.Installation install(ApplianceVariant variant, Direction facing) {
            prepareDeed(variant, facing);
            InteractionResult nativeDeed = owner.gameMode.useItemOn(owner, level,
                    owner.getMainHandItem(), InteractionHand.MAIN_HAND,
                    new BlockHitResult(Vec3.atCenterOf(root.below()).relative(Direction.UP, .5),
                            Direction.UP, root.below(), false));
            check(data().at(root) == null,
                    "native server deed action mutated before the explicit outer-veto-safe request");
            if (!ApplianceService.requestPlacement(owner, root.below())) {
                throw new GameTestAssertException("validated registered intent entry point refused "
                        + variant + "/" + facing + "; eye=" + owner.getEyePosition()
                        + "; ray=" + rayDescription(owner)
                        + "; view=" + owner.getDirection()
                        + "; yaw/pitch=" + owner.getYRot() + "/" + owner.getXRot()
                        + "; range=" + owner.blockInteractionRange()
                        + "; reach=" + owner.canInteractWithBlock(root.below(), 0)
                        + "; creative=" + owner.isCreative()
                        + "; held=" + owner.getMainHandItem());
            }
            var entry = data().at(root);
            check(entry != null && entry.status == ApplianceStructures.Status.COMMITTED,
                    "successful intent did not commit its structure identity");
            return entry;
        }

        void click(ServerPlayer player, BlockPos pos, ItemStack stack) {
            var installation = data().at(pos);
            Direction face = installation == null ? Direction.NORTH : installation.facing;
            clickFace(this, player, pos, face, stack);
            if(stack.getItem() instanceof net.minecraft.world.item.AxeItem)confirmPending(player);
        }

        ServerPlayer stranger() {
            ServerPlayer guest = ApplianceTestPlayers.survival(level, "appliance-guest");
            check(!guest.isCreative(), "fixture guest incorrectly reports creative despite its game mode");
            guest.setGameMode(GameType.ADVENTURE);
            stand(guest, Direction.NORTH, 0);
            SurvivalZoneHandler.applyTo(guest);
            guests.add(guest);
            return guest;
        }

        void disconnect(ServerPlayer player) {
            new SurvivalZoneHandler().onLogout(new PlayerEvent.PlayerLoggedOutEvent(player));
            level.getServer().getPlayerList().remove(player);
            guests.remove(player);
        }

        @Override
        public void close() {
            // Test cleanup removes only its own indexed root before restoring, so production damage
            // callbacks cannot leave a fixture tombstone or touch another concurrently running test.
            for (var e : new ArrayList<>(data().all())) {
                if (!e.root.equals(root)) continue;
                data().remove(e);
                for (var row : e.cells.entrySet()) {
                    ApplianceRoofAdapter.restore(level, row.getKey(),
                            row.getValue().original(), row.getValue().roofData());
                }
            }
            for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) {
                for (int y = -1; y <= 20; y++) {
                    level.setBlock(root.offset(x, y, z), Blocks.AIR.defaultBlockState(),
                            Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS);
                }
            }
            StructureRegionManager.unregisterStructure(house);
            for (ServerPlayer guest : new ArrayList<>(guests)) disconnect(guest);
            disconnect(owner);
        }
    }
}
