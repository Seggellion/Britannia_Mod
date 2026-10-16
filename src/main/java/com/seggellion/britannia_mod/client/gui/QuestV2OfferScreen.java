package com.seggellion.britannia_mod.client.gui;

import com.seggellion.britannia_mod.quest.v2.QuestV2ClientOffers;
import com.seggellion.britannia_mod.quest.v2.QuestV2ClientSession;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Interface-only offer picker: Rails quest text and identifiers never reach the client. */
public final class QuestV2OfferScreen extends Screen {
    public QuestV2OfferScreen() { super(Component.literal("Available quests")); }

    @Override protected void init() {
        QuestV2ClientOffers.State offers = QuestV2ClientOffers.state();
        if (offers == null) { onClose(); return; }
        int visible = Math.min(offers.count(), Math.max(0, (height - 70) / 24));
        for (int index = 0; index < visible; index++) {
            int selected = index;
            addRenderableWidget(Button.builder(Component.literal("Accept quest " + (index + 1)), button -> {
                if (QuestV2ClientSession.accept(offers.token(), selected)) onClose();
            }).bounds(Math.max(8, width / 2 - 75), 30 + index * 24, 150, 20).build());
        }
        addRenderableWidget(Button.builder(Component.literal("Close"), button -> onClose())
                .bounds(Math.max(8, width / 2 - 40), Math.max(8, height - 28), 80, 20).build());
    }

    @Override public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderBackground(graphics, mouseX, mouseY, partialTick);
        graphics.drawCenteredString(font, title, width / 2, 10, 0xFFFFFF);
        super.render(graphics, mouseX, mouseY, partialTick);
    }

    @Override public boolean isPauseScreen() { return false; }
}
