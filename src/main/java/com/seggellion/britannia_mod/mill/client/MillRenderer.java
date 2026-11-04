package com.seggellion.britannia_mod.mill.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.seggellion.britannia_mod.mill.MillBlockEntity;
import com.seggellion.britannia_mod.mill.MillGeometry;
import com.seggellion.britannia_mod.mill.MillBlock;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import software.bernie.geckolib.renderer.GeoBlockRenderer;

/** Normal packed block/sky lighting, bounded frustum, and the same centre rotation as member cells. */
public final class MillRenderer extends GeoBlockRenderer<MillBlockEntity> {
    public MillRenderer(BlockEntityRendererProvider.Context context) {super(new MillModel());}
    @Override protected void rotateBlock(Direction facing,PoseStack poses) {
        int degrees=switch(facing) {case EAST->270;case SOUTH->180;case WEST->90;default->0;};
        poses.mulPose(Axis.YP.rotationDegrees(degrees));
    }
    @Override public AABB getRenderBoundingBox(MillBlockEntity mill) {return mill.getRenderBoundingBox();}
    @Override public boolean shouldRenderOffScreen(MillBlockEntity mill) {
        // NeoForge still frustum-checks the finite installation box and applies normal render distance.
        // This only includes cross-section roots in its normal off-section block-entity registry.
        return MillGeometry.crossesSection(mill.getBlockPos(),mill.getBlockState().getValue(MillBlock.FACING));
    }
}
