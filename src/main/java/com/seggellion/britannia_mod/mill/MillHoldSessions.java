package com.seggellion.britannia_mod.mill;

import java.util.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;

/** Server-thread only. At most one sample per world tick and one operator per installation. */
public final class MillHoldSessions {
    public static final int TAP_TICKS=6,LEASE_TICKS=3;
    private static final Map<ServerLevel,Map<UUID,Session>> SESSIONS=new WeakHashMap<>();
    private static final class Session {
        final UUID player,gesture,installation;final net.minecraft.core.BlockPos root;final ItemStack offhand;
        final int slot;final long started;long pulseTick;int sequence,consumed,samples;boolean operating;
        Session(ServerPlayer p,MillHoldPayload request,long now){player=p.getUUID();gesture=request.gesture();installation=request.installation();root=request.root().immutable();offhand=p.getOffhandItem().copy();slot=p.getInventory().selected;started=pulseTick=now;}
    }
    private MillHoldSessions(){}
    public static boolean operating(ServerLevel level,UUID installation){
        return SESSIONS.getOrDefault(level,Map.of()).values().stream().anyMatch(s->s.operating&&s.installation.equals(installation));
    }
    private static BlockHitResult target(ServerPlayer p,MillStructures.Installation e,boolean lever){
        if(!(p.pick(p.blockInteractionRange(),1,false) instanceof BlockHitResult hit)
                || !MillService.canOperate(p.serverLevel(),p,e,hit.getBlockPos()))return null;
        return MillGeometry.LEVER.contains(MillGeometry.inverse(e.root,e.facing,hit.getLocation()))==lever?hit:null;
    }
    private static boolean valid(ServerPlayer p,Session s,MillStructures.Installation e){
        return p!=null&&p.isAlive()&&!p.isSpectator()&&p.getMainHandItem().isEmpty()
                &&p.getInventory().selected==s.slot&&ItemStack.matches(p.getOffhandItem(),s.offhand)
                &&p.containerMenu==p.inventoryMenu&&e!=null&&e.id.equals(s.installation)&&e.root.equals(s.root)
                &&target(p,e,false)!=null;
    }
    public static void handle(ServerPlayer player,MillHoldPayload p){
        var level=player.serverLevel();var sessions=SESSIONS.computeIfAbsent(level,k->new HashMap<>());var s=sessions.get(player.getUUID());
        long now=level.getGameTime();
        if(p.action()==MillHoldPayload.RELEASE||p.action()==MillHoldPayload.ABORT){
            if(s==null||!s.gesture.equals(p.gesture())||!s.installation.equals(p.installation())||!s.root.equals(p.root()))return;
            var e=MillStructures.get(level).byId(s.installation);
            boolean tap=p.action()==MillHoldPayload.RELEASE&&!s.operating&&s.samples<TAP_TICKS
                    &&now-s.started<=TAP_TICKS+LEASE_TICKS&&valid(player,s,e);
            stop(level,s);if(tap)MillService.openView(player,e,target(player,e,false).getBlockPos());return;
        }
        if(p.action()==MillHoldPayload.PULSE){
            if(s==null||!s.gesture.equals(p.gesture())||!s.installation.equals(p.installation())||!s.root.equals(p.root())
                    ||p.sequence()<=s.sequence||p.sequence()-s.sequence>128||now-s.pulseTick>LEASE_TICKS)return;
            s.sequence=p.sequence();s.pulseTick=now;return;
        }
        if(p.action()!=MillHoldPayload.START&&p.action()!=MillHoldPayload.LEVER)return;
        // Reach before any lookup which might acquire a chunk.
        if(!player.canInteractWithBlock(p.root(),3)||!com.seggellion.britannia_mod.appliance.ApplianceService.available(level,p.root()))return;
        var e=MillStructures.get(level).byId(p.installation());
        if(e==null||!e.root.equals(p.root())||!player.getMainHandItem().isEmpty()||player.containerMenu!=player.inventoryMenu||!player.isAlive())return;
        if(p.action()==MillHoldPayload.LEVER){if(target(player,e,true)!=null)MillService.selectMode(player,e,e.contents.mode().toggle());return;}
        if(s!=null)return; // Repeated start packets cannot reset progress or obtain extra samples.
        var created=new Session(player,p,now);if(!valid(player,created,e))return;
        sessions.put(player.getUUID(),created);
    }
    public static void tick(ServerLevel level){
        var sessions=SESSIONS.get(level);if(sessions==null)return;
        for(var s:List.copyOf(sessions.values())){
            var player=level.getServer().getPlayerList().getPlayer(s.player);
            var e=MillStructures.get(level).byId(s.installation);long now=level.getGameTime();
            if(player==null||player.serverLevel()!=level||!valid(player,s,e)||now-s.pulseTick>LEASE_TICKS){stop(level,s);continue;}
            if(s.sequence==s.consumed){
                if(s.operating&&level.getBlockEntity(e.root) instanceof MillBlockEntity root&&!root.workPaused()){root.setWorkPaused(true);MillService.synchronize(level,e);}
                continue;
            }
            s.consumed=s.sequence;
            if(!s.operating){
                if(++s.samples<TAP_TICKS)continue;
                if(operating(level,e.id)||!MillService.activate(player,e,target(player,e,false).getBlockPos())){stop(level,s);continue;}
                s.operating=true;continue; // Recognition never counts as paid work.
            }
            if(!e.contents.output().isEmpty())continue;
            if(!e.contents.busy()&&!MillService.activate(player,e,target(player,e,false).getBlockPos())){stop(level,s);continue;}
            if(e.lastWorkTick==now)continue;e.lastWorkTick=now;
            boolean resumed=level.getBlockEntity(e.root) instanceof MillBlockEntity root&&root.workPaused();
            if(level.getBlockEntity(e.root) instanceof MillBlockEntity root)root.setWorkPaused(false);
            var step=e.contents.advanceEligibleTick();MillStructures.get(level).setDirty();
            if(step==MillContents.WorkStep.COMPLETED){MillService.synchronize(level,e);MillService.dispense(level,e);}
            else if(resumed||e.contents.job().orElseThrow().elapsed()%5==0)MillService.synchronize(level,e);
        }
        if(sessions.isEmpty())SESSIONS.remove(level);
    }
    private static void stop(ServerLevel level,Session s){
        var sessions=SESSIONS.get(level);if(sessions!=null)sessions.remove(s.player,s);
        var e=MillStructures.get(level).byId(s.installation);
        if(e!=null&&s.operating){
            e.contents.cancelAttempt();MillStructures.get(level).setDirty();
            if(com.seggellion.britannia_mod.appliance.ApplianceService.available(level,e.root)&&level.getBlockEntity(e.root) instanceof MillBlockEntity root)root.setWorkPaused(true);
            MillService.synchronize(level,e);
        }
    }
    public static void cancelInstallation(ServerLevel level,UUID id){
        var sessions=SESSIONS.get(level);if(sessions!=null)for(var s:List.copyOf(sessions.values()))if(s.installation.equals(id))stop(level,s);
    }
}
