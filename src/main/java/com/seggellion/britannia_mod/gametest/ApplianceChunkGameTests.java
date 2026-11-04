package com.seggellion.britannia_mod.gametest;

import com.seggellion.britannia_mod.appliance.ApplianceBlockEntity;
import com.seggellion.britannia_mod.appliance.ApplianceFuel;
import com.seggellion.britannia_mod.appliance.ApplianceGeometry;
import com.seggellion.britannia_mod.appliance.ApplianceRegistry;
import com.seggellion.britannia_mod.appliance.ApplianceRoofAdapter;
import com.seggellion.britannia_mod.appliance.ApplianceService;
import com.seggellion.britannia_mod.appliance.ApplianceStructures;
import com.seggellion.britannia_mod.appliance.ApplianceVariant;
import com.seggellion.britannia_mod.block.VariantTopOnlySlabBlock;
import com.seggellion.britannia_mod.block.entity.AdaptiveRoofBlockEntity;
import com.seggellion.britannia_mod.registry.BlockRegistry;
import com.seggellion.britannia_mod.structure.StructureRecord;
import com.seggellion.britannia_mod.structure.StructureRegionManager;
import com.seggellion.britannia_mod.structure.SurvivalZoneHandler;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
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
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Actual Anvil chunk eviction and both partial-load orders in a disposable GameTest world.
 * Deeds use the registered validated server intent target; controls use native game-mode item
 * interaction. This is neither a simulated ChunkEvent nor a client packet roundtrip.
 */
@GameTestHolder("britannia_appliances")
@PrefixGameTestTemplate(false)
public final class ApplianceChunkGameTests {
    private static final ApplianceVariant VARIANT = ApplianceVariant.COBBLESTONE_FIREPLACE;

    private ApplianceChunkGameTests() {}

    @GameTest(template = "appliance_empty", timeoutTicks = 1400, skyAccess = true, batch="appliance-chunk-lifecycle")
    public static void realWingBoundaryUnloadAndBothReloadOrdersPreserveFuelAndRestore(GameTestHelper h) {
        runCase(h, 0);
    }

    @GameTest(template="appliance_empty",timeoutTicks=100,skyAccess=true)
    public static void dirtyFuelSaveDoesNotProbeAcrossAnUnrelatedConductor(GameTestHelper h){
        var level=h.getLevel();BlockPos root=new BlockPos(360008,80,360014),conductor=root.south(),outside=root.south(2);
        var chunk=level.getChunk(root);var absent=new ChunkPos(outside);
        check(level.getChunkSource().getChunkNow(absent.x,absent.z)==null,"Comparator-probe fixture needs absent second chunk");
        check(level.getBlockState(root).isAir()&&level.getBlockState(conductor).isAir(),"Comparator-probe fixture refuses occupied cells");
        int flags=Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE|Block.UPDATE_SUPPRESS_DROPS;
        try{
            level.setBlock(root,ApplianceRegistry.ROOTS.get(VARIANT).get().defaultBlockState(),flags);
            level.setBlock(conductor,Blocks.STONE.defaultBlockState(),flags);
            check(level.getChunkSource().getChunkNow(absent.x,absent.z)==null,"Fixture setup loaded its second chunk");
            var controller=(ApplianceBlockEntity)level.getBlockEntity(root);chunk.setUnsaved(false);controller.setChanged();
            check(chunk.isUnsaved(),"Fuel mutation did not mark its loaded own chunk for save");
            check(level.getChunkSource().getChunkNow(absent.x,absent.z)==null,"Dirty fuel save probed through an unrelated conductor into absent chunk");
        }finally{level.setBlock(root,Blocks.AIR.defaultBlockState(),flags);level.setBlock(conductor,Blocks.AIR.defaultBlockState(),flags);}
        h.succeed();
    }

    private static void runCase(GameTestHelper h, int order) {
        if (order == 2) {
            h.succeed();
            return;
        }
        Fixture f = new Fixture(h, order);
        try {
            f.prepare();
            // Removing the only nearby player in this same callback prevents a player-watching
            // tick from adding surrounding FULL tickets. These two explicit fixture reads use
            // ordinary UNKNOWN tickets; no forced tickets are created or manually removed.
            f.disconnect();
            f.level.getServer().saveEverything(false, true, true);
        } catch (RuntimeException failure) {
            f.closeLoaded();
            throw failure;
        }
        h.startSequence().thenWaitUntil(() -> {
            check(f.absent(f.rootChunk) && f.absent(f.wingChunk)
                            && f.unloaded.contains(f.rootChunk) && f.unloaded.contains(f.wingChunk)
                            && f.oldController.isRemoved(),
                    "waiting for completed real eviction, order=" + order
                            + "; actualUnloadEvents=" + f.unloaded
                            + "; oldRemoved=" + f.oldController.isRemoved());
        }).thenExecute(() -> {
            try {
                f.checkReload(order == 1);
            } finally {
                f.closeLoaded();
            }
        }).thenExecuteAfter(5, () -> runCase(h, order + 1));
    }

