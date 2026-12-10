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
import com.seggellion.britannia_mod.appliance.ApplianceCorrectedGeometry;
import com.seggellion.britannia_mod.appliance.ApplianceKind;
import com.seggellion.britannia_mod.appliance.ApplianceRegistry;
import com.seggellion.britannia_mod.appliance.ApplianceRoofAdapter;
import com.seggellion.britannia_mod.appliance.ApplianceService;
import com.seggellion.britannia_mod.appliance.ApplianceStructures;
import com.seggellion.britannia_mod.appliance.ApplianceVariant;
import com.seggellion.britannia_mod.block.VariantTopOnlySlabBlock;
import com.seggellion.britannia_mod.block.entity.AdaptiveRoofBlockEntity;
import com.seggellion.britannia_mod.registry.BlockRegistry;
import com.seggellion.britannia_mod.registry.ItemRegistry;
import com.seggellion.britannia_mod.structure.StructureRecord;
import com.seggellion.britannia_mod.structure.StructureRegionManager;
import com.seggellion.britannia_mod.structure.SurvivalZoneHandler;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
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
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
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
    private static final org.slf4j.Logger LOG=com.mojang.logging.LogUtils.getLogger();
    private static final int FLAGS = Block.UPDATE_ALL | Block.UPDATE_SUPPRESS_DROPS;
    private static final Set<Block> CLEARABLE = Set.of(
            Blocks.AIR, Blocks.CAVE_AIR, Blocks.STONE, Blocks.DIRT, Blocks.GRASS_BLOCK,
            Blocks.GRANITE, Blocks.ANDESITE, Blocks.DIORITE, Blocks.DEEPSLATE);
    private static final List<String> VIEWS = List.of(
            "front", "side", "back", "oblique", "inside", "outside", "cap", "upslope");
    private static final List<String> STATES = List.of(
            "empty", "loaded", "lit", "extinguished", "exhausted", "level1", "level3", "level5", "level8", "level10");
    private static final List<String> SLOPE_FAMILIES = List.of("cedar", "thatch", "tile", "slate");
    private static final List<String> FACINGS = List.of("north", "east", "south", "west");

    private ApplianceVisualFixture() {}

    @SubscribeEvent
    public static void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("appliancefixture")
                .requires(source -> source.hasPermission(2))
                .then(Commands.literal("prepare").executes(c -> run(c.getSource(), "prepare", -1, "")))
                .then(Commands.literal("prepareboundary").executes(c -> run(c.getSource(), "prepareboundary", -1, "")))
                .then(Commands.literal("install").executes(c -> run(c.getSource(), "install", -1, "")))
                .then(Commands.literal("status").executes(c -> run(c.getSource(), "status", -1, "")))
                .then(Commands.literal("decay").then(Commands.argument("slot",IntegerArgumentType.integer(0,3))
                        .then(Commands.argument("ticks",IntegerArgumentType.integer(1,ApplianceFuel.MAX_ACTIVE_TICKS))
                                .executes(c->run(c.getSource(),"decay",IntegerArgumentType.getInteger(c,"slot"),Integer.toString(IntegerArgumentType.getInteger(c,"ticks")))))))
                .then(Commands.literal("arm").then(Commands.argument("slot",IntegerArgumentType.integer(0,3))
                        .then(Commands.argument("gesture",StringArgumentType.word()).executes(c->run(c.getSource(),"arm",IntegerArgumentType.getInteger(c,"slot"),StringArgumentType.getString(c,"gesture"))))))
                .then(Commands.literal("wall")
                        .then(Commands.argument("slot", IntegerArgumentType.integer(0, 3))
                                .then(Commands.argument("mode", StringArgumentType.word())
                                        .suggests((c, b) -> { List.of("on", "off").forEach(b::suggest); return b.buildFuture(); })
                                        .executes(c -> run(c.getSource(), "wall", IntegerArgumentType.getInteger(c, "slot"),
                                                StringArgumentType.getString(c, "mode"))))))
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
                .then(Commands.literal("domefacing")
                        .then(Commands.argument("slot",IntegerArgumentType.integer(2,3))
                                .then(Commands.argument("direction",StringArgumentType.word())
                                        .executes(c->run(c.getSource(),"domefacing",IntegerArgumentType.getInteger(c,"slot"),StringArgumentType.getString(c,"direction"))))))
                .then(Commands.literal("facing")
                        .then(Commands.argument("slot", IntegerArgumentType.integer(0, 3))
                                .then(Commands.argument("direction", StringArgumentType.word())
                                        .suggests((c, b) -> { FACINGS.forEach(b::suggest); return b.buildFuture(); })
                                        .executes(c -> run(c.getSource(), "facing", IntegerArgumentType.getInteger(c, "slot"), StringArgumentType.getString(c, "direction"))))))
                .then(Commands.literal("content")
                        .then(Commands.argument("slot", IntegerArgumentType.integer(2, 3))
                                .then(Commands.argument("block", StringArgumentType.word())
                                        .suggests((c, b) -> { List.of("cake", "pot", "wool", "clear").forEach(b::suggest); return b.buildFuture(); })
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
                || !(source.getServer().getWorldData().getLevelName().startsWith("Appliance")
                        || source.getServer().isSingleplayer() && source.getServer().getWorldData().getLevelName().equals("Tier 0 Palm Art"))
                || level.dimension() != Level.OVERWORLD) {
            source.sendFailure(Component.literal("Fixture refused: use an Applianceâ€¦ singleplayer world or explicitly marked loopback qualification copy."));
            return 0;
        }
        FixtureData data = data(level);
        try {
            require(data.wallFailureRaw == null || "status".equals(action),
                    "Malformed wall fixture data is quarantined; original NBT and world blocks are preserved.");
            if ("prepare".equals(action) || "prepareboundary".equals(action))
                prepare(source, player, data, "prepareboundary".equals(action));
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
                    case "decay" -> decay(player,data,slot,Integer.parseInt(argument));
                    case "arm" -> arm(player,data,slot,argument);
                    case "view" -> view(player, data, slot, argument);
                    case "content" -> content(player, data, slot, argument);
                    case "roof" -> replaceRoof(player, data, slot, argument);
                    case "facing" -> replaceFacing(player, data, slot, argument);
                    case "domefacing" -> replaceDomeFacing(player,data,slot,argument);
                    case "wall" -> wall(player, data, slot, argument);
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

    private static void prepare(CommandSourceStack source, ServerPlayer player, FixtureData data, boolean boundary) {
        require(!boundary || data.origin == null, "Boundary preparation requires a fresh fixture; existing scene positions are never relocated.");
        data.stride(); // Reject malformed persisted stride before any scene write.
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
        BlockPos origin = new BlockPos((player.blockPosition().getX() >> 4) * 16 + (boundary ? 11 : 0), boundary ? 108 : 100,
                (player.blockPosition().getZ() >> 4) * 16 + (boundary ? 13 : 0));
        int width = boundary ? 64 : 32;
        require(origin.getY() + 24 < level.getMaxBuildHeight(), "Dimension is too short for this fixture.");
        BlockPos min = origin.offset(0, -1, -6), max = origin.offset(width, 13, 11);
        for (BlockPos pos : BlockPos.betweenClosed(min, max)) {
            require(ApplianceService.available(level, pos), "Scene chunks are not loaded; wait near the player, then retry prepare.");
            require(level.getBlockEntity(pos) == null && CLEARABLE.contains(level.getBlockState(pos).getBlock()),
                    "Scene contains an unexpected block at " + pos.toShortString() + "; choose a fresh empty/flat Appliance world.");
        }
        source.sendSuccess(() -> Component.literal("Preparing disposable box " + min.toShortString() + " through "
                + max.toShortString() + " inclusive; originals are only air/natural terrain. This is not a live-world command."), false);
        for (BlockPos pos : BlockPos.betweenClosed(min, max)) level.setBlock(pos, Blocks.AIR.defaultBlockState(), FLAGS);
        for (int x = 0; x <= width; x++) for (int z = -6; z <= 11; z++) {
            level.setBlock(origin.offset(x, -1, z), Blocks.STONE_BRICKS.defaultBlockState(), FLAGS);
        }
        data.origin = origin;
        data.stride = boundary ? 16 : 8;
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
                p.getX() + data.sceneWidth() + 1, p.getY() + 9, p.getZ() + 12);
        StructureRegionManager.registerStructure(new StructureRecord(data.owner, box, box, data.house,
                "visual", "APPLIANCE_VISUAL_FIXTURE", null, 0, level.dimension()));
    }

    /** Change only this fixture's verified panel, never a player's later construction. */
    private static void replaceRoof(ServerPlayer player, FixtureData data, int slot, String family) {
        require(!data.walls.containsKey(slot), "Turn the fixture wall off before changing its roof panel.");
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
        WallFixture wall = data.walls.get(slot);
        if (wall != null) {
            require("ACTIVE".equals(wall.phase) && wall.facing == data.facing(slot),
                    "Wall fixture is incomplete or its saved facing changed; installation refused.");
            verifyAuthoredWall(level, wall, true);
        }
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
        require(!data.walls.containsKey(slot), "Turn the fixture wall off before changing its facing.");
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

    /** Focused geometry capture setup, not client warning/packet qualification. */
    private static void replaceDomeFacing(ServerPlayer player,FixtureData data,int slot,String direction){
        require(slot>=2&&!data.walls.containsKey(slot),"Only free oven capture slots may be replaced");
        Direction selected=horizontalFacing(direction);
        var e=requiredEntry(player,data,slot);
        standForUse(player,e.root,e.facing,0);
        player.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.STONE_AXE));
        require(ApplianceService.redeedRefusal(player.serverLevel(),player,e).isEmpty(),"Capture replacement refused by normal owner/content policy");
        // Issue one exact fixture session and pass it through the production consume and
        // revalidation transaction. No client prompt is fabricated or dismissed here.
        var target=new com.seggellion.britannia_mod.grabbyhands.destruction.GrabbyDestructionSession.ApplianceTarget(player.level().dimension(),e.id,e.root);
        var session=com.seggellion.britannia_mod.grabbyhands.destruction.GrabbyDestructionSessions.issueAppliance(player.getUUID(),e.root,
                player.serverLevel().getBlockState(e.root),player.getMainHandItem(),target,System.currentTimeMillis());
        var dropsBefore=fixtureDrops(player.serverLevel(),e.root);
        com.seggellion.britannia_mod.grabbyhands.destruction.GrabbyDestructionService.confirm(player,session.sessionId());
        discardNewFixtureDrops(player.serverLevel(),e.root,dropsBefore);
        require(ApplianceStructures.get(player.serverLevel()).byId(e.id)==null,"Confirmed capture restoration failed");
        for(var row:e.cells.entrySet())require(player.serverLevel().getBlockState(row.getKey()).equals(row.getValue().original())
                &&ApplianceRoofAdapter.capture(player.serverLevel().getBlockEntity(row.getKey())).equals(row.getValue().roofData()),"Capture restoration mismatch");
        data.facings[slot]=selected.getName();data.setDirty();install(player,data,slot);view(player,data,slot,"front");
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
                    // State preparation is explicitly accelerated simulation, not player-transition evidence.
                    long desired=(long)target*ApplianceFuel.TICKS_PER_TINDER;
                    for(int added=0;controller.fuel.remainingActiveTicks()<desired&&added<ApplianceFuel.MAX_UNITS;added++){
                        if(controller.fuel.remainingActiveTicks()>ApplianceFuel.MAX_ACTIVE_TICKS-ApplianceFuel.TICKS_PER_TINDER)break;
                        click(player,e,new ItemStack(ApplianceRegistry.TINDER.get()));
                    }
                    int consumed=0;
                    while(controller.fuel.remainingActiveTicks()>desired&&controller.fuel.ignited()) {controller.fuel.tick(true);consumed++;}
                    controller.synchronize();ApplianceService.refresh(player.serverLevel(),e,controller.fuel.ignited());
                    require(controller.fireLevel()==target,"Fuel-derived stage setup refused; reset the fixture if a whole unit cannot fit.");
                    LOG.info("APPLIANCE_POLISH_STAGE_SETUP slot={} stage={} accelerated_active_ticks={} remaining={}",slot,target,consumed,controller.fuel.remainingActiveTicks());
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

    private static void decay(ServerPlayer player,FixtureData data,int slot,int ticks){
        var e=requiredEntry(player,data,slot);var root=controller(player.serverLevel(),e);
        require(ticks>0&&ticks<=ApplianceFuel.MAX_ACTIVE_TICKS&&ApplianceService.validateWithBudget(player.serverLevel(),e),"Controlled decay requires a validated loaded fixture");
        long before=root.fuel.remainingActiveTicks();int used=0;
        while(used<ticks&&root.fuel.tick(true))used++;
        root.synchronize();ApplianceService.refresh(player.serverLevel(),e,root.fuel.ignited());
        require(before-root.fuel.remainingActiveTicks()==used,"Controlled decay changed more than consumed active ticks");
        LOG.info("APPLIANCE_POLISH_CONTROLLED_DECAY slot={} requested={} consumed={} before={} after={}",slot,ticks,used,before,root.fuel.remainingActiveTicks());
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
        WallFixture wall = data.walls.get(slot);
        if (wall != null) verifyAuthoredWall(player.serverLevel(), wall, true);
        data.lastTeardown = slot;
        data.restoredCells = e.cells.size();
        data.setDirty();
    }

    private static void content(ServerPlayer player, FixtureData data, int slot, String content) {
        var e = requiredEntry(player, data, slot);
        require(e.variant.kind() == ApplianceKind.OVEN, "Only oven slots have content chambers.");
        require(List.of("cake", "pot", "wool", "clear").contains(content), "Content must be cake, pot or clear.");
        ServerLevel level = player.serverLevel();
        BlockPos cavity = ApplianceCorrectedGeometry.cavity(e.root,e.facing,e.geometryVersion);
        standForUse(player, e.root, e.facing, 1);
        require(ApplianceService.available(level, cavity) && ApplianceService.available(level, cavity.below()),
                "Fixture content cell or its support is not loaded.");
        BlockState existing = level.getBlockState(cavity);
        if (!existing.isAir()) {
            require(existing.is(Blocks.CAKE) || existing.is(Blocks.FLOWER_POT) || existing.is(Blocks.RED_WOOL),
                    "Cavity holds an unrelated block; remove it normally. Fixture will not erase it.");
            // House rules intentionally refuse bare-handed removal even for its owner.
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_PICKAXE));
            var dropsBefore=fixtureDrops(level,cavity);
            require(player.gameMode.destroyBlock(cavity), "Native content-block removal was refused.");
            discardNewFixtureDrops(level,cavity,dropsBefore);
        }
        if (!"clear".equals(content)) {
            ItemStack stack = new ItemStack("cake".equals(content) ? Items.CAKE : "wool".equals(content) ? Items.RED_WOOL : Items.FLOWER_POT);
            player.setItemInHand(InteractionHand.MAIN_HAND, stack);
            player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
            player.gameMode.useItemOn(player, level, stack, InteractionHand.MAIN_HAND,
                    new BlockHitResult(Vec3.atCenterOf(cavity.below()).relative(Direction.UP, .5), Direction.UP, cavity.below(), false));
            require(level.getBlockState(cavity).is("cake".equals(content) ? Blocks.CAKE : "wool".equals(content) ? Blocks.RED_WOOL : Blocks.FLOWER_POT),
                    "Native content placement refused; cavity is not being substituted by a debug model.");
            require(ApplianceStructures.get(level).at(cavity) == null, "Content cell unexpectedly belongs to appliance membership.");
        }
        player.containerMenu.broadcastChanges();
        view(player, data, slot, "oblique");
    }

    private static java.util.Set<UUID> fixtureDrops(ServerLevel level,BlockPos pos){
        return level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,new AABB(pos).inflate(6)).stream()
                .map(net.minecraft.world.entity.Entity::getUUID).collect(java.util.stream.Collectors.toSet());
    }
    /** Only drops created synchronously by this fixture's own action are cleanup. */
    private static void discardNewFixtureDrops(ServerLevel level,BlockPos pos,java.util.Set<UUID> before){
        for(var drop:level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,new AABB(pos).inflate(6)))
            if(!before.contains(drop.getUUID()))drop.discard();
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
        require(List.of("deed","kindling","palmwood","flint","axe","empty").contains(gesture),"Unknown native wire gesture");
        BlockPos root=root(data,slot);var e=entry(player,data,slot);Direction facing=e==null?data.facing(slot):e.facing;
        require((e==null)==gesture.equals("deed"),"Deed needs an empty slot; controls need an existing installation");
        standForUse(player,root,facing,0);BlockPos target;Direction face;Vec3 hit;
        if(gesture.equals("deed")){target=root.below();face=Direction.UP;hit=Vec3.atCenterOf(target).relative(Direction.UP,.5);}
        else{
            boolean hearth=e.geometryVersion>=3&&e.variant.kind()==ApplianceKind.FIREPLACE;
            target=hearth?ApplianceGeometry.world(root,facing,new BlockPos(0,0,-1)):root;face=facing;
            hit=hearth?Vec3.atLowerCornerOf(target).add(.5,.125,.5):Vec3.atCenterOf(root).relative(facing,.5).multiply(1,0,1).add(0,root.getY()+.125,0);
        }
        // Real players lose iron axes to RestrictedEquipmentControl on the next tick.
        // Use the normal project axe so the wire test exercises a supported inventory.
        if (gesture.equals("palmwood")) {
            var inventory = player.getInventory();
            var log = com.seggellion.britannia_mod.palm.PalmBlocks.PALM_WOOD_LOG.get();
            int woodSlot = inventory.findSlotMatchingItem(new ItemStack(log));
            require(woodSlot >= 0 && woodSlot < 9, "Put your harvested Palm Wood Logs in the hotbar first.");
            inventory.selected = woodSlot;
            player.connection.send(new net.minecraft.network.protocol.game.ClientboundSetCarriedItemPacket(woodSlot));
        } else {
            ItemStack held=switch(gesture){case "deed"->new ItemStack(ApplianceRegistry.DEEDS.get(ApplianceVariant.values()[slot]).get());case "kindling"->new ItemStack(ApplianceRegistry.TINDER.get());case "flint"->new ItemStack(Items.FLINT_AND_STEEL);case "axe"->new ItemStack(ItemRegistry.TWO_HANDED_AXE.get());default->ItemStack.EMPTY;};
            player.setItemInHand(InteractionHand.MAIN_HAND,held);player.setItemInHand(InteractionHand.OFF_HAND,ItemStack.EMPTY);
        }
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
            case "upslope" -> {
                require(slot >= 2 && facing == Direction.NORTH, "Upslope camera requires a north-facing fixture oven; roof panels retain their actual north slope.");
                // Geometry3 north collar lies ahead of the shaft outer wall at z=.75.
                // Approach alongside/above the panel and target the exposed z=.625 apron.
                camera = new Vec3(root.getX() + 4.8, root.getY() + 12, root.getZ() + .125);
                target = new Vec3(root.getX() + .5, root.getY() + 9.5, root.getZ() + .625);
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

    /** Dev fixture construction only; never substitutes for a production placement policy. */
    private static void wall(ServerPlayer player, FixtureData data, int slot, String mode) {
        require(slot >= 0 && slot < 4 && List.of("on", "off").contains(mode),
                "Wall requires slot 0 through 3 and on or off.");
        ServerLevel level = player.serverLevel();
        require(!ApplianceStructures.get(level).quarantined(), "Appliance journal is quarantined.");
        require(entry(player, data, slot) == null
                        && ApplianceStructures.get(level).all().stream().noneMatch(e -> e.root.equals(root(data, slot))),
                "Normally owner-redeed this slot before changing its fixture wall.");
        if ("off".equals(mode)) {
            WallFixture saved = data.walls.get(slot);
            require(saved != null && "ACTIVE".equals(saved.phase),
                    "No complete authored wall is available; incomplete records are preserved for recovery.");
            require(saved.facing == data.facing(slot), "Saved wall facing differs from fixture selection.");
            verifyAuthoredWall(level, saved, true);
            saved.phase = "REMOVING";
            data.setDirty();
            try {
                for (var row : saved.originals.entrySet()) {
                    requireUnclaimedWallCell(level, row.getKey());
                    require(authoredWallCell(level, row.getKey()), "Wall changed immediately before restoration.");
                    require(ApplianceRoofAdapter.restore(level, row.getKey(), row.getValue().original(),
                                    row.getValue().recognizedRoofData()),
                            "Wall original state/BottomTexture restoration refused at " + row.getKey().toShortString());
                }
                for (var row : saved.originals.entrySet()) {
                    level.updateNeighborsAt(row.getKey(), row.getValue().original().getBlock());
                }
                require(saved.originals.entrySet().stream().allMatch(row -> wallOriginalMatches(level, row.getKey(), row.getValue())),
                        "Wall restoration changed during neighbor callbacks; recovery originals retained.");
                data.walls.remove(slot);
                data.setDirty();
            } catch (RuntimeException failure) {
                saved.phase = "DAMAGED";
                data.setDirty();
                throw new IllegalStateException("Wall removal incomplete; originals and later edits are preserved. "
                        + failure.getMessage(), failure);
            }
            return;
        }

        require(!data.walls.containsKey(slot), "Wall already has an authored or recovery record; no overwrite.");
        require(data.lastTeardown == slot, "Use /appliancefixture redeed for this slot before wall on.");
        LinkedHashMap<BlockPos, WallOriginal> originals = new LinkedHashMap<>();
        for (BlockPos pos : wallPositions(root(data, slot), data.facing(slot))) {
            requireUnclaimedWallCell(level, pos);
            require(data.walls.values().stream().noneMatch(wall -> wall.originals.containsKey(pos)),
                    "Wall overlaps another fixture wall record.");
            originals.put(pos, captureWallOriginal(level, pos));
        }
        require(originals.size() == 20 && data.walls.size() < 4, "Wall record exceeds its bounded fixture envelope.");
        WallFixture created = new WallFixture(data.facing(slot), "PREPARING", originals);
        data.walls.put(slot, created);
        data.setDirty();
        try {
            for (var row : originals.entrySet()) {
                requireUnclaimedWallCell(level, row.getKey());
                require(wallOriginalMatches(level, row.getKey(), row.getValue()),
                        "Wall original changed before construction at " + row.getKey().toShortString());
                boolean set = level.setBlock(row.getKey(), Blocks.COBBLESTONE.defaultBlockState(),
                        Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS);
                require(set || authoredWallCell(level, row.getKey()),
                        "Fixture wall write refused at " + row.getKey().toShortString());
                require(authoredWallCell(level, row.getKey()), "Unexpected fixture wall block entity or state.");
            }
            for (BlockPos pos : originals.keySet()) level.updateNeighborsAt(pos, Blocks.COBBLESTONE);
            verifyAuthoredWall(level, created, true);
            created.phase = "ACTIVE";
            data.setDirty();
        } catch (RuntimeException failure) {
            created.phase = "DAMAGED";
            // Roll back only exact fixture cobblestone or already-matching originals.
            // A callback edit or another installation is never erased to finish setup.
            for (var row : originals.entrySet()) {
                if (wallOriginalMatches(level, row.getKey(), row.getValue())) continue;
                if (wallUnclaimed(level, row.getKey()) && authoredWallCell(level, row.getKey())) {
                    ApplianceRoofAdapter.restore(level, row.getKey(), row.getValue().original(),
                            row.getValue().recognizedRoofData());
                }
            }
            if (originals.entrySet().stream().allMatch(row -> wallOriginalMatches(level, row.getKey(), row.getValue()))) {
                data.walls.remove(slot);
            }
            data.setDirty();
            throw new IllegalStateException("Wall setup incomplete; exact writes rolled back where safe, later edits preserved. "
                    + failure.getMessage(), failure);
        }
    }

    private static List<BlockPos> wallPositions(BlockPos root, Direction facing) {
        List<BlockPos> positions = new ArrayList<>(20);
        for (int x = -2; x <= 2; x++) for (int y = 4; y <= 7; y++) {
            positions.add(ApplianceGeometry.world(root, facing, new BlockPos(x, y, 2)).immutable());
        }
        return positions;
    }

    private static boolean wallUnclaimed(ServerLevel level, BlockPos pos) {
        return ApplianceService.available(level, pos) && level.isInWorldBounds(pos)
                && level.getWorldBorder().isWithinBounds(pos)
                && !ApplianceStructures.get(level).quarantined()
                && ApplianceStructures.get(level).all().stream()
                        .noneMatch(e -> e.cells.containsKey(pos) || e.retained.containsKey(pos));
    }

    private static void requireUnclaimedWallCell(ServerLevel level, BlockPos pos) {
        require(wallUnclaimed(level, pos),
                "Wall cell is unloaded, outside the world or claimed by an installation: " + pos.toShortString());
    }

    private static WallOriginal captureWallOriginal(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        var entity = level.getBlockEntity(pos);
        require(state.getFluidState().isEmpty()
                        && (state.isAir() ? entity == null : ApplianceRoofAdapter.supports(state, entity)),
                "Wall original is not air or a recognized dry floor/roof at " + pos.toShortString());
        CompoundTag recognizedRoofData = ApplianceRoofAdapter.capture(entity);
        require(ApplianceRoofAdapter.validPayload(state, recognizedRoofData), "Invalid wall original payload.");
        return new WallOriginal(state, recognizedRoofData);
    }

    private static boolean wallOriginalMatches(ServerLevel level, BlockPos pos, WallOriginal original) {
        if (!ApplianceService.available(level, pos) || !level.getBlockState(pos).equals(original.original())) return false;
        try {
            return ApplianceRoofAdapter.capture(level.getBlockEntity(pos)).equals(original.recognizedRoofData())
                    && (original.original().isAir() ? level.getBlockEntity(pos) == null
                        : ApplianceRoofAdapter.supports(original.original(), level.getBlockEntity(pos)));
        } catch (RuntimeException unsupportedEntity) {
            return false;
        }
    }

    private static boolean authoredWallCell(ServerLevel level, BlockPos pos) {
        return ApplianceService.available(level, pos)
                && level.getBlockState(pos).equals(Blocks.COBBLESTONE.defaultBlockState())
                && level.getBlockEntity(pos) == null;
    }

    private static void verifyAuthoredWall(ServerLevel level, WallFixture wall, boolean requireUnclaimed) {
        require(wall.originals.size() == 20, "Invalid authored wall cell count.");
        for (BlockPos pos : wall.originals.keySet()) {
            if (requireUnclaimed) requireUnclaimedWallCell(level, pos);
            require(authoredWallCell(level, pos), "Wall contains a later edit or block entity at " + pos.toShortString());
        }
    }

    private record WallOriginal(BlockState original, CompoundTag recognizedRoofData) {
        WallOriginal { recognizedRoofData = recognizedRoofData.copy(); }
        @Override public CompoundTag recognizedRoofData() { return recognizedRoofData.copy(); }
    }

    private static final class WallFixture {
        final Direction facing;
        final LinkedHashMap<BlockPos, WallOriginal> originals;
        String phase;

        WallFixture(Direction facing, String phase, Map<BlockPos, WallOriginal> originals) {
            this.facing = facing;
            this.phase = phase;
            this.originals = new LinkedHashMap<>(originals);
        }
    }

    private static BlockPos actionPart(ApplianceStructures.Installation e) {
        return ApplianceGeometry.world(e.root, e.facing, new BlockPos(-1, 1, 0));
    }

    private static BlockPos root(FixtureData data, int slot) { return data.origin.offset(4 + slot * data.stride(), 0, 2); }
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
        result.addProperty("stride", data.stride());
        result.addProperty("boundary_scene", data.stride() == 16);
        result.addProperty("last_successful_redeed_slot", data.lastTeardown);
        result.addProperty("last_restored_cell_count", data.restoredCells);
        result.addProperty("wall_data_quarantined", data.wallFailureRaw != null);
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
            WallFixture wall = data.walls.get(i);
            row.addProperty("wall_mode", wall == null ? "off" : "ACTIVE".equals(wall.phase) ? "on" : wall.phase.toLowerCase(java.util.Locale.ROOT));
            row.addProperty("wall_original_cells", wall == null ? 0 : wall.originals.size());
            if (wall != null) {
                row.addProperty("wall_facing", wall.facing.getName());
                row.addProperty("wall_loaded_cells", wall.originals.keySet().stream()
                        .filter(pos -> ApplianceService.available(player.serverLevel(), pos)).count());
                row.addProperty("wall_exact_authored_cells", wall.originals.keySet().stream()
                        .filter(pos -> authoredWallCell(player.serverLevel(), pos)).count());
                row.addProperty("wall_retained_contacts", e == null ? 0 : wall.originals.keySet().stream()
                        .filter(e.retained::containsKey).count());
                row.addProperty("wall_owned_contacts", e == null ? 0 : wall.originals.keySet().stream()
                        .filter(e.cells::containsKey).count());
            }
            if (e != null) {
                row.addProperty("installation_uuid", e.id.toString()); row.addProperty("terminal", e.terminal.toShortString());
                row.addProperty("status", e.status.name()); row.addProperty("dirty", e.dirty);
                row.addProperty("geometry_version",e.geometryVersion);row.addProperty("owned_cells",e.cells.size());row.addProperty("retained_contacts",e.retained.size());
                if (player.serverLevel().getBlockEntity(e.root) instanceof ApplianceBlockEntity root) {
                    row.addProperty("controller_present", true);
                    row.addProperty("queued_tinder", root.fuel.queuedTinder());
                    row.addProperty("remaining_active_ticks",root.fuel.remainingActiveTicks());row.addProperty("pending_tinder",root.fuel.pendingTinder());
                    row.addProperty("current_fuel_ticks", root.fuel.currentFuelTicks()); row.addProperty("ignited", root.fuel.ignited());
                    row.addProperty("fire_level",root.fireLevel());row.addProperty("heat_output_01",root.heatOutput01());
                } else row.addProperty("controller_present", false);
                if (v.kind() == ApplianceKind.OVEN) row.addProperty("cavity_content",
                        player.serverLevel().getBlockState(ApplianceCorrectedGeometry.cavity(e.root,e.facing,e.geometryVersion)).toString());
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
        int stride = 8;
        Tag malformedStride;
        UUID owner, house;
        String lastView = "unviewed";
        final String[] slopeFamilies = {"cedar", "thatch"};
        final String[] facings = {"north", "north", "north", "north"};
        int lastTeardown = -1, restoredCells;
        BlockPos armedPos;Direction armedFace;Vec3 armedHit;String armedGesture;
        final Map<Integer, WallFixture> walls = new LinkedHashMap<>();
        CompoundTag wallFailureRaw;

        int stride() {
            require(malformedStride == null && (stride == 8 || stride == 16), "Malformed fixture stride; refusing spatial operations instead of guessing scene positions.");
            return stride;
        }
        int sceneWidth() { return stride() == 16 ? 64 : 32; }

        String slopeFamily(int slot) {
            require(slot == 2 || slot == 3, "Only slots 2 and 3 have switchable slope roofs.");
            return slopeFamilies[slot - 2];
        }

        Direction facing(int slot) {
            require(slot >= 0 && slot < facings.length, "Fixture slot must be 0 through 3.");
            return horizontalFacing(facings[slot]);
        }

        private void readWalls(CompoundTag tag, HolderLookup.Provider provider) {
            if (!tag.contains("Walls") && !tag.contains("WallSchema")) return;
            try {
                stride(); // A wall record must never be interpreted with a guessed scene layout.
                require(origin != null && owner != null && house != null, "Wall journal has no fixture identity.");
                require(tag.contains("WallSchema", Tag.TAG_INT) && tag.getInt("WallSchema") == 1
                                && tag.get("Walls") instanceof ListTag,
                        "Unknown wall journal schema or list type.");
                ListTag rows = (ListTag) tag.get("Walls");
                require(rows.size() <= 4 && (rows.isEmpty() || rows.getElementType() == Tag.TAG_COMPOUND),
                        "Wall journal exceeds four slots or has an invalid row type.");
                Set<BlockPos> all = new HashSet<>();
                for (int i = 0; i < rows.size(); i++) {
                    CompoundTag row = rows.getCompound(i);
                    require(row.getAllKeys().equals(Set.of("Slot", "Facing", "Phase", "Originals"))
                                    && row.contains("Slot", Tag.TAG_INT) && row.contains("Facing", Tag.TAG_STRING)
                                    && row.contains("Phase", Tag.TAG_STRING) && row.get("Originals") instanceof ListTag,
                            "Malformed wall journal fields.");
                    int slot = row.getInt("Slot");
                    require(slot >= 0 && slot < 4 && !walls.containsKey(slot), "Invalid or duplicate wall slot.");
                    Direction facing = horizontalFacing(row.getString("Facing"));
                    require(facing == facing(slot), "Saved wall facing differs from its fixture slot.");
                    String phase = row.getString("Phase");
                    require(Set.of("PREPARING", "ACTIVE", "REMOVING", "DAMAGED").contains(phase), "Invalid wall phase.");
                    ListTag originals = (ListTag) row.get("Originals");
                    require(originals.size() == 20 && originals.getElementType() == Tag.TAG_COMPOUND,
                            "Wall must retain exactly twenty original cells.");
                    LinkedHashMap<BlockPos, WallOriginal> decoded = new LinkedHashMap<>();
                    Set<BlockPos> expected = new HashSet<>(wallPositions(root(this, slot), facing));
                    for (int j = 0; j < originals.size(); j++) {
                        CompoundTag cell = originals.getCompound(j);
                        require(cell.getAllKeys().equals(Set.of("Pos", "Original", "Roof"))
                                        && cell.contains("Pos", Tag.TAG_LONG)
                                        && cell.contains("Original", Tag.TAG_COMPOUND) && cell.contains("Roof", Tag.TAG_COMPOUND),
                                "Malformed wall original cell.");
                        BlockPos pos = BlockPos.of(cell.getLong("Pos"));
                        require(expected.contains(pos) && all.add(pos), "Wall position is outside its bounded plane or duplicated.");
                        CompoundTag encoded = cell.getCompound("Original");
                        BlockState original = NbtUtils.readBlockState(provider.lookupOrThrow(Registries.BLOCK), encoded);
                        require(NbtUtils.writeBlockState(original).equals(encoded)
                                        && ApplianceRoofAdapter.validPayload(original, cell.getCompound("Roof")),
                                "Unknown wall original state or invalid recognized roof payload.");
                        decoded.put(pos, new WallOriginal(original, cell.getCompound("Roof")));
                    }
                    require(decoded.keySet().equals(expected), "Wall originals do not cover the exact twenty-cell plane.");
                    walls.put(slot, new WallFixture(facing, phase, decoded));
                }
            } catch (RuntimeException malformed) {
                walls.clear();
                wallFailureRaw = tag.copy();
                // Preserve the complete raw fixture compound, including malformed or unknown
                // wall payload. Commands refuse mutations and save returns this raw copy.
            }
        }

        private void saveWalls(CompoundTag tag) {
            tag.putInt("WallSchema", 1);
            ListTag rows = new ListTag();
            for (var entry : walls.entrySet()) {
                CompoundTag row = new CompoundTag();
                row.putInt("Slot", entry.getKey());
                row.putString("Facing", entry.getValue().facing.getName());
                row.putString("Phase", entry.getValue().phase);
                ListTag originals = new ListTag();
                for (var cell : entry.getValue().originals.entrySet()) {
                    CompoundTag encoded = new CompoundTag();
                    encoded.putLong("Pos", cell.getKey().asLong());
                    encoded.put("Original", NbtUtils.writeBlockState(cell.getValue().original()));
                    encoded.put("Roof", cell.getValue().recognizedRoofData());
                    originals.add(encoded);
                }
                row.put("Originals", originals);
                rows.add(row);
            }
            tag.put("Walls", rows);
        }

        static FixtureData load(CompoundTag tag, HolderLookup.Provider provider) {
            FixtureData data = new FixtureData();
            // Missing stride means the original eight-block layout. Preserve malformed
            // present payloads verbatim and make every spatial accessor refuse them.
            if (tag.contains("Stride")) {
                if (tag.contains("Stride", Tag.TAG_INT) && (tag.getInt("Stride") == 8 || tag.getInt("Stride") == 16)) data.stride = tag.getInt("Stride");
                else data.malformedStride = tag.get("Stride").copy();
            }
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
            data.readWalls(tag, provider);
            return data;
        }
        @Override public CompoundTag save(CompoundTag tag, HolderLookup.Provider provider) {
            if (wallFailureRaw != null) return wallFailureRaw.copy();
            if (origin != null) {
                tag.putLong("Origin", origin.asLong()); tag.putUUID("Owner", owner); tag.putUUID("House", house);
                if (malformedStride == null) tag.putInt("Stride", stride);
                else tag.put("Stride", malformedStride.copy());
                tag.putString("View", lastView); tag.putInt("LastTeardown", lastTeardown); tag.putInt("RestoredCells", restoredCells);
                tag.putString("Roof2", slopeFamilies[0]); tag.putString("Roof3", slopeFamilies[1]);
                for (int slot = 0; slot < facings.length; slot++) tag.putString("Facing" + slot, facings[slot]);
                saveWalls(tag);
            }
            return tag;
        }
    }
}
