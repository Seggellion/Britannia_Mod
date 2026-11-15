package com.seggellion.britannia_mod.cannon;
import com.seggellion.britannia_mod.grabbyhands.destruction.*;
import com.seggellion.britannia_mod.network.NetworkHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

public final class CannonConfirmation {
    private CannonConfirmation(){}
    public static boolean request(ServerPlayer p,CannonStructures.Installation e,BlockPos pos){
        var l=p.serverLevel();
        if(e!=null&&e.status==CannonStructures.Status.ACTIVE&&!e.contents.isEmpty()){CannonService.tell(p,"unload_first");return false;}
        if(e==null||!(pos.equals(e.root)||CannonStructures.get(l).at(pos)==e)||!CannonService.recoverable(l,p,e,pos)){CannonService.tell(p,"unavailable");return false;}
        if(!NetworkRegistry.hasChannel(p.connection,CannonPromptPayload.TYPE_ID)){CannonService.tell(p,"protocol");return false;}
        var target=new GrabbyDestructionSession.ApplianceTarget(l.dimension(),e.id,e.root);
        var session=GrabbyDestructionSessions.issueCannon(p.getUUID(),pos,l.getBlockState(pos),p.getMainHandItem(),target,System.currentTimeMillis());
        NetworkHandler.sendToPlayer(p,new CannonPromptPayload(session.sessionId(),!e.paidDeed().isEmpty()||!e.contents.paidInputs().isEmpty()));return true;
    }
    public static boolean requestUnload(ServerPlayer p,CannonStructures.Installation e,BlockPos target){
        if(!p.isShiftKeyDown()||!CannonActions.canUnload(p,e,target)){CannonService.tell(p,"unload_gesture");return false;}
        if(!NetworkRegistry.hasChannel(p.connection,CannonUnloadPromptPayload.TYPE_ID)){CannonService.tell(p,"protocol");return false;}
        var id=new GrabbyDestructionSession.ApplianceTarget(p.level().dimension(),e.id,e.root);
        var s=GrabbyDestructionSessions.issueCannonUnload(p.getUUID(),target,p.serverLevel().getBlockState(target),id,e.epoch,System.currentTimeMillis());
        NetworkHandler.sendToPlayer(p,new CannonUnloadPromptPayload(s.sessionId()));return true;
    }
    public static boolean confirm(ServerPlayer p,GrabbyDestructionSession session){
        var target=session.cannon();
        if(target==null||!session.belongsTo(p.getUUID())||!p.level().dimension().equals(target.dimension()))return false;
        var e=CannonStructures.get(p.serverLevel()).byId(target.installationId());
        if(session.cannonUnload())return e!=null&&e.root.equals(target.root())&&CannonActions.unload(p,e,session.position(),session.cannonRevision(),session.expectedState());
        return e!=null&&e.root.equals(target.root())&&CannonService.dismantle(p,e,session.position(),session.expectedTool(),session.expectedState());
    }
}
