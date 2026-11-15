package com.seggellion.britannia_mod.network;

import com.google.gson.Gson;
import com.google.gson.JsonSyntaxException;
import com.mojang.logging.LogUtils;
import com.seggellion.britannia_mod.client.gui.HouseManagementScreen;
import com.seggellion.britannia_mod.client.gui.NpcCatalogScreen;
import com.seggellion.britannia_mod.network.HouseManagementScreenPayload;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import com.seggellion.britannia_mod.network.ManaSyncPayload;
import com.seggellion.britannia_mod.npc.TraderRoleHandler;
import com.seggellion.britannia_mod.network.RenameStorePayload;
import com.seggellion.britannia_mod.network.StoreSignScreenPayload;
import com.seggellion.britannia_mod.npc.NpcRoleHandler;
import com.seggellion.britannia_mod.shop.Product;

import com.seggellion.britannia_mod.network.payload.OpenBlacksmithGuiS2CPayload;
import com.seggellion.britannia_mod.network.payload.BritanniaSpawnScreenS2CPayload;
import com.seggellion.britannia_mod.client.screen.BritanniaSpawnScreen;
import com.seggellion.britannia_mod.client.screen.BlacksmithyScreen;
import com.seggellion.britannia_mod.network.payload.TraderSpawnScreenS2CPayload;
import com.seggellion.britannia_mod.network.payload.MerchantSpawnScreenS2CPayload;
import com.seggellion.britannia_mod.network.ClientboundOpenNpcScreenPayload;
import com.seggellion.britannia_mod.client.screen.TraderSpawnScreen;
import com.seggellion.britannia_mod.client.screen.MerchantSpawnScreen;
import com.seggellion.britannia_mod.client.screen.StoreSignScreen;
import com.seggellion.britannia_mod.entity.ArchitectEntity;
import com.seggellion.britannia_mod.ui.ManaOverlayScreen;

// --- NEW IMPORTS START ---
import com.seggellion.britannia_mod.network.payload.QuestDestinationScreenS2CPayload;
import com.seggellion.britannia_mod.client.screen.QuestDestinationScreen;
import com.seggellion.britannia_mod.network.payload.EscortArrivedS2CPayload;
import com.seggellion.britannia_mod.client.gui.QuestScreenText;
import com.seggellion.britannia_mod.client.gui.QuestTriggerResultPresentation;
import com.seggellion.britannia_mod.quest.ClientQuestEntry;
import com.seggellion.britannia_mod.quest.ClientQuestTable;
import com.seggellion.britannia_mod.quest.QuestEntryParser;
import com.seggellion.britannia_mod.network.payload.QuestTriggerResultS2CPayload;
import com.seggellion.britannia_mod.client.screen.QuestDecisionScreen;
import com.seggellion.britannia_mod.network.payload.QuestGiverSpawnScreenS2CPayload;
import com.seggellion.britannia_mod.client.screen.QuestGiverSpawnScreen;
import com.seggellion.britannia_mod.client.screen.ChessBoardScreen;
import com.seggellion.britannia_mod.client.screen.ServiceNpcSpawnScreen;
import com.seggellion.britannia_mod.network.payload.ServiceNpcSpawnStateS2CPayload;
import com.seggellion.britannia_mod.client.screen.DyePreviewScreen;
import com.seggellion.britannia_mod.network.payload.dye.S2CDyeApplicationResultPayload;
import com.seggellion.britannia_mod.network.payload.dye.S2COpenDyePreviewPayload;
import com.seggellion.britannia_mod.network.payload.banner.S2CBannerRenderDataPayload;
import com.seggellion.britannia_mod.network.payload.banner.S2CBannerPlacementOrientationPayload;
import com.seggellion.britannia_mod.quest.QuestManager;
import com.seggellion.britannia_mod.quest.network.QuestModels;
// --- NEW IMPORTS END ---

