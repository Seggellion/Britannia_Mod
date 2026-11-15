package com.seggellion.britannia_mod.cannon;

import com.seggellion.britannia_mod.grabbyhands.destruction.*;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.*;
import static org.junit.jupiter.api.Assertions.*;

class CannonPileSessionTest {
    @BeforeAll static void bootstrap(){net.minecraft.SharedConstants.tryDetectVersion();net.minecraft.server.Bootstrap.bootStrap();}
    @BeforeEach void clear(){GrabbyDestructionSessions.clear();}
    static GrabbyDestructionSession.PileTarget target(){return new GrabbyDestructionSession.PileTarget(Level.OVERWORLD,UUID.randomUUID(),BlockPos.ZERO,7);}
    @Test void pileTargetSharesExistingOneUseSessionStore(){var p=UUID.randomUUID();var t=target();var s=GrabbyDestructionSessions.issuePile(p,BlockPos.ZERO,Blocks.STONE.defaultBlockState(),new ItemStack(Items.IRON_AXE),t,1000);assertEquals(GrabbyDestructionAction.CANNON_PILE,s.action());assertEquals(t,s.pile());assertTrue(GrabbyDestructionSessions.consume(p,s.sessionId(),1001).isPresent());assertTrue(GrabbyDestructionSessions.consume(p,s.sessionId(),1002).isEmpty());}
    @Test void foreignConfirmationDoesNotConsumeOwnersQuestion(){var p=UUID.randomUUID();var s=GrabbyDestructionSessions.issuePile(p,BlockPos.ZERO,Blocks.STONE.defaultBlockState(),ItemStack.EMPTY,target(),1000);assertTrue(GrabbyDestructionSessions.consume(UUID.randomUUID(),s.sessionId(),1001).isEmpty());assertTrue(GrabbyDestructionSessions.pending(p).isPresent());}
    @Test void newerQuestionReplacesPileAndLifecycleInvalidationClearsIt(){var p=UUID.randomUUID();var a=GrabbyDestructionSessions.issuePile(p,BlockPos.ZERO,Blocks.STONE.defaultBlockState(),ItemStack.EMPTY,target(),1000);var b=GrabbyDestructionSessions.issue(p,BlockPos.ZERO,Blocks.STONE.defaultBlockState(),ItemStack.EMPTY,1001);assertTrue(GrabbyDestructionSessions.consume(p,a.sessionId(),1002).isEmpty());assertEquals(b,GrabbyDestructionSessions.pending(p).orElseThrow());GrabbyDestructionSessions.invalidate(p);assertTrue(GrabbyDestructionSessions.pending(p).isEmpty());}
    @Test void revisionCannotBeNegative(){assertThrows(IllegalArgumentException.class,()->new GrabbyDestructionSession.PileTarget(Level.OVERWORLD,UUID.randomUUID(),BlockPos.ZERO,-1));}
    @Test void existingWireOrdinalsRemainUnchanged(){assertEquals(0,GrabbyDestructionAction.FURNITURE.ordinal());assertEquals(1,GrabbyDestructionAction.APPLIANCE.ordinal());assertEquals(5,GrabbyDestructionAction.CANNON_PILE.ordinal());}
}
