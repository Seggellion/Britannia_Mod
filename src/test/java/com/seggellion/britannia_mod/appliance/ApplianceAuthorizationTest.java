package com.seggellion.britannia_mod.appliance;

import com.seggellion.britannia_mod.structure.StructureRecord;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

class ApplianceAuthorizationTest {
    private final UUID owner = UUID.randomUUID();
    private final StructureRecord house = new StructureRecord(owner, new AABB(-2,0,-2,3,4,3),
            new AABB(-2,0,-2,3,4,3), UUID.randomUUID(),"small","TEST",null,0,Level.OVERWORLD);
    private boolean allowed(UUID actor, boolean admin, BlockPos pos, boolean body, StructureRecord own, List<StructureRecord> claims) {
        return ApplianceAuthorization.geography(actor,admin,Level.OVERWORLD,pos,own,claims,body);
    }
    @Test void bodyCannotUseTheAboveHouseChimneyException() {
        assertTrue(allowed(owner,false,new BlockPos(0,3,0),true,house,List.of(house)));
        assertFalse(allowed(owner,false,new BlockPos(0,4,0),true,house,List.of(house)));
        assertTrue(allowed(owner,false,new BlockPos(0,4,0),false,house,List.of(house)));
        assertFalse(allowed(owner,false,new BlockPos(-3,5,0),false,house,List.of(house)));
    }
    @Test void missingHouseAndVisitorDenyEvenWithAnOtherwiseValidCell() {
        assertFalse(allowed(owner,false,BlockPos.ZERO,true,null,List.of()));
        assertFalse(allowed(UUID.randomUUID(),false,BlockPos.ZERO,true,house,List.of(house)));
    }
    @Test void foreignClaimsExcludeEveryVerticalHeight() {
        var foreign=new StructureRecord(UUID.randomUUID(),new AABB(-1,100,-1,2,110,2),
                new AABB(-1,100,-1,2,110,2),UUID.randomUUID(),"small","TEST",null,0,Level.OVERWORLD);
        assertFalse(allowed(owner,false,BlockPos.ZERO,false,house,List.of(house,foreign)));
        assertTrue(allowed(owner,true,BlockPos.ZERO,false,house,List.of(house,foreign)));
    }
    @Test void adminGeographyDoesNotRequireAHouseOrOwnership() {
        assertTrue(allowed(UUID.randomUUID(),true,new BlockPos(100,60,100),true,null,List.of()));
        assertTrue(allowed(UUID.randomUUID(),true,BlockPos.ZERO,true,house,List.of(house)));
    }
    @Test void dimensionIsPartOfHouseIdentity() {
        assertFalse(ApplianceAuthorization.geography(owner,false,Level.NETHER,BlockPos.ZERO,house,List.of(house),true));
    }
}