import com.seggellion.britannia_mod.network.payload.BankAccountOpenedS2CPayload;
import com.seggellion.britannia_mod.client.screen.BankMainScreen;
import com.seggellion.britannia_mod.client.screen.bank.BankNavigation;
import com.seggellion.britannia_mod.client.screen.bank.BankingScreen;
import com.seggellion.britannia_mod.client.screen.bank.ClientBankingSession;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.world.entity.player.Player;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.slf4j.Logger;

@OnlyIn(Dist.CLIENT)
public class ClientNetworkHandler {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final Gson GSON = new Gson();

    /** Client-only screen boundary; common network registration must not verify a Screen subtype. */
    public static void openQuestV2Offers() {
        if (com.seggellion.britannia_mod.quest.v2.QuestV2ClientOffers.state() != null) {
            Minecraft.getInstance().setScreen(
                    new com.seggellion.britannia_mod.client.gui.QuestV2OfferScreen());
        } else if (Minecraft.getInstance().screen
                instanceof com.seggellion.britannia_mod.client.gui.QuestV2OfferScreen) {
            Minecraft.getInstance().setScreen(null);
        }
    }

    private static final TextColor GRAY_848484 = TextColor.fromRgb(0x848484);
    private static final ResourceLocation FONT_UO_CLASSIC =
            ResourceLocation.fromNamespaceAndPath("britannia_mod", "uo_classic");
    private static final Style UO_STYLE = Style.EMPTY.withFont(FONT_UO_CLASSIC);

    public static void handleServiceNpcSpawnState(
            ServiceNpcSpawnStateS2CPayload payload,
            IPayloadContext context
    ) {
        context.enqueueWork(() -> {
            Minecraft minecraft = Minecraft.getInstance();
            if (minecraft.screen instanceof ServiceNpcSpawnScreen screen) {
                screen.acceptState(payload);
            }
        });
    }
// 1. Your existing 4-argument method for NPCs
    public static void openQuestDecisionScreen(
        com.seggellion.britannia_mod.quest.network.QuestModels.QuestResponse response, 
        String npcName, 
        String gender, 
        java.util.UUID npcUuid
    ) {
        net.minecraft.client.Minecraft.getInstance().setScreen(
            new com.seggellion.britannia_mod.client.screen.QuestDecisionScreen(response, npcName, gender, npcUuid)
        );
    }

    // 2. ADD THIS: The 3-argument fallback for Environmental Triggers
    public static void openQuestDecisionScreen(
        com.seggellion.britannia_mod.quest.network.QuestModels.QuestResponse response, 
        String title, 
        java.util.UUID npcUuid
    ) {
        // Automatically passes "unknown" for the gender so the 4-arg method is happy
        openQuestDecisionScreen(response, title, "unknown", npcUuid);
    }

