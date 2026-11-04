package com.seggellion.britannia_mod.gametest;

import com.seggellion.britannia_mod.mill.*;
import java.util.UUID;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/** Real registered server-player intents, one fresh pulse per game tick. Not a client-wire/OS test. */
final class HeldMillTestDriver implements AutoCloseable {
    final ServerPlayer player;final MillStructures.Installation mill;final UUID gesture=UUID.randomUUID();
    final boolean gravity;int sequence;long last=Long.MIN_VALUE;boolean closed;
    HeldMillTestDriver(GameTestHelper h,ServerPlayer p,MillStructures.Installation e){
        player=p;mill=e;gravity=p.isNoGravity();p.setNoGravity(true);
        var eye=MillGeometry.world(e.root,e.facing,new Vec3(1,1.65,-2.5));
        p.setPos(eye.x,eye.y-p.getEyeHeight(),eye.z);
        p.lookAt(EntityAnchorArgument.Anchor.EYES,MillGeometry.world(e.root,e.facing,new Vec3(1,.51,.27)));p.setOldPosAndRot();
        send(MillHoldPayload.START);net.neoforged.neoforge.common.NeoForge.EVENT_BUS.register(this);
    }
    void send(int action){MillHoldSessions.handle(player,new MillHoldPayload(mill.root,mill.id,gesture,sequence,action));}
    void pulse(){long now=player.serverLevel().getGameTime();if(closed||last==now)return;last=now;sequence++;send(MillHoldPayload.PULSE);}
    @net.neoforged.bus.api.SubscribeEvent public void pre(net.neoforged.neoforge.event.tick.LevelTickEvent.Pre event){if(event.getLevel()==player.serverLevel())pulse();}
    void release(){if(!closed){closed=true;net.neoforged.neoforge.common.NeoForge.EVENT_BUS.unregister(this);send(MillHoldPayload.RELEASE);player.setNoGravity(gravity);}}
    @Override public void close(){if(!closed){closed=true;net.neoforged.neoforge.common.NeoForge.EVENT_BUS.unregister(this);send(MillHoldPayload.ABORT);player.setNoGravity(gravity);}}
}
