package com.seggellion.britannia_mod.appliance;

import com.seggellion.britannia_mod.mill.MillBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;

/** Only installation-owned block types; the cavity's food and retained construction are ordinary blocks. */
@EventBusSubscriber(modid="britannia_mod")
public final class StructuralMiningProtection {
    private StructuralMiningProtection() {}
    public static boolean protects(BlockState state) {
        var b=state.getBlock();
        return b instanceof MillBlock || b instanceof AppliancePartBlock
                || b instanceof ApplianceFragmentBlock || b instanceof ApplianceChimneyBlock;
    }
    @SubscribeEvent(priority=EventPriority.HIGHEST)
    public static void attack(PlayerInteractEvent.LeftClickBlock event) {
        if(protects(event.getLevel().getBlockState(event.getPos()))) event.setCanceled(true);
    }
    @SubscribeEvent(priority=EventPriority.HIGHEST)
    public static void breaking(BlockEvent.BreakEvent event) {
        if(protects(event.getState())) event.setCanceled(true);
    }
}
