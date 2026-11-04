package com.seggellion.britannia_mod.mill;

import com.seggellion.britannia_mod.grabbyhands.destruction.GrabbyDestructionSession;
import com.seggellion.britannia_mod.grabbyhands.destruction.GrabbyDestructionSessions;
import com.seggellion.britannia_mod.network.NetworkHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.AxeItem;

public final class MillConfirmation {
    private MillConfirmation() {}
    public static boolean request(ServerLevel level,ServerPlayer player,BlockPos member) {
        if(!(player.getMainHandItem().getItem() instanceof AxeItem)) return false;
        var e=MillStructures.get(level).at(member);
        var refusal=MillService.redeedRefusal(level,player,e,member);
        if(refusal.isPresent()) {MillService.tell(player,refusal.get());return false;}
        if(!net.neoforged.neoforge.network.registration.NetworkRegistry.hasChannel(player.connection,MillPromptPayload.TYPE_ID)) {
            MillService.tell(player,"protocol");return false;
        }
        var target=new GrabbyDestructionSession.ApplianceTarget(level.dimension(),e.id,e.root);
        var session=GrabbyDestructionSessions.issueMill(player.getUUID(),member,level.getBlockState(member),
                player.getMainHandItem(),target,System.currentTimeMillis());
        NetworkHandler.sendToPlayer(player,new MillPromptPayload(session.sessionId()));return true;
    }
    public static boolean confirm(ServerPlayer player,GrabbyDestructionSession session) {
        var target=session.mill();
        if(target==null || !session.belongsTo(player.getUUID()) || !player.level().dimension().equals(target.dimension())) return false;
        var e=MillStructures.get(player.serverLevel()).byId(target.installationId());
        return e!=null && e.root.equals(target.root()) && MillService.redeed(player,e,session.position(),session.expectedTool(),session.expectedState());
    }
}
