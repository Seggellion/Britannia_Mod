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