    public static void handleHouseScreenOnClient(HouseManagementScreenPayload data, IPayloadContext context) {
        context.enqueueWork(() -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player != null && mc.level != null) {
                mc.setScreen(new HouseManagementScreen(
                    data.pos(), // BlockPos
                    data.uuid(),    // UUID
                    data.username(),
                    data.houseType(),
                    data.houseName()
                ));
            }
        });
    }

    public static void handleOpenGrabbyDestructionPrompt(
            com.seggellion.britannia_mod.network.payload.grabby.S2COpenGrabbyDestructionPromptPayload payload,
            IPayloadContext context) {
        context.enqueueWork(() -> Minecraft.getInstance().setScreen(
                new com.seggellion.britannia_mod.client.screen.GrabbyDestructionScreen(
                        payload.sessionId(), payload.objectName(), payload.occupiedSlots(), payload.action(), payload.infiniteMaterials())));
    }

    public static void handleMillPrompt(com.seggellion.britannia_mod.mill.MillPromptPayload payload,IPayloadContext context) {
        context.enqueueWork(()->Minecraft.getInstance().setScreen(
                new com.seggellion.britannia_mod.client.screen.GrabbyDestructionScreen(payload.sessionId(),"",0,
                        com.seggellion.britannia_mod.grabbyhands.destruction.GrabbyDestructionAction.MILL,false)));
    }
    public static void handleCannonUnloadPrompt(com.seggellion.britannia_mod.cannon.CannonUnloadPromptPayload payload,IPayloadContext context){
        context.enqueueWork(()->Minecraft.getInstance().setScreen(new com.seggellion.britannia_mod.client.screen.GrabbyDestructionScreen(payload.sessionId(),"",0,
            com.seggellion.britannia_mod.grabbyhands.destruction.GrabbyDestructionAction.CANNON_UNLOAD,false)));
    }
    public static void handleCannonPrompt(com.seggellion.britannia_mod.cannon.CannonPromptPayload payload,IPayloadContext context) {
        context.enqueueWork(()->Minecraft.getInstance().setScreen(
                new com.seggellion.britannia_mod.client.screen.GrabbyDestructionScreen(payload.sessionId(),"",0,
                        com.seggellion.britannia_mod.grabbyhands.destruction.GrabbyDestructionAction.CANNON,!payload.paid())));
    }

    /**
     * Records whether the server currently lends this player the right to build.
     *
     * <p>Consumed only by {@code ClientAdventureBreakGateMixin}, which stops the client refusing a
     * break the server would have allowed. It grants nothing by itself.
     */
    public static void handleHouseBuildRights(
            com.seggellion.britannia_mod.network.payload.housing.S2CHouseBuildRightsPayload payload,
            IPayloadContext context) {
        context.enqueueWork(() ->
                com.seggellion.britannia_mod.client.house.ClientHouseBuildRights.set(payload.granted()));
    }

    public static void handleOpenBlacksmithGui(OpenBlacksmithGuiS2CPayload payload, IPayloadContext context) {
        // enqueueWork ensures this runs on the main client rendering thread
        context.enqueueWork(() -> {
            // Open the screen and pass it the ingotId we sent from the server
            Minecraft.getInstance().setScreen(new BlacksmithyScreen(payload.ingotId(), payload.learnedRecipes(),
                    payload.race(), payload.gender(), payload.sessionToken()));
        });
    }

    public static void handleOpenNpcScreen(ClientboundOpenNpcScreenPayload pkt, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null || mc.level == null) return;

            Player player = mc.player;
            NpcRoleHandler roleHandler = com.seggellion.britannia_mod.npc.TraderRoleHandlers.create(
                    pkt.npcType(), pkt.role(), pkt.city());

            java.util.List<Product> products = pkt.products().stream().map(product -> new Product(
                    product.itemId(),
                    product.name(),
                    product.price(),
                    product.currency(),
                    product.icon().isBlank() ? null : ResourceLocation.tryParse(product.icon())
            )).toList();
            // Anything the trader declined is said out loud, whether or not the rest of the
            // offer stands: a partly-refused sale used to look identical to a wholly refused
            // one, and a wholly refused one looked identical to a misrouted endpoint.
            int spoken = 0;
            for (ClientboundOpenNpcScreenPayload.Notice notice : pkt.notices()) {
                String line = noticeLine(pkt.role(), notice);
                if (line == null) continue;
                say(player, line);
                spoken++;
            }

            if (products.isEmpty()) {
                    if (spoken == 0) {
                        say(player, pkt.npcType() == com.seggellion.britannia_mod.npc.NpcType.MERCHANT
                                ? pkt.role() + " says: 'I have nothing the city can produce right now.'"
                                : pkt.role() + " says: 'I am not interested in anything you have.'");
                    }
                    return;
            }

            mc.setScreen(new NpcCatalogScreen(
                    pkt.npcType(),
                    pkt.role(),
                    pkt.city(),
                    pkt.entityId(),
                    player,
                    roleHandler,
                    products
            ));
        });
    }

    private static void say(Player player, String message) {
        player.sendSystemMessage(Component.literal(message)
                .withStyle(Style.EMPTY.withFont(FONT_UO_CLASSIC).withColor(GRAY_848484)));
    }

    /**
     * The trader's own words for a Rails refusal code, or {@code null} for a code this client
     * keeps quiet about — see {@link com.seggellion.britannia_mod.npc.NpcNoticeVoice}, which owns
     * the wording and the silences so both can be tested off the client thread.
     */
    private static String noticeLine(String role, ClientboundOpenNpcScreenPayload.Notice notice) {
        return com.seggellion.britannia_mod.npc.NpcNoticeVoice.line(role, notice.code(), notice.subject());
    }

    public static void handleStoreSignScreenOnClient(StoreSignScreenPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player != null && mc.level != null) {
                mc.setScreen(new StoreSignScreen(
                    payload.pos(),
                    payload.storeName(),
                    payload.signType(),
                    payload.isAdmin()
                ));
            }
        });
    }

    public static void handleBritanniaSpawnScreen(BritanniaSpawnScreenS2CPayload p, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            var mc = Minecraft.getInstance();
            if (mc.player == null) return;
            mc.setScreen(new BritanniaSpawnScreen(
                    p.pos(),
                    p.entityId(),
                    p.radius(),
                    p.minTicks(),
                    p.maxTicks(),
                    p.nightOnly(),
                    p.maxEntities(),
                    p.activeEntities() // ✅ added
            ));
        });
    }

