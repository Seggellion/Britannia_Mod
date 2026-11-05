package com.seggellion.britannia_mod.baking;

import com.seggellion.britannia_mod.appliance.*;
import com.seggellion.britannia_mod.grabbyhands.blockentity.GrabbyPlacedItemBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.AABB;

/** Shared dispatch boundary: entrance support and mouth are as intentional as the cavity itself. */
public final class BakingOvenTarget {
    private BakingOvenTarget() {}
    public static ApplianceStructures.Installation resolve(ServerLevel level,BlockHitResult hit) {
        var data=ApplianceStructures.get(level);var pos=hit.getBlockPos();
        for(var candidate:java.util.List.of(pos,pos.relative(hit.getDirection()))) {
            var e=data.ovenAtCavity(candidate);if(e==null)e=data.ovenAtAccess(candidate);
            if(e!=null)return e;
        }
        var e=data.at(pos);if(e==null || e.variant.kind()!=ApplianceKind.OVEN)return null;
        int y=e.geometryVersion>=5?1:2;
        var mouth=ApplianceCorrectedGeometry.rotate(new AABB(-.5,y-.35,-.15,1.5,y+1.25,2.05),e.facing).move(e.root).inflate(.02);
        var point=hit.getLocation();
        double front=point.subtract(net.minecraft.world.phys.Vec3.atCenterOf(e.root)).dot(net.minecraft.world.phys.Vec3.atLowerCornerOf(e.facing.getNormal()));
        int height=e.geometryVersion>=3?4:e.variant.kind().height();
        // A front footing/rim is still a front gesture. The actual indexed member and ray,
        // installation-facing half-space and body height exclude unrelated blocks/chimneys.
        boolean frontBody=point.y>=e.root.getY() && point.y<e.root.getY()+height && front>=.25;
        return mouth.contains(point)||frontBody?e:null;
    }
    public static boolean gesture(Player player) {
        return player.getMainHandItem().getItem() instanceof BakingPortionIdentity
                || player.getMainHandItem().isEmpty() && !player.isShiftKeyDown();
    }
    /** Client consumes the block use too, so refused insertion never becomes a held-food use. */
    public static boolean handles(Level level,Player player,BlockHitResult hit) {
        if(FlourBagService.bagAt(level,hit.getBlockPos())!=null)return false;
        if(!gesture(player))return false;
        if(level instanceof ServerLevel server)return resolve(server,hit)!=null;
        var state=level.getBlockState(hit.getBlockPos());var block=state.getBlock();
        return state.is(BakingRegistry.CONTENT.get())
                || block instanceof AppliancePartBlock part && part.variant.kind()==ApplianceKind.OVEN
                || block instanceof ApplianceFragmentBlock
                || level.getBlockEntity(hit.getBlockPos()) instanceof GrabbyPlacedItemBlockEntity host
                    && host.grabbyPayload().getItem() instanceof BakingPortionIdentity;
    }
}
