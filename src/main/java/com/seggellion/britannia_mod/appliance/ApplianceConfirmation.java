package com.seggellion.britannia_mod.appliance;

import com.seggellion.britannia_mod.grabbyhands.destruction.*;
import com.seggellion.britannia_mod.network.NetworkHandler;
import com.seggellion.britannia_mod.network.payload.grabby.S2COpenGrabbyDestructionPromptPayload;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.AxeItem;

/** Appliance target adapter for the existing one-per-player axe confirmation sessions. */
public final class ApplianceConfirmation {
    private ApplianceConfirmation() {}

    public static boolean request(ServerLevel level, ServerPlayer player, BlockPos member) {
        if (player.serverLevel() != level || player.isSpectator()
                || !(player.getMainHandItem().getItem() instanceof AxeItem)
                || !player.canInteractWithBlock(member, 0) || !ApplianceService.available(level, member)) return false;
        if (!net.neoforged.neoforge.network.registration.NetworkRegistry.hasChannel(player.connection,
                S2COpenGrabbyDestructionPromptPayload.TYPE_ID)) {
            ApplianceService.tell(player, "A matching client warning protocol is required to re-deed appliances.");
            return false;
        }
        var entry = ApplianceStructures.get(level).at(member);
        var refusal = ApplianceService.redeedRefusal(level, player, entry);
        if (refusal.isPresent()) { ApplianceService.tell(player, refusal.get()); return false; }
        var target = new GrabbyDestructionSession.ApplianceTarget(level.dimension(), entry.id, entry.root);
        var session = GrabbyDestructionSessions.issueAppliance(player.getUUID(), member,
                level.getBlockState(member), player.getMainHandItem(), target, System.currentTimeMillis());
        NetworkHandler.sendToPlayer(player, new S2COpenGrabbyDestructionPromptPayload(session.sessionId(),
                ApplianceRegistry.ROOTS.get(entry.variant).get().getName().getString(), 0,
                GrabbyDestructionAction.APPLIANCE, player.hasInfiniteMaterials()));
        return true;
    }

    public static boolean confirm(ServerPlayer player, GrabbyDestructionSession session) {
        var target = session.appliance();
        if (target == null || !session.belongsTo(player.getUUID())
                || !player.level().dimension().equals(target.dimension())) return false;
        ServerLevel level = player.serverLevel();
        var entry = ApplianceStructures.get(level).byId(target.installationId());
        if (entry == null || !entry.root.equals(target.root())) return false;
        return ApplianceService.redeedConfirmed(level, player, entry, session.position(), session.expectedTool());
    }
}