/**
 * Milestone 6: nothing sends this payload, and what it did -- ask the client to assert a trigger
 * the server had already decided -- is exactly the round trip finding Q-05 is about. It is kept
 * registered so an older client cannot desync on an unknown type, and it no longer acts.
 */
public static void handleTriggerQuest(com.seggellion.britannia_mod.network.payload.TriggerQuestS2CPayload payload, IPayloadContext ctx) {
    ctx.enqueueWork(() -> LOGGER.debug("Ignoring legacy trigger-quest payload quest_id={} trigger_key={}; "
            + "objectives are decided server-side", payload.questId(), payload.triggerKey()));
}

public static void handleQuestTriggerResult(QuestTriggerResultS2CPayload payload, IPayloadContext ctx) {
    ctx.enqueueWork(() -> {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            LOGGER.warn("Quest trigger result ignored because client player is null quest_id={} trigger_key={}",
                    payload.questId(), payload.triggerKey());
            return;
        }

        QuestModels.QuestResponse response;
        try {
            response = GSON.fromJson(payload.responseJson(), QuestModels.QuestResponse.class);
        } catch (JsonSyntaxException e) {
            LOGGER.error("Quest trigger result JSON parse failed quest_id={} trigger_key={} body={}",
                    payload.questId(), payload.triggerKey(), payload.responseJson(), e);
            return;
        }

        if (response == null) {
            LOGGER.warn("Quest trigger result was empty quest_id={} trigger_key={}", payload.questId(), payload.triggerKey());
            return;
        }

        if (!response.success) {
            LOGGER.warn("Quest trigger result failure quest_id={} trigger_key={} error={}",
                    payload.questId(), payload.triggerKey(), response.error);
            if (response.error != null && !response.error.isBlank()) {
                mc.player.sendSystemMessage(uoMessage(response.error));
            }
            return;
        }

        QuestManager.getInstance().setCurrentQuestState(response);

        // Rowan farming questline M8. Before anything is composed from the journal: this payload
        // carries the advanced journal entry, and nothing was reading it. ClientQuestTable was
        // written only by the login/quit sync and by talking to a giver, so the notice below read
        // pre-advance detail and printed the same objective after hoeing, after fertilizing, after
        // planting and after watering, claimPending was stale-false so the return-to-Rowan line
        // never fired at the moment it exists for, and the journal screen was frozen between
        // conversations. The refresh has to happen here, ahead of both the notice and the dialogue
        // screen, because both read the table rather than the response.
        refreshJournalFromTriggerResult(payload.responseJson(), payload.questId(),
                payload.triggerKey());

        handleQuestClientActions(response, payload.questId(), payload.triggerKey());

        // Rowan farming questline M8 item 4. Two changes here:
        //
        // 1. A farming objective completing no longer opens a screen. Those objectives fire while
        //    the player is hoeing, fertilizing, planting and watering, so the old behaviour put a
        //    dialogue over the plot they were standing on and took the mouse mid-task. The reward
        //    is claimed at the quest giver, not in a popup at the plot, so an unprompted result is
        //    now an action-bar line and a toast and nothing else. A result that arrived because
        //    the player is talking to somebody still opens the dialogue.
        //
        // 2. The attribution is no longer the hardcoded "The Guardian" -- wrong for every quest,
        //    and conspicuously wrong for a questline whose giver is a farmer called Rowan. The
        //    name comes from the conversation, then the response, then the journal entry.
        TriggerPresentation presentation = PENDING_TRIGGER_PRESENTATION;
        boolean fromConversation = presentation != null
                && presentation.matches(payload.questId(), payload.triggerKey());
        if (fromConversation) {
            PENDING_TRIGGER_PRESENTATION = null;
        }

        QuestTriggerResultPresentation.Outcome outcome =
                QuestTriggerResultPresentation.decide(response.currentNode != null, fromConversation);
        switch (outcome) {
            case OPEN_DIALOGUE -> openQuestDecisionScreen(response, presentation.npcName(),
                    presentation.npcGender(), presentation.npcUuid());
            case QUIET_NOTICE -> showQuietObjectiveNotice(mc, response, payload.questId());
            case NOTHING -> LOGGER.warn(
                    "Quest trigger response missing node quest_id={} trigger_key={}",
                    payload.questId(), payload.triggerKey());
        }
    });
}

