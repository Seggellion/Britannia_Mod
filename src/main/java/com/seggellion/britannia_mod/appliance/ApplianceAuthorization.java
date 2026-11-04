package com.seggellion.britannia_mod.appliance;

import com.seggellion.britannia_mod.grabbyhands.GrabbyPolicy;
import com.seggellion.britannia_mod.structure.StructureRecord;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import java.util.Collection;
import java.util.UUID;

/** Appliance authority only. Creative and build abilities never grant this permission. */
public final class ApplianceAuthorization {
    private ApplianceAuthorization() {}

    public static boolean isAdmin(ServerPlayer player) {
        return player.hasPermissions(GrabbyPolicy.ADMIN_PERMISSION_LEVEL);
    }

    /** Shared deed body policy; creative/build abilities do not bypass house ownership. */
    public static boolean bodyAllowed(net.minecraft.server.level.ServerLevel level, ServerPlayer player,
            BlockPos pos, StructureRecord own) {
        return ApplianceService.available(level,pos) && level.mayInteract(player,pos)
                && geography(player.getUUID(),isAdmin(player),level.dimension(),pos,own,
                com.seggellion.britannia_mod.structure.StructureRegionManager.getStructuresInChunk(
                        level.dimension(),pos.getX()>>4,pos.getZ()>>4),true);
    }

    public static boolean sameAuthority(net.minecraft.server.level.ServerLevel level, ServerPlayer player,
            UUID creator, UUID house, BlockPos root) {
        if(player.isSpectator() || player.serverLevel()!=level) return false;
        if(creator.equals(player.getUUID()) && isAdmin(player)) return true;
        var current=com.seggellion.britannia_mod.util.HouseUtil.enclosingStructure(level,root);
        return current!=null && house!=null && house.equals(current.getHouseUuid())
                && player.getUUID().equals(current.getOwnerUuid());
    }

    static boolean geography(UUID actor, boolean admin, ResourceKey<Level> dimension, BlockPos pos,
            StructureRecord own, Collection<StructureRecord> claims, boolean body) {
        if (admin) return true;
        if (own == null || !dimension.equals(own.getDimension()) || !actor.equals(own.getOwnerUuid())
                || own.getFullBox() == null) return false;
        var box = own.getFullBox();
        Vec3 center = Vec3.atCenterOf(pos);
        boolean inside = body ? box.contains(center)
                : center.x >= box.minX && center.x < box.maxX && center.z >= box.minZ
                && center.z < box.maxZ && center.y >= box.minY;
        if (!inside) return false;
        for (StructureRecord claim : claims) {
            var b = claim.getFullBox();
            if (dimension.equals(claim.getDimension()) && b != null
                    && !claim.getHouseUuid().equals(own.getHouseUuid())
                    && center.x >= b.minX && center.x < b.maxX && center.z >= b.minZ && center.z < b.maxZ)
                return false;
        }
        return true;
    }
}
