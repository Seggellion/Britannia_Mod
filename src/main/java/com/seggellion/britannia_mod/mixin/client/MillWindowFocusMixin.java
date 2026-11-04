package com.seggellion.britannia_mod.mixin.client;

import com.seggellion.britannia_mod.mill.MillHoldClient;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value=Minecraft.class,remap=false)
public abstract class MillWindowFocusMixin {
    @Inject(method="setWindowActive",at=@At("RETURN"))
    private void britannia$stopHeldMillOnFocusLoss(boolean active,CallbackInfo ci){if(!active)MillHoldClient.focusLost();}
}
