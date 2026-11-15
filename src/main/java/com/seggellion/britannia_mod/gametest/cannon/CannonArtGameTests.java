package com.seggellion.britannia_mod.gametest.cannon;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Dedicated-side registry + pose serialization. No client classes or gameplay. */
@GameTestHolder("britannia_cannon_art")
@PrefixGameTestTemplate(false)
public final class CannonArtGameTests {
    @GameTest(template="appliance_empty",timeoutTicks=100)
    public static void allFacingsPreserveTheirArtPoseThroughBlockEntitySerialization(GameTestHelper helper) {
        helper.assertTrue(CannonArtPreview.enabled(),"Enable the development cannon art fixture");
        for(Direction facing:Direction.Plane.HORIZONTAL) {
            var local=new BlockPos(2+facing.get2DDataValue()*2,2,2);
            var state=CannonArtPreview.block.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING,facing);
            helper.setBlock(local,state);
            var world=helper.absolutePos(local);
            var c=(CannonArtPreview.Controller)helper.getLevel().getBlockEntity(world);
            c.setArtPose(-8,30);
            var saved=c.saveWithFullMetadata(helper.getLevel().registryAccess());
            var restored=(CannonArtPreview.Controller)BlockEntity.loadStatic(world,state,saved,helper.getLevel().registryAccess());
            helper.assertTrue(restored!=null&&restored.yaw()==-8&&restored.elevation()==30,"Art pose lost on save/load");
            helper.assertTrue(restored.getBlockState().getValue(BlockStateProperties.HORIZONTAL_FACING)==facing,"Facing changed");
            var tracked=new CannonArtPreview.Controller(world,state);
            tracked.handleUpdateTag(c.getUpdateTag(helper.getLevel().registryAccess()),helper.getLevel().registryAccess());
            helper.assertTrue(tracked.yaw()==-8&&tracked.elevation()==30,"Late tracking view differs");
        }
        helper.succeed();
    }
}
