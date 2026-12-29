package com.seggellion.britannia_mod.event;

import com.mojang.logging.LogUtils;
import com.seggellion.britannia_mod.BritanniaMod;
import com.seggellion.britannia_mod.quest.v2.QuestV2Feature;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import org.slf4j.Logger;

/** Removes the one live QuestV1 artifact retirement is allowed to change: a tagged escort NPC. */
@EventBusSubscriber(modid = BritanniaMod.MODID, bus = EventBusSubscriber.Bus.GAME)
public final class LegacyQuestRetirementHandler {
    private static final Logger LOGGER = LogUtils.getLogger();

    private LegacyQuestRetirementHandler() {}

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        if (!QuestV2Feature.legacyRetired(event.getServer())) return;
        for (ServerLevel level : event.getServer().getAllLevels()) {
            for (Entity entity : level.getAllEntities()) retire(entity);
        }
    }

    @SubscribeEvent
    public static void onEntityJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide() || !isLegacyEscort(event.getEntity())
                || !QuestV2Feature.legacyRetired(event.getEntity().getServer())) return;
        if (retire(event.getEntity())) event.setCanceled(true);
    }

    /** Public test seam; discarding is silent and therefore cannot award, penalize, or call Rails. */
    public static boolean retire(Entity entity) {
        if (entity == null || entity.isRemoved() || !isLegacyEscort(entity)
                || !QuestV2Feature.legacyRetired(entity.getServer())) return false;
        String assignment = entity.getTags().stream()
                .filter(tag -> tag.startsWith("quest_escort_"))
                .findFirst().orElse("quest_escort_unknown");
        LOGGER.info("event=quest_v1_retired_escort_removed entity_uuid={} entity_type={} assignment={}",
                entity.getStringUUID(), entity.getType().toShortString(), assignment);
        entity.discard();
        return true;
    }

    public static boolean isLegacyEscort(Entity entity) {
        return entity != null && entity.getTags().stream().anyMatch(tag -> tag.startsWith("quest_escort_"));
    }
}
