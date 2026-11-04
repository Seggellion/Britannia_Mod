package com.seggellion.britannia_mod.gametest;

import com.seggellion.britannia_mod.appliance.*;
import com.seggellion.britannia_mod.structure.StructureRegionManager;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.gametest.*;

/** Historical assertions of the reported old behavior, selected only with the explicit baseline namespace. */
@GameTestHolder("britannia_native_baseline")
@PrefixGameTestTemplate(false)
public final class NativeDefectBaselineGameTests {
    @GameTest(template="appliance_empty",timeoutTicks=150,skyAccess=true)
    public static void baselineCreativeAttackRemovesAnInstalledOvenMember(GameTestHelper h) {
        try(var f=new ApplianceGameTests.Fixture(h)) {
            var e=f.install(ApplianceVariant.COBBLESTONE_OVEN,Direction.NORTH);f.owner.setGameMode(GameType.CREATIVE);
            var pos=e.cells.keySet().stream().filter(p->!p.equals(e.root)).findFirst().orElseThrow();
            boolean removed=f.owner.gameMode.destroyBlock(pos);
            h.assertTrue(removed && !f.level.getBlockState(pos).equals(e.cells.get(pos).placed()),"Baseline no longer reproduces creative structural removal");
            System.out.println("NATIVE_DEFECT_BASELINE creative_member_removed="+removed+" status="+e.status);
        }h.succeed();
    }
    @GameTest(template="appliance_empty",timeoutTicks=150,skyAccess=true)
    public static void baselineFlueValidationAlsoDependsOnTheTransientHouseIndex(GameTestHelper h) {
        try(var f=new ApplianceGameTests.Fixture(h)) {
            for(var variant:java.util.List.of(ApplianceVariant.COBBLESTONE_FIREPLACE,ApplianceVariant.COBBLESTONE_OVEN)) {
                var e=f.install(variant,Direction.NORTH);
                h.assertTrue(ApplianceService.matchesAll(f.level,e)&&ApplianceService.validateWithBudget(f.level,e),"fresh physical baseline invalid");
                StructureRegionManager.unregisterStructure(f.house);
                try {
                    h.assertTrue(ApplianceService.matchesAll(f.level,e)&&!ApplianceService.validateWithBudget(f.level,e),"missing house index false flue refusal no longer reproduces");
                    System.out.println("NATIVE_DEFECT_BASELINE "+variant+" intact_members=true clear_loaded_flue=true missing_house_index=true generic_validation=false");
                } finally {StructureRegionManager.registerStructure(f.house);}
                h.assertTrue(ApplianceService.validateWithBudget(f.level,e),"restored index did not restore validation");
                f.click(f.owner,e.root,new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_AXE));
            }
        }h.succeed();
    }
}
