package com.shokiteufel.shokimod.gui;

import com.shokiteufel.shokimod.data.ChatRule;
import com.shokiteufel.shokimod.data.ModConfig;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.List;

/**
 * Which other rules are blocked as soon as this one here fires.
 *
 * Meant for lines that several rules match and for which you want only one
 * reaction. Who gets its turn first is determined by the order of the rule list -
 * so a blocked rule further up can no longer be locked out.
 */
public class RuleBlockScreen extends Screen {

    private static final int ROW_HEIGHT = 22;
    private static final int ROW_WIDTH = 300;
    private static final int LIST_TOP = 52;

    private final Screen parent;
    private final ChatRule rule;
    private int page;

    /**
     * The other rules, built once and kept. Stream, filter and toList per call otherwise ran in every frame, because others() is part of
     * pageCount(), and the window asks for that several times per frame.
     *
     * The source (the rule list) changes only in the rule windows, not in the background: ChatRuleHandler only reads it. The list is
     * discarded on every init() (every rebuild) and, to be safe, when the rule list is a different one or its length changes.
     */
    private List<ChatRule> andere;
    private List<ChatRule> andereQuelle;
    private int andereGroesse = -1;
    /** "These rules stay silent when X fires" - rebuilt only when the name of the rule changes */
    private final FensterText.Gemerkt hinweis = new FensterText.Gemerkt();

    public RuleBlockScreen(Screen parent, ChatRule rule) {
        super(Component.literal("Blocked rules"));
        this.parent = parent;
        this.rule = rule;
    }

    private List<ChatRule> others() {
        List<ChatRule> quelle = ModConfig.INSTANCE.chat.chatRules;
        if (andere == null || quelle != andereQuelle || quelle.size() != andereGroesse) {
            andere = quelle.stream()
                    .filter(other -> !other.id.equals(rule.id))
                    .toList();
            andereQuelle = quelle;
            andereGroesse = quelle.size();
        }
        return andere;
    }

    /** The composed text of the frame: built only when the name of the rule changes (label() returns the same String object as long as it is the same) */
    private void texteAktualisieren() {
        String name = rule.label();
        if (!hinweis.gilt(0L, name)) {
            hinweis.setze(0L, name, Component.literal("These rules stay silent when " + name + " fires")
                    .withStyle(ChatFormatting.GRAY));
        }
    }

    private int rowsPerPage() {
        return Math.max(1, (height - 70 - LIST_TOP) / ROW_HEIGHT);
    }

    private int pageCount() {
        return Math.max(1, (others().size() + rowsPerPage() - 1) / rowsPerPage());
    }

    @Override
    protected void init() {
        // Every rebuild (button, window size) has the list of other rules rebuilt
        andere = null;
        page = Math.min(page, pageCount() - 1);

        List<ChatRule> list = others();
        int left = width / 2 - ROW_WIDTH / 2;
        int start = page * rowsPerPage();

        for (int i = 0; i < rowsPerPage() && start + i < list.size(); i++) {
            ChatRule other = list.get(start + i);
            int y = LIST_TOP + i * ROW_HEIGHT;

            Button button = Button.builder(label(other), b -> {
                toggle(other);
                b.setMessage(label(other));
            }).bounds(left, y, ROW_WIDTH, 20).build();
            button.setTooltip(Tooltip.create(Component.literal("Filter: " + other.filter)));
            addRenderableWidget(button);
        }

        int y = height - 30;
        addRenderableWidget(Button.builder(Component.literal("Block none"), button -> {
            rule.blocks.clear();
            rebuild();
        }).bounds(left, y, 90, 20).build());

        if (pageCount() > 1) {
            addRenderableWidget(Button.builder(Component.literal("◀"), button -> {
                page = (page - 1 + pageCount()) % pageCount();
                rebuild();
            }).bounds(left + 98, y, 20, 20).build());
            addRenderableWidget(Button.builder(Component.literal("▶"), button -> {
                page = (page + 1) % pageCount();
                rebuild();
            }).bounds(left + 122, y, 20, 20).build());
        }

        addRenderableWidget(Button.builder(Component.literal("Done"), button -> onClose())
                .bounds(left + ROW_WIDTH - 90, y, 90, 20).build());
    }

    private void toggle(ChatRule other) {
        if (!rule.blocks.remove(other.id)) rule.blocks.add(other.id);
    }

    private Component label(ChatRule other) {
        boolean blocked = rule.blocks.contains(other.id);
        Component name = Component.literal(other.label())
                .withStyle(blocked ? ChatFormatting.RED : ChatFormatting.GRAY);
        return blocked
                ? Component.literal("✕ ").withStyle(ChatFormatting.RED).append(name)
                : name;
    }

    private void rebuild() {
        clearWidgets();
        init();
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);

        int centerX = width / 2;
        graphics.centeredText(font, this.title, centerX, 14, 0xFFFFFFFF);
        // The hint with the rule name is ready in a cached field; fixed texts and "2 / 5" come from the cache
        texteAktualisieren();
        graphics.centeredText(font, hinweis.component(), centerX, 28, 0xFFAAAAAA);

        if (others().isEmpty()) {
            graphics.centeredText(font, FensterText.grau("No other rules yet."), centerX, LIST_TOP + 12, 0xFFAAAAAA);
        }
        if (pageCount() > 1) {
            graphics.centeredText(font, FensterText.seite(page, pageCount()), centerX, height - 46, 0xFFAAAAAA);
        }
    }

    @Override
    public void onClose() {
        ModConfig.INSTANCE.saveNow();
        if (minecraft != null) minecraft.setScreenAndShow(parent);
    }
}
