package com.seggellion.britannia_mod.appliance;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.UUID;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.registries.GameData;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Detached journal serialization/index checks; these never install a clone into a live world. */
class ApplianceStructuresTest {
    private static final ApplianceVariant VARIANT = ApplianceVariant.COBBLESTONE_FIREPLACE;
    private static ApplianceRootBlock rootBlock;
    private static AppliancePartBlock partBlock;
    private static ApplianceChimneyBlock chimneyBlock;
    private static ApplianceChimneyBlock sandstoneChimneyBlock;
    private static ApplianceRootBlock ovenRootBlock;
    private static AppliancePartBlock ovenPartBlock;
    private static HolderLookup.Provider registries;

    @BeforeAll
    static void bootstrapRegisteredStateFixtures() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        GameData.unfreezeData();
        // Plain JUnit does not run the mod's deferred registers. Use private test-only IDs,
        // following existing registered shrine test fixtures, rather than claiming runtime IDs.
        rootBlock = Registry.register(BuiltInRegistries.BLOCK, id("journal_root"), new ApplianceRootBlock(VARIANT));
        partBlock = Registry.register(BuiltInRegistries.BLOCK, id("journal_part"), new AppliancePartBlock(VARIANT));
        chimneyBlock = Registry.register(BuiltInRegistries.BLOCK, id("journal_chimney"),
                new ApplianceChimneyBlock(ApplianceMaterial.COBBLESTONE));
        sandstoneChimneyBlock = Registry.register(BuiltInRegistries.BLOCK, id("journal_sandstone_chimney"),
                new ApplianceChimneyBlock(ApplianceMaterial.SANDSTONE));
        ovenRootBlock = Registry.register(BuiltInRegistries.BLOCK, id("journal_oven_root"),
                new ApplianceRootBlock(ApplianceVariant.COBBLESTONE_OVEN));
        ovenPartBlock = Registry.register(BuiltInRegistries.BLOCK, id("journal_oven_part"),
                new AppliancePartBlock(ApplianceVariant.COBBLESTONE_OVEN));
        registries = new RegistryAccess.ImmutableRegistryAccess(BuiltInRegistries.REGISTRY.stream().toList());
    }

    @Test
    void unknownSchemaPreservesEntireRawDocumentAndCopiesItDefensively() {
        CompoundTag raw = new CompoundTag();
        raw.putInt("Schema", 42);
        raw.putString("FutureMeaning", "retain rather than replace with empty schema 1");
        raw.putByteArray("Opaque", new byte[]{1, 4, 9});
        CompoundTag expected = raw.copy();
        var data = ApplianceStructures.load(raw, registries);
        raw.putString("FutureMeaning", "caller changed its own buffer");
        assertTrue(data.quarantined());
        assertTrue(data.all().isEmpty());
        CompoundTag saved = data.save(new CompoundTag(), registries);
        assertEquals(expected, saved);
        saved.putString("FutureMeaning", "caller changed returned buffer");
        assertEquals(expected, data.save(new CompoundTag(), registries));
    }

    @Test
    void malformedTopLevelContainersRetainRawDataInQuarantineInsteadOfBecomingEmptyLists() {
        CompoundTag compoundInsteadOfList = emptyJournal();
        CompoundTag opaque = new CompoundTag();
        opaque.putString("Unrecognized", "must survive recovery");
        compoundInsteadOfList.put("Installations", opaque);

        CompoundTag wrongElementType = emptyJournal();
        ListTag strings = new ListTag();
        strings.add(StringTag.valueOf("not an installation compound"));
        wrongElementType.put("Installations", strings);

        CompoundTag malformedRejected = emptyJournal();
        malformedRejected.putString("Rejected", "prior recovery bytes must not disappear");

        for (CompoundTag raw : List.of(compoundInsteadOfList, wrongElementType, malformedRejected)) {
            var data = ApplianceStructures.load(raw, registries);
            assertTrue(data.quarantined(), "wrong-typed saved containers must not look like a clean empty journal");
            assertEquals(raw, data.save(new CompoundTag(), registries), "raw recovery document was dropped or normalized");
        }
    }

    @Test
    void unknownBlockIdAndNoncanonicalStateKeepCompleteRejectedEntryAcrossReloads() {
        for (boolean missingId : new boolean[]{true, false}) {
            CompoundTag row = encoded(fixture(new BlockPos(8, 64, 8), ApplianceStructures.Status.COMMITTED));
            CompoundTag cell = row.getList("Cells", Tag.TAG_COMPOUND).getCompound(0);
            CompoundTag original = cell.getCompound("Original");
            if (missingId) original.putString("Name", "missing_appliance_test:retired_floor");
            else {
                CompoundTag extra = new CompoundTag();
                extra.putString("invented_property", "value");
                original.put("Properties", extra);
            }
            row.putString("OpaqueDiagnostic", "keep the complete rejected record");
            var data = ApplianceStructures.load(journal(row), registries);
            assertRejectedOnly(data, row);
            var reloaded = ApplianceStructures.load(data.save(new CompoundTag(), registries), registries);
            assertRejectedOnly(reloaded, row);
        }
    }

    @Test
    void wrongTypedRoofPayloadAndInventoryPayloadCannotBeDiscardedIntoAnEmptyOriginal() {
        for (boolean wrongType : new boolean[]{true, false}) {
            CompoundTag row = encoded(fixture(new BlockPos(8, 64, 8), ApplianceStructures.Status.COMMITTED));
            CompoundTag cell = row.getList("Cells", Tag.TAG_COMPOUND).getCompound(0);
            if (wrongType) cell.putString("Roof", "opaque payload, not a recognized empty compound");
            else {
                CompoundTag payload = new CompoundTag();
                payload.put("Items", new ListTag());
                cell.put("Roof", payload);
            }
            var data = ApplianceStructures.load(journal(row), registries);
            assertRejectedOnly(data, row);
        }
    }

    @Test
    void duplicateCellWithinRecordIsRejectedWithoutPartialMembership() {
        var entry = fixture(new BlockPos(8, 64, 8), ApplianceStructures.Status.COMMITTED);
        CompoundTag row = encoded(entry);
        ListTag cells = row.getList("Cells", Tag.TAG_COMPOUND);
        cells.add(cells.getCompound(0).copy());
        var data = ApplianceStructures.load(journal(row), registries);
        assertRejectedOnly(data, row);
        for (BlockPos p : entry.cells.keySet()) assertNull(data.at(p));
        assertTrue(data.affected(entry.terminal.above()).isEmpty());
    }

    @Test
    void duplicateIdentityDoesNotOverwriteFirstIndexOrLeakSecondCells() {
        var first = fixture(new BlockPos(8, 64, 8), ApplianceStructures.Status.COMMITTED);
        var second = fixture(new BlockPos(40, 64, 40), ApplianceStructures.Status.COMMITTED);
        CompoundTag firstRow = encoded(first);
        CompoundTag secondRow = encoded(second);
        secondRow.putUUID("Id", first.id);
        var data = ApplianceStructures.load(journal(firstRow, secondRow), registries);
        assertTrue(data.quarantined());
        assertEquals(1, data.all().size());
        assertEquals(first.root, data.byId(first.id).root);
        assertEquals(first.id, data.at(first.root).id);
        for (BlockPos p : second.cells.keySet()) assertNull(data.at(p));
        assertTrue(data.affected(second.terminal.above()).isEmpty(), "failed add leaked a sky-column index");
        assertEquals(secondRow, rejected(data).getCompound(0));
    }

    @Test
    void overlappingMemberAndDuplicateRootCannotCreateTwoOwnersOfOneWorldPosition() {
        var first = fixture(new BlockPos(8, 64, 8), ApplianceStructures.Status.COMMITTED);
        for (BlockPos root : List.of(first.root, first.root.east())) {
            var second = fixture(root, ApplianceStructures.Status.COMMITTED);
            CompoundTag secondRow = encoded(second);
            var data = ApplianceStructures.load(journal(encoded(first), secondRow), registries);
            assertTrue(data.quarantined());
            assertEquals(1, data.all().size());
            assertNotNull(data.byId(first.id));
            assertNull(data.byId(second.id));
            assertEquals(first.id, data.at(first.root).id);
            for (BlockPos p : second.cells.keySet()) {
                if (!first.cells.containsKey(p)) assertNull(data.at(p), "rejected overlap leaked membership");
            }
            assertEquals(secondRow, rejected(data).getCompound(0));
        }
    }

    @Test
    void missingRootOrTerminalRecordKeepsDiagnosticsRatherThanInventingParts() {
        var entry = fixture(new BlockPos(8, 64, 8), ApplianceStructures.Status.COMMITTED);
        for (String field : List.of("Root", "Terminal")) {
            CompoundTag row = encoded(entry);
            row.putLong(field, new BlockPos(99, 99, 99).asLong());
            var data = ApplianceStructures.load(journal(row), registries);
            assertRejectedOnly(data, row);
            assertNull(data.at(entry.root));
            assertTrue(data.affected(entry.terminal.above()).isEmpty());
        }
    }

    @Test
    void variantFacingRootRoleAndPartIndexCannotRedefineTheRecordedDeedContract() {
        var entry = fixture(new BlockPos(8, 64, 8), ApplianceStructures.Status.COMMITTED);
        assertFalse(ApplianceStructures.load(journal(encoded(entry)), registries).quarantined(),
                "uncorrupted structural fixture must pass before testing one-field changes");
        for (String corruption : List.of("variant", "facing", "root-index", "root-role", "body-original")) {
            CompoundTag row = encoded(entry);
            switch (corruption) {
                case "variant" -> row.putString("Variant", ApplianceVariant.SANDSTONE_FIREPLACE.name());
                case "facing" -> row.putString("Facing", "east");
                case "root-index" -> cell(row, entry.root).getCompound("Placed")
                        .getCompound("Properties").putString("part", "0");
                case "root-role" -> cell(row, entry.root).put("Placed",
                        NbtUtils.writeBlockState(partBlock.defaultBlockState()));
                case "body-original" -> cell(row, entry.root).put("Original",
                        NbtUtils.writeBlockState(Blocks.STONE.defaultBlockState()));
                default -> throw new AssertionError(corruption);
            }
            assertRejectedOnly(ApplianceStructures.load(journal(row), registries), row);
        }
    }

    @Test
    void shaftMaterialAndTerminalCapRoleMustMatchTheRecordedAppliance() {
        var entry = fixture(new BlockPos(8, 64, 8), ApplianceStructures.Status.COMMITTED);
        for (boolean mismatchedMaterial : new boolean[]{true, false}) {
            CompoundTag row = encoded(entry);
            var placed = mismatchedMaterial
                    ? sandstoneChimneyBlock.defaultBlockState().setValue(ApplianceChimneyBlock.SECTION,
                            ApplianceChimneyBlock.Section.CAP)
                    : chimneyBlock.defaultBlockState().setValue(ApplianceChimneyBlock.SECTION,
                            ApplianceChimneyBlock.Section.SHAFT);
            cell(row, entry.terminal).put("Placed", NbtUtils.writeBlockState(placed));
            assertRejectedOnly(ApplianceStructures.load(journal(row), registries), row);
        }
    }

    @Test
    void cavityAccessAndExtraWorldPositionCannotBecomeForgedRestorationMembership() {
        var entry = fixture(new BlockPos(8, 64, 8), ApplianceStructures.Status.COMMITTED,
                ApplianceVariant.COBBLESTONE_OVEN);
        assertFalse(ApplianceStructures.load(journal(encoded(entry)), registries).quarantined(),
                "complete uncooked oven fixture must load before testing extra members");
        for (BlockPos extra : List.of(ApplianceGeometry.cavity(entry.root, entry.facing),
                ApplianceGeometry.access(entry.root, entry.facing), entry.root.east(5))) {
            CompoundTag row = encoded(entry);
            CompoundTag forgedCell = new CompoundTag();
            forgedCell.putLong("Pos", extra.asLong());
            forgedCell.put("Original", NbtUtils.writeBlockState(Blocks.AIR.defaultBlockState()));
            forgedCell.put("Roof", new CompoundTag());
            forgedCell.put("Placed", NbtUtils.writeBlockState(ovenPartBlock.defaultBlockState()));
            row.getList("Cells", Tag.TAG_COMPOUND).add(forgedCell);
            var data = ApplianceStructures.load(journal(row), registries);
            assertRejectedOnly(data, row);
            assertNull(data.at(extra));
        }
    }

    @Test
    void realOvenContentAndAccessAreOutsideFlueInvalidationButItsShaftIsWatched(){
        var entry=fixture(new BlockPos(8,64,8),ApplianceStructures.Status.COMMITTED,ApplianceVariant.COBBLESTONE_OVEN);
        var data=new ApplianceStructures();assertTrue(data.add(entry));
        assertTrue(data.affected(ApplianceGeometry.cavity(entry.root,entry.facing)).isEmpty());
        assertTrue(data.affected(ApplianceGeometry.access(entry.root,entry.facing)).isEmpty());
        assertTrue(data.affected(entry.terminal.above(20)).contains(entry));
        assertTrue(data.affected(entry.root).contains(entry));
    }

    @Test
    void shaftGapsAndLateralTerminalMovesAreRejectedRatherThanInferredOrRepaired() {
        var entry = fixture(new BlockPos(8, 64, 8), ApplianceStructures.Status.COMMITTED);
        BlockPos start = ApplianceGeometry.world(entry.root, entry.facing, new BlockPos(0, 4, 1));
        CompoundTag gap = encoded(entry);
        ListTag rows = gap.getList("Cells", Tag.TAG_COMPOUND);
        for (int i = 0; i < rows.size(); i++) {
            if (rows.getCompound(i).getLong("Pos") == start.asLong()) {
                rows.remove(i);
                break;
            }
        }
        assertRejectedOnly(ApplianceStructures.load(journal(gap), registries), gap);

        CompoundTag bent = encoded(entry);
        CompoundTag capCell = cell(bent, entry.terminal);
        capCell.putLong("Pos", entry.terminal.east().asLong());
        bent.putLong("Terminal", entry.terminal.east().asLong());
        assertRejectedOnly(ApplianceStructures.load(journal(bent), registries), bent);
    }

    @Test
    void uncommittedLifecycleStatesSurviveReloadAndAreNeverPromotedToCommittedSuccess() {
        for (var status : List.of(ApplianceStructures.Status.PREPARING,
                ApplianceStructures.Status.REMOVING, ApplianceStructures.Status.DAMAGED)) {
            var entry = fixture(new BlockPos(8, 64, 8), status);
            var data = ApplianceStructures.load(journal(encoded(entry)), registries);
            assertFalse(data.quarantined(), "recognized pending status is a retained record, not invalid bytes");
            var copy = data.byId(entry.id);
            assertNotNull(copy);
            assertEquals(status, copy.status);
            assertTrue(copy.dirty, "reload must await reconciliation rather than trust a prior validation");
            assertTrue(data.hasHouse(entry.house), "an unresolved installation still blocks house re-deeding");
            var reloaded = ApplianceStructures.load(data.save(new CompoundTag(), registries), registries);
            assertEquals(status, reloaded.byId(entry.id).status);
            assertEquals(entry.cells, reloaded.byId(entry.id).cells);
        }
    }

    @Test
    void removingOneIdentityClearsItsMemberSkyAndEnvelopeIndexesWithoutDisturbingNeighbor() {
        var first = fixture(new BlockPos(8, 64, 8), ApplianceStructures.Status.COMMITTED);
        var neighbor = fixture(new BlockPos(40, 64, 40), ApplianceStructures.Status.COMMITTED);
        var data = new ApplianceStructures();
        assertTrue(data.add(first));
        assertTrue(data.add(neighbor));
        assertFalse(data.add(first), "same instance/UUID was admitted twice");
        assertTrue(data.affected(first.terminal.above(20)).contains(first));
        assertTrue(data.affected(first.terminal.east()).contains(first));
        data.remove(first);
        data.remove(first);
        assertNull(data.byId(first.id));
        for (BlockPos p : first.cells.keySet()) assertNull(data.at(p));
        assertTrue(data.affected(first.terminal.above(20)).isEmpty());
        assertTrue(data.affected(first.terminal.east()).isEmpty());
        assertFalse(data.hasHouse(first.house));
        assertSame(neighbor, data.byId(neighbor.id));
        assertSame(neighbor, data.at(neighbor.root));
        assertTrue(data.affected(neighbor.terminal.above(20)).contains(neighbor));
    }

    private static ApplianceStructures.Installation fixture(BlockPos root, ApplianceStructures.Status status) {
        return fixture(root, status, VARIANT);
    }

    private static ApplianceStructures.Installation fixture(
            BlockPos root, ApplianceStructures.Status status, ApplianceVariant variant) {
        var cells = new LinkedHashMap<BlockPos, ApplianceStructures.Cell>();
        AppliancePartBlock selectedRoot = variant.kind() == ApplianceKind.OVEN ? ovenRootBlock : rootBlock;
        AppliancePartBlock selectedPart = variant.kind() == ApplianceKind.OVEN ? ovenPartBlock : partBlock;
        for (BlockPos local : ApplianceGeometry.cells(variant.kind())) {
            var block = local.equals(BlockPos.ZERO) ? selectedRoot : selectedPart;
            var placed = block.defaultBlockState().setValue(AppliancePartBlock.PART,
                    ApplianceGeometry.index(variant.kind(), local));
            cells.put(ApplianceGeometry.world(root, Direction.NORTH, local), new ApplianceStructures.Cell(
                    Blocks.AIR.defaultBlockState(), new CompoundTag(), placed));
        }
        BlockPos shaft = ApplianceGeometry.world(root, Direction.NORTH, new BlockPos(0, 4, 1));
        cells.put(shaft, new ApplianceStructures.Cell(Blocks.AIR.defaultBlockState(), new CompoundTag(),
                chimneyBlock.defaultBlockState().setValue(ApplianceChimneyBlock.SECTION,
                        ApplianceChimneyBlock.Section.SHAFT)));
        BlockPos terminal = shaft.above();
        cells.put(terminal, new ApplianceStructures.Cell(Blocks.AIR.defaultBlockState(), new CompoundTag(),
                chimneyBlock.defaultBlockState().setValue(ApplianceChimneyBlock.SECTION,
                        ApplianceChimneyBlock.Section.CAP)));
        return new ApplianceStructures.Installation(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                variant, root, Direction.NORTH, terminal, cells, status);
    }

    private static CompoundTag cell(CompoundTag row, BlockPos pos) {
        ListTag cells = row.getList("Cells", Tag.TAG_COMPOUND);
        for (int i = 0; i < cells.size(); i++) {
            CompoundTag cell = cells.getCompound(i);
            if (cell.getLong("Pos") == pos.asLong()) return cell;
        }
        throw new AssertionError("Fixture has no cell at " + pos);
    }

    private static CompoundTag encoded(ApplianceStructures.Installation entry) {
        var data = new ApplianceStructures();
        assertTrue(data.add(entry));
        return data.save(new CompoundTag(), registries).getList("Installations", Tag.TAG_COMPOUND)
                .getCompound(0).copy();
    }

    private static CompoundTag journal(CompoundTag... rows) {
        CompoundTag tag = emptyJournal();
        ListTag entries = new ListTag();
        for (CompoundTag row : rows) entries.add(row.copy());
        tag.put("Installations", entries);
        return tag;
    }

    private static CompoundTag emptyJournal() {
        CompoundTag tag = new CompoundTag();
        tag.putInt("Schema", 1);
        tag.put("Installations", new ListTag());
        return tag;
    }

    private static ListTag rejected(ApplianceStructures data) {
        return data.save(new CompoundTag(), registries).getList("Rejected", Tag.TAG_COMPOUND);
    }

    private static void assertRejectedOnly(ApplianceStructures data, CompoundTag row) {
        assertTrue(data.quarantined());
        assertTrue(data.all().isEmpty());
        ListTag rejected = rejected(data);
        assertEquals(1, rejected.size());
        assertEquals(row, rejected.getCompound(0));
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath("britannia_appliance_junit", path);
    }
}
