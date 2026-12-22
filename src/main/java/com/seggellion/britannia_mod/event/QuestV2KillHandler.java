package com.seggellion.britannia_mod.event;

import com.seggellion.britannia_mod.BritanniaMod;
import com.seggellion.britannia_mod.quest.v2.QuestV2Loader;
import com.seggellion.britannia_mod.quest.v2.QuestV2Runtime;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;

/**
 * Observes final deaths for QuestV2 kill objectives. It runs last and does not receive cancelled
 * events, so a death another handler refused is never reported. {@link QuestEventHandler} keeps the
 * QuestV1 call, which it makes only for players QuestV1 still owns.
 */
@EventBusSubscriber(modid = BritanniaMod.MODID, bus = EventBusSubscriber.Bus.GAME)
public final class QuestV2KillHandler {
    private QuestV2KillHandler() {}

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onLivingDeath(LivingDeathEvent event) {
        LivingEntity victim = event.getEntity();
        // A player's UUID survives death, so it cannot identify one; no release-1 target is a player.
        if (victim.level().isClientSide() || victim instanceof Player) return;
        ServerPlayer player = lethalPlayer(event.getSource());
        if (player == null || QuestV2Runtime.executor(player, QuestV2Runtime.GameplayEvent.KILL)
                != QuestV2Runtime.Executor.V2) return;
        QuestV2Loader loader = QuestV2Runtime.find(player.getServer());
        if (loader == null) return;
        loader.playerKilled(player.getServer(), player.getUUID(), victim.getUUID(),
                BuiltInRegistries.ENTITY_TYPE.getKey(victim.getType()).toString());
    }

    /**
     * The player named by the lethal damage source itself, or who owns its projectile. Earlier
     * attackers, vanilla kill credit, nearby players and pet owners are deliberately not consulted.
     */
    static ServerPlayer lethalPlayer(DamageSource source) {
        Entity cause = source.getEntity();
        if ((cause == null || cause == source.getDirectEntity())
                && source.getDirectEntity() instanceof Projectile projectile) {
            cause = projectile.getOwner();
        }
        return cause instanceof ServerPlayer player && !player.isFakePlayer() ? player : null;
    }
}