    private static final class Fixture {
        private final ServerLevel level;
        private final BlockPos root;
        private final BlockPos wing;
        private final ChunkPos rootChunk;
        private final ChunkPos wingChunk;
        private final UUID houseId = UUID.randomUUID();
        private final List<BlockPos> supports = new ArrayList<>();
        private final Set<ChunkPos> unloaded = new HashSet<>();
        private StructureRecord house;
        private ServerPlayer owner;
        private ApplianceStructures.Installation entry;
        private ApplianceBlockEntity oldController;

        Fixture(GameTestHelper helper, int order) {
            level = helper.getLevel();
            // Local x=15/z=8, with the east fireplace wing at x=16. Each order uses separate
            // remote chunks and a separate genuine eviction cycle, far from the test arena.
            root = new BlockPos(245775 + order * 4096, 80, 245768);
            wing = root.east();
            rootChunk = new ChunkPos(root);
            wingChunk = new ChunkPos(wing);
            NeoForge.EVENT_BUS.register(this);
        }

        @SubscribeEvent
        public void observedActualUnload(ChunkEvent.Unload event) {
            if (event.getLevel() != level) return;
            ChunkPos pos = event.getChunk().getPos();
            if (pos.equals(rootChunk) || pos.equals(wingChunk)) unloaded.add(pos);
        }

        ApplianceStructures data() { return ApplianceStructures.get(level); }

        boolean absent(ChunkPos chunk) {
            return level.getChunkSource().getChunkNow(chunk.x, chunk.z) == null;
        }

        void prepare() {
            check((root.getX() & 15) == 15 && (root.getZ() & 15) == 8
                            && !rootChunk.equals(wingChunk), "fixture is not a local15/16 boundary");
            level.getChunk(root); // Explicit setup loads, outside production queries.
            level.getChunk(wing);
            for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) {
                BlockPos pos = root.offset(x, -1, z);
                supports.add(pos);
                level.setBlock(pos, Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
            }
            BlockPos roof = ApplianceGeometry.world(root, Direction.NORTH, new BlockPos(0, 6, 1));
            level.setBlock(roof, BlockRegistry.SLATE_ROOF_FLAT.get().defaultBlockState()
                    .setValue(VariantTopOnlySlabBlock.VARIATION, 5), Block.UPDATE_ALL);
            check(level.getBlockEntity(roof) instanceof AdaptiveRoofBlockEntity,
                    "fixture did not create its registered adaptive roof");
            ((AdaptiveRoofBlockEntity) level.getBlockEntity(roof)).setBottomTexture(
                    ResourceLocation.withDefaultNamespace("block/oak_planks"));
            connectOwner();
            owner.lookAt(EntityAnchorArgument.Anchor.EYES,
                    Vec3.atCenterOf(root.below()).relative(Direction.UP, .5));
            owner.setOldPosAndRot();
            owner.setItemInHand(InteractionHand.MAIN_HAND,
                    new ItemStack(ApplianceRegistry.DEEDS.get(VARIANT).get()));
            var nativeDeed = owner.gameMode.useItemOn(owner, level, owner.getMainHandItem(),
                    InteractionHand.MAIN_HAND, new BlockHitResult(
                            Vec3.atCenterOf(root.below()).relative(Direction.UP, .5),
                            Direction.UP, root.below(), false));
            check(nativeDeed.consumesAction() && data().at(root) == null,
                    "native deed did not remain an intent-only action");
            check(ApplianceService.requestPlacement(owner, root.below()),
                    "validated chunk fixture deed refused; ray=" + owner.pick(owner.blockInteractionRange(), 1, false));
            entry = data().at(root);
            check(entry != null && entry.status == ApplianceStructures.Status.COMMITTED
                            && entry.cells.containsKey(wing), "registered structure does not span both chunks");
            check(entry.cells.keySet().stream().allMatch(p -> {
                ChunkPos c = new ChunkPos(p);
                return c.equals(rootChunk) || c.equals(wingChunk);
            }), "fixture generated members outside its two explicitly loaded chunks");
            check(owner.getMainHandItem().isEmpty(), "committed placement did not consume one deed");
            oldController = controller();
            click(root, new ItemStack(ApplianceRegistry.TINDER.get(), 2));
            click(root, owner.getMainHandItem());
            click(root, new ItemStack(Items.FLINT_AND_STEEL));
            for (int tick = 0; tick < 37; tick++) oldController.serverTick();
            check(oldController.fuel.queuedTinder() == 1
                            && oldController.fuel.currentFuelTicks() == ApplianceFuel.TICKS_PER_TINDER - 37
                            && oldController.fuel.ignited(), "native load/light did not establish partial fuel");
        }

