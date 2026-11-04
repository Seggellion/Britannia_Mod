package com.seggellion.britannia_mod.mill;

import java.util.HashSet;
import java.util.Set;
import java.util.function.BooleanSupplier;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.event.level.BlockEvent;

/** Exact aggregate-event adapter to existing house protection; never a general placement bypass. */
public final class MillPlacementAuthorization {
    private record Context(ServerLevel level,ServerPlayer actor,MillStructures.Installation entry,Set<BlockPos> cells) {}
    private static final ThreadLocal<Context> CURRENT=new ThreadLocal<>();
    private MillPlacementAuthorization() {}
    static boolean around(ServerLevel level,ServerPlayer actor,MillStructures.Installation entry,BooleanSupplier event) {
        if(CURRENT.get()!=null) throw new IllegalStateException("Nested mill placement event");
        CURRENT.set(new Context(level,actor,entry,Set.copyOf(MillGeometry.cells(entry.root,entry.facing))));
        try {return event.getAsBoolean();} finally {CURRENT.remove();}
    }
    public static boolean permits(BlockEvent.EntityPlaceEvent event,ServerPlayer actor) {
        var c=CURRENT.get();
        if(c==null || c.actor!=actor || event.getEntity()!=actor || event.getLevel()!=c.level
                || actor.serverLevel()!=c.level || !c.cells.contains(event.getPos())
                || !(event instanceof BlockEvent.EntityMultiPlaceEvent multi)
                || multi.getReplacedBlockSnapshots().size()!=18) return false;
        var actual=new HashSet<BlockPos>();
        for(var snapshot:multi.getReplacedBlockSnapshots()) {
            if(snapshot.getLevel()!=c.level) return false;
            actual.add(snapshot.getPos());
        }
        return actual.equals(c.cells) && c.entry.status==MillStructures.Status.PREPARING
                && MillStructures.get(c.level).byId(c.entry.id)==c.entry
                && MillService.authorized(c.level,actor,c.entry) && MillService.matchesAll(c.level,c.entry);
    }
}
