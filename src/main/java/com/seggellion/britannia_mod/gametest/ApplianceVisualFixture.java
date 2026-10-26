package com.seggellion.britannia_mod.gametest;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.seggellion.britannia_mod.BritanniaMod;
import com.seggellion.britannia_mod.appliance.ApplianceBlockEntity;
import com.seggellion.britannia_mod.appliance.ApplianceFuel;
import com.seggellion.britannia_mod.appliance.ApplianceGeometry;
import com.seggellion.britannia_mod.appliance.ApplianceKind;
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
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.Set;
import java.util.UUID;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.StairsShape;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/**
 * Disposable native-render fixture, never packaged in the production jar (gametest exclusion).
 * It refuses every world except an explicitly named singleplayer Appliance* acceptance world.
 */
@EventBusSubscriber(modid = BritanniaMod.MODID)
public final class ApplianceVisualFixture {
    private static final int FLAGS = Block.UPDATE_ALL | Block.UPDATE_SUPPRESS_DROPS;
    private static final Set<Block> CLEARABLE = Set.of(
            Blocks.AIR, Blocks.CAVE_AIR, Blocks.STONE, Blocks.DIRT, Blocks.GRASS_BLOCK,
            Blocks.GRANITE, Blocks.ANDESITE, Blocks.DIORITE, Blocks.DEEPSLATE);
    private static final List<String> VIEWS = List.of(
            "front", "side", "back", "oblique", "inside", "outside", "cap");
    private static final List<String> STATES = List.of(
            "empty", "loaded", "lit", "extinguished", "exhausted", "level1", "level5", "level10");
    private static final List<String> SLOPE_FAMILIES = List.of("cedar", "thatch", "tile", "slate");
    private static final List<String> FACINGS = List.of("north", "east", "south", "west");

    private ApplianceVisualFixture() {}

