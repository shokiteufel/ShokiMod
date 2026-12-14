package com.shokiteufel.shokimod.gui;

import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.handler.HideFishingMobs;
import com.shokiteufel.shokimod.util.SeaCreatures;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Fishing > Frozen Blaze > Hide fishing mobs: which sea creatures are hidden.
 *
 * One switch per creature, in columns, with a search field - the same idea as the window of /shoki seacreatures, only with a single decision per creature. "Here" shows only those
 * that can be caught on the island you are on.
 */
public class HideMobsScreen extends Screen {

    private static final int ROW_HEIGHT = 22;
    private static final int GAP = 4;
    private static final int COLUMN_WIDTH = 132;
    private static final int LIST_TOP = 62;
    private static final int SIDE_MARGIN = 8;

    private final Screen parent;
    private static String filter = "";
    /** 0 = all, 1 = only the picked ones, 2 = only those of this island */
    private static int show = 0;
    private static int page = 0;

    /** Built once per init(): every button and the search field end in rebuild() */
    private List<SeaCreatures.Creature> sichtbar;
    private final FensterText.Gemerkt info = new FensterText.Gemerkt();
    private final FensterText.Gemerkt nichtsGefunden = new FensterText.Gemerkt();

    public HideMobsScreen(Screen parent) {
        super(Component.literal("Hide fishing mobs"));
        this.parent = parent;
    }

    private List<SeaCreatures.Creature> visible() {
        if (sichtbar != null) return sichtbar;
        String suche = filter.trim().toLowerCase(Locale.ROOT);
        String map = GameState.Server.map;
        List<SeaCreatures.Creature> out = new ArrayList<>();
        for (SeaCreatures.Creature c : SeaCreatures.withHpOnly()) {
            if (!suche.isEmpty() && !c.name().toLowerCase(Locale.ROOT).contains(suche)) continue;
            if (show == 1 && !HideFishingMobs.wants(c)) continue;
            if (show == 2 && !SeaCreatures.availableIn(c.name(), map)) continue;
            out.add(c);
        }
        sichtbar = out;
        return out;
    }

    private int columns() {
        return Math.max(1, Math.min(4, (width - 2 * SIDE_MARGIN + GAP) / (COLUMN_WIDTH + GAP)));
    }

    private int rowsPerPage() {
        return Math.max(1, (height - 60 - LIST_TOP) / ROW_HEIGHT);
    }

    private int perPage() {
        return columns() * rowsPerPage();
    }

    private int pageCount() {
        return Math.max(1, (visible().size() + perPage() - 1) / perPage());
    }

    private void rebuild() {
        clearWidgets();
        init();
    }

    private static String showLabel() {
        return show == 1 ? "Picked" : show == 2 ? "Here" : "All";
    }

    @Override
    protected void init() {
        sichtbar = null;
        page = Math.clamp(page, 0, pageCount() - 1);
        List<SeaCreatures.Creature> liste = visible();

        int columns = columns();
        int gridWidth = columns * COLUMN_WIDTH + (columns - 1) * GAP;
        int left = width / 2 - gridWidth / 2;

        int showWidth = 56;
        int clearWidth = 56;
        int searchWidth = Math.max(60, gridWidth - showWidth - clearWidth - 2 * GAP);
        EditBox search = new EditBox(font, left, 34, searchWidth, 20, Component.literal("Search"));
        search.setValue(filter);
        search.setHint(Component.literal("Search").withStyle(ChatFormatting.DARK_GRAY));
        search.setResponder(value -> {
            filter = value;
            page = 0;
            rebuild();
        });
        addRenderableWidget(search);

        Button showButton = Button.builder(Component.literal(showLabel()).withStyle(ChatFormatting.AQUA), button -> {
            show = (show + 1) % 3;
            page = 0;
            rebuild();
        }).bounds(left + searchWidth + GAP, 34, showWidth, 20).build();
        showButton.setTooltip(Tooltip.create(Component.literal(
                "All: every sea creature. Picked: only the hidden ones. Here: only those of the island you are on.")));
        addRenderableWidget(showButton);

        Button clear = Button.builder(Component.literal("Clear"), button -> {
            HideFishingMobs.clearPicks();
            rebuild();
        }).bounds(left + searchWidth + showWidth + 2 * GAP, 34, clearWidth, 20).build();
        clear.setTooltip(Tooltip.create(Component.literal("Unpicks every creature: nothing is hidden any more.")));
        addRenderableWidget(clear);

        int start = page * perPage();
        for (int i = 0; i < perPage() && start + i < liste.size(); i++) {
            SeaCreatures.Creature c = liste.get(start + i);
            int x = left + (i % columns) * (COLUMN_WIDTH + GAP);
            int y = LIST_TOP + (i / columns) * ROW_HEIGHT;
            boolean an = HideFishingMobs.wants(c);
            Button name = Button.builder(
                    Component.literal((an ? "☑ " : "☐ ") + c.name()).withStyle(style -> style.withColor(an ? c.colour() : 0x777777)),
                    button -> {
                        HideFishingMobs.toggle(c);
                        rebuild();
                    }).bounds(x, y, COLUMN_WIDTH, 20).build();
            name.setTooltip(Tooltip.create(Component.literal(c.rarity() + (an ? " - hidden" : " - shown"))));
            addRenderableWidget(name);
        }

        if (pageCount() > 1) {
            int mitte = width / 2;
            addRenderableWidget(Button.builder(Component.literal("◀"), button -> {
                page = (page - 1 + pageCount()) % pageCount();
                rebuild();
            }).bounds(mitte - 60, height - 50, 20, 20).build());
            addRenderableWidget(Button.builder(Component.literal("▶"), button -> {
                page = (page + 1) % pageCount();
                rebuild();
            }).bounds(mitte + 40, height - 50, 20, 20).build());
        }

        addRenderableWidget(Button.builder(Component.literal("Done"), button -> onClose())
                .bounds(left + gridWidth - 80, height - 28, 80, 20).build());
    }

    @Override
    public void onClose() {
        if (minecraft != null) minecraft.setScreenAndShow(parent);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        int centerX = width / 2;
        graphics.centeredText(font, FensterText.gold("Hide fishing mobs"), centerX, 10, 0xFFFFAA00);

        int picked = HideFishingMobs.pickedCount();
        if (!info.gilt(picked)) {
            info.setze(picked, Component.literal(picked + " hidden  ·  only in full Frozen Blaze armor")
                    .withStyle(ChatFormatting.DARK_GRAY));
        }
        graphics.centeredText(font, info.component(), centerX, 22, 0xFF888888);

        if (visible().isEmpty()) {
            if (!nichtsGefunden.gilt(show, filter)) {
                nichtsGefunden.setze(show, filter, Component.literal(
                        filter.isBlank() ? "Nothing in this view" : "Nothing found for \"" + filter + "\"")
                        .withStyle(ChatFormatting.GRAY));
            }
            graphics.centeredText(font, nichtsGefunden.component(), centerX, LIST_TOP + 20, 0xFFAAAAAA);
        }
        if (pageCount() > 1) {
            graphics.centeredText(font, FensterText.seite(page, pageCount()), centerX, height - 44, 0xFFAAAAAA);
        }
    }
}
