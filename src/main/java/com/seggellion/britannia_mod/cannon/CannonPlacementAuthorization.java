package com.seggellion.britannia_mod.cannon;
import java.util.*;
import java.util.function.BooleanSupplier;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.*;
import net.neoforged.neoforge.event.level.BlockEvent;

/** Exact aggregate-event permit; no unrelated placement or general Creative bypass is introduced. */
public final class CannonPlacementAuthorization {
    private record Context(ServerLevel level,ServerPlayer actor,CannonStructures.Installation entry,Set<BlockPos> cells){}
    private static final ThreadLocal<Context> CURRENT=new ThreadLocal<>();
    private CannonPlacementAuthorization(){}
    static boolean around(ServerLevel l,ServerPlayer p,CannonStructures.Installation e,BooleanSupplier action){
        if(CURRENT.get()!=null)throw new IllegalStateException("Nested cannon placement");
        CURRENT.set(new Context(l,p,e,Set.copyOf(CannonGeometry.cells(e.root,e.facing))));try{return action.getAsBoolean();}finally{CURRENT.remove();}
    }
    public static boolean permits(BlockEvent.EntityPlaceEvent event,ServerPlayer p){
        var c=CURRENT.get();if(c==null||c.actor!=p||event.getEntity()!=p||event.getLevel()!=c.level||p.serverLevel()!=c.level
                ||!c.cells.contains(event.getPos())||!(event instanceof BlockEvent.EntityMultiPlaceEvent multi)||multi.getReplacedBlockSnapshots().size()!=CannonGeometry.CELLS)return false;
        var actual=new HashSet<BlockPos>();for(var snapshot:multi.getReplacedBlockSnapshots()){if(snapshot.getLevel()!=c.level)return false;actual.add(snapshot.getPos());}
        return actual.equals(c.cells)&&c.entry.status==CannonStructures.Status.PREPARING&&CannonStructures.get(c.level).byId(c.entry.id)==c.entry
                &&CannonService.authorizedPlacement(c.level,p,c.entry)&&CannonService.matchesAll(c.level,c.entry);
    }
}
