package com.seggellion.britannia_mod.network;

import com.seggellion.britannia_mod.ui.ManaOverlayScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import com.seggellion.britannia_mod.client.gui.HouseManagementScreen;
import com.seggellion.britannia_mod.network.ManaSyncPayload;
import com.seggellion.britannia_mod.block.entity.TraderSpawnBlockEntity;
import com.seggellion.britannia_mod.block.entity.MerchantSpawnBlockEntity;
import com.seggellion.britannia_mod.block.entity.QuestGiverSpawnBlockEntity;
import com.seggellion.britannia_mod.network.RenameStorePayload;
import com.seggellion.britannia_mod.network.StoreSignScreenPayload;
import com.seggellion.britannia_mod.network.payload.TogglePrivacyPayload;
import com.seggellion.britannia_mod.network.payload.BuyItemsC2SPayload;
import com.seggellion.britannia_mod.network.payload.BuyMerchantItemsC2SPayload;
import com.seggellion.britannia_mod.network.payload.TransactionSuccessS2CPayload;
import com.seggellion.britannia_mod.network.payload.TransactionFailedS2CPayload;
import com.seggellion.britannia_mod.network.payload.CloseScreenS2CPayload;
import com.seggellion.britannia_mod.network.payload.OpenBlacksmithGuiS2CPayload;
import com.seggellion.britannia_mod.network.HousePlacementPayload;
import com.seggellion.britannia_mod.network.HouseManagementScreenPayload;
import com.seggellion.britannia_mod.network.SkillSyncPayload;
import com.seggellion.britannia_mod.network.payload.BritanniaSpawnConfigC2SPayload;
import com.seggellion.britannia_mod.network.payload.BritanniaSpawnScreenS2CPayload;
import com.seggellion.britannia_mod.network.payload.TraderSpawnConfigC2SPayload;
import com.seggellion.britannia_mod.network.payload.TraderSpawnResyncC2SPayload;
import com.seggellion.britannia_mod.network.payload.TraderSpawnScreenS2CPayload;
import com.seggellion.britannia_mod.network.payload.MerchantSpawnConfigC2SPayload;
import com.seggellion.britannia_mod.network.payload.MerchantSpawnResyncC2SPayload;
import com.seggellion.britannia_mod.network.payload.MerchantSpawnScreenS2CPayload;
import com.seggellion.britannia_mod.network.payload.QuestGiverSpawnScreenS2CPayload;
import com.seggellion.britannia_mod.network.payload.QuestGiverSpawnConfigC2SPayload;
import com.seggellion.britannia_mod.network.payload.QuestDestinationScreenS2CPayload;
import com.seggellion.britannia_mod.network.payload.QuestDestinationConfigC2SPayload;
import com.seggellion.britannia_mod.network.payload.CraftBlacksmithItemC2SPayload;
import com.seggellion.britannia_mod.network.payload.ChessBoardMoveC2SPayload;
import com.seggellion.britannia_mod.network.payload.ChessBoardScreenS2CPayload;
import com.seggellion.britannia_mod.network.payload.EscortArrivedS2CPayload;
import com.seggellion.britannia_mod.network.payload.OpenQuestScreenS2CPayload;
import com.seggellion.britannia_mod.network.payload.ItemBurnedS2CPayload;
import com.seggellion.britannia_mod.network.payload.ClientboundSyncGrapeColorsPayload;
import com.seggellion.britannia_mod.network.payload.ClientboundSyncQuestsPayload;
import com.seggellion.britannia_mod.network.payload.ServerboundQuitQuestPayload;
import com.seggellion.britannia_mod.network.payload.ClientboundQuestV2Payload;
import com.seggellion.britannia_mod.network.payload.ServerboundQuestV2ChoosePayload;
import com.seggellion.britannia_mod.network.payload.ServerboundQuestV2AbandonPayload;
import com.seggellion.britannia_mod.network.payload.ServerboundQuestV2NoticeAckPayload;
import com.seggellion.britannia_mod.network.payload.ServerboundQuestV2AcceptPayload;
import com.seggellion.britannia_mod.network.payload.QuestV2HelloPayload;
import com.seggellion.britannia_mod.quest.v2.QuestV2ClientSession;
import com.seggellion.britannia_mod.quest.v2.QuestV2Runtime;
import com.seggellion.britannia_mod.skill.crafting.CraftableDef;
import com.seggellion.britannia_mod.skill.crafting.CraftableRegistry;
import com.seggellion.britannia_mod.skill.BlacksmithCrafting;
import com.seggellion.britannia_mod.network.payload.SellItemsC2SPayload;
import com.seggellion.britannia_mod.network.HousePlacementHandler;
import com.seggellion.britannia_mod.structure.HousePrivacyHandler;
import com.seggellion.britannia_mod.block.entity.HouseLotBlockEntity;
import com.seggellion.britannia_mod.city.CityManager;
import com.seggellion.britannia_mod.inventory.CityInventory;
import com.seggellion.britannia_mod.city.City;
import com.seggellion.britannia_mod.registry.ItemRegistry;
import com.seggellion.britannia_mod.economy.ServerEconomyService;
import com.seggellion.britannia_mod.economy.MerchantEconomyService;
import com.seggellion.britannia_mod.spawner.BritanniaSpawnableEntities;
import com.seggellion.britannia_mod.quest.ServerQuestService;
import com.seggellion.britannia_mod.quest.ServerQuestTable;

import net.minecraft.world.level.block.entity.BlockEntity;

import com.seggellion.britannia_mod.structure.HouseActionHandler;
import com.seggellion.britannia_mod.network.ClientboundOpenNpcScreenPayload;
import com.seggellion.britannia_mod.network.QuestPayloadHandler;

import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.event.RegisterConfigurationTasksEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.handling.IPayloadHandler;
import net.minecraft.nbt.CompoundTag;
import com.seggellion.britannia_mod.registry.DataComponentRegistry;
import net.minecraft.core.registries.BuiltInRegistries;
import com.seggellion.britannia_mod.item.WeightedFishItem;
import net.neoforged.fml.loading.FMLLoader;

import net.minecraft.world.item.ItemStack;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.ChunkPos;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import org.slf4j.Logger;
import com.mojang.logging.LogUtils;

