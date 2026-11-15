package com.seggellion.britannia_mod.cannon;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.*;
import org.junit.jupiter.api.Test;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

class CannonStructuresTest {
    @org.junit.jupiter.api.BeforeAll static void bootstrap(){net.minecraft.SharedConstants.tryDetectVersion();net.minecraft.server.Bootstrap.bootStrap();}
    static CompoundTag row(){var t=new CompoundTag();t.putUUID("Id",UUID.randomUUID());t.putUUID("Creator",UUID.randomUUID());t.putLong("Root",0);t.putString("Facing","north");t.putString("Status","ACTIVE");t.put("PaidDeed",new CompoundTag());t.putLongArray("Pending",new long[0]);return t;}
    static CompoundTag table(CompoundTag... rows){var t=new CompoundTag();t.putInt("Schema",1);t.put("Rejected",new ListTag());var list=new ListTag();for(var r:rows)list.add(r);t.put("Installations",list);return t;}
    @Test void futureSchemasArePreservedAndCannotAdmitNewClaims(){var t=new CompoundTag();t.putInt("Schema",99);t.putString("Future","keep");var d=CannonStructures.load(t,RegistryAccess.EMPTY);assertTrue(d.quarantined());assertEquals(t,d.save(new CompoundTag(),RegistryAccess.EMPTY));}
    @Test void overlappingRowsAreQuarantinedWithoutGuessingPaidDeeds(){var t=table(row(),row());var d=CannonStructures.load(t,RegistryAccess.EMPTY);assertTrue(d.quarantined());assertEquals(1,d.all().size());assertEquals(1,d.save(new CompoundTag(),RegistryAccess.EMPTY).getList("Rejected",Tag.TAG_COMPOUND).size());}
    @Test void cleanupCannotNameForeignPositions(){var r=row();r.putString("Status","RECOVERY");r.putLongArray("Pending",new long[]{new net.minecraft.core.BlockPos(100,100,100).asLong()});var d=CannonStructures.load(table(r),RegistryAccess.EMPTY);assertTrue(d.quarantined());assertTrue(d.all().isEmpty());}
}
