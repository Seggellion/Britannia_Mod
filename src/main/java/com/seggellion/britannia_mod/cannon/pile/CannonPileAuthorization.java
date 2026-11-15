package com.seggellion.britannia_mod.cannon.pile;

import java.util.function.BooleanSupplier;
import com.seggellion.britannia_mod.appliance.ApplianceStructures;
import com.seggellion.britannia_mod.cannon.CannonStructures;
import com.seggellion.britannia_mod.grabbyhands.*;
import com.seggellion.britannia_mod.structure.HouseBuildRights;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.*;
import net.neoforged.neoforge.event.level.BlockEvent;

/** The shared geography/admin policy, with exact-event adapters for its owned transaction only. */
public final class CannonPileAuthorization {
    private static final ThreadLocal<BlockEvent.BreakEvent> QUERY=new ThreadLocal<>();
    private CannonPileAuthorization(){}
    public static boolean allowed(ServerPlayer p,BlockPos pos){
        var l=p.serverLevel();if(!CannonPileService.actor(p)||!CannonPileService.available(l,pos)||!l.mayInteract(p,pos)||!l.getWorldBorder().isWithinBounds(pos))return false;
        var actor=GrabbyActor.of(p);
        return GrabbyPolicy.mayPlace(p.isCreative(),actor.permissionLevel(),actor.insideForeignStructure(pos))
                &&HouseBuildRights.evaluateBreak(l,pos,p,GrabbyPolicy.isAdministrator(p)).permitted()
                &&CannonStructures.get(l).at(pos)==null&&!ApplianceStructures.get(l).claims(pos)
                &&ApplianceStructures.get(l).ovenAtCavity(pos)==null&&ApplianceStructures.get(l).ovenAtAccess(pos)==null
                &&com.seggellion.britannia_mod.mill.MillStructures.get(l).at(pos)==null;
    }
    static boolean around(BlockEvent.BreakEvent e,BooleanSupplier action){if(QUERY.get()!=null)return false;QUERY.set(e);try{return action.getAsBoolean();}finally{QUERY.remove();}}
    public static boolean isQuery(BlockEvent.BreakEvent e){return QUERY.get()==e;}
    public static boolean permitsBreak(BlockEvent.BreakEvent e){return isQuery(e)&&e.getPlayer() instanceof ServerPlayer p&&e.getLevel()==p.serverLevel()&&allowed(p,e.getPos())&&p.serverLevel().getBlockState(e.getPos()).equals(e.getState());}
}