public class NetworkHandler {
    private static final Logger LOGGER = LogUtils.getLogger();

    public static void handleQuestV2Hello(ServerPlayer player, QuestV2HelloPayload payload) {
        if (!currentQuestV2Player(player)) return;
        var loader = QuestV2Runtime.get(player.getServer());
        if (loader != null) loader.confirmHello(player.getServer(), player.getUUID(), payload.protocol());
    }

    public static void handleQuestV2Accept(ServerPlayer player, ServerboundQuestV2AcceptPayload payload) {
        if (!currentQuestV2Player(player)) return;
        var loader = QuestV2Runtime.get(player.getServer());
        if (loader == null) return;
        try { loader.accept(player.getServer(), player.getUUID(), payload.token(), payload.index()); }
        catch (java.io.IOException failure) {
            LOGGER.error("Quest v2 acceptance persistence failed player={}", player.getStringUUID(), failure);
        }
    }

    public static void handleQuestV2Choose(ServerPlayer player, ServerboundQuestV2ChoosePayload payload) {
        if (!currentQuestV2Player(player)) return;
        var loader = QuestV2Runtime.get(player.getServer());
        if (loader == null) return;
        try { loader.choose(player.getServer(), player.getUUID(), payload.runPublicId(), payload.choiceKey()); }
        catch (java.io.IOException failure) {
            player.sendSystemMessage(Component.literal("The quest choice could not be saved."));
        }
    }

    public static void handleQuestV2Abandon(ServerPlayer player, ServerboundQuestV2AbandonPayload payload) {
        if (!currentQuestV2Player(player)) return;
        var loader = QuestV2Runtime.get(player.getServer());
        if (loader == null) return;
        try {
            loader.abandon(player.getServer(), player.getUUID(), payload.runPublicId(), payload.expectedRevision());
        }
        catch (java.io.IOException failure) {
            player.sendSystemMessage(Component.literal("The quest abandonment could not be saved."));
        }
    }

    public static void handleQuestV2NoticeAck(ServerPlayer player, ServerboundQuestV2NoticeAckPayload payload) {
        if (!currentQuestV2Player(player)) return;
        var loader = QuestV2Runtime.get(player.getServer());
        if (loader != null) loader.acknowledgeTerminalNotice(player.getServer(), player.getUUID(),
                payload.runPublicId(), payload.revision(), payload.outcome());
    }

    public static void dispatchQuestV2Payload(ClientboundQuestV2Payload payload,
                                               Consumer<ServerboundQuestV2NoticeAckPayload> acknowledgementSender,
                                               Runnable offerOpener) {
        ClientboundQuestV2Payload.HandleResult result = ClientboundQuestV2Payload.handle(payload,
                reason -> LOGGER.warn("Quest v2 client frame dropped reason={} kind={}",
                        reason, payload == null ? null : payload.kind()));
        if (result.acknowledgement() != null) acknowledgementSender.accept(result.acknowledgement());
        if (result.offersApplied()) offerOpener.run();
    }

    private static boolean currentQuestV2Player(ServerPlayer player) {
        return player != null && !player.hasDisconnected() && player.getServer() != null
                && player.getServer().getPlayerList().getPlayer(player.getUUID()) == player;
    }

    /**
     * Server-side gate for {@link QuestGiverSpawnConfigC2SPayload} (Rowan farming questline M1,
     * discovery D3). The screen that sends this payload opens only for administrators, but a client
     * can craft the packet without the screen, so the handler decides on its own: Creative or
     * permission level 2; within block-interaction reach of the position (the check vanilla applies
     * to the block-use packet that opened the screen); a quest-giver spawner actually at that
     * position; and a payload the spawner understands. Anything else changes nothing and logs one
     * line naming the player by UUID only.
     *
     * @return true when the configuration was applied
     */
    public static boolean applyQuestGiverSpawnConfig(ServerPlayer player, QuestGiverSpawnConfigC2SPayload payload) {
        if (player == null || payload == null) return false;
        ServerLevel level = player.serverLevel();
        String rejection = questGiverSpawnConfigRejection(player, level, payload);
        if (rejection != null) {
            net.minecraft.core.BlockPos pos = payload.pos();
            LOGGER.warn("event=quest_giver_spawn_config_rejected reason={} player={} pos={}",
                rejection, player.getStringUUID(),
                pos == null ? "none" : pos.getX() + "," + pos.getY() + "," + pos.getZ());
            return false;
        }
        if (level.getBlockEntity(payload.pos()) instanceof QuestGiverSpawnBlockEntity spawner) {
            // The directions hint is carried through untouched: it is presentation for this one
            // spawner and reaches neither the archetype nor the Rails identity.
            spawner.applyConfig(payload.npcName(), payload.cityName(), payload.customApiId(),
                payload.gender(), payload.spawnRadius(), payload.directions());
            return true;
        }
        return false;
    }

    /** The first gate the request fails, as the rejection log's {@code reason}; null when none. */
    private static String questGiverSpawnConfigRejection(ServerPlayer player, ServerLevel level,
                                                         QuestGiverSpawnConfigC2SPayload payload) {
        if (!(player.isCreative() || player.hasPermissions(2))) return "permission";
        net.minecraft.core.BlockPos pos = payload.pos();
        // Reach before the block lookup: asking for a block entity at a far position loads its chunk.
        if (level == null || pos == null || !player.canInteractWithBlock(pos, 1.0D)) return "reach";
        if (!(level.getBlockEntity(pos) instanceof QuestGiverSpawnBlockEntity)) return "block_entity";
        if (!payload.isValidShape()) return "payload";
        return null;
    }

