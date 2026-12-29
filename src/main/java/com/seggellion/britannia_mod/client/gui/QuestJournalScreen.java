package com.seggellion.britannia_mod.client.gui;

import com.seggellion.britannia_mod.network.NetworkHandler;
import com.seggellion.britannia_mod.quest.ClientQuestEntry;
import com.seggellion.britannia_mod.quest.ClientQuestTable;
import com.seggellion.britannia_mod.quest.v2.QuestV2ClientJournal;
import com.seggellion.britannia_mod.quest.v2.QuestV2ClientSession;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/**
 * The quest journal.
 *
 * <h2>Milestone 8</h2>
 * Item 3 wants the quest number, the next action, the ordered progress and the return-to-Rowan
 * state in every entry, and item 9 wants the panel responsive with keyboard focus and a Quit
 * confirmation. The geometry for all of that is in {@link QuestJournalLayout}, where JUnit can
 * assert it; this file holds state and events.
 *
 * <p>The panel was a fixed 370x260 centred on the screen, which is wider and taller than the screen
 * itself at 320x240 scaled units -- a 1280x1024 window at GUI scale 4, or any window with Force
 * Unicode Font on. It is now clamped, and rows are measured from their own content instead of
 * every row taking a constant 62 units whether it has five progress steps or none.
 *
 * <p>Quit no longer fires on the first press. It arms a confirmation, because quitting a quest is
 * not undoable from here and the button sat one row away from the mouse wheel.
 */
public class QuestJournalScreen extends Screen {

    private static final int V2_ACTION_HEIGHT = 20;
    private static final int V2_ACTION_GAP = 2;

    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(
            "britannia_mod", "textures/screens/quest-journal.png");

    private QuestJournalLayout layout;
    private int scrollOffset;
    private int v2ScrollOffset;
    private final QuestV1QuitConfirmation v1QuitConfirmation = new QuestV1QuitConfirmation();
    private final QuestV2AbandonConfirmation v2AbandonConfirmation = new QuestV2AbandonConfirmation();
    private List<ClientQuestEntry> quests = List.of();
    private String lastSignature = "";

    public QuestJournalScreen() {
        super(Component.translatable(QuestScreenText.JOURNAL_TITLE));
    }

    @Override
    protected void init() {
        super.init();
        refreshWidgets();
    }

    @Override
    public void tick() {
        String signature = currentSignature();
        if (!signature.equals(lastSignature)) {
            refreshWidgets();
        }
    }

    private void refreshWidgets() {
        this.clearWidgets();
        if (usesV2Presentation(QuestV2ClientJournal.mode())) {
            refreshV2Widgets();
            return;
        }
        this.quests = ClientQuestTable.snapshot();
        this.lastSignature = "legacy:" + signature(this.quests);
        v1QuitConfirmation.retainForSize(this.quests.size());

        List<Integer> stepCounts = new ArrayList<>(quests.size());
        List<Boolean> claimPending = new ArrayList<>(quests.size());
        for (ClientQuestEntry quest : quests) {
            stepCounts.add(quest.detail().progress().size());
            claimPending.add(quest.detail().claimPending());
        }

        this.layout = QuestJournalLayout.calculate(this.width, this.height, QuestScreenDraw.lineHeight(this.font),
                stepCounts, claimPending, scrollOffset, v1QuitConfirmation.entryIndex());
        this.scrollOffset = layout.firstVisibleRow();

        // Widgets are added in the layout's focus order, so vanilla's Tab handling walks them in
        // the order QuestJournalLayoutTest asserts. While the confirmation is up it is the only
        // thing focusable, which is what makes it a confirmation.
        if (layout.confirmation().active()) {
            addConfirmationWidgets();
            return;
        }

        for (QuestJournalLayout.Row row : layout.rows()) {
            ScreenRect at = row.quitButton();
            if (at.isEmpty()) continue;
            int index = row.entryIndex();
            addRenderableWidget(Button.builder(QuestScreenDraw.text(QuestScreenText.JOURNAL_QUIT),
                            b -> armQuit(index))
                    .bounds(at.x(), at.y(), at.width(), at.height())
                    .build());
        }

        ScreenRect close = layout.closeButton();
        Button closeButton = Button.builder(QuestScreenDraw.text(QuestScreenText.JOURNAL_CLOSE),
                        b -> onClose())
                .bounds(close.x(), close.y(), close.width(), close.height())
                .build();
        addRenderableWidget(closeButton);
        if (layout.rows().isEmpty()) {
            setInitialFocus(closeButton);
        }
    }

