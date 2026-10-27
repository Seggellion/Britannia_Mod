package com.seggellion.britannia_mod.gametest;

import com.seggellion.britannia_mod.network.payload.grabby.S2COpenGrabbyDestructionPromptPayload;
import net.minecraft.network.ConnectionProtocol;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.registration.ChannelAttributes;
import net.neoforged.neoforge.network.registration.NetworkChannel;
import net.neoforged.neoforge.network.registration.NetworkPayloadSetup;
import java.util.Map;
import java.util.UUID;

/** Headless peers explicitly negotiate the warning channel; no production network guard is skipped. */
final class ApplianceTestPlayers {
    private ApplianceTestPlayers() {}
    static ServerPlayer survival(ServerLevel level, String name) { return survival(level,name,UUID.randomUUID()); }
    static ServerPlayer survival(ServerLevel level, String name, UUID identity) {
        ServerPlayer player=ManagedResourceTestPlayers.survival(level,name,identity);
        var id=S2COpenGrabbyDestructionPromptPayload.TYPE_ID;
        ChannelAttributes.setPayloadSetup(player.connection.getConnection(),new NetworkPayloadSetup(
                Map.of(ConnectionProtocol.PLAY,Map.of(id,new NetworkChannel(id,"2")))));
        return player;
    }
}