 @SubscribeEvent
public static void register(final RegisterPayloadHandlersEvent event) {
    ClientModWhitelist.registerPayloads(event);

    final PayloadRegistrar registrar = event.registrar("1");
    // Axe warning codec v2 requires matching peers; unrelated channels retain their versions.
    final PayloadRegistrar confirmationRegistrar = event.registrar("2");
    final PayloadRegistrar v2Registrar = event.registrar("2").optional();
    registrar.playToServer(com.seggellion.britannia_mod.mill.MillHoldPayload.TYPE,
        com.seggellion.britannia_mod.mill.MillHoldPayload.STREAM_CODEC,
        (payload,context)->context.enqueueWork(()->{
            if(context.player() instanceof ServerPlayer player)
                com.seggellion.britannia_mod.mill.MillHoldSessions.handle(player,payload);
        }));
    registrar.playToServer(com.seggellion.britannia_mod.mill.MillPlacePayload.TYPE,
        com.seggellion.britannia_mod.mill.MillPlacePayload.STREAM_CODEC,
        (payload,context)->context.enqueueWork(()->{
            if(context.player() instanceof ServerPlayer player)
                com.seggellion.britannia_mod.mill.MillService.requestPlacement(player,payload.support());
        }));
    registrar.playToServer(com.seggellion.britannia_mod.cannon.CannonPlacePayload.TYPE,
        com.seggellion.britannia_mod.cannon.CannonPlacePayload.STREAM_CODEC,
        (payload,context)->context.enqueueWork(()->{
            if(context.player() instanceof ServerPlayer player)
                com.seggellion.britannia_mod.cannon.CannonService.requestPlacement(player,payload.support());
        }));
    event.registrar("1").optional().playToClient(com.seggellion.britannia_mod.cannon.CannonPromptPayload.TYPE,
        com.seggellion.britannia_mod.cannon.CannonPromptPayload.STREAM_CODEC,
        FMLLoader.getDist().isClient()?ClientNetworkHandler::handleCannonPrompt:(payload,context)->{});
    event.registrar("1").optional().playToClient(com.seggellion.britannia_mod.cannon.CannonUnloadPromptPayload.TYPE,
        com.seggellion.britannia_mod.cannon.CannonUnloadPromptPayload.STREAM_CODEC,
        FMLLoader.getDist().isClient()?ClientNetworkHandler::handleCannonUnloadPrompt:(payload,context)->{});
    event.registrar("1").optional().playToClient(com.seggellion.britannia_mod.mill.MillPromptPayload.TYPE,
        com.seggellion.britannia_mod.mill.MillPromptPayload.STREAM_CODEC,
        FMLLoader.getDist().isClient()?ClientNetworkHandler::handleMillPrompt:(payload,context)->{});
    registrar.playToServer(
        com.seggellion.britannia_mod.appliance.AppliancePlacePayload.TYPE,
        com.seggellion.britannia_mod.appliance.AppliancePlacePayload.STREAM_CODEC,
        (payload, context) -> context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player)
                com.seggellion.britannia_mod.appliance.ApplianceService.requestPlacement(player, payload.support());
        }));

    confirmationRegistrar.playToServer(
        com.seggellion.britannia_mod.network.payload.grabby.C2SCancelGrabbyDestructionPayload.TYPE,
        com.seggellion.britannia_mod.network.payload.grabby.C2SCancelGrabbyDestructionPayload.STREAM_CODEC,
        (payload, context) -> context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player)
                com.seggellion.britannia_mod.grabbyhands.destruction.GrabbyDestructionSessions.cancelAppliance(player.getUUID(), payload.sessionId());
        }));

    /* ---------- packets that exist on BOTH sides or are SERVER-bound ---------- */

    registrar.playToServer(
        com.seggellion.britannia_mod.network.payload.TrainingDummyHitC2SPayload.TYPE,
        com.seggellion.britannia_mod.network.payload.TrainingDummyHitC2SPayload.STREAM_CODEC,
        (payload, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer player) {
                com.seggellion.britannia_mod.network.payload.TrainingDummyHitC2SPayload.handle(payload, player);
            }
        }));

    registrar.playToServer(
        com.seggellion.britannia_mod.network.payload.ServiceNpcSpawnConfigureC2SPayload.TYPE,
        com.seggellion.britannia_mod.network.payload.ServiceNpcSpawnConfigureC2SPayload.STREAM_CODEC,
        com.seggellion.britannia_mod.network.payload.ServiceNpcSpawnPayloadHandler::handleConfigure
    );
    registrar.playToServer(
        com.seggellion.britannia_mod.network.payload.ServiceNpcSpawnResyncC2SPayload.TYPE,
        com.seggellion.britannia_mod.network.payload.ServiceNpcSpawnResyncC2SPayload.STREAM_CODEC,
        com.seggellion.britannia_mod.network.payload.ServiceNpcSpawnPayloadHandler::handleResync
    );
    registrar.playToClient(
        com.seggellion.britannia_mod.network.payload.ServiceNpcSpawnStateS2CPayload.TYPE,
        com.seggellion.britannia_mod.network.payload.ServiceNpcSpawnStateS2CPayload.STREAM_CODEC,
        FMLLoader.getDist().isClient()
            ? ClientNetworkHandler::handleServiceNpcSpawnState
            : (payload, context) -> {}
    );

    confirmationRegistrar.playToClient(
        com.seggellion.britannia_mod.network.payload.grabby.S2COpenGrabbyDestructionPromptPayload.TYPE,
        com.seggellion.britannia_mod.network.payload.grabby.S2COpenGrabbyDestructionPromptPayload.STREAM_CODEC,
        FMLLoader.getDist().isClient()
            ? ClientNetworkHandler::handleOpenGrabbyDestructionPrompt
            : (payload, context) -> {}
    );

    // Housing: the one flag ClientboundPlayerAbilitiesPacket does not carry. Without it a house
    // owner's client refuses their own break before the packet is ever sent.
    registrar.playToClient(
        com.seggellion.britannia_mod.network.payload.housing.S2CHouseBuildRightsPayload.TYPE,
        com.seggellion.britannia_mod.network.payload.housing.S2CHouseBuildRightsPayload.STREAM_CODEC,
        FMLLoader.getDist().isClient()
            ? ClientNetworkHandler::handleHouseBuildRights
            : (payload, context) -> {}
    );

    confirmationRegistrar.playToServer(
        com.seggellion.britannia_mod.network.payload.grabby.C2SConfirmGrabbyDestructionPayload.TYPE,
        com.seggellion.britannia_mod.network.payload.grabby.C2SConfirmGrabbyDestructionPayload.STREAM_CODEC,
        (payload, context) -> context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) {
                com.seggellion.britannia_mod.grabbyhands.destruction.GrabbyDestructionService
                        .confirm(player, payload.sessionId());
            }
        })
    );

    registrar.playToServer(
        BuyItemsC2SPayload.TYPE, BuyItemsC2SPayload.STREAM_CODEC,
        (payload, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer p) {
                BuyItemsC2SPayload.handle(payload, p);
            }
        }));

    registrar.playToServer(
        SellItemsC2SPayload.TYPE, SellItemsC2SPayload.STREAM_CODEC,
        (payload, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer p) {
                ServerEconomyService.sellRequestedItems(p, payload);
            }
        }));

    registrar.playToServer(
        BuyMerchantItemsC2SPayload.TYPE, BuyMerchantItemsC2SPayload.STREAM_CODEC,
        (payload, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer p) {
                MerchantEconomyService.buyRequestedItems(p, payload);
            }
        }));

    registrar.playToServer(
        HousePlacementPayload.TYPE, HousePlacementPayload.STREAM_CODEC,
        (payload, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer p) {
                HousePlacementHandler.handle(payload, p);
            }
        }));

    registrar.playToServer(
        SpellCastPayload.TYPE, SpellCastPayload.STREAM_CODEC,
        (data, ctx) -> handleSpellCastOnServer(data, ctx));

    registrar.playToServer(
        RenameStorePayload.TYPE, RenameStorePayload.STREAM_CODEC,
        (payload, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer p) {
                RenameStorePayload.handle(payload, p);
            }
        }));

    registrar.playToServer(
        RenameHousePayload.TYPE, RenameHousePayload.STREAM_CODEC,
        (payload, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer p) {
                RenameHouseHandler.handle(payload, p);
            }
        }));

    registrar.playToServer(
        UpdateSignStylePayload.TYPE, UpdateSignStylePayload.STREAM_CODEC,
        (payload, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer p) {
                UpdateSignStyleHandler.handle(payload, p);
            }
        }));

    registrar.playToServer(
        HouseManagementActionPayload.TYPE, HouseManagementActionPayload.STREAM_CODEC,
        (data, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer p
                    && data.action() == HouseManagementActionPayload.Action.REDEED) {
                HouseActionHandler.handleRedeed(p);
            }
        }));