/**
 * Applies the journal entry a trigger result carried, so the client's mirror is level with the
 * advance before anything is composed from it.
 *
 * <p>Reads {@code accepted_quest} / {@code accepted_quests} out of the payload body, as
 * {@code QuestActionDispatcher} does server-side. Direct action paths can forward the raw Rails
 * body; watcher and environmental paths re-serialize {@code QuestResponse}, whose
 * {@code acceptedQuest} member preserves the singular {@code accepted_quest} entry. A body carrying
 * no journal entry leaves the table exactly as it was: absent is "this response said nothing about
 * the journal", never "the journal is empty".
 */
private static void refreshJournalFromTriggerResult(String responseJson, long questId,
                                                    String triggerKey) {
    if (responseJson == null || responseJson.isBlank()) return;
    try {
        com.google.gson.JsonElement parsed = com.google.gson.JsonParser.parseString(responseJson);
        if (!parsed.isJsonObject()) return;
        java.util.List<ClientQuestEntry> advanced =
                QuestEntryParser.parseAcceptedQuests(parsed.getAsJsonObject());
        ClientQuestTable.updateFromTriggerResult(parsed.getAsJsonObject(), questId, advanced);
    } catch (RuntimeException malformed) {
        // The response already parsed as a QuestResponse to get here, so this is a shape problem
        // rather than a syntax one. A journal that could not be refreshed is the old behaviour,
        // not a reason to drop the notice the player is waiting for.
        LOGGER.warn("Quest trigger result journal refresh failed quest_id={} trigger_key={} error={}",
                questId, triggerKey, malformed.toString());
    }
}

/**
 * The quiet form of a quest result (M8 item 4): a line on the action bar and a toast, attributed
 * to the quest giver by name, and no screen.
 *
 * <p>Attribution goes through {@link QuestTriggerResultPresentation#attribution} rather than a
 * constant. When nothing at all names a giver the toast says so in a translated string; it does
 * not invent one, which is what "The Guardian" was.
 *
 * <p>Which of the two sentences to say is {@link QuestTriggerResultPresentation#objectiveNotice},
 * a pure function, so "a second objective says something different from the first" and "the last
 * one switches to the claim line" are assertable. It reads the journal entry, which
 * {@link #refreshJournalFromTriggerResult} has already brought level with this advance.
 */
