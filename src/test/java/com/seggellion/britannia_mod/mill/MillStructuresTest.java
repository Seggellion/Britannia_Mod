package com.seggellion.britannia_mod.mill;

import java.util.UUID;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.ChunkPos;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class MillStructuresTest {
    @BeforeAll static void bootstrap() { SharedConstants.tryDetectVersion();Bootstrap.bootStrap(); }
    private static RegistryAccess registries() { return RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY); }
    private static MillStructures.Installation entry() {
        var e=new MillStructures.Installation(UUID.randomUUID(),UUID.randomUUID(),UUID.randomUUID(),new BlockPos(15,64,15),Direction.NORTH);
        e.status=MillStructures.Status.COMMITTED;e.paid=true;return e;
    }

    @Test void everyMemberAndChunkResolvesTheSameSavedInstallationWithoutDuplicatingIt() {
        var data=new MillStructures();var e=entry();e.contents.insert(new ItemStack(Items.WHEAT,31));e.contents.toggle();assertTrue(data.add(e));
        var saved=data.save(new CompoundTag(),registries());var restored=MillStructures.load(saved,registries());
        assertFalse(restored.quarantined());assertEquals(1,restored.all().size());
        for(var member:MillGeometry.cells(e.root,e.facing)) {
            assertEquals(e.id,restored.at(member).id);
            assertEquals(1,restored.inChunk(new ChunkPos(member)).size());
        }
        assertEquals(31,restored.byId(e.id).contents.storedCount());assertEquals(MillMode.COARSE,restored.byId(e.id).contents.mode());
        assertEquals(saved,restored.save(new CompoundTag(),registries()));
        restored.remove(restored.byId(e.id));
        for(var member:MillGeometry.cells(e.root,e.facing)) {assertNull(restored.at(member));assertTrue(restored.inChunk(new ChunkPos(member)).isEmpty());}
    }

    @Test void duplicateOrOverlappingSavedRowsAreRetainedInQuarantine() {
        var data=new MillStructures();var e=entry();assertTrue(data.add(e));
        var saved=data.save(new CompoundTag(),registries());var rows=saved.getList("Installations",10);rows.add(rows.getCompound(0).copy());
        var loaded=MillStructures.load(saved,registries());
        assertTrue(loaded.quarantined());assertEquals(1,loaded.all().size());
        assertEquals(rows.getCompound(1),loaded.save(new CompoundTag(),registries()).getList("Rejected",10).getCompound(0));
        assertFalse(loaded.add(new MillStructures.Installation(UUID.randomUUID(),UUID.randomUUID(),null,new BlockPos(100,64,100),Direction.WEST)));
    }

    @Test void unknownJournalAndIllegalPortionsNeverCreateRecoveryPayouts() {
        var future=new CompoundTag();future.putInt("Schema",91);future.putString("RecoveryEvidence","preserve");
        var loaded=MillStructures.load(future,registries());assertTrue(loaded.quarantined());assertEquals(future,loaded.save(new CompoundTag(),registries()));
        var data=new MillStructures();var e=entry();e.contents.insert(new ItemStack(Items.WHEAT,40));data.add(e);
        var saved=data.save(new CompoundTag(),registries());
        var row=saved.getList("Installations",10).getCompound(0);row.getCompound("Contents").getList("Input",10).add(new ItemStack(Items.WHEAT).save(registries()));
        loaded=MillStructures.load(saved,registries());assertTrue(loaded.quarantined());assertTrue(loaded.all().isEmpty());
        assertEquals(row,loaded.save(new CompoundTag(),registries()).getList("Rejected",10).getCompound(0));
    }

    @Test void undeliveredRefundsAndDeferredCleanupHaveOnePersistentOwner() {
        var data=new MillStructures();var e=entry();e.status=MillStructures.Status.REMOVING;e.paid=false;
        e.cleanup.addAll(MillGeometry.cells(e.root,e.facing).subList(0,7));
        var refund=new ItemStack(Items.WHEAT,40);var proof=new CompoundTag();proof.putString("Proof","exact paid contents");refund.set(DataComponents.CUSTOM_DATA,CustomData.of(proof));
        e.owed.add(refund);e.owed.add(new ItemStack(Items.PAPER));assertTrue(data.add(e));
        var loaded=MillStructures.load(data.save(new CompoundTag(),registries()),registries());assertFalse(loaded.quarantined());
        var restored=loaded.byId(e.id);assertEquals(e.cleanup(),restored.cleanup());assertEquals(2,restored.owed().size());assertTrue(ItemStack.matches(refund,restored.owed().getFirst()));
        restored.owed().getFirst().shrink(40);assertEquals(40,restored.owed().getFirst().getCount());
        var invalid=data.save(new CompoundTag(),registries());var row=invalid.getList("Installations",10).getCompound(0);
        var input=new MillContents();input.insert(new ItemStack(Items.WHEAT));row.put("Contents",input.save(registries()));
        assertTrue(MillStructures.load(invalid,registries()).quarantined(),"same paid contents cannot have both buffer and recovery owners");
    }

    @Test void teardownRowsCannotRetainASecondDeedOrBufferedContents() {
        var data=new MillStructures();var e=entry();assertTrue(data.add(e));
        var saved=data.save(new CompoundTag(),registries());var row=saved.getList("Installations",10).getCompound(0);
        row.putString("Status","DAMAGED");
        assertTrue(MillStructures.load(saved,registries()).quarantined(),"recovery plus still-paid deed must refuse");
        row.putBoolean("Paid",false);
        assertFalse(MillStructures.load(saved,registries()).quarantined());
        var input=new MillContents();input.insert(new ItemStack(Items.WHEAT,10));row.put("Contents",input.save(registries()));
        var refused=MillStructures.load(saved,registries());assertTrue(refused.quarantined());
        assertEquals(row,refused.save(new CompoundTag(),registries()).getList("Rejected",10).getCompound(0));
    }

    @Test void savedJobAndInstallationEpochMustAgreeWithoutGuessingAResult() {
        var data=new MillStructures();var e=entry();e.contents.insert(new ItemStack(Items.WHEAT,10));
        assertTrue(e.contents.begin(net.minecraft.resources.ResourceLocation.parse("britannia_mod:codec_fixture"),MillMode.FINE,
                e.contents.previewBatch(),new ItemStack(Items.PAPER),3));
        e.epoch=3;assertTrue(data.add(e));
        assertTrue(MillStructures.load(data.save(new CompoundTag(),registries()),registries()).quarantined(),"unapproved legacy paper result must retain its raw evidence");
        e.epoch=2;var raw=data.save(new CompoundTag(),registries());var restored=MillStructures.load(raw,registries());
        assertTrue(restored.quarantined());assertTrue(restored.all().isEmpty());
        assertEquals(raw.getList("Installations",10).getCompound(0),restored.save(new CompoundTag(),registries()).getList("Rejected",10).getCompound(0));
    }
}
