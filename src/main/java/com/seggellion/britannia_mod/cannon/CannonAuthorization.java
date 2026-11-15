package com.seggellion.britannia_mod.cannon;

import com.seggellion.britannia_mod.appliance.*;
import com.seggellion.britannia_mod.structure.StructureRecord;
import com.seggellion.britannia_mod.util.HouseUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.*;
import net.minecraft.world.level.GameType;

/** User-authorized cannon-only Creative placement exception; shared protections stay unchanged. */
public final class CannonAuthorization {
    private CannonAuthorization() {}
    public static boolean creative(ServerPlayer p){return p.gameMode.getGameModeForPlayer()==GameType.CREATIVE;}
    public static boolean privilegedPlacement(ServerPlayer p){return creative(p)||ApplianceAuthorization.isAdmin(p);}
    public static boolean placementCell(ServerLevel l,ServerPlayer p,BlockPos pos,StructureRecord house){
        return ApplianceService.available(l,pos)&&l.mayInteract(p,pos)
                &&(privilegedPlacement(p)||ApplianceAuthorization.bodyAllowed(l,p,pos,house));
    }
    public static boolean owns(ServerLevel l,ServerPlayer p,CannonStructures.Installation e){
        if(e==null||p.isSpectator()||p.serverLevel()!=l)return false;
        if(ApplianceAuthorization.isAdmin(p))return true;
        var current=HouseUtil.enclosingStructure(l,e.root);
        if(e.house!=null)return current!=null&&e.house.equals(current.getHouseUuid())&&p.getUUID().equals(current.getOwnerUuid());
        // A later foreign claim is not permission to transfer an unbound cannon or enter that claim.
        return p.getUUID().equals(e.creator)&&(current==null||p.getUUID().equals(current.getOwnerUuid()));
    }
    public static boolean envelope(ServerLevel l,ServerPlayer p,CannonStructures.Installation e){
        if(!owns(l,p,e))return false;var house=HouseUtil.enclosingStructure(l,e.root);
        for(var pos:CannonStructures.claimCells(e)){
            if(!ApplianceService.available(l,pos)||!l.mayInteract(p,pos))return false;
            if(ApplianceAuthorization.isAdmin(p))continue;
            if(e.house==null){if(HouseUtil.enclosingStructure(l,pos)!=null&&!HouseUtil.enclosingStructure(l,pos).getOwnerUuid().equals(p.getUUID()))return false;}
            else if(!ApplianceAuthorization.bodyAllowed(l,p,pos,house))return false;
        }return true;
    }
}
