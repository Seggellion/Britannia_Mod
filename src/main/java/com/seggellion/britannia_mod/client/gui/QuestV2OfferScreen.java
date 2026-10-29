package com.seggellion.britannia_mod.client.gui;

import com.seggellion.britannia_mod.quest.v2.QuestV2ClientOffers;
import com.seggellion.britannia_mod.quest.v2.QuestV2ClientSession;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** D-0118 offer confirmation: server-authored title and summary are rendered as literal components. */
public final class QuestV2OfferScreen extends Screen {
    private int firstOffer;

    public QuestV2OfferScreen() { super(Component.literal("Available quests")); }

    @Override protected void init() {
        super.init();
        refreshWidgets();
    }

    private void refreshWidgets() {
        clearWidgets();
        QuestV2ClientOffers.State offers = QuestV2ClientOffers.state();
        if (offers == null) { onClose(); return; }
        int capacity = Math.max(1, (Math.max(108, height) - 70) / 38);
        QuestV2OfferPresentation.Page page = QuestV2OfferPresentation.page(offers.count(), firstOffer, capacity);
        firstOffer = page.firstOffer();
        for (int index : page.offerIndices()) {
            int selected = index;
            QuestV2OfferPresentation.Offer offered = QuestV2OfferPresentation.offer(offers, index);
            String label = offered.title() == null ? "Accept quest " + (index + 1) : offered.title();
            Button accept = Button.builder(Component.literal(label), button -> {
                if (QuestV2ClientSession.accept(offers.token(), selected)) refreshWidgets();
            }).bounds(Math.max(8, width / 2 - 110), 28 + (index - page.firstOffer()) * 38, 220, 20).build();
            accept.active = QuestV2ClientOffers.canAccept();
            addRenderableWidget(accept);
        }
        int bottom = Math.max(8, height - 28);
        if (page.hasPrevious()) addRenderableWidget(Button.builder(Component.literal("Previous"), button -> {
            firstOffer = page.previousFirst(); refreshWidgets();
        }).bounds(Math.max(8, width / 2 - 126), bottom, 80, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Close"), button -> onClose())
                .bounds(Math.max(8, width / 2 - 40), bottom, 80, 20).build());
        if (page.hasNext()) addRenderableWidget(Button.builder(Component.literal("Next"), button -> {
            firstOffer = page.nextFirst(); refreshWidgets();
        }).bounds(Math.max(8, width / 2 + 46), bottom, 80, 20).build());
    }

    @Override public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderBackground(graphics, mouseX, mouseY, partialTick);
        graphics.drawCenteredString(font, title, width / 2, 10, 0xFFFFFF);
        QuestV2ClientOffers.State offers = QuestV2ClientOffers.state();
        if (offers != null) {
            QuestV2OfferPresentation.Page page = QuestV2OfferPresentation.page(offers.count(), firstOffer,
                    Math.max(1, (Math.max(108, height) - 70) / 38));
            for (int index : page.offerIndices()) {
                QuestV2OfferPresentation.Offer offered = QuestV2OfferPresentation.offer(offers, index);
                if (offered.summary() != null) {
                    graphics.drawCenteredString(font, QuestScreenDraw.fit(font, Component.literal(offered.summary()),
                            Math.max(1, width - 24)), width / 2,
                            50 + (index - page.firstOffer()) * 38, 0xFFFFFF);
                }
            }
            if (page.totalOffers() > page.capacity()) {
                graphics.drawString(font, Component.literal((page.firstOffer() + 1) + "-"
                                + page.lastOfferExclusive() + " / " + page.totalOffers()),
                        8, Math.max(8, height - 42), 0xFFFFFF, false);
            }
        }
        super.render(graphics, mouseX, mouseY, partialTick);
    }

    @Override public boolean isPauseScreen() { return false; }
}
