package com.seggellion.britannia_mod.baking;

import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/** Ordinary-player read-only help. No permissions, recipes, inventory or timers are changed. */
@EventBusSubscriber(modid="britannia_mod")
public final class BakingCommands {
    private BakingCommands() {}
    @SubscribeEvent public static void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("baking")
            .then(Commands.literal("help").executes(context->{
                for(String section:new String[]{"grains","mill","flour","dough","rest","malting","oven","stages","returns"})
                    context.getSource().sendSuccess(()->Component.translatable("help.britannia_mod.baking."+section),false);
                return 1;
            })));
    }
}
