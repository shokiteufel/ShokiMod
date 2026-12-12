package com.shokiteufel.shokimod.gui;

import com.shokiteufel.shokimod.handler.SeaCreatureTracker;
import com.shokiteufel.shokimod.util.SeaCreatures;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Which sea creatures get their own line in the tracker - one per line.
 *
 * All that are not checked here are added up under "Others". Structure
 * and operation as in the selection for the alert: search field, "All on" / "Off" and
 * pages, because ninety creatures do not fit on one screen.
 */
public class SeaTrackerScreen extends Screen {

    private static final int ROW_HEIGHT = 22;
    private static final int NAME_WIDTH = 200;
    private static final int COUNT_WIDTH = 90;
    private static final int LIST_TOP = 74;

    private final Screen parent;
    private static String filter = "";
    private static boolean onlyPicked = false;
    private static int page = 0;

    public SeaTrackerScreen(Screen parent) {
        super(Component.literal("Sea creature tracker"));
        this.parent = parent;
    }

    /**
     * The filtered list, built once and kept.
     *
     * Its inputs change only through the buttons and the search field of this window (search text, "Picked/All", checkboxes - also
     * {@code SeaCreatureTracker.togglePicked} is called nowhere else), and each of these actions ends in {@link #rebuild()},
     * which runs {@link #init()} again. There it is discarded and rebuilt on the next access - not in every frame.
     */
    private List<SeaCreatures.Creature> sichtbar;
    /** How many creatures have their own line (all, not only the filtered ones) - counted together with the list */
    private int gewaehlt;
    /** "3 of 90 get their own line ..." - rebuilt only when the number changes */
    private final FensterText.Gemerkt info = new FensterText.Gemerkt();
    /** "Nothing found for ..." - rebuilt only when the search text changes */
    private final FensterText.Gemerkt nichtsGefunden = new FensterText.Gemerkt();

    private List<SeaCreatures.Creature> visible() {
        if (sichtbar == null) listeBauen();
        return sichtbar;
    }

    private void listeBauen() {
        String suche = filter.trim().toLowerCase(Locale.ROOT);
        List<SeaCreatures.Creature> out = new ArrayList<>();
        for (SeaCreatures.Creature c : SeaCreatures.all()) {
            if (!suche.isEmpty() && !c.name().toLowerCase(Locale.ROOT).contains(suche)) continue;
            if (onlyPicked && !SeaCreatureTracker.picked(c)) continue;
            out.add(c);
        }
        int anzahl = 0;
        for (SeaCreatures.Creature c : SeaCreatures.all()) {
            if (SeaCreatureTracker.picked(c)) anzahl++;
        }
        sichtbar = out;
        gewaehlt = anzahl;
    }

    /** The composed texts of the frame: built only when their sources (number of checkboxes, search text) have changed */
    private void texteAktualisieren() {
        boolean leer = visible().isEmpty();
        long schluessel = gewaehlt * 1000L + SeaCreatures.all().size();
        if (!info.gilt(schluessel)) {
            info.setze(schluessel, Component.literal(
                            gewaehlt + " of " + SeaCreatures.all().size()
                                    + " get their own line  ·  the rest is counted under Others")
                    .withStyle(ChatFormatting.DARK_GRAY));
        }
        if (leer && !nichtsGefunden.gilt(0L, filter)) {
            nichtsGefunden.setze(0L, filter, Component.literal("Nothing found for \"" + filter + "\"")
                    .withStyle(ChatFormatting.GRAY));
        }
    }

    private int rowsPerPage() {
        return Math.max(1, (height - 70 - LIST_TOP) / ROW_HEIGHT);
    }

    private int pageCount() {
        return Math.max(1, (visible().size() + rowsPerPage() - 1) / rowsPerPage());
    }

    private void rebuild() {
        clearWidgets();
        init();
    }

    @Override
    protected void init() {
        // Every rebuild means: search, switch or a checkbox has changed - have the list rebuilt
        sichtbar = null;
        page = Math.clamp(page, 0, pageCount() - 1);

        List<SeaCreatures.Creature> liste = visible();
        int gridWidth = NAME_WIDTH + 4 + COUNT_WIDTH;
        int left = width / 2 - gridWidth / 2;

        EditBox search = new EditBox(font, left, 34, NAME_WIDTH, 20, Component.literal("Search"));
        search.setValue(filter);
        search.setHint(Component.literal("Search").withStyle(ChatFormatting.DARK_GRAY));
        search.setResponder(value -> {
            filter = value;
            page = 0;
            rebuild();
        });
        addRenderableWidget(search);

        addRenderableWidget(Button.builder(
                Component.literal(onlyPicked ? "Picked" : "All").withStyle(ChatFormatting.AQUA),
                button -> {
                    onlyPicked = !onlyPicked;
                    page = 0;
                    rebuild();
                }).bounds(left + NAME_WIDTH + 4, 34, COUNT_WIDTH / 2 - 2, 20).build());

        // All on or all off: with ninety lines this saves a lot of clicking
        addRenderableWidget(Button.builder(Component.literal("All on"), button -> {
            for (SeaCreatures.Creature c : visible()) {
                if (!SeaCreatureTracker.picked(c)) SeaCreatureTracker.togglePicked(c);
            }
            rebuild();
        }).bounds(left, 56, NAME_WIDTH / 2 - 2, 14).build());

        addRenderableWidget(Button.builder(Component.literal("Off"), button -> {
            for (SeaCreatures.Creature c : visible()) {
                if (SeaCreatureTracker.picked(c)) SeaCreatureTracker.togglePicked(c);
            }
            rebuild();
        }).bounds(left + NAME_WIDTH / 2 + 2, 56, NAME_WIDTH / 2 - 2, 14).build());

        int start = page * rowsPerPage();
        for (int i = 0; i < rowsPerPage() && start + i < liste.size(); i++) {
            SeaCreatures.Creature c = liste.get(start + i);
            int y = LIST_TOP + i * ROW_HEIGHT;
            boolean an = SeaCreatureTracker.picked(c);

            addRenderableWidget(Button.builder(
                    Component.literal((an ? "☑ " : "☐ ") + c.name())
                            .withStyle(style -> style.withColor(an ? c.colour() : 0x777777)),
                    button -> {
                        SeaCreatureTracker.togglePicked(c);
                        rebuild();
                    }).bounds(left, y, NAME_WIDTH, 20).build());

            addRenderableWidget(Button.builder(
                    Component.literal(an ? "own line" : "Others")
                            .withStyle(an ? ChatFormatting.GREEN : ChatFormatting.DARK_GRAY),
                    button -> {
                        SeaCreatureTracker.togglePicked(c);
                        rebuild();
                    }).bounds(left + NAME_WIDTH + 4, y, COUNT_WIDTH, 20).build());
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

        graphics.centeredText(font, FensterText.gold("Sea creature tracker"), centerX, 14, 0xFFFFAA00);

        // Counters and search text are ready in cached fields; rebuilding happens only when their sources change
        texteAktualisieren();
        graphics.centeredText(font, info.component(), centerX, 14 + 12, 0xFF888888);

        if (visible().isEmpty()) {
            graphics.centeredText(font, nichtsGefunden.component(), centerX, LIST_TOP + 20, 0xFFAAAAAA);
        }
        if (pageCount() > 1) {
            graphics.centeredText(font, FensterText.seite(page, pageCount()), centerX, height - 44, 0xFFAAAAAA);
        }
    }
}
