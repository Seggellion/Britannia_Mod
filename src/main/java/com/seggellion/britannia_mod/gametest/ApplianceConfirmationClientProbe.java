package com.seggellion.britannia_mod.gametest;

import com.seggellion.britannia_mod.BritanniaMod;
import com.seggellion.britannia_mod.client.screen.GrabbyDestructionScreen;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ScreenEvent;
import org.lwjgl.glfw.GLFW;

/** Dev-only F8 exercises removed(), after a real wire-originated warning, on the disposable server. */
@EventBusSubscriber(modid=BritanniaMod.MODID,value=Dist.CLIENT)
public final class ApplianceConfirmationClientProbe {
    private ApplianceConfirmationClientProbe() {}
    @SubscribeEvent
    public static void closeExistingWarning(ScreenEvent.KeyPressed.Pre event) {
        Minecraft mc=Minecraft.getInstance();
        if(event.getKeyCode()!=GLFW.GLFW_KEY_F8||!(event.getScreen() instanceof GrabbyDestructionScreen)
                ||mc.getCurrentServer()==null||!"127.0.0.1:25577".equals(mc.getCurrentServer().ip))return;
        event.setCanceled(true);
        mc.setScreen(null);
        System.out.println("APPLIANCE_CONFIRMATION_NATIVE_CLOSE existing wire screen removed through F8; no screen constructed");
    }
}