    @SubscribeEvent
    public static void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("appliancefixture")
                .requires(source -> source.hasPermission(2))
                .then(Commands.literal("prepare").executes(c -> run(c.getSource(), "prepare", -1, "")))
                .then(Commands.literal("install").executes(c -> run(c.getSource(), "install", -1, "")))
                .then(Commands.literal("status").executes(c -> run(c.getSource(), "status", -1, "")))
                .then(Commands.literal("arm").then(Commands.argument("slot",IntegerArgumentType.integer(0,3))
                        .then(Commands.argument("gesture",StringArgumentType.word()).executes(c->run(c.getSource(),"arm",IntegerArgumentType.getInteger(c,"slot"),StringArgumentType.getString(c,"gesture"))))))
                .then(Commands.literal("redeed")
                        .then(Commands.argument("slot", IntegerArgumentType.integer(0, 3))
                                .executes(c -> run(c.getSource(), "redeed", IntegerArgumentType.getInteger(c, "slot"), ""))))
                .then(Commands.literal("state")
                        .then(Commands.argument("slot", IntegerArgumentType.integer(0, 3))
                                .then(Commands.argument("state", StringArgumentType.word())
                                        .suggests((c, b) -> { STATES.forEach(b::suggest); return b.buildFuture(); })
                                        .executes(c -> run(c.getSource(), "state", IntegerArgumentType.getInteger(c, "slot"), StringArgumentType.getString(c, "state"))))))
                .then(Commands.literal("view")
                        .then(Commands.argument("slot", IntegerArgumentType.integer(0, 3))
                                .then(Commands.argument("view", StringArgumentType.word())
                                        .suggests((c, b) -> { VIEWS.forEach(b::suggest); return b.buildFuture(); })
                                        .executes(c -> run(c.getSource(), "view", IntegerArgumentType.getInteger(c, "slot"), StringArgumentType.getString(c, "view"))))))
                .then(Commands.literal("roof")
                        .then(Commands.argument("slot", IntegerArgumentType.integer(2, 3))
                                .then(Commands.argument("family", StringArgumentType.word())
                                        .suggests((c, b) -> { SLOPE_FAMILIES.forEach(b::suggest); return b.buildFuture(); })
                                        .executes(c -> run(c.getSource(), "roof", IntegerArgumentType.getInteger(c, "slot"), StringArgumentType.getString(c, "family"))))))
                .then(Commands.literal("facing")
                        .then(Commands.argument("slot", IntegerArgumentType.integer(0, 3))
                                .then(Commands.argument("direction", StringArgumentType.word())
                                        .suggests((c, b) -> { FACINGS.forEach(b::suggest); return b.buildFuture(); })
                                        .executes(c -> run(c.getSource(), "facing", IntegerArgumentType.getInteger(c, "slot"), StringArgumentType.getString(c, "direction"))))))
                .then(Commands.literal("content")
                        .then(Commands.argument("slot", IntegerArgumentType.integer(2, 3))
                                .then(Commands.argument("block", StringArgumentType.word())
                                        .suggests((c, b) -> { List.of("cake", "pot", "clear").forEach(b::suggest); return b.buildFuture(); })
                                        .executes(c -> run(c.getSource(), "content", IntegerArgumentType.getInteger(c, "slot"), StringArgumentType.getString(c, "block")))))));
    }

    private static int run(CommandSourceStack source, String action, int slot, String argument)
            throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        ServerLevel level = player.serverLevel();
        boolean disposableDedicated=Boolean.getBoolean("britannia.applianceDedicatedQualification")
                &&source.getServer().isDedicatedServer()&&"127.0.0.1".equals(source.getServer().getLocalIp())
                &&Files.isRegularFile(source.getServer().getWorldPath(LevelResource.ROOT).resolve("APPLIANCE_DISPOSABLE_TEST_WORLD"));
        if ((!source.getServer().isSingleplayer()&&!disposableDedicated)
                || !source.getServer().getWorldData().getLevelName().startsWith("Appliance")
                || level.dimension() != Level.OVERWORLD) {
            source.sendFailure(Component.literal("Fixture refused: use an Appliance… singleplayer world or explicitly marked loopback qualification copy."));
            return 0;
        }
        FixtureData data = data(level);
        try {
            if ("prepare".equals(action)) prepare(source, player, data);
            else {
                require(data.origin != null, "Run /appliancefixture prepare in this disposable world first.");
                require(data.owner.equals(player.getUUID()), "Only the player who prepared this fixture can mutate or view it.");
                registerHouse(level, data);
                switch (action) {
                    case "install" -> {
                        for (int i = 0; i < 4; i++) install(player, data, i);
                        view(player, data, 0, "oblique");
                    }
                    case "state" -> state(player, data, slot, argument);
                    case "arm" -> arm(player,data,slot,argument);
                    case "view" -> view(player, data, slot, argument);
                    case "content" -> content(player, data, slot, argument);
                    case "roof" -> replaceRoof(player, data, slot, argument);
                    case "facing" -> replaceFacing(player, data, slot, argument);
                    case "redeed" -> {
                        redeed(player, data, slot);
                        view(player, data, slot, "outside");
                    }
                    case "status" -> { }
                    default -> throw new IllegalArgumentException("Unknown fixture action.");
                }
            }
            JsonObject metadata = metadata(player, data, action + " " + slot + " " + argument);
            Path output = source.getServer().getWorldPath(LevelResource.ROOT).resolve("appliance-fixture.json");
            Files.writeString(output, new GsonBuilder().setPrettyPrinting().create().toJson(metadata) + "\n");
            source.sendSuccess(() -> Component.literal("Appliance fixture: " + action + " " + slot + " " + argument
                    + "; scene metadata " + output.toAbsolutePath()), false);
            if ("status".equals(action)) source.sendSuccess(() -> Component.literal(metadata.toString()), false);
            return 1;
        } catch (IllegalArgumentException | IllegalStateException | IOException ex) {
            source.sendFailure(Component.literal("Appliance fixture: " + ex.getMessage()));
            return 0;
        }
    }

    private static void prepare(CommandSourceStack source, ServerPlayer player, FixtureData data) {
        if (data.origin != null) {
            require(data.owner.equals(player.getUUID()), "Fixture already belongs to another preparing player.");
            source.sendSuccess(() -> Component.literal("Retaining existing scene at " + data.origin.toShortString()
                    + "; prepare does not reset appliances, content or recovery records."), false);
            registerHouse(player.serverLevel(), data);
            return;
        }
        ServerLevel level = player.serverLevel();
        require(ApplianceStructures.get(level).all().isEmpty() && !ApplianceStructures.get(level).quarantined(),
                "Prepare requires a fresh appliance journal; it never erases installations/recovery data.");
        BlockPos origin = new BlockPos((player.blockPosition().getX() >> 4) * 16, 100,
                (player.blockPosition().getZ() >> 4) * 16);
        require(origin.getY() + 24 < level.getMaxBuildHeight(), "Dimension is too short for this fixture.");
        BlockPos min = origin.offset(0, -1, -6), max = origin.offset(32, 13, 11);
        for (BlockPos pos : BlockPos.betweenClosed(min, max)) {
            require(ApplianceService.available(level, pos), "Scene chunks are not loaded; wait near the player, then retry prepare.");
            require(level.getBlockEntity(pos) == null && CLEARABLE.contains(level.getBlockState(pos).getBlock()),
                    "Scene contains an unexpected block at " + pos.toShortString() + "; choose a fresh empty/flat Appliance world.");
        }
        source.sendSuccess(() -> Component.literal("Preparing disposable box " + min.toShortString() + " through "
                + max.toShortString() + " inclusive; originals are only air/natural terrain. This is not a live-world command."), false);
        for (BlockPos pos : BlockPos.betweenClosed(min, max)) level.setBlock(pos, Blocks.AIR.defaultBlockState(), FLAGS);
        for (int x = 0; x <= 32; x++) for (int z = -6; z <= 11; z++) {
            level.setBlock(origin.offset(x, -1, z), Blocks.STONE_BRICKS.defaultBlockState(), FLAGS);
        }
        data.origin = origin;
        data.owner = player.getUUID();
        data.house = UUID.randomUUID();
        data.setDirty();
        for (int i = 0; i < 4; i++) roofAndFloor(level, data, i);
        registerHouse(level, data);
        level.setDayTime(6000);
        level.setWeatherParameters(0, 6000, false, false);
        view(player, data, 0, "oblique");
    }

    private static void roofAndFloor(ServerLevel level, FixtureData data, int slot) {
        BlockPos root = root(data, slot);
        BlockState floor = slot % 2 == 0 ? BlockRegistry.WOODEN_BOARD_FLOOR.get().defaultBlockState()
                : BlockRegistry.WOODEN_PLANK_FLOOR_SLAB.get().defaultBlockState();
        for (int x = -3; x <= 3; x++) for (int z = -1; z <= 4; z++) {
            level.setBlock(root.offset(x, 5, z), floor, FLAGS);
            if (slot < 2) {
                BlockState roof = (slot == 0 ? BlockRegistry.SLATE_ROOF_FLAT.get() : BlockRegistry.TILE_ROOF_FLAT.get())
                        .defaultBlockState();
                if (roof.hasProperty(VariantTopOnlySlabBlock.VARIATION)) roof = roof.setValue(VariantTopOnlySlabBlock.VARIATION, 4);
                BlockPos p = root.offset(x, 8, z);
                level.setBlock(p, roof, FLAGS);
                require(level.getBlockEntity(p) instanceof AdaptiveRoofBlockEntity, "Adaptive roof BE missing.");
                ((AdaptiveRoofBlockEntity) level.getBlockEntity(p)).setBottomTexture(
                        ResourceLocation.withDefaultNamespace("block/spruce_planks"));
            } else {
                BlockState roof = slopeState(data.slopeFamily(slot));
                // North-facing rise: shaft is local z=1, so its final obstruction is root.y+8.
                level.setBlock(root.offset(x, 9 - z, z), roof, FLAGS);
            }
        }
    }

    private static void registerHouse(ServerLevel level, FixtureData data) {
        BlockPos p = data.origin;
        AABB box = new AABB(p.getX(), p.getY() - 1, p.getZ() - 6,
                p.getX() + 33, p.getY() + 9, p.getZ() + 12);
        StructureRegionManager.registerStructure(new StructureRecord(data.owner, box, box, data.house,
                "visual", "APPLIANCE_VISUAL_FIXTURE", null, 0, level.dimension()));
    }

    /** Change only this fixture's verified panel, never a player's later construction. */
    private static void replaceRoof(ServerPlayer player, FixtureData data, int slot, String family) {
        require(slot >= 2 && slot <= 3 && SLOPE_FAMILIES.contains(family),
                "Roof requires oven slot 2 or 3 and cedar, thatch, tile or slate.");
        ServerLevel level = player.serverLevel();
        BlockPos root = root(data, slot);
        BlockState original = slopeState(data.slopeFamily(slot));
        var installed = entry(player, data, slot);
        if (installed != null) {
            require(installed.status == ApplianceStructures.Status.COMMITTED
                            && ApplianceService.matchesAll(level, installed),
                    "Roof change refused: installation is damaged/unreconciled or has unloaded parts.");
        }
        verifySlopePanel(level, root, original, installed);
        // Production teardown owns contents, fuel, original state/payload and payout preflight.
        // Failure here changes no panel states and never force-removes an occupied oven.
        if (installed != null) redeed(player, data, slot);
        verifySlopePanel(level, root, original, null);

        BlockState replacement = slopeState(family);
        List<BlockPos> changed = new ArrayList<>();
        try {
            for (BlockPos pos : slopePanel(root)) {
                require(ApplianceService.available(level, pos)
                                && level.getBlockState(pos).equals(original) && level.getBlockEntity(pos) == null,
                        "Roof panel changed before mutation at " + pos.toShortString());
                boolean set = level.setBlock(pos, replacement,
                        Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS);
                require(set || level.getBlockState(pos).equals(replacement),
                        "Roof state refused at " + pos.toShortString());
                changed.add(pos);
            }
            verifySlopePanel(level, root, replacement, null);
            for (BlockPos pos : slopePanel(root)) level.updateNeighborsAt(pos, replacement.getBlock());
            verifySlopePanel(level, root, replacement, null);
        } catch (RuntimeException failure) {
            // Restore only exact fixture-written states; an unrelated callback edit is preserved.
            for (int i = changed.size() - 1; i >= 0; i--) {
                BlockPos pos = changed.get(i);
                if (ApplianceService.available(level, pos) && level.getBlockState(pos).equals(replacement)
                        && level.getBlockEntity(pos) == null) {
                    level.setBlock(pos, original,
                            Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS);
                }
            }
            throw new IllegalStateException("Roof switch incomplete; unrelated edits preserved. "
                    + "Expected family remains " + data.slopeFamily(slot) + ". " + failure.getMessage(), failure);
        }
        data.slopeFamilies[slot - 2] = family;
        data.setDirty();
        install(player, data, slot);
        view(player, data, slot, "outside");
    }

    private static List<BlockPos> slopePanel(BlockPos root) {
        List<BlockPos> positions = new ArrayList<>(42);
        for (int x = -3; x <= 3; x++) for (int z = -1; z <= 4; z++) {
            positions.add(root.offset(x, 9 - z, z));
        }
        return positions;
    }

    private static void verifySlopePanel(ServerLevel level, BlockPos root, BlockState expected,
            ApplianceStructures.Installation installation) {
        for (BlockPos pos : slopePanel(root)) {
            require(ApplianceService.available(level, pos),
                    "Roof panel is not loaded at " + pos.toShortString());
            var member = installation == null ? null : installation.cells.get(pos);
            if (member != null) {
                require(member.original().equals(expected) && member.roofData().isEmpty()
                                && ApplianceService.matches(level, pos, member, installation),
                        "Installed roof original is not the expected fixture family at " + pos.toShortString());
            } else {
                require(level.getBlockState(pos).equals(expected) && level.getBlockEntity(pos) == null
                                && ApplianceRoofAdapter.isSlope(level.getBlockState(pos)),
                        "Unrelated or altered roof panel at " + pos.toShortString() + "; refusing overwrite.");
            }
        }
    }

    private static BlockState slopeState(String family) {
        require(SLOPE_FAMILIES.contains(family), "Unknown persisted fixture roof family: " + family);
        Block roof = switch (family) {
            case "cedar" -> BlockRegistry.CEDAR_ROOF.get();
            case "thatch" -> BlockRegistry.THATCH_ROOF.get();
            case "tile" -> BlockRegistry.TILE_ROOF.get();
            default -> BlockRegistry.SLATE_ROOF.get();
        };
        return roof.defaultBlockState().setValue(StairBlock.FACING, Direction.NORTH)
                .setValue(StairBlock.HALF, Half.BOTTOM).setValue(StairBlock.SHAPE, StairsShape.STRAIGHT)
                .setValue(StairBlock.WATERLOGGED, false);
    }

    private static void install(ServerPlayer player, FixtureData data, int slot) {
        ServerLevel level = player.serverLevel();
        BlockPos root = root(data, slot);
        if (ApplianceStructures.get(level).at(root) != null) return;
        ApplianceVariant variant = ApplianceVariant.values()[slot];
        Direction facing = data.facing(slot);
        standForUse(player, root, facing, 0);
        ItemStack deed = new ItemStack(ApplianceRegistry.DEEDS.get(variant).get());
        player.setItemInHand(InteractionHand.MAIN_HAND, deed);
        player.lookAt(EntityAnchorArgument.Anchor.EYES, Vec3.atCenterOf(root.below()).relative(Direction.UP, .5));
        player.setOldPosAndRot();
        require(player.getDirection().getOpposite() == facing,
                "Settled server view did not select requested facing " + facing.getName());
        InteractionResult nativeAction = player.gameMode.useItemOn(player, level, deed, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(root.below()).relative(Direction.UP, .5), Direction.UP, root.below(), false));
        require(nativeAction.consumesAction(), "Native deed action did not consume its gesture for slot " + slot);
        require(ApplianceService.requestPlacement(player, root.below()), "Validated placement intent refused slot " + slot + "; inspect action-bar error.");
        var installed = ApplianceStructures.get(level).at(root);
        require(installed != null && installed.variant == variant && installed.facing == facing,
                "Placement did not produce the requested variant/facing.");
        player.containerMenu.broadcastChanges();
    }

    private static void replaceFacing(ServerPlayer player, FixtureData data, int slot, String direction) {
        Direction selected = horizontalFacing(direction);
        var installed = requiredEntry(player, data, slot);
        require(installed.variant == ApplianceVariant.values()[slot],
                "Facing change refused: slot variant does not match its prepared fixture.");
        // The normal owner axe owns content/damage/availability refusal and exact restoration.
        // A refused teardown leaves selection and the existing installation untouched.
        redeed(player, data, slot);
        data.facings[slot] = selected.getName();
        data.setDirty();
        // Roof panels keep their real north-facing geometry. The production planner discovers
        // the selected facing's shifted shaft through those existing supported roof cells.
        install(player, data, slot);
        view(player, data, slot, "front");
    }

    private static Direction horizontalFacing(String value) {
        require(FACINGS.contains(value), "Facing must be north, east, south or west: " + value);
        return Direction.byName(value);
    }

    private static void state(ServerPlayer player, FixtureData data, int slot, String state) {
        require(STATES.contains(state), "Unknown fixture fuel state.");
        if ("empty".equals(state)) {
            if (entry(player, data, slot) != null) redeed(player, data, slot);
            install(player, data, slot);
        } else {
            var e = requiredEntry(player, data, slot);
            var controller = controller(player.serverLevel(), e);
            if ("loaded".equals(state) || "extinguished".equals(state)) {
                if (controller.fuel.ignited()) extinguish(player, e);
                if ("loaded".equals(state) && !controller.fuel.hasWood()) click(player, e,
                        new ItemStack(ApplianceRegistry.TINDER.get()));
            } else {
                if (!controller.fuel.hasWood()) click(player, e, new ItemStack(ApplianceRegistry.TINDER.get()));
                if (!controller.fuel.ignited()) click(player, e, new ItemStack(Items.FLINT_AND_STEEL));
                require(controller.fuel.ignited(), "Ignition refused; inspect flue/ownership feedback.");
                if(state.startsWith("level")){
                    int target=Integer.parseInt(state.substring(5));
                    require(controller.fireLevel()<=target,"Clear/reset the fixture before requesting a lower level; no fuel is silently removed.");
                    for(int added=0;controller.fireLevel()<target&&added<10;added++)click(player,e,new ItemStack(ApplianceRegistry.TINDER.get()));
                    require(controller.fireLevel()==target,"Native stoking failed to reach the requested fuel-derived band.");
                }
                if ("exhausted".equals(state)) {
                    // Deliberate state-setup acceleration, not a claim of wall-clock timing evidence.
                    int consumed = 0;
                    while (controller.fuel.ignited() && consumed <= ApplianceFuel.MAX_UNITS * ApplianceFuel.TICKS_PER_TINDER) {
                        controller.fuel.tick(true); consumed++;
                    }
                    require(!controller.fuel.hasWood(), "Accelerated exhaustion did not reach an empty budget.");
                    controller.synchronize();
                    ApplianceService.refresh(player.serverLevel(), e, false);
                }
            }
        }
        view(player, data, slot, "front");
    }

    private static void extinguish(ServerPlayer player, ApplianceStructures.Installation e) {
        standForUse(player, e.root, e.facing, 0);
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        player.setShiftKeyDown(true);
        try { nativeClick(player, actionPart(e), e.facing, ItemStack.EMPTY); }
        finally { player.setShiftKeyDown(false); }
        require(!controller(player.serverLevel(), e).fuel.ignited(), "Native sneak-empty extinguish did not stop the fire.");
    }

    private static void click(ServerPlayer player, ApplianceStructures.Installation e, ItemStack held) {
        standForUse(player, e.root, e.facing, 0);
        nativeClick(player, actionPart(e), e.facing, held);
    }

    private static void nativeClick(ServerPlayer player, BlockPos pos, Direction face, ItemStack held) {
        require(ApplianceService.available(player.serverLevel(), pos), "Fixture action part is not loaded.");
        player.setItemInHand(InteractionHand.MAIN_HAND, held);
        player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        player.gameMode.useItemOn(player, player.serverLevel(), held, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(pos).relative(face, .5), face, pos, false));
        player.containerMenu.broadcastChanges();
    }

    private static void redeed(ServerPlayer player, FixtureData data, int slot) {
        var e = requiredEntry(player, data, slot);
        click(player, e, new ItemStack(Items.IRON_AXE));
        require(ApplianceStructures.get(player.serverLevel()).at(e.root) == null,
                "Native owner axe refused removal (occupied cavity, damage or recovery); no reset performed.");
        for (var row : e.cells.entrySet()) {
            require(player.serverLevel().getBlockState(row.getKey()).equals(row.getValue().original())
                    && ApplianceRoofAdapter.capture(player.serverLevel().getBlockEntity(row.getKey())).equals(row.getValue().roofData()),
                    "Teardown did not restore original state/BottomTexture at " + row.getKey().toShortString());
        }
        data.lastTeardown = slot;
        data.restoredCells = e.cells.size();
        data.setDirty();
    }

    private static void content(ServerPlayer player, FixtureData data, int slot, String content) {
        var e = requiredEntry(player, data, slot);
        require(e.variant.kind() == ApplianceKind.OVEN, "Only oven slots have content chambers.");
        require(List.of("cake", "pot", "clear").contains(content), "Content must be cake, pot or clear.");
        ServerLevel level = player.serverLevel();
        BlockPos cavity = ApplianceGeometry.cavity(e.root, e.facing);
        standForUse(player, e.root, e.facing, 1);
        require(ApplianceService.available(level, cavity) && ApplianceService.available(level, cavity.below()),
                "Fixture content cell or its support is not loaded.");
        BlockState existing = level.getBlockState(cavity);
        if (!existing.isAir()) {
            require(existing.is(Blocks.CAKE) || existing.is(Blocks.FLOWER_POT),
                    "Cavity holds an unrelated block; remove it normally. Fixture will not erase it.");
            // House rules intentionally refuse bare-handed removal even for its owner.
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_PICKAXE));
            require(player.gameMode.destroyBlock(cavity), "Native content-block removal was refused.");
        }
        if (!"clear".equals(content)) {
            ItemStack stack = new ItemStack("cake".equals(content) ? Items.CAKE : Items.FLOWER_POT);
            player.setItemInHand(InteractionHand.MAIN_HAND, stack);
            player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
            player.gameMode.useItemOn(player, level, stack, InteractionHand.MAIN_HAND,
                    new BlockHitResult(Vec3.atCenterOf(cavity.below()).relative(Direction.UP, .5), Direction.UP, cavity.below(), false));
            require(level.getBlockState(cavity).is("cake".equals(content) ? Blocks.CAKE : Blocks.FLOWER_POT),
                    "Native content placement refused; cavity is not being substituted by a debug model.");
            require(ApplianceStructures.get(level).at(cavity) == null, "Content cell unexpectedly belongs to appliance membership.");
        }
        player.containerMenu.broadcastChanges();
        view(player, data, slot, "oblique");
    }

    private static void standForUse(ServerPlayer player, BlockPos root, Direction facing, int rise) {
        Vec3 front = Vec3.atCenterOf(root).relative(facing, 3);
        require(ApplianceService.available(player.serverLevel(), BlockPos.containing(front.x, root.getY() + rise, front.z)),
                "Fixture use position is not loaded; approach the scene and wait before retrying.");
        player.setGameMode(GameType.ADVENTURE);
        player.teleportTo(front.x, root.getY() + rise, front.z);
        SurvivalZoneHandler.applyTo(player);
    }
    /** Test setup only: equip/aim. The client driver must perform the native use and packets. */
    private static void arm(ServerPlayer player,FixtureData data,int slot,String gesture){
        require(List.of("deed","tinder","flint","axe","empty").contains(gesture),"Unknown native wire gesture");
        BlockPos root=root(data,slot);var e=entry(player,data,slot);Direction facing=e==null?data.facing(slot):e.facing;
        require((e==null)==gesture.equals("deed"),"Deed needs an empty slot; controls need an existing installation");
        standForUse(player,root,facing,0);BlockPos target;Direction face;Vec3 hit;
        if(gesture.equals("deed")){target=root.below();face=Direction.UP;hit=Vec3.atCenterOf(target).relative(Direction.UP,.5);}
        else{
            boolean hearth=e.geometryVersion==3&&e.variant.kind()==ApplianceKind.FIREPLACE;
            target=hearth?ApplianceGeometry.world(root,facing,new BlockPos(0,0,-1)):root;face=facing;
            hit=hearth?Vec3.atLowerCornerOf(target).add(.5,.125,.5):Vec3.atCenterOf(root).relative(facing,.5).multiply(1,0,1).add(0,root.getY()+.125,0);
        }
        ItemStack held=switch(gesture){case "deed"->new ItemStack(ApplianceRegistry.DEEDS.get(ApplianceVariant.values()[slot]).get());case "tinder"->new ItemStack(ApplianceRegistry.TINDER.get());case "flint"->new ItemStack(Items.FLINT_AND_STEEL);case "axe"->new ItemStack(Items.IRON_AXE);default->ItemStack.EMPTY;};
        player.setItemInHand(InteractionHand.MAIN_HAND,held);player.setItemInHand(InteractionHand.OFF_HAND,ItemStack.EMPTY);
        player.lookAt(EntityAnchorArgument.Anchor.EYES,hit);player.setOldPosAndRot();player.containerMenu.broadcastChanges();
        data.armedPos=target;data.armedFace=face;data.armedHit=hit;data.armedGesture=gesture;
    }

    private static void view(ServerPlayer player, FixtureData data, int slot, String view) {
        require(VIEWS.contains(view), "View must be " + String.join(", ", VIEWS));
        BlockPos root = root(data, slot);
        var e = entry(player, data, slot);
        Direction facing = e == null ? data.facing(slot) : e.facing;
        // Author the existing cameras in the north-facing frame, then rotate both feet/target.
        // The cap's actual Y can vary because roof panels retain their north-oriented slopes.
        BlockPos cap = e == null ? root.offset(0, 10, 1)
                : new BlockPos(root.getX(), e.terminal.getY(), root.getZ() + 1);
        Vec3 target = new Vec3(root.getX() + .5, root.getY() + 4.5, root.getZ() + 1);
        Vec3 camera;
        switch (view) {
            case "front" -> camera = new Vec3(root.getX() + .5, root.getY() + 1.5, root.getZ() - 8.5);
            case "side" -> {
                camera = new Vec3(root.getX()+5.9,root.getY()+1.1,root.getZ()+1.5);
                target = new Vec3(root.getX()+.5,root.getY()+2,root.getZ()+1.5);
            }
            case "back" -> camera = new Vec3(root.getX() + .5, root.getY() + 2.5, root.getZ() + 10);
            case "inside" -> {
                camera = new Vec3(root.getX() - 2.5, root.getY() + 5.8, root.getZ() - .5);
                target = new Vec3(root.getX() + .5, root.getY() + 7.5, root.getZ() + 1.5);
            }
            case "outside" -> {
                camera = new Vec3(root.getX() + 4.8, root.getY() + 10.5, root.getZ() - 4.5);
                target = new Vec3(root.getX() + .5, root.getY() + 8.8, root.getZ() + 1.5);
            }
            case "cap" -> {
                camera = new Vec3(cap.getX() + 3.7, cap.getY() + 1.3, cap.getZ() - 3.2);
                target = Vec3.atCenterOf(cap).add(0, .4, 0);
            }
            default -> camera = new Vec3(root.getX() + 7, root.getY() + 3.5, root.getZ() - 7);
        }
        camera = rotateCamera(root, facing, camera);
        target = rotateCamera(root, facing, target);
        player.setGameMode(GameType.CREATIVE);
        player.getAbilities().flying = true;
        player.onUpdateAbilities();
        player.teleportTo(camera.x, camera.y, camera.z);
        player.lookAt(EntityAnchorArgument.Anchor.EYES, target);
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        player.containerMenu.broadcastChanges();
        data.lastView = slot + ":" + view;
        data.setDirty();
    }

    private static Vec3 rotateCamera(BlockPos root, Direction facing, Vec3 northPoint) {
        double centerX = root.getX() + .5, centerZ = root.getZ() + .5;
        double localX = northPoint.x - centerX, localZ = northPoint.z - centerZ;
        Direction right = facing.getClockWise(), back = facing.getOpposite();
        return new Vec3(centerX + right.getStepX() * localX + back.getStepX() * localZ,
                northPoint.y, centerZ + right.getStepZ() * localX + back.getStepZ() * localZ);
    }

    private static BlockPos actionPart(ApplianceStructures.Installation e) {
        return ApplianceGeometry.world(e.root, e.facing, new BlockPos(-1, 1, 0));
    }

    private static BlockPos root(FixtureData data, int slot) { return data.origin.offset(4 + slot * 8, 0, 2); }
    private static ApplianceStructures.Installation entry(ServerPlayer player, FixtureData data, int slot) {
        return ApplianceStructures.get(player.serverLevel()).at(root(data, slot));
    }
    private static ApplianceStructures.Installation requiredEntry(ServerPlayer player, FixtureData data, int slot) {
        var e = entry(player, data, slot);
        require(e != null, "Slot " + slot + " is not installed; run /appliancefixture install.");
        return e;
    }
    private static ApplianceBlockEntity controller(ServerLevel level, ApplianceStructures.Installation e) {
        require(level.getBlockEntity(e.root) instanceof ApplianceBlockEntity, "Missing controller.");
        return (ApplianceBlockEntity) level.getBlockEntity(e.root);
    }
    private static void require(boolean condition, String message) {
        if (!condition) throw new IllegalStateException(message);
    }

    private static JsonObject metadata(ServerPlayer player, FixtureData data, String action) {
        JsonObject result = new JsonObject();
        result.addProperty("fixture_schema", 1);
        result.addProperty("world", player.server.getWorldData().getLevelName());
        result.addProperty("dimension", player.level().dimension().location().toString());
        result.addProperty("last_action", action);
        result.addProperty("last_view", data.lastView);
        result.addProperty("game_time", player.serverLevel().getGameTime());
        result.addProperty("fixture_owner", data.owner.toString());
        result.addProperty("fixture_house", data.house.toString());
        result.addProperty("origin", data.origin.toShortString());
        result.addProperty("last_successful_redeed_slot", data.lastTeardown);
        result.addProperty("last_restored_cell_count", data.restoredCells);
        if(data.armedPos!=null){result.addProperty("armed_pos",data.armedPos.toShortString());result.addProperty("armed_face",data.armedFace.getSerializedName());result.addProperty("armed_gesture",data.armedGesture);JsonArray armedHit=new JsonArray();armedHit.add(data.armedHit.x);armedHit.add(data.armedHit.y);armedHit.add(data.armedHit.z);result.add("armed_hit",armedHit);}
        Properties build = new Properties();
        try (InputStream in = ApplianceVisualFixture.class.getResourceAsStream("/britannia_mod_build.properties")) {
            if (in != null) build.load(in);
        } catch (IOException ignored) { }
        result.addProperty("git_head", build.getProperty("git.head", "unavailable"));
        result.addProperty("git_branch", build.getProperty("git.branch", "unavailable"));
        JsonObject camera = new JsonObject();
        camera.addProperty("x", player.getX()); camera.addProperty("y", player.getY()); camera.addProperty("z", player.getZ());
        camera.addProperty("yaw", player.getYRot()); camera.addProperty("pitch", player.getXRot());
        result.add("camera", camera);
        JsonArray slots = new JsonArray();
        for (int i = 0; i < 4; i++) {
            JsonObject row = new JsonObject();
            ApplianceVariant v = ApplianceVariant.values()[i];
            row.addProperty("slot", i); row.addProperty("variant", v.id());
            row.addProperty("root", root(data, i).toShortString());
            row.addProperty("selected_facing", data.facing(i).getName());
            row.addProperty("roof", i < 2 ? (i == 0 ? "slate_roof_flat variation4 decorated" : "tile_roof_flat decorated")
                    : data.slopeFamily(i) + "_roof bottom straight north");
            if (i >= 2) row.addProperty("roof_family", data.slopeFamily(i));
            row.addProperty("floor", i % 2 == 0 ? "wooden_board_floor" : "wooden_plank_floor_slab");
            var e = entry(player, data, i);
            row.addProperty("facing", (e == null ? data.facing(i) : e.facing).getName());
            row.addProperty("installed", e != null);
            if (e != null) {
                row.addProperty("installation_uuid", e.id.toString()); row.addProperty("terminal", e.terminal.toShortString());
                row.addProperty("status", e.status.name()); row.addProperty("dirty", e.dirty);
                row.addProperty("geometry_version",e.geometryVersion);row.addProperty("owned_cells",e.cells.size());row.addProperty("retained_contacts",e.retained.size());
                if (player.serverLevel().getBlockEntity(e.root) instanceof ApplianceBlockEntity root) {
                    row.addProperty("controller_present", true);
                    row.addProperty("queued_tinder", root.fuel.queuedTinder());
                    row.addProperty("current_fuel_ticks", root.fuel.currentFuelTicks()); row.addProperty("ignited", root.fuel.ignited());
                    row.addProperty("fire_level",root.fireLevel());row.addProperty("heat_output_01",root.heatOutput01());
                } else row.addProperty("controller_present", false);
                if (v.kind() == ApplianceKind.OVEN) row.addProperty("cavity_content",
                        player.serverLevel().getBlockState(ApplianceGeometry.cavity(e.root, e.facing)).toString());
            }
            slots.add(row);
        }
        result.add("slots", slots);
        return result;
    }

    private static FixtureData data(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(new SavedData.Factory<>(FixtureData::new, FixtureData::load),
                "appliance_visual_fixture");
    }

    public static final class FixtureData extends SavedData {
        BlockPos origin;
        UUID owner, house;
        String lastView = "unviewed";
        final String[] slopeFamilies = {"cedar", "thatch"};
        final String[] facings = {"north", "north", "north", "north"};
        int lastTeardown = -1, restoredCells;
        BlockPos armedPos;Direction armedFace;Vec3 armedHit;String armedGesture;

        String slopeFamily(int slot) {
            require(slot == 2 || slot == 3, "Only slots 2 and 3 have switchable slope roofs.");
            return slopeFamilies[slot - 2];
        }

        Direction facing(int slot) {
            require(slot >= 0 && slot < facings.length, "Fixture slot must be 0 through 3.");
            return horizontalFacing(facings[slot]);
        }

        static FixtureData load(CompoundTag tag, HolderLookup.Provider provider) {
            FixtureData data = new FixtureData();
            if (tag.contains("Origin") && tag.hasUUID("Owner") && tag.hasUUID("House")) {
                data.origin = BlockPos.of(tag.getLong("Origin")); data.owner = tag.getUUID("Owner"); data.house = tag.getUUID("House");
                data.lastView = tag.getString("View"); data.lastTeardown = tag.getInt("LastTeardown"); data.restoredCells = tag.getInt("RestoredCells");
                // Missing fields are legacy cedar/thatch scenes. Malformed existing values are
                // retained so slopeState refuses them instead of guessing and overwriting a roof.
                if (tag.contains("Roof2")) data.slopeFamilies[0] = tag.getString("Roof2");
                if (tag.contains("Roof3")) data.slopeFamilies[1] = tag.getString("Roof3");
                // Older fixtures have no Facing fields and remain north-facing. Invalid present
                // values are retained and refused by facing(), never silently reset to north.
                for (int slot = 0; slot < data.facings.length; slot++) {
                    if (tag.contains("Facing" + slot)) data.facings[slot] = tag.getString("Facing" + slot);
                }
            }
            return data;
        }
        @Override public CompoundTag save(CompoundTag tag, HolderLookup.Provider provider) {
            if (origin != null) {
                tag.putLong("Origin", origin.asLong()); tag.putUUID("Owner", owner); tag.putUUID("House", house);
                tag.putString("View", lastView); tag.putInt("LastTeardown", lastTeardown); tag.putInt("RestoredCells", restoredCells);
                tag.putString("Roof2", slopeFamilies[0]); tag.putString("Roof3", slopeFamilies[1]);
                for (int slot = 0; slot < facings.length; slot++) tag.putString("Facing" + slot, facings[slot]);
            }
            return tag;
        }
    }
}