private static void showQuietObjectiveNotice(Minecraft mc, QuestModels.QuestResponse response,
                                             long questId) {
    if (mc.player == null) return;

    ClientQuestEntry entry = ClientQuestTable.findByQuestId(Long.toString(questId));
    String giver = QuestTriggerResultPresentation.attribution(
            "", response.questGiverName, entry == null ? "" : entry.questGiverName());

    QuestTriggerResultPresentation.Notice notice = QuestTriggerResultPresentation.objectiveNotice(
            entry == null ? "" : entry.detail().objective(),
            response.questTitle,
            entry != null && entry.detail().claimPending(),
            giver);

    Component argument = switch (notice.kind()) {
        case READY_TO_CLAIM -> notice.argument().isEmpty()
                ? Component.translatable(QuestScreenText.GIVER_UNKNOWN)
                : Component.literal(notice.argument());
        case ADVANCED -> Component.literal(notice.argument());
    };
    Component line = Component.translatable(notice.translationKey(), argument);

    mc.player.displayClientMessage(line.copy().withStyle(UO_STYLE), true);
    mc.getToasts().addToast(SystemToast.multiline(mc, SystemToast.SystemToastId.PERIODIC_NOTIFICATION,
            Component.translatable(QuestScreenText.OBJECTIVE_TOAST_TITLE).withStyle(UO_STYLE),
            line.copy().withStyle(UO_STYLE)));
}

/**
 * Rowan farming questline M10: the rendering moved to
 * {@link com.seggellion.britannia_mod.client.quest.QuestClientActions}, so the turn-in path --
 * which comes back through {@code QuestClient}, not through this payload -- shows the same
 * achievement toast and plays the same sound as an objective result. Whether an achievement is
 * announced at all is the server's decision, already made and applied to this response.
 */
private static void handleQuestClientActions(QuestModels.QuestResponse response, long questId, String triggerKey) {
    com.seggellion.britannia_mod.client.quest.QuestClientActions.present(
            response.client_actions, questId, triggerKey);
}