registrar.playToServer(
    BritanniaSpawnConfigC2SPayload.TYPE,
    BritanniaSpawnConfigC2SPayload.STREAM_CODEC,
    (payload, ctx) -> ctx.enqueueWork(() -> {
        if (!(ctx.player() instanceof ServerPlayer player)) return;
        ServerLevel level = player.serverLevel();
        if (level == null) return;

        var be = level.getBlockEntity(payload.pos());
        if (be instanceof com.seggellion.britannia_mod.block.entity.BritanniaSpawnBlockEntity spawner) {
            if (!(player.isCreative() || player.hasPermissions(2))) return;
            if (!BritanniaSpawnableEntities.isAllowed(payload.entityId())) {
                player.sendSystemMessage(Component.literal("That entity is not allowed in a Britannia spawn block."));
                return;
            }
            spawner.applyConfig(
                payload.entityId(),
                payload.radius(),
                payload.minTicks(),
                payload.maxTicks(),
                payload.nightOnly(),
                payload.maxEntities()
            );
        }
    })
);

registrar.playToServer(
    TraderSpawnConfigC2SPayload.TYPE,
    TraderSpawnConfigC2SPayload.STREAM_CODEC,
    (payload, ctx) -> ctx.enqueueWork(() -> {
        if (!(ctx.player() instanceof ServerPlayer player)) return;

        LOGGER.info("Network TraderSpawnConfig received");

        ServerLevel level = player.serverLevel();
        if (level == null) return;

        var be = level.getBlockEntity(payload.pos());
        if (be instanceof TraderSpawnBlockEntity spawner) {
            spawner.applyAndResync(
                payload.traderType(),
                payload.cityName(),
                payload.townPersonAmount()
            );
        }
    })
);

registrar.playToServer(
    MerchantSpawnConfigC2SPayload.TYPE,
    MerchantSpawnConfigC2SPayload.STREAM_CODEC,
    (payload, ctx) -> ctx.enqueueWork(() -> {
        if (!(ctx.player() instanceof ServerPlayer player)) return;

        LOGGER.info("Network MerchantSpawnConfig received");

        ServerLevel level = player.serverLevel();
        if (level == null) return;

        var be = level.getBlockEntity(payload.pos());
        if (be instanceof MerchantSpawnBlockEntity spawner) {
            spawner.applyAndResync(
                payload.merchantType(),
                payload.cityName(),
                payload.townPersonAmount()
            );
        }
    })
);

registrar.playToServer(
    QuestGiverSpawnConfigC2SPayload.TYPE,
    QuestGiverSpawnConfigC2SPayload.STREAM_CODEC,
    (payload, ctx) -> ctx.enqueueWork(() -> {
        if (ctx.player() instanceof ServerPlayer player) {
            applyQuestGiverSpawnConfig(player, payload);
        }
    })
);

// Server bound (C2S) - When admin clicks Save
registrar.playToServer(
    QuestDestinationConfigC2SPayload.TYPE,
    QuestDestinationConfigC2SPayload.STREAM_CODEC,
    (payload, ctx) -> ctx.enqueueWork(() -> {
        if (!(ctx.player() instanceof net.minecraft.server.level.ServerPlayer player)) return;
        net.minecraft.server.level.ServerLevel level = player.serverLevel();
        if (level == null) return;

        net.minecraft.world.level.block.entity.BlockEntity be = level.getBlockEntity(payload.pos());
        if (be instanceof com.seggellion.britannia_mod.block.entity.QuestDestinationBlockEntity dest) {
            dest.applyConfig(payload.cityName());
        }
    })
);


registrar.playToServer(
    com.seggellion.britannia_mod.network.payload.QuestActionC2SPayload.TYPE,
    com.seggellion.britannia_mod.network.payload.QuestActionC2SPayload.STREAM_CODEC,
    (payload, ctx) -> ctx.enqueueWork(() -> {
        if (!(ctx.player() instanceof ServerPlayer player)) return;
        com.seggellion.britannia_mod.quest.QuestProxyService.handle(player, payload);
    })
);

