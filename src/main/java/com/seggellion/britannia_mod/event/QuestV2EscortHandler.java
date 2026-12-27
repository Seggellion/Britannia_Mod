package com.seggellion.britannia_mod.event;

import com.seggellion.britannia_mod.BritanniaMod;
import com.seggellion.britannia_mod.entity.QuestGiverEntity;
import com.seggellion.britannia_mod.quest.v2.QuestV2Loader;
import com.seggellion.britannia_mod.quest.v2.QuestV2Runtime;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Loaded-entity hooks for v2 escorts; no hook loads or forces a chunk. */
@EventBusSubscriber(modid = BritanniaMod.MODID, bus = EventBusSubscriber.Bus.GAME)
public final class QuestV2EscortHandler {
    private QuestV2EscortHandler() {}

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof QuestGiverEntity escort)
                || escort.level().isClientSide() || escort.getQuestV2EscortBinding() == null) return;
        QuestV2Loader loader = QuestV2Runtime.find(escort.getServer());
        if (loader != null) loader.escortDied(escort.getServer(), escort);
    }

    @SubscribeEvent
    public static void onJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide() || !(event.getEntity() instanceof QuestGiverEntity escort)
                || escort.getQuestV2EscortBinding() == null || escort.getServer() == null) return;
        QuestV2Loader loader = QuestV2Runtime.get(escort.getServer());
        if (loader != null) loader.escortJoined(escort.getServer(), escort);
    }

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        QuestV2Loader loader = QuestV2Runtime.get(event.getServer());
        if (loader == null) return;
        for (ServerLevel level : event.getServer().getAllLevels()) {
            for (Entity entity : level.getAllEntities()) {
                if (entity instanceof QuestGiverEntity escort && escort.getQuestV2EscortBinding() != null) {
                    loader.escortJoined(event.getServer(), escort);
                }
            }
        }
        loader.maintainEscorts(event.getServer());
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        if (event.getServer().getTickCount() % 20 != 0) return;
        QuestV2Loader loader = QuestV2Runtime.find(event.getServer());
        if (loader != null) loader.maintainEscorts(event.getServer());
    }
}
