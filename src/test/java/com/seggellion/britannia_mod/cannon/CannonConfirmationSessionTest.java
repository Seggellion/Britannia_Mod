package com.seggellion.britannia_mod.cannon;
import com.seggellion.britannia_mod.grabbyhands.destruction.*;
import io.netty.buffer.Unpooled;
import java.util.UUID;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.*;
import static org.junit.jupiter.api.Assertions.*;
class CannonConfirmationSessionTest {
    @BeforeAll static void bootstrap(){SharedConstants.tryDetectVersion();Bootstrap.bootStrap();}
    @Test void cannonChannelAndSharedSingleUseSessionsPreserveExistingOrdinals(){
        assertEquals(0,GrabbyDestructionAction.FURNITURE.ordinal());assertEquals(1,GrabbyDestructionAction.APPLIANCE.ordinal());assertEquals(2,GrabbyDestructionAction.MILL.ordinal());
        var player=UUID.randomUUID();var pos=BlockPos.ZERO;var target=new GrabbyDestructionSession.ApplianceTarget(Level.OVERWORLD,UUID.randomUUID(),pos);
        var s=GrabbyDestructionSessions.issueCannon(player,pos,Blocks.STONE.defaultBlockState(),new ItemStack(Items.IRON_AXE),target,100);
        assertEquals(GrabbyDestructionAction.CANNON,s.action());assertNull(s.appliance());assertNull(s.mill());
        var buf=new FriendlyByteBuf(Unpooled.buffer());try{CannonPromptPayload.STREAM_CODEC.encode(buf,new CannonPromptPayload(s.sessionId(),true));assertEquals(17,buf.readableBytes());assertTrue(CannonPromptPayload.STREAM_CODEC.decode(buf).paid());}finally{buf.release();}
        assertTrue(GrabbyDestructionSessions.consume(UUID.randomUUID(),s.sessionId(),101).isEmpty());assertTrue(GrabbyDestructionSessions.consume(player,s.sessionId(),101).isPresent());assertTrue(GrabbyDestructionSessions.consume(player,s.sessionId(),102).isEmpty());
        s=GrabbyDestructionSessions.issueCannon(player,pos,Blocks.STONE.defaultBlockState(),new ItemStack(Items.IRON_AXE),target,200);assertTrue(GrabbyDestructionSessions.cancelAppliance(player,s.sessionId()));assertTrue(GrabbyDestructionSessions.consume(player,s.sessionId(),201).isEmpty());
    }
}