        void connectOwner() {
            connectOwner(root);
        }

        void connectOwner(BlockPos loadedSide) {
            owner = ApplianceTestPlayers.survival(level, "appl-chunk-owner");
            check(!owner.isCreative(), "chunk fixture owner reports creative");
            // SurvivalZoneHandler inspects the player's current chunk when applying house rights.
            // Stand on the loaded side so fixture authority setup cannot load the missing side.
            owner.setPos(loadedSide.getX() + .5, root.getY(), root.getZ() - 2);
            owner.setOldPosAndRot();
            AABB box = new AABB(root.getX() - 3, root.getY() - 1, root.getZ() - 3,
                    root.getX() + 4, root.getY() + 7, root.getZ() + 4);
            // A reconnected ordinary player becomes the current owner of the same recorded house.
            house = new StructureRecord(owner.getUUID(), box, box, houseId, "small",
                    "APPLIANCE_CHUNK_TEST", null, 0, level.dimension());
            StructureRegionManager.registerStructure(house);
            owner.setGameMode(GameType.ADVENTURE);
            SurvivalZoneHandler.applyTo(owner);
        }

        void checkReload(boolean wingFirst) {
            check(absent(rootChunk) && absent(wingChunk) && oldController.isRemoved()
                            && unloaded.contains(rootChunk) && unloaded.contains(wingChunk),
                    "reload phase started before completed real eviction");
            // Read the detached old instance only AFTER real eviction: unload handlers may have
            // paused it, and any ordinary active ticks before eviction belong in this baseline.
            ApplianceFuel.Snapshot frozen = oldController.fuel.snapshot();
            check(frozen.queuedTinder() == 1 && frozen.currentFuelTicks() > 0
                            && frozen.currentFuelTicks() <= ApplianceFuel.TICKS_PER_TINDER - 37,
                    "unload lost queue or reset the partial unit");
            check(data().byId(entry.id) == entry && entry.status == ApplianceStructures.Status.COMMITTED,
                    "ordinary chunk unload damaged or removed the installation journal");
            ChunkPos missing = wingFirst ? rootChunk : wingChunk;
            BlockPos first = wingFirst ? wing : root;
            level.getChunk(first); // Explicitly reload just one side, never both here.
            check(absent(missing), "explicit first reload pulled the opposite FULL chunk");
            if (!wingFirst) {
                check(controller() != oldController, "real eviction reused the removed controller instance");
                assertFuel(controller(), frozen, "root-only decode");
                controller().serverTick();
                check(absent(wingChunk), "root reconciliation force-loaded the absent horizontal wing");
                check(!controller().fuel.ignited(), "unknown wing left the controller burning"
                        + "; reused=" + (oldController == controller())
                        + "; oldRemoved=" + oldController.isRemoved()
                        + "; wingHasChunkAt=" + level.hasChunkAt(wing)
                        + "; wingAvailable=" + ApplianceService.available(level, wing)
                        + "; dirty=" + entry.dirty + "; lastValidation=" + entry.lastValidation
                        + "; now=" + level.getGameTime());
                assertFuel(controller(), frozen, "root-only reconciliation");
            }
            var loadedState = level.getBlockState(first);
            // All remaining operations happen in this same callback. The fresh owner's watcher
            // never gets a server tick in which it could load the missing side for the test.
            connectOwner(first);
            check(absent(missing), "ordinary owner creation implicitly loaded the missing FULL chunk");
            click(first, new ItemStack(Items.IRON_AXE));
            check(absent(missing), "refused native owner axe force-loaded the missing member chunk");
            check(data().byId(entry.id) == entry && entry.status == ApplianceStructures.Status.COMMITTED
                            && level.getBlockState(first).equals(loadedState),
                    "partial-load refusal changed a loaded member, journal identity or committed status");
            check(countDeeds() == 0 && owner.getInventory().countItem(ApplianceRegistry.TINDER.get()) == 0,
                    "partial-load refusal paid a speculative deed or kindling refund");
            if (!wingFirst) assertFuel(controller(), frozen, "root-only axe refusal");
            level.getChunk(wingFirst ? root : wing); // Explicit final fixture reload.
            check(!absent(rootChunk) && !absent(wingChunk), "explicit second reload did not load both sides");
            check(controller() != oldController, "second load reused the removed controller instance");
            assertFuel(controller(), frozen, "both sides decoded without elapsed-time catch-up");
            check(ApplianceService.matchesAll(level, entry), "real reload changed part identities or geometry");
            click(root, new ItemStack(Items.IRON_AXE));
            check(data().byId(entry.id) == null, "fully loaded native owner axe refused clean teardown");
            check(countDeeds() == 1 && owner.getInventory().countItem(ApplianceRegistry.TINDER.get()) == 1,
                    "fully loaded teardown did not return exactly one deed and one queued unit");
            for (var row : entry.cells.entrySet()) {
                check(level.getBlockState(row.getKey()).equals(row.getValue().original())
                                && ApplianceRoofAdapter.capture(level.getBlockEntity(row.getKey()))
                                        .equals(row.getValue().roofData())
                                && data().at(row.getKey()) == null,
                        "real reload teardown did not restore exact state/payload/index at " + row.getKey());
            }
            click(root, owner.getMainHandItem());
            check(countDeeds() == 1 && owner.getInventory().countItem(ApplianceRegistry.TINDER.get()) == 1,
                    "repeat native axe duplicated the post-reload payout");
            System.out.println("APPLIANCE_CHUNK actual eviction/reload root=" + root + " wing=" + wing
                    + " order=" + (wingFirst ? "wing-first" : "root-first") + " frozen=" + frozen
                    + " actualUnloadEvents=" + unloaded + " oldRemoved=" + oldController.isRemoved());
        }