registrar.playToServer(
    ServerboundQuitQuestPayload.TYPE,
    ServerboundQuitQuestPayload.STREAM_CODEC,
    (payload, ctx) -> ctx.enqueueWork(() -> {
        if (!(ctx.player() instanceof ServerPlayer player)) return;
        ServerQuestService.quitQuest(player, payload.questStateId());
    })
);


    registrar.playToClient(
        ItemBurnedS2CPayload.TYPE,
        ItemBurnedS2CPayload.CODEC,
        QuestPayloadHandler::handleItemBurned
    );

registrar.playToServer(
    TraderSpawnResyncC2SPayload.TYPE,
    TraderSpawnResyncC2SPayload.STREAM_CODEC,
    (payload, ctx) -> ctx.enqueueWork(() -> {
        if (!(ctx.player() instanceof ServerPlayer player)) return;
        ServerLevel level = player.serverLevel();
        if (level == null) return;

        var be = level.getBlockEntity(payload.pos());
        if (be instanceof com.seggellion.britannia_mod.block.entity.TraderSpawnBlockEntity spawner) {
            spawner.forceResync();
        }
    })
);

registrar.playToServer(
    MerchantSpawnResyncC2SPayload.TYPE,
    MerchantSpawnResyncC2SPayload.STREAM_CODEC,
    (payload, ctx) -> ctx.enqueueWork(() -> {
        if (!(ctx.player() instanceof ServerPlayer player)) return;
        ServerLevel level = player.serverLevel();
        if (level == null) return;

        var be = level.getBlockEntity(payload.pos());
        if (be instanceof MerchantSpawnBlockEntity spawner) {
            spawner.forceResync();
        }
    })
);


registrar.playToServer(
    TogglePrivacyPayload.TYPE,
    TogglePrivacyPayload.STREAM_CODEC,
    (pkt, ctx) -> ctx.enqueueWork(() -> {

        if (!(ctx.player() instanceof ServerPlayer player)) return;
        ServerLevel level = player.serverLevel();

        BlockEntity be = level.getBlockEntity(pkt.pos());
        if (!(be instanceof HouseLotBlockEntity lot)) return;

        HousePrivacyHandler.handle(player, lot, pkt.makePrivate());
    }));


// blacksmithing window

registrar.playToClient(
    com.seggellion.britannia_mod.network.payload.TriggerQuestS2CPayload.TYPE,
    com.seggellion.britannia_mod.network.payload.TriggerQuestS2CPayload.STREAM_CODEC,
    net.neoforged.fml.loading.FMLLoader.getDist().isClient()
        ? com.seggellion.britannia_mod.network.ClientNetworkHandler::handleTriggerQuest
        : (p, c) -> {}
);

registrar.playToClient(
    com.seggellion.britannia_mod.network.payload.QuestTriggerResultS2CPayload.TYPE,
    com.seggellion.britannia_mod.network.payload.QuestTriggerResultS2CPayload.STREAM_CODEC,
    net.neoforged.fml.loading.FMLLoader.getDist().isClient()
        ? com.seggellion.britannia_mod.network.ClientNetworkHandler::handleQuestTriggerResult
        : (p, c) -> {}
);

registrar.playToClient(
    com.seggellion.britannia_mod.network.payload.QuestActionResultS2CPayload.TYPE,
    com.seggellion.britannia_mod.network.payload.QuestActionResultS2CPayload.STREAM_CODEC,
    net.neoforged.fml.loading.FMLLoader.getDist().isClient()
        ? (payload, context) -> com.seggellion.britannia_mod.quest.network.QuestClient.handleProxyResult(payload)
        : (payload, context) -> {}
);

registrar.playToClient(
    OpenBlacksmithGuiS2CPayload.TYPE,
    OpenBlacksmithGuiS2CPayload.STREAM_CODEC,
    FMLLoader.getDist().isClient() 
        ? ClientNetworkHandler::handleOpenBlacksmithGui 
        : (payload, context) -> {} // Do nothing on a dedicated server
);


        // Mana sync
       /* ---------- client-bound packets ---------- */
// Mana sync
registrar.playToClient(
    ManaSyncPayload.TYPE,
    ManaSyncPayload.STREAM_CODEC,
    FMLLoader.getDist().isClient()
        ? ClientNetworkHandler::handleManaSyncOnClient
        : (p, c) -> {});

// Architect screen
registrar.playToClient(
    ClientboundOpenNpcScreenPayload.TYPE,
    ClientboundOpenNpcScreenPayload.STREAM_CODEC,
    FMLLoader.getDist().isClient()
        ? ClientNetworkHandler::handleOpenNpcScreen
        : (p, c) -> {}
);

// Close current screen
registrar.playToClient(
    CloseScreenS2CPayload.TYPE,
    CloseScreenS2CPayload.STREAM_CODEC,
    FMLLoader.getDist().isClient()
        ? CloseScreenS2CPayload::handle
        : (p, c) -> {});

// Store-sign screen
registrar.playToClient(
    StoreSignScreenPayload.TYPE,
    StoreSignScreenPayload.STREAM_CODEC,
    FMLLoader.getDist().isClient()
        ? ClientNetworkHandler::handleStoreSignScreenOnClient
        : (p, c) -> {});

// Transaction success / failure
registrar.playToClient(
    TransactionSuccessS2CPayload.TYPE,
    TransactionSuccessS2CPayload.STREAM_CODEC,
    FMLLoader.getDist().isClient()
        ? TransactionSuccessS2CPayload::handle
        : (p, c) -> {});

registrar.playToClient(
    TransactionFailedS2CPayload.TYPE,
    TransactionFailedS2CPayload.STREAM_CODEC,
    FMLLoader.getDist().isClient()
        ? TransactionFailedS2CPayload::handle
        : (p, c) -> {});

// Winery Bottling Logic
    registrar.playToServer(
        com.seggellion.britannia_mod.network.payload.BottlingPayload.TYPE,
        com.seggellion.britannia_mod.network.payload.BottlingPayload.STREAM_CODEC,
        com.seggellion.britannia_mod.network.ServerPayloadHandler::handleBottling
    );