    public static boolean usesV2Presentation(QuestV2ClientJournal.Mode mode) {
        return mode == QuestV2ClientJournal.Mode.V2 || mode == QuestV2ClientJournal.Mode.SUSPENDED;
    }

    private void refreshV2Widgets() {
        this.layout = null;
        this.quests = List.of();
        this.lastSignature = currentSignature();
        QuestV2JournalPresentation.Page page = v2Page();
        this.v2ScrollOffset = page.firstLine();
        if (v2AbandonConfirmation.active()) {
            if (v2AbandonConfirmation.retainIfCurrent(QuestV2JournalPresentation.abandonments())) {
                addV2ConfirmationWidgets();
                return;
            }
        }
        int y = 10;
        boolean hasAction = false;
        for (QuestV2JournalPresentation.Line line : page.lines()) {
            QuestV2JournalPresentation.Choice choice = line.choice();
            if (choice != null && !choice.locked()) {
                hasAction = true;
                String display = choice.label() == null ? choice.key() : choice.label();
                addRenderableWidget(Button.builder(Component.literal("Choose " + display), button ->
                            QuestV2ClientSession.choose(choice.runPublicId(), choice.key()))
                    .bounds(Math.max(8, this.width - 158), y, 150, V2_ACTION_HEIGHT)
                    .build());
            }
            QuestV2JournalPresentation.Abandon abandon = line.abandon();
            if (abandon != null) {
                hasAction = true;
                addRenderableWidget(Button.builder(QuestScreenDraw.literal("Abandon"), button ->
                            armV2Abandon(abandon))
                        .bounds(Math.max(8, this.width - 158), y, 150, V2_ACTION_HEIGHT)
                        .build());
            }
            y += v2RowHeight(line);
        }
        Button close = Button.builder(QuestScreenDraw.text(QuestScreenText.JOURNAL_CLOSE), button -> onClose())
                .bounds(Math.max(8, this.width - 88), Math.max(8, this.height - 28), 80, 20)
                .build();
        addRenderableWidget(close);
        if (!hasAction) setInitialFocus(close);
    }

    private void addV2ConfirmationWidgets() {
        int buttonY = Math.max(36, this.height / 2 + 28);
        int cancelX = Math.max(8, this.width / 2 - 92);
        Button cancel = Button.builder(QuestScreenDraw.literal("Keep it"), button -> {
                    v2AbandonConfirmation.cancel();
                    refreshWidgets();
                }).bounds(cancelX, buttonY, 86, 20).build();
        addRenderableWidget(cancel);
        addRenderableWidget(Button.builder(QuestScreenDraw.literal("Abandon quest"), button -> {
                    QuestV2JournalPresentation.Abandon action =
                            v2AbandonConfirmation.confirm(QuestV2JournalPresentation.abandonments());
                    if (action != null) QuestV2ClientSession.abandon(action.runPublicId(), action.revision());
                    refreshWidgets();
                }).bounds(Math.min(this.width - 94, this.width / 2 + 6), buttonY, 86, 20).build());
        setInitialFocus(cancel);
    }

    private void armV2Abandon(QuestV2JournalPresentation.Abandon abandon) {
        v2AbandonConfirmation.arm(abandon);
        refreshWidgets();
    }

    private String currentSignature() {
        List<com.google.gson.JsonObject> v2 = QuestV2ClientJournal.runs();
        return switch (QuestV2ClientJournal.mode()) {
            case LEGACY, UNKNOWN -> "legacy:" + signature(ClientQuestTable.snapshot());
            case V2 -> "v2:" + v2 + ":" + QuestV2ClientJournal.lastOutcome();
            case SUSPENDED -> "suspended";
        };
    }