private static MutableComponent uoMessage(String text) {
    return Component.literal(text).withStyle(UO_STYLE);
}

    public static void handleTraderSpawnScreen(TraderSpawnScreenS2CPayload payload, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            Minecraft mc = Minecraft.getInstance();
            mc.setScreen(new TraderSpawnScreen(
                payload.pos(),
                payload.traderType(),
                payload.cityName(),
                payload.townPersonAmount()
            ));
        });
    }

    public static void handleMerchantSpawnScreen(MerchantSpawnScreenS2CPayload payload, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            Minecraft mc = Minecraft.getInstance();
            mc.setScreen(new MerchantSpawnScreen(
                    payload.pos(),
                    payload.merchantType(),
                    payload.cityName(),
                    payload.townPersonAmount()
            ));
        });
    }

    public static void handleManaSyncOnClient(ManaSyncPayload data, IPayloadContext context) {
        context.enqueueWork(() -> {
            ManaOverlayScreen overlay = ManaOverlayScreen.getInstance();
            if (overlay != null) {
                overlay.updateMana(data.mana());
            }
        });
    }

    // --- NEW HANDLERS START ---
    
    public static void handleQuestDestinationScreen(QuestDestinationScreenS2CPayload payload, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            Minecraft.getInstance().setScreen(
                new QuestDestinationScreen(
                    payload.pos(),
                    payload.cityName()
                )
            );
        });
    }

    /**
     * An escort reached its destination.
     *
     * <p>Milestone 6: the SERVER detects the arrival and fires the trigger; this payload is
     * presentation only. It records who arrived so the trigger result that follows can open the
     * decision screen with their name and gender rather than a generic narrator, and it asserts
     * nothing -- the client no longer tells the server that an objective was met.
     */
    public static void handleEscortArrived(EscortArrivedS2CPayload payload, IPayloadContext ctx) {
        ctx.enqueueWork(() -> PENDING_TRIGGER_PRESENTATION = new TriggerPresentation(
            payload.questId(), payload.triggerKey(), payload.npcName(),
            payload.npcGender(), payload.npcUuid()));
    }

    /** Who a pending server-fired trigger belongs to, for presentation only. */
    private record TriggerPresentation(long questId, String triggerKey, String npcName,
                                       String npcGender, java.util.UUID npcUuid) {
        boolean matches(long otherQuestId, String otherTriggerKey) {
            return questId == otherQuestId && triggerKey != null && triggerKey.equals(otherTriggerKey);
        }
    }

    private static TriggerPresentation PENDING_TRIGGER_PRESENTATION;

    /**
     * A {@code bank.open} result, or the refresh push that follows every confirmed mutation --
     * the two are the same payload and cannot be told apart here.
     *
     * <p><b>Bank interface rebuild, Milestone 4: this is the cutover.</b> It used to be
     * {@code setScreen(new BankScreen(payload))} unconditionally, which rebuilt the whole screen
     * on every refresh and threw away whatever the player had selected, scrolled to or typed. Now
     * the payload updates {@link ClientBankingSession} and the screen is left alone if banking is
     * already open -- screens read the session as they draw, so fresh state needs no rebuild.
     *
     * <p>{@link BankNavigation#refreshRoute} owns the decision so it can be tested without a
     * client; see its docs for the one behaviour deliberately preserved rather than improved.
     */
    /**
     * Guildmaster milestone 6. Opens the training screen unconditionally: this payload is only
     * ever sent in direct response to the player interacting with a Guildmaster, so unlike
     * banking there is no refresh case that must avoid re-opening a dismissed screen.
     */
    public static void handleGuildTrainingOpen(
            com.seggellion.britannia_mod.network.payload.GuildTrainingOpenS2CPayload payload,
            IPayloadContext ctx
    ) {
        ctx.enqueueWork(() -> net.minecraft.client.Minecraft.getInstance().setScreen(
                new com.seggellion.britannia_mod.client.screen.guild.GuildmasterTrainingScreen(payload)));
    }

    public static void handleBankAccountOpened(BankAccountOpenedS2CPayload payload, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            Minecraft minecraft = Minecraft.getInstance();
            boolean bankingOpen = minecraft.screen instanceof BankingScreen;

            // The mutation sounds (owner, 2026-08-04) play on SUCCESS, and the refresh IS the
            // success signal -- a rejection arrives as a result payload and stays silent.
            // Captured before applyAccountOpened resolves the lock, and only for the same
            // teller: a refresh from a different teller starts a fresh session and says nothing
            // about the old request.
            ClientBankingSession before = ClientBankingSession.active();
            com.seggellion.britannia_mod.client.screen.bank.BankMutationCue cue =
                    before != null && before.tellerEntityId() == payload.entityId()
                            ? com.seggellion.britannia_mod.client.screen.bank.BankMutationCue.forSuccess(
                                    before.pendingOperation(), before.pendingMovesCurrency())
                            : com.seggellion.britannia_mod.client.screen.bank.BankMutationCue.SILENT;

            switch (BankNavigation.refreshRoute(bankingOpen, payload.refresh())) {
                // Milestone 17: a late refresh after the player closed banking. Not applied to
                // the session either -- that would resurrect a session for an interaction the
                // player ended, and the next genuine open re-fetches everything anyway.
                case DISCARD -> { }
                case OPEN_MAIN -> {
                    ClientBankingSession.applyAccountOpened(payload);
                    playMutationSuccessSound(minecraft, cue);
                    minecraft.setScreen(new BankMainScreen());
                }
                case KEEP_CURRENT -> {
                    ClientBankingSession.applyAccountOpened(payload);
                    playMutationSuccessSound(minecraft, cue);
                }
            }
        });
    }

    /**
     * Coins jingle whichever way they move; an item thuds into the vault and the satchel creaks
     * when it comes back. {@link com.seggellion.britannia_mod.client.screen.bank.BankMutationCue}
     * made the decision (and is tested); this only maps a cue to a registered event.
     */
    private static void playMutationSuccessSound(
            Minecraft minecraft, com.seggellion.britannia_mod.client.screen.bank.BankMutationCue cue
    ) {
        net.minecraft.sounds.SoundEvent event = switch (cue) {
            case COIN -> com.seggellion.britannia_mod.ModSounds.GOLD_COIN.get();
            case ITEM_DEPOSITED -> com.seggellion.britannia_mod.ModSounds.BANK_DEPOSIT.get();
            case ITEM_WITHDRAWN -> com.seggellion.britannia_mod.ModSounds.BANK_WITHDRAW.get();
            case SILENT -> null;
        };
        if (event == null) return;
        minecraft.getSoundManager().play(
                net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(event, 1.0F));
    }

    /**
     * A clean-rejection, reconciliation-required, or other non-success outcome for an in-flight
     * banking mutation. A clean confirm never reaches this handler at all -- see {@code
     * BankTransferResultS2CPayload}'s own docs for why the account/bank_items refresh (a fresh
     * {@link BankAccountOpenedS2CPayload}, handled just above) is the success signal instead.
     *
     * <p>Milestone 19: this handler no longer touches any screen. Every rebuilt screen reads the
     * outcome off {@link ClientBankingSession} while rendering, so recording it there is the
     * whole job -- and a result that arrives after the player closed banking is dropped by the
     * session itself rather than by a screen check here (design §5.3).
     */
    public static void handleBankTransferResult(
            com.seggellion.britannia_mod.network.payload.BankTransferResultS2CPayload payload, IPayloadContext ctx
    ) {
        ctx.enqueueWork(() -> ClientBankingSession.applyTransferResult(payload));
    }

    public static void handleQuestGiverSpawnScreen(QuestGiverSpawnScreenS2CPayload payload, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            Minecraft.getInstance().setScreen(
                new QuestGiverSpawnScreen(
                    payload.pos(),
                    payload.npcName(),
                    payload.cityName(),
                    payload.customApiId(),
                    payload.gender(),
                    payload.spawnRadius()
                )
            );
        });
    }

    public static void handleChessBoardScreen(com.seggellion.britannia_mod.network.payload.ChessBoardScreenS2CPayload payload, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.screen instanceof ChessBoardScreen chessScreen) {
                chessScreen.updateState(payload.state());
            } else {
                mc.setScreen(new ChessBoardScreen(payload.pos(), payload.state()));
            }
        });
    }

    public static void handleOpenDyePreview(S2COpenDyePreviewPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> Minecraft.getInstance().setScreen(new DyePreviewScreen(payload)));
    }

    public static void handleBannerRenderData(S2CBannerRenderDataPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> com.seggellion.britannia_mod.client.banner.ClientBannerRenderData
                .replace(payload.snapshot()));
    }

    public static void handleBannerRegistrySync(
            com.seggellion.britannia_mod.network.payload.banner.S2CBannerRegistrySyncPayload payload,
            IPayloadContext context) {
        context.enqueueWork(() -> {
            // The integrated server shares the JVM-wide BannerDataRegistries with its client:
            // the datapack publication already present is authoritative and must not be
            // replaced by a wire round-trip of itself (which would also discard the validation
            // diagnostics keyed to that exact publication instance). Only a remote client,
            // which has no publication of its own, adopts the synced snapshot.
            if (Minecraft.getInstance().hasSingleplayerServer()) {
                return;
            }
            if (payload.published()) {
                com.seggellion.britannia_mod.bannerdyeing.registry.BannerRegistryClientSync
                        .publishFromServerSync(payload.snapshot());
            }
        });
    }

    public static void handleBannerPlacementOrientation(
            S2CBannerPlacementOrientationPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> com.seggellion.britannia_mod.client.banner.ClientBannerPlacementState
                .replace(payload.orientation()));
    }

    public static void handleDyeApplicationResult(
            S2CDyeApplicationResultPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            Minecraft minecraft = Minecraft.getInstance();
            if (minecraft.screen instanceof DyePreviewScreen screen) {
                screen.handleResult(payload);
            }
        });
    }

    // Helper method to safely send packets to the server from the client side
    public static void sendToServer(CustomPacketPayload payload) {
        if (Minecraft.getInstance().getConnection() != null) {
            Minecraft.getInstance().getConnection().send(payload);
        }
    }
    
    // --- NEW HANDLERS END ---
}
