package com.seggellion.britannia_mod.cannon;
import com.seggellion.britannia_mod.grabbyhands.destruction.*;
import com.seggellion.britannia_mod.network.payload.grabby.S2COpenGrabbyDestructionPromptPayload;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.*;
import static org.junit.jupiter.api.Assertions.*;
class CannonUnloadSessionTest {
    @BeforeAll static void bootstrap(){net.minecraft.SharedConstants.tryDetectVersion();net.minecraft.server.Bootstrap.bootStrap();}
    @Test void unloadIntentIsDistinctRevisionBoundAndUsesExistingCancellationAndOneUse(){
        assertEquals(3,GrabbyDestructionAction.CANNON.ordinal());assertEquals(4,GrabbyDestructionAction.CANNON_UNLOAD.ordinal());
        var actor=UUID.randomUUID();var target=new GrabbyDestructionSession.ApplianceTarget(Level.OVERWORLD,UUID.randomUUID(),BlockPos.ZERO);
        var s=GrabbyDestructionSessions.issueCannonUnload(actor,BlockPos.ZERO,Blocks.STONE.defaultBlockState(),target,42,100);
        assertTrue(s.cannonUnload());assertEquals(42,s.cannonRevision());assertEquals(GrabbyDestructionAction.CANNON_UNLOAD,s.action());assertTrue(s.expectedTool().isEmpty());
        assertThrows(IllegalArgumentException.class,()->new S2COpenGrabbyDestructionPromptPayload(s.sessionId(),"Cannon",0,GrabbyDestructionAction.CANNON_UNLOAD,false));
        assertTrue(GrabbyDestructionSessions.consume(UUID.randomUUID(),s.sessionId(),101).isEmpty());assertTrue(GrabbyDestructionSessions.consume(actor,s.sessionId(),101).isPresent());assertTrue(GrabbyDestructionSessions.consume(actor,s.sessionId(),102).isEmpty());
        var newer=GrabbyDestructionSessions.issueCannonUnload(actor,BlockPos.ZERO,Blocks.STONE.defaultBlockState(),target,43,103);
        assertFalse(GrabbyDestructionSessions.cancelAppliance(actor,s.sessionId()));assertTrue(GrabbyDestructionSessions.cancelAppliance(actor,newer.sessionId()));
    }
}