// House-management screen
registrar.playToClient(
    HouseManagementScreenPayload.TYPE,
    HouseManagementScreenPayload.STREAM_CODEC,
    FMLLoader.getDist().isClient()
        ? ClientNetworkHandler::handleHouseScreenOnClient
        : (p, c) -> {});

    // skill system registration
    registrar.playToClient(
        SkillSyncPayload.TYPE,
        SkillSyncPayload.STREAM_CODEC,
        FMLLoader.getDist().isClient()
            ? (payload, ctx) -> ctx.enqueueWork(() -> SkillSyncPayload.handle(payload))
            : (p, c) -> {});

    registrar.playToClient(
        ClientboundSyncQuestsPayload.TYPE,
        ClientboundSyncQuestsPayload.STREAM_CODEC,
        FMLLoader.getDist().isClient()
            ? (payload, ctx) -> ctx.enqueueWork(() -> ClientboundSyncQuestsPayload.handle(payload))
            : (p, c) -> {});

    v2Registrar.playToClient(
        ClientboundQuestV2Payload.TYPE,
        ClientboundQuestV2Payload.STREAM_CODEC,
        FMLLoader.getDist().isClient()
            ? (payload, ctx) -> ctx.enqueueWork(() -> {
                if (!QuestV2ClientSession.compatible()) return;
                dispatchQuestV2Payload(payload, QuestV2ClientSession::acknowledge,
                        ClientNetworkHandler::openQuestV2Offers);
            })
            : (p, c) -> {});

    v2Registrar.playToServer(
        ServerboundQuestV2NoticeAckPayload.TYPE,
        ServerboundQuestV2NoticeAckPayload.STREAM_CODEC,
        (payload, ctx) -> ctx.enqueueWork(() -> {
            if (!(ctx.player() instanceof ServerPlayer player)) return;
            handleQuestV2NoticeAck(player, payload);
        }));

    v2Registrar.playToServer(
        ServerboundQuestV2ChoosePayload.TYPE,
        ServerboundQuestV2ChoosePayload.STREAM_CODEC,
        (payload, ctx) -> ctx.enqueueWork(() -> {
            if (!(ctx.player() instanceof ServerPlayer player)) return;
            handleQuestV2Choose(player, payload);
        }));

    v2Registrar.playToServer(
        ServerboundQuestV2AbandonPayload.TYPE,
        ServerboundQuestV2AbandonPayload.STREAM_CODEC,
        (payload, ctx) -> ctx.enqueueWork(() -> {
            if (!(ctx.player() instanceof ServerPlayer player)) return;
            handleQuestV2Abandon(player, payload);
        }));

    v2Registrar.playToServer(
        ServerboundQuestV2AcceptPayload.TYPE,
        ServerboundQuestV2AcceptPayload.STREAM_CODEC,
        (payload, ctx) -> ctx.enqueueWork(() -> {
            if (!(ctx.player() instanceof ServerPlayer player)) return;
            handleQuestV2Accept(player, payload);
        }));

    v2Registrar.playBidirectional(
        QuestV2HelloPayload.TYPE,
        QuestV2HelloPayload.STREAM_CODEC,
        (payload, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.flow().isClientbound()) {
                if (FMLLoader.getDist().isClient()) ctx.reply(QuestV2ClientSession.hello(payload.protocol()));
                return;
            }
            if (ctx.player() instanceof ServerPlayer player) {
                handleQuestV2Hello(player, payload);
            }
        }));

    // The shard's grape id-to-colour table. Server-authoritative and clientbound only: the client
    // already receives the planted variety id, and this is the table it needs to colour it.
    registrar.playToClient(
        ClientboundSyncGrapeColorsPayload.TYPE,
        ClientboundSyncGrapeColorsPayload.STREAM_CODEC,
        FMLLoader.getDist().isClient()
            ? (payload, ctx) -> ctx.enqueueWork(() -> ClientboundSyncGrapeColorsPayload.handle(payload))
            : (p, c) -> {});

registrar.playToClient(
    BritanniaSpawnScreenS2CPayload.TYPE,
    BritanniaSpawnScreenS2CPayload.STREAM_CODEC,
    net.neoforged.fml.loading.FMLLoader.getDist().isClient()
        ? com.seggellion.britannia_mod.network.ClientNetworkHandler::handleBritanniaSpawnScreen
        : (p, c) -> {}
);

registrar.playToServer(
    CraftBlacksmithItemC2SPayload.TYPE,
    CraftBlacksmithItemC2SPayload.STREAM_CODEC,
    NetworkHandler::handleCraftBlacksmithItem
);

registrar.playToServer(
    ChessBoardMoveC2SPayload.TYPE,
    ChessBoardMoveC2SPayload.STREAM_CODEC,
    (payload, ctx) -> ctx.enqueueWork(() -> {
        if (ctx.player() instanceof ServerPlayer player) {
            ChessBoardMoveC2SPayload.handle(payload, player);
        }
    })
);

registrar.playToClient(
    ChessBoardScreenS2CPayload.TYPE,
    ChessBoardScreenS2CPayload.STREAM_CODEC,
    net.neoforged.fml.loading.FMLLoader.getDist().isClient()
        ? com.seggellion.britannia_mod.network.ClientNetworkHandler::handleChessBoardScreen
        : (p, c) -> {}
);

registrar.playToClient(
    TraderSpawnScreenS2CPayload.TYPE,
    TraderSpawnScreenS2CPayload.STREAM_CODEC,
    net.neoforged.fml.loading.FMLLoader.getDist().isClient()
        ? com.seggellion.britannia_mod.network.ClientNetworkHandler::handleTraderSpawnScreen
        : (p, c) -> {}
);

// ✅ Safe Registration
registrar.playToClient(
    MerchantSpawnScreenS2CPayload.TYPE,
    MerchantSpawnScreenS2CPayload.STREAM_CODEC,
    net.neoforged.fml.loading.FMLLoader.getDist().isClient()
        ? com.seggellion.britannia_mod.network.ClientNetworkHandler::handleMerchantSpawnScreen
        : (p, c) -> {}
);

registrar.playToClient(
    QuestDestinationScreenS2CPayload.TYPE,
    QuestDestinationScreenS2CPayload.STREAM_CODEC,
    net.neoforged.fml.loading.FMLLoader.getDist().isClient()
        ? com.seggellion.britannia_mod.network.ClientNetworkHandler::handleQuestDestinationScreen
        : (p, c) -> {}
);

registrar.playToClient(
    EscortArrivedS2CPayload.TYPE,
    EscortArrivedS2CPayload.STREAM_CODEC,
    net.neoforged.fml.loading.FMLLoader.getDist().isClient()
        ? com.seggellion.britannia_mod.network.ClientNetworkHandler::handleEscortArrived
        : (p, c) -> {}
);