        ApplianceBlockEntity controller() {
            check(!absent(rootChunk), "test tried to read controller while its chunk was unloaded");
            check(level.getBlockEntity(root) instanceof ApplianceBlockEntity,
                    "actual reloaded root has no registered controller");
            return (ApplianceBlockEntity) level.getBlockEntity(root);
        }

        void assertFuel(ApplianceBlockEntity controller, ApplianceFuel.Snapshot expected, String phase) {
            check(controller.fuel.queuedTinder() == expected.queuedTinder()
                            && controller.fuel.currentFuelTicks() == expected.currentFuelTicks(),
                    phase + " consumed, reset or refunded partial fuel: " + controller.fuel.snapshot());
        }

        int countDeeds() { return owner.getInventory().countItem(ApplianceRegistry.DEEDS.get(VARIANT).get()); }

        void click(BlockPos pos, ItemStack held) {
            owner.setItemInHand(InteractionHand.MAIN_HAND, held);
            owner.gameMode.useItemOn(owner, level, owner.getMainHandItem(), InteractionHand.MAIN_HAND,
                    new BlockHitResult(new Vec3(pos.getX() + .5, pos.getY() + .125, pos.getZ()),
                            Direction.NORTH, pos, false));
            if(held.getItem() instanceof net.minecraft.world.item.AxeItem)
                com.seggellion.britannia_mod.grabbyhands.destruction.GrabbyDestructionSessions.pending(owner.getUUID())
                        .ifPresent(session->com.seggellion.britannia_mod.grabbyhands.destruction.GrabbyDestructionService.confirm(owner,session.sessionId()));
        }

        void disconnect() {
            if (owner == null) return;
            new SurvivalZoneHandler().onLogout(new PlayerEvent.PlayerLoggedOutEvent(owner));
            level.getServer().getPlayerList().remove(owner);
            owner = null;
        }

        void closeLoaded() {
            NeoForge.EVENT_BUS.unregister(this);
            disconnect();
            if (house != null) StructureRegionManager.unregisterStructure(house);
            if (entry != null) {
                data().remove(entry);
                for (var row : entry.cells.entrySet()) {
                    if (!absent(new ChunkPos(row.getKey()))) ApplianceRoofAdapter.restore(level,
                            row.getKey(), row.getValue().original(), row.getValue().roofData());
                }
            }
            for (BlockPos pos : supports) if (!absent(new ChunkPos(pos))) {
                level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS
                        | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS);
            }
        }
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new GameTestAssertException(message);
    }
}
