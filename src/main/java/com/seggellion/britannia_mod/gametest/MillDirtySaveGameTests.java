package com.seggellion.britannia_mod.gametest;

import com.seggellion.britannia_mod.mill.MillBlockEntity;
import com.seggellion.britannia_mod.mill.MillRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("britannia_grain")
@PrefixGameTestTemplate(false)
public final class MillDirtySaveGameTests {
    @GameTest(template="service_npc_spawn_test_empty",batch="grain-mill-dirty-save",timeoutTicks=100)
    public static void dirtyIdentityAndViewSaveDoNotProbeThroughAConductorIntoAnAbsentChunk(GameTestHelper h) {
        var level=h.getLevel();var root=new BlockPos(380008,80,380014);var conductor=root.south();var outside=new ChunkPos(root.south(2));
        var chunk=level.getChunk(root);
        h.assertTrue(level.getChunkSource().getChunkNow(outside.x,outside.z)==null,"fixture needs an absent second chunk");
        h.assertTrue(level.getBlockState(root).isAir() && level.getBlockState(conductor).isAir(),"dirty-save fixture requires empty cells");
        int flags=Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE|Block.UPDATE_SUPPRESS_DROPS;
        try {
            level.setBlock(root,MillRegistry.MILL.get().defaultBlockState(),flags);
            level.setBlock(conductor,Blocks.STONE.defaultBlockState(),flags);
            var controller=(MillBlockEntity)level.getBlockEntity(root);chunk.setUnsaved(false);controller.setChanged();
            h.assertTrue(chunk.isUnsaved(),"mill dirty state was not saved to its loaded chunk");
            controller.synchronize();
            h.assertTrue(level.getChunkSource().getChunkNow(outside.x,outside.z)==null,"mill dirty/view update forced a chunk through an unrelated conductor");
        } finally {
            level.setBlock(root,Blocks.AIR.defaultBlockState(),flags);level.setBlock(conductor,Blocks.AIR.defaultBlockState(),flags);
        }
        h.succeed();
    }
}