registrar.playToClient(
    QuestGiverSpawnScreenS2CPayload.TYPE,
    QuestGiverSpawnScreenS2CPayload.STREAM_CODEC,
    net.neoforged.fml.loading.FMLLoader.getDist().isClient()
        ? com.seggellion.britannia_mod.network.ClientNetworkHandler::handleQuestGiverSpawnScreen
        : (p, c) -> {}
);

// Milestone 7 Slice B: real Bank Screen (replaces Slice A's chat-message placeholder)
registrar.playToClient(
    com.seggellion.britannia_mod.network.payload.BankAccountOpenedS2CPayload.TYPE,
    com.seggellion.britannia_mod.network.payload.BankAccountOpenedS2CPayload.STREAM_CODEC,
    net.neoforged.fml.loading.FMLLoader.getDist().isClient()
        ? com.seggellion.britannia_mod.network.ClientNetworkHandler::handleBankAccountOpened
        : (p, c) -> {}
);

// Milestone 9 Slice 3a: real deposit/withdrawal triggers from the Bank Box screen
registrar.playToClient(
    com.seggellion.britannia_mod.network.payload.GuildTrainingOpenS2CPayload.TYPE,
    com.seggellion.britannia_mod.network.payload.GuildTrainingOpenS2CPayload.STREAM_CODEC,
    net.neoforged.fml.loading.FMLEnvironment.dist.isClient()
        ? com.seggellion.britannia_mod.network.ClientNetworkHandler::handleGuildTrainingOpen
        : (payload, ctx) -> { }
);
// Guildmaster milestone 6: the training request. Intent only - the packet names a
// Guildmaster and a skill, and every price, value and balance is derived server-side.
registrar.playToServer(
    com.seggellion.britannia_mod.network.payload.GuildTrainingRequestC2SPayload.TYPE,
    com.seggellion.britannia_mod.network.payload.GuildTrainingRequestC2SPayload.STREAM_CODEC,
    (payload, ctx) -> ctx.enqueueWork(() -> {
        if (ctx.player() instanceof ServerPlayer p) {
            com.seggellion.britannia_mod.service.guild.GuildTrainingPacketService
                .handleTrainingRequest(p, payload);
        }
    })
);
registrar.playToServer(
    com.seggellion.britannia_mod.network.payload.BankDepositRequestC2SPayload.TYPE,
    com.seggellion.britannia_mod.network.payload.BankDepositRequestC2SPayload.STREAM_CODEC,
    (payload, ctx) -> ctx.enqueueWork(() -> {
        if (ctx.player() instanceof ServerPlayer p) {
            com.seggellion.britannia_mod.service.banking.BankingTransferPacketService.handleDeposit(p, payload);
        }
    })
);
registrar.playToServer(
    com.seggellion.britannia_mod.network.payload.BankWithdrawalRequestC2SPayload.TYPE,
    com.seggellion.britannia_mod.network.payload.BankWithdrawalRequestC2SPayload.STREAM_CODEC,
    (payload, ctx) -> ctx.enqueueWork(() -> {
        if (ctx.player() instanceof ServerPlayer p) {
            com.seggellion.britannia_mod.service.banking.BankingTransferPacketService.handleWithdrawal(p, payload);
        }
    })
);
registrar.playToClient(
    com.seggellion.britannia_mod.network.payload.BankTransferResultS2CPayload.TYPE,
    com.seggellion.britannia_mod.network.payload.BankTransferResultS2CPayload.STREAM_CODEC,
    net.neoforged.fml.loading.FMLLoader.getDist().isClient()
        ? com.seggellion.britannia_mod.network.ClientNetworkHandler::handleBankTransferResult
        : (p, c) -> {}
);

// Milestone 10 Slice 2: real currency withdrawal trigger from the Bank Box screen
registrar.playToServer(
    com.seggellion.britannia_mod.network.payload.BankCurrencyWithdrawalRequestC2SPayload.TYPE,
    com.seggellion.britannia_mod.network.payload.BankCurrencyWithdrawalRequestC2SPayload.STREAM_CODEC,
    (payload, ctx) -> ctx.enqueueWork(() -> {
        if (ctx.player() instanceof ServerPlayer p) {
            com.seggellion.britannia_mod.service.banking.BankingTransferPacketService.handleCurrencyWithdrawal(p, payload);
        }
    })
);

// Milestone 17 gate corrective: explicit cheque redemption (double-click in the Bank Box's
// pack grid). The deposit packet stores cheques like any item now; cashing is this request.
registrar.playToServer(
    com.seggellion.britannia_mod.network.payload.BankChequeRedemptionRequestC2SPayload.TYPE,
    com.seggellion.britannia_mod.network.payload.BankChequeRedemptionRequestC2SPayload.STREAM_CODEC,
    (payload, ctx) -> ctx.enqueueWork(() -> {
        if (ctx.player() instanceof ServerPlayer p) {
            com.seggellion.britannia_mod.service.banking.BankingTransferPacketService.handleChequeRedemption(p, payload);
        }
    })
);

// Cashing a cheque that is stored in the vault (double-click in the Bank Box grid).
registrar.playToServer(
    com.seggellion.britannia_mod.network.payload.BankStoredChequeRedemptionRequestC2SPayload.TYPE,
    com.seggellion.britannia_mod.network.payload.BankStoredChequeRedemptionRequestC2SPayload.STREAM_CODEC,
    (payload, ctx) -> ctx.enqueueWork(() -> {
        if (ctx.player() instanceof ServerPlayer p) {
            com.seggellion.britannia_mod.service.banking.BankingTransferPacketService.handleStoredChequeRedemption(p, payload);
        }
    })
);

// Bank interface rebuild, Milestone 6b: Deposit All Coins, from the Bank Balance Screen.
registrar.playToServer(
    com.seggellion.britannia_mod.network.payload.BankDepositAllCoinsRequestC2SPayload.TYPE,
    com.seggellion.britannia_mod.network.payload.BankDepositAllCoinsRequestC2SPayload.STREAM_CODEC,
    (payload, ctx) -> ctx.enqueueWork(() -> {
        if (ctx.player() instanceof ServerPlayer p) {
            com.seggellion.britannia_mod.service.banking.BankingTransferPacketService.handleDepositAllCoins(p, payload);
        }
    })
);

