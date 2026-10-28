package com.seggellion.britannia_mod.appliance;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Physical fit in geometry7's independent world cells, including adjacent roof overhangs. */
public final class ApplianceContentFit {
    public static boolean fits(VoxelShape candidate,BlockPos localCell,Direction facing,int geometry){
        VoxelShape placed=candidate.move(localCell.getX(),localCell.getY(),localCell.getZ());
        for(var row:ApplianceCorrectedGeometry.body(ApplianceKind.OVEN,geometry)){
            var offset=ApplianceGeometry.world(BlockPos.ZERO,facing,row.offset());
            var masonry=ApplianceCorrectedGeometry.shape(List.of(row.piece()),facing)
                    .move(offset.getX(),offset.getY(),offset.getZ());
            if(Shapes.joinIsNotEmpty(placed,masonry,BooleanOp.AND))return false;
        }
        return true;
    }
    private ApplianceContentFit(){}
}