    private void addConfirmationWidgets() {
        QuestJournalLayout.Confirmation confirmation = layout.confirmation();
        ScreenRect cancel = confirmation.cancelButton();
        Button cancelButton = Button.builder(QuestScreenDraw.text(QuestScreenText.QUIT_CONFIRM_NO),
                        b -> {
                            v1QuitConfirmation.cancel();
                            refreshWidgets();
                        })
                .bounds(cancel.x(), cancel.y(), cancel.width(), cancel.height())
                .build();
        addRenderableWidget(cancelButton);

        ScreenRect confirm = confirmation.confirmButton();
        addRenderableWidget(Button.builder(QuestScreenDraw.text(QuestScreenText.QUIT_CONFIRM_YES),
                        b -> confirmQuit())
                .bounds(confirm.x(), confirm.y(), confirm.width(), confirm.height())
                .build());

        // Cancel takes focus, so a stray Enter keeps the quest rather than losing it.
        setInitialFocus(cancelButton);
    }

    private void armQuit(int entryIndex) {
        v1QuitConfirmation.arm(entryIndex);
        refreshWidgets();
    }

    private void confirmQuit() {
        v1QuitConfirmation.confirm(quests, NetworkHandler::sendToServer);
        refreshWidgets();
    }

    // ------------------------------------------------------------ rendering

    /**
     * {@code super.render} first, then anything that belongs on top of the widgets.
     *
     * <p>{@code Screen#render} begins with {@code this.renderBackground(...)} and then draws the
     * renderables, so a screen that paints its panel and <i>then</i> calls {@code super.render}
     * is relying on its own background override being harmless. This one's was -- it was empty --
     * but the arrangement is the same one that painted the help view of {@link QuestDecisionScreen}
     * black, and it only stays safe for as long as nobody gives this screen a real background. The
     * panel, the rows and the confirmation now live in {@link #renderBackground}, which is where
     * {@code Screen} already draws them from, in exactly the order they were drawn in before: panel,
     * header, rows, confirmation dim, then the buttons.
     */
    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        if (layout == null) {
            drawV2Journal(graphics);
            drawV2AbandonConfirmation(graphics);
            return;
        }

        ScreenRect panel = layout.panel();
        graphics.blit(TEXTURE, panel.x(), panel.y(), 0, 0, panel.width(), panel.height(),
                panel.width(), panel.height());

