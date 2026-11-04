package com.seggellion.britannia_mod.mill;

import com.seggellion.britannia_mod.grabbyhands.destruction.*;
import com.seggellion.britannia_mod.network.payload.grabby.S2COpenGrabbyDestructionPromptPayload;
import io.netty.buffer.Unpooled;
import java.util.UUID;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class MillConfirmationSessionTest {
    @BeforeAll static void bootstrap() {SharedConstants.tryDetectVersion();Bootstrap.bootStrap();}
    @Test void newMillWarningCannotChangeTheExistingWarningWireShape() {
        var token=UUID.randomUUID();var buffer=new FriendlyByteBuf(Unpooled.buffer());
        try {
            MillPromptPayload.STREAM_CODEC.encode(buffer,new MillPromptPayload(token));
            assertEquals(16,buffer.readableBytes());assertEquals(token,MillPromptPayload.STREAM_CODEC.decode(buffer).sessionId());
            assertThrows(IllegalArgumentException.class,()->new S2COpenGrabbyDestructionPromptPayload(token,"Mill",0,GrabbyDestructionAction.MILL,false));
            assertEquals(0,GrabbyDestructionAction.FURNITURE.ordinal());assertEquals(1,GrabbyDestructionAction.APPLIANCE.ordinal());
        } finally {buffer.release();}
    }
    @Test void millSessionsShareReplacementCancellationExpiryAndSingleUseWithExistingQuestions() {
        var player=UUID.randomUUID();var pos=BlockPos.ZERO;
        var target=new GrabbyDestructionSession.ApplianceTarget(Level.OVERWORLD,UUID.randomUUID(),pos);
        var first=GrabbyDestructionSessions.issueMill(player,pos,Blocks.STONE.defaultBlockState(),new ItemStack(Items.IRON_AXE),target,100);
        assertEquals(GrabbyDestructionAction.MILL,first.action());assertNull(first.appliance());
        var second=GrabbyDestructionSessions.issueMill(player,pos,Blocks.STONE.defaultBlockState(),new ItemStack(Items.IRON_AXE),target,101);
        assertFalse(GrabbyDestructionSessions.cancelAppliance(player,first.sessionId()));
        assertTrue(GrabbyDestructionSessions.cancelAppliance(player,second.sessionId()));
        assertTrue(GrabbyDestructionSessions.consume(player,second.sessionId(),102).isEmpty());
        var third=GrabbyDestructionSessions.issueMill(player,pos,Blocks.STONE.defaultBlockState(),new ItemStack(Items.IRON_AXE),target,200);
        assertTrue(GrabbyDestructionSessions.consume(player,third.sessionId(),201).isPresent());
        assertTrue(GrabbyDestructionSessions.consume(player,third.sessionId(),202).isEmpty());
        var fourth=GrabbyDestructionSessions.issueMill(player,pos,Blocks.STONE.defaultBlockState(),new ItemStack(Items.IRON_AXE),target,300);
        assertTrue(GrabbyDestructionSessions.consume(player,fourth.sessionId(),300+GrabbyDestructionSessions.TTL_MILLIS).isEmpty());
    }
}
