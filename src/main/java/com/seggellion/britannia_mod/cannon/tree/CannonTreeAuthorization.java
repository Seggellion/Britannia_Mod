package com.seggellion.britannia_mod.cannon.tree;

import java.util.function.BooleanSupplier;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.*;
import net.neoforged.neoforge.event.level.BlockEvent;
import com.seggellion.britannia_mod.resource.extraction.ManagedBreakAuthorization;
import com.seggellion.britannia_mod.cannon.CannonStructures;
import com.seggellion.britannia_mod.appliance.ApplianceStructures;
import com.seggellion.britannia_mod.mill.MillStructures;

/** Exact event identity, not a player/tool/global permission. External cancellations remain authoritative. */
public final class CannonTreeAuthorization {
    private static final ThreadLocal<BlockEvent.BreakEvent> QUERY=new ThreadLocal<>();
    private CannonTreeAuthorization(){}
    public static boolean cell(ServerLevel level,ServerPlayer actor,BlockPos pos){
        return ManagedBreakAuthorization.evaluate(level,pos,actor).allowed()&&level.mayInteract(actor,pos)
                &&level.getWorldBorder().isWithinBounds(pos)&&!level.isOutsideBuildHeight(pos)
                &&CannonStructures.get(level).at(pos)==null&&!ApplianceStructures.get(level).claims(pos)
                &&MillStructures.get(level).at(pos)==null;
    }
    static boolean around(BlockEvent.BreakEvent event,BooleanSupplier post){
        if(QUERY.get()!=null)return false;QUERY.set(event);try{return post.getAsBoolean();}finally{QUERY.remove();}
    }
    public static boolean permits(BlockEvent.BreakEvent event){
        return isQuery(event)&&event.getLevel() instanceof ServerLevel level
                &&event.getPlayer() instanceof ServerPlayer player&&player.serverLevel()==level
                &&cell(level,player,event.getPos())&&level.getBlockState(event.getPos()).equals(event.getState());
    }
    /** Mutating resource listeners must stand aside even if an earlier callback made the query stale. */
    public static boolean isQuery(BlockEvent.BreakEvent event){return QUERY.get()==event;}
}