// Milestone 11 NeoForge Slice 1: real cheque issuance trigger from BankChequeIssuanceScreen
registrar.playToServer(
    com.seggellion.britannia_mod.network.payload.BankChequeIssuanceRequestC2SPayload.TYPE,
    com.seggellion.britannia_mod.network.payload.BankChequeIssuanceRequestC2SPayload.STREAM_CODEC,
    (payload, ctx) -> ctx.enqueueWork(() -> {
        if (ctx.player() instanceof ServerPlayer p) {
            com.seggellion.britannia_mod.service.banking.BankingTransferPacketService.handleChequeIssuance(p, payload);
        }
    })
);

registrar.playToServer(
    com.seggellion.britannia_mod.network.payload.dye.C2SConfirmDyeApplicationPayload.TYPE,
    com.seggellion.britannia_mod.network.payload.dye.C2SConfirmDyeApplicationPayload.STREAM_CODEC,
    (payload, context) -> context.enqueueWork(() -> {
        if (context.player() instanceof ServerPlayer player) {
            com.seggellion.britannia_mod.dye.preview.DyePreviewRuntime.confirm(player, payload.sessionId());
        }
    })
);

registrar.playToServer(
    com.seggellion.britannia_mod.network.payload.dye.C2SCancelDyePreviewPayload.TYPE,
    com.seggellion.britannia_mod.network.payload.dye.C2SCancelDyePreviewPayload.STREAM_CODEC,
    (payload, context) -> context.enqueueWork(() -> {
        if (context.player() instanceof ServerPlayer player) {
            com.seggellion.britannia_mod.dye.preview.DyePreviewRuntime.cancel(player, payload.sessionId());
        }
    })
);

registrar.playToClient(
    com.seggellion.britannia_mod.network.payload.dye.S2COpenDyePreviewPayload.TYPE,
    com.seggellion.britannia_mod.network.payload.dye.S2COpenDyePreviewPayload.STREAM_CODEC,
    FMLLoader.getDist().isClient()
        ? ClientNetworkHandler::handleOpenDyePreview
        : (payload, context) -> {}
);

registrar.playToClient(
    com.seggellion.britannia_mod.network.payload.dye.S2CDyeApplicationResultPayload.TYPE,
    com.seggellion.britannia_mod.network.payload.dye.S2CDyeApplicationResultPayload.STREAM_CODEC,
    FMLLoader.getDist().isClient()
        ? ClientNetworkHandler::handleDyeApplicationResult
        : (payload, context) -> {}
);

registrar.playToClient(
    com.seggellion.britannia_mod.network.payload.banner.S2CBannerRenderDataPayload.TYPE,
    com.seggellion.britannia_mod.network.payload.banner.S2CBannerRenderDataPayload.STREAM_CODEC,
    FMLLoader.getDist().isClient()
        ? ClientNetworkHandler::handleBannerRenderData
        : (payload, context) -> {}
);

registrar.playToClient(
    com.seggellion.britannia_mod.network.payload.banner.S2CBannerPlacementOrientationPayload.TYPE,
    com.seggellion.britannia_mod.network.payload.banner.S2CBannerPlacementOrientationPayload.STREAM_CODEC,
    FMLLoader.getDist().isClient()
        ? ClientNetworkHandler::handleBannerPlacementOrientation
        : (payload, context) -> {}
);

registrar.playToClient(
    com.seggellion.britannia_mod.network.payload.banner.S2CBannerRegistrySyncPayload.TYPE,
    com.seggellion.britannia_mod.network.payload.banner.S2CBannerRegistrySyncPayload.STREAM_CODEC,
    FMLLoader.getDist().isClient()
        ? ClientNetworkHandler::handleBannerRegistrySync
        : (payload, context) -> {}
);


    
}

@SubscribeEvent
public static void registerConfigurationTasks(final RegisterConfigurationTasksEvent event) {
    ClientModWhitelist.registerConfigurationTasks(event);
}

public static void handleCraftBlacksmithItem(CraftBlacksmithItemC2SPayload payload, IPayloadContext context) {
    // ALWAYS enqueue work to the main thread when modifying game state/inventory
    context.enqueueWork(() -> {
        ServerPlayer player = (ServerPlayer) context.player();
        if (!com.seggellion.britannia_mod.skill.BlacksmithSessionManager.validate(player, payload.sessionToken())) {
            player.sendSystemMessage(net.minecraft.network.chat.Component.literal("Blacksmithing session expired."));
            return;
        }
        
        switch (payload.action()) {
            case CRAFT -> {
                CraftableDef def = CraftableRegistry.get(payload.craftableId());
                if (def != null) BlacksmithCrafting.processCraftRequest(player, def);
            }
            case REPAIR -> BlacksmithCrafting.processRepairRequest(player, payload.targetToken());
            case SMELT -> BlacksmithCrafting.processSmeltRequest(player, payload.targetToken());
        }
    });
}





public static void sendToServer(SpellCastPayload payload) {
    if (FMLLoader.getDist().isClient()) {
        Minecraft.getInstance().getConnection().send(new ServerboundCustomPayloadPacket(payload));
    }
}

   public static void sendToServer(HousePlacementPayload payload) {
        if (FMLLoader.getDist().isClient()) {
            Minecraft.getInstance()
                     .getConnection()
                     .send(new ServerboundCustomPayloadPacket(payload));
        }
    }
    

public static void sendToServer(CustomPacketPayload payload) {
    if (FMLLoader.getDist().isClient()) {
        Minecraft.getInstance().getConnection().send(new ServerboundCustomPayloadPacket(payload));
    }
}

    // Method to send packets from server → client
    public static void sendToPlayer(ServerPlayer player, CustomPacketPayload payload) {
        player.connection.send(new ClientboundCustomPayloadPacket(payload));
    }
        // ✅ Handle spell casting on server
    public static void handleSpellCastOnServer(SpellCastPayload data, IPayloadContext context) {
        context.enqueueWork(() -> {
            Player playerEntity = context.player();
            if (playerEntity instanceof ServerPlayer player) {
                data.handleOnServer(player);
            }
        });
    }
}
