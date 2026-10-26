package com.seggellion.britannia_mod.appliance;
import java.util.function.BiConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
/** Client installs this hook; common/server class loading never resolves a renderer. */
public final class ApplianceClientEffects {
    public static BiConsumer<Level,BlockPos> terminalSeen=(l,p)->{};
    private ApplianceClientEffects(){}
}