        drawHeader(graphics);
        drawRows(graphics);
        drawConfirmationBackdrop(graphics);
    }

    private void drawV2Journal(GuiGraphics graphics) {
        QuestJournalLayout.V2Geometry geometry = QuestJournalLayout.v2Geometry(
                this.width, this.height, this.font.lineHeight);
        ScreenRect backdrop = geometry.backdrop();
        graphics.fill(backdrop.x(), backdrop.y(), backdrop.right(), backdrop.bottom(),
                QuestScreenDraw.JOURNAL_BACKDROP_COLOR);
        int y = geometry.lines().y();
        int maxWidth = geometry.lines().width();
        QuestV2JournalPresentation.Page page = v2Page();
        for (QuestV2JournalPresentation.Line line : page.lines()) {
            if (line.trailingStatus() == null) {
                graphics.drawString(this.font,
                        QuestScreenDraw.fit(this.font, Component.literal(line.text()), maxWidth),
                        geometry.lines().x(), y, QuestScreenDraw.TEXT_COLOR, false);
            } else {
                Component status = Component.literal(line.trailingStatus());
                int statusWidth = this.font.width(status);
                int labelWidth = Math.max(0, maxWidth - statusWidth - this.font.width(" "));
                graphics.drawString(this.font, QuestScreenDraw.fit(this.font,
                                Component.literal(line.text()), labelWidth),
                        geometry.lines().x(), y, QuestScreenDraw.TEXT_COLOR, false);
                graphics.drawString(this.font, status,
                        geometry.lines().x() + Math.max(0, maxWidth - statusWidth), y,
                        QuestScreenDraw.TEXT_COLOR, false);
            }
            y += v2RowHeight(line);
        }
        if (page.scrolls()) {
            String position = (page.firstLine() + 1) + "-" + page.lastLineExclusive() + " / " + page.totalLines();
            graphics.drawString(this.font, Component.literal(position), geometry.footer().x(),
                    geometry.footer().y(), QuestScreenDraw.MUTED_COLOR, false);
        }
    }

    private void drawV2AbandonConfirmation(GuiGraphics graphics) {
        QuestV2JournalPresentation.Abandon armed = v2AbandonConfirmation.armed();
        if (armed == null) return;
        int left = Math.max(8, this.width / 2 - 150);
        int right = Math.min(this.width - 8, this.width / 2 + 150);
        int top = Math.max(8, this.height / 2 - 52);
        int bottom = Math.min(this.height - 8, this.height / 2 + 56);
        graphics.fill(0, 0, this.width, this.height, 0x99000000);
        graphics.fill(left, top, right, bottom, 0xF2E8DCC8);
        graphics.renderOutline(left, top, right - left, bottom - top, 0xFF8B0000);
        String name = armed.questTitle() == null ? armed.runPublicId().toString() : armed.questTitle();
        QuestScreenDraw.drawWrapped(graphics, this.font,
                QuestScreenDraw.literal("Abandon \"" + name + "\"? Its progress will be lost. This cannot be undone."),
                new ScreenRect(left + 10, top + 10, Math.max(1, right - left - 20), 44),
                Math.max(1, right - left - 20), 0, QuestScreenDraw.TEXT_COLOR);
    }

    private QuestV2JournalPresentation.Page v2Page() {
        int lineHeight = Math.max(1, this.font.lineHeight + 2);
        int reservedRowHeight = Math.max(lineHeight, V2_ACTION_HEIGHT + V2_ACTION_GAP);
        int capacity = Math.max(1, (Math.max(62, this.height) - 62) / reservedRowHeight + 1);
        return QuestV2JournalPresentation.page(v2ScrollOffset, capacity);
    }

    private int v2RowHeight(QuestV2JournalPresentation.Line line) {
        return QuestV2JournalPresentation.rowHeight(line, this.font.lineHeight + 2,
                V2_ACTION_HEIGHT, V2_ACTION_GAP);
    }

    private void drawHeader(GuiGraphics graphics) {
        // "Quest Journal" is already part of quest-journal.png. The old empty path drew it a
        // second time, while the non-empty path put this count in the same top strip. Only the
        // count belongs to the Java text layer, in the separate rectangle reserved below it.
        ScreenRect count = layout.count();
        if (layout.isEmpty() || count.isEmpty()) return;
        Component text = QuestScreenDraw.text(QuestScreenText.JOURNAL_COUNT,
                layout.visibleRowCount(), layout.totalRowCount());
        QuestScreenDraw.drawLine(graphics, this.font, QuestScreenDraw.fit(this.font, text, count.width()),
                count.x(), count.y(), QuestScreenDraw.HEADING_COLOR);
    }

    private void drawRows(GuiGraphics graphics) {
        if (layout.isEmpty()) {
            Component empty = QuestScreenDraw.text(QuestScreenText.JOURNAL_EMPTY);
            ScreenRect list = layout.list();
            QuestScreenDraw.drawLine(graphics, this.font, QuestScreenDraw.fit(this.font, empty, list.width()),
                    // Screen units on both sides: font.width answers in font units, TEXT_SCALE
                    // smaller, so the empty-journal line sat left of centre by a tenth of itself.
                    list.x() + Math.max(0, (list.width() - QuestScreenDraw.width(this.font, empty)) / 2),
                    list.y() + Math.max(0, (list.height() - QuestScreenDraw.lineHeight(this.font)) / 2),
                    QuestScreenDraw.MUTED_COLOR);
            return;
        }

        for (QuestJournalLayout.Row row : layout.rows()) {
            if (row.entryIndex() >= quests.size()) continue;
            ClientQuestEntry quest = quests.get(row.entryIndex());
            ClientQuestEntry.JournalDetail detail = quest.detail();

            graphics.fill(row.bounds().x(), row.bounds().y(), row.bounds().right(),
                    row.bounds().bottom(), 0x33A06B32);

            drawLine(graphics, row.stageLabel(), stageLine(detail), QuestScreenDraw.HEADING_COLOR);
            drawLine(graphics, row.title(), QuestScreenDraw.literal(quest.name()),
                    QuestScreenDraw.HEADING_COLOR);
            drawLine(graphics, row.objective(), objectiveLine(quest), QuestScreenDraw.TEXT_COLOR);

            List<ClientQuestEntry.ProgressStep> steps = detail.progress();
            for (int i = 0; i < row.progressRows().size() && i < steps.size(); i++) {
                QuestScreenDraw.drawProgressStep(graphics, this.font, row.progressRows().get(i),
                        steps.get(i));
            }
            // M11 deferred defect F11: the count goes on its own reserved line. It used to be
            // drawn at the LAST step's rectangle -- over a step, not after it -- and only when at
            // least one step had been drawn, so at the smallest size, where no step fits, the row
            // said nothing about the steps it was hiding.
            if (row.hiddenSteps() > 0 && !row.hiddenStepsLine().isEmpty()) {
                drawLine(graphics, row.hiddenStepsLine(),
                        QuestScreenDraw.text(QuestScreenText.JOURNAL_MORE_STEPS, row.hiddenSteps()),
                        QuestScreenDraw.MUTED_COLOR);
            }
            if (!row.claimBadge().isEmpty()) {
                drawLine(graphics, row.claimBadge(),
                        QuestScreenDraw.text(QuestScreenText.JOURNAL_RETURN_TO, giverName(quest)),
                        QuestScreenDraw.CLAIM_COLOR);
            }
        }
    }

    /**
     * The confirmation's dim and panel, drawn before the widgets so its two buttons -- the only
     * widgets on the screen while it is up -- land on top of it rather than under it.
     */
    private void drawConfirmationBackdrop(GuiGraphics graphics) {
        QuestJournalLayout.Confirmation confirmation = layout.confirmation();
        if (!confirmation.active()) return;

        ScreenRect box = confirmation.panel();
        graphics.fill(0, 0, this.width, this.height, 0x99000000);
        graphics.fill(box.x(), box.y(), box.right(), box.bottom(), 0xF2E8DCC8);
        graphics.renderOutline(box.x(), box.y(), box.width(), box.height(), 0xFF8B0000);

        String name = confirmation.entryIndex() >= 0 && confirmation.entryIndex() < quests.size()
                ? quests.get(confirmation.entryIndex()).name()
                : "";
        Component message = QuestScreenDraw.text(QuestScreenText.QUIT_CONFIRM_MESSAGE,
                QuestScreenDraw.literal(name));
        QuestScreenDraw.drawWrapped(graphics, this.font, message, confirmation.message(),
                confirmation.messageWrapWidth(), 0, QuestScreenDraw.TEXT_COLOR);
    }

    private void drawLine(GuiGraphics graphics, ScreenRect at, Component text, int color) {
        if (at.isEmpty()) return;
        QuestScreenDraw.drawLine(graphics, this.font, QuestScreenDraw.fit(this.font, text, at.width()),
                at.x(), at.y(), color);
    }

    private Component stageLine(ClientQuestEntry.JournalDetail detail) {
        ClientQuestEntry.Stage stage = detail.stage();
        return stage.known()
                ? QuestScreenDraw.text(QuestScreenText.STAGE, stage.index(), stage.count())
                : QuestScreenDraw.text(QuestScreenText.STAGE_UNKNOWN);
    }

    /**
     * The next action.
     *
     * <p>Prefers the node's objective; falls back to the quest's own brief description, and then to
     * a translated "nothing pending" line. Never blank, so a row never looks like it lost its text.
     */
    private Component objectiveLine(ClientQuestEntry quest) {
        String objective = quest.detail().objective();
        if (!objective.isBlank()) {
            return QuestScreenDraw.text(QuestScreenText.JOURNAL_OBJECTIVE,
                    QuestScreenDraw.literal(objective));
        }
        if (!quest.briefDescription().isBlank()) {
            return QuestScreenDraw.text(QuestScreenText.JOURNAL_OBJECTIVE,
                    QuestScreenDraw.literal(quest.briefDescription()));
        }
        return QuestScreenDraw.text(QuestScreenText.JOURNAL_OBJECTIVE_NONE);
    }

    private Component giverName(ClientQuestEntry quest) {
        return quest.questGiverName().isBlank()
                ? QuestScreenDraw.text(QuestScreenText.JOURNAL_GIVER_UNKNOWN)
                : QuestScreenDraw.literal(quest.questGiverName());
    }

    // ------------------------------------------------------------ input

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (layout == null) {
            QuestV2JournalPresentation.Page page = v2Page();
            int next = v2ScrollOffset - (int) Math.signum(scrollY);
            v2ScrollOffset = Math.max(0,
                    Math.min(Math.max(0, page.totalLines() - page.lines().size()), next));
            refreshWidgets();
            return true;
        }
        if (layout.confirmation().active() || !isInsidePanel(mouseX, mouseY)) {
            return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
        }
        int next = scrollOffset - (int) Math.signum(scrollY);
        scrollOffset = Math.max(0, Math.min(layout.scrollMax(), next));
        refreshWidgets();
        return true;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT && layout != null
                && !layout.confirmation().active() && !isInsidePanel(mouseX, mouseY)) {
            onClose();
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_ESCAPE && layout == null && v2AbandonConfirmation.active()) {
            v2AbandonConfirmation.cancel();
            refreshWidgets();
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_ESCAPE && layout != null && layout.confirmation().active()) {
            // Escape cancels the confirmation instead of closing the journal: the safe answer.
            v1QuitConfirmation.cancel();
            refreshWidgets();
            return true;
        }
        if (layout == null && (keyCode == GLFW.GLFW_KEY_PAGE_DOWN || keyCode == GLFW.GLFW_KEY_PAGE_UP)) {
            QuestV2JournalPresentation.Page page = v2Page();
            int amount = Math.max(1, page.lines().size());
            int next = keyCode == GLFW.GLFW_KEY_PAGE_DOWN ? v2ScrollOffset + amount : v2ScrollOffset - amount;
            v2ScrollOffset = Math.max(0,
                    Math.min(Math.max(0, page.totalLines() - page.lines().size()), next));
            refreshWidgets();
            return true;
        }
        if (layout != null && !layout.confirmation().active() && layout.scrolls()) {
            if (keyCode == GLFW.GLFW_KEY_PAGE_DOWN) {
                scrollOffset = Math.min(layout.scrollMax(), scrollOffset + 1);
                refreshWidgets();
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_PAGE_UP) {
                scrollOffset = Math.max(0, scrollOffset - 1);
                refreshWidgets();
                return true;
            }
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    private boolean isInsidePanel(double mouseX, double mouseY) {
        ScreenRect panel = layout.panel();
        return mouseX >= panel.x() && mouseX <= panel.right()
                && mouseY >= panel.y() && mouseY <= panel.bottom();
    }

    private static String signature(List<ClientQuestEntry> entries) {
        return entries.stream()
                .map(entry -> entry.questStateId()
                        + ":" + entry.questGiverName()
                        + ":" + entry.name()
                        + ":" + entry.briefDescription()
                        + ":" + entry.acceptedAt()
                        + ":" + entry.status()
                        + ":" + entry.detail().objective()
                        + ":" + entry.detail().completedSteps()
                        + "/" + entry.detail().progress().size()
                        + ":" + entry.detail().claimPending())
                .collect(Collectors.joining("|"));
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
