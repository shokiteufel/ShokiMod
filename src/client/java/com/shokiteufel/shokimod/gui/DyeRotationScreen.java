package com.shokiteufel.shokimod.gui;

import com.mojang.blaze3d.platform.InputConstants;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.util.SkyBlockYear;
import com.shokiteufel.shokimod.util.VincentRotation;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** /shoki dyerotation: the boosted dyes of this and the next 20 SkyBlock years, and a search for the years of one dye */
public class DyeRotationScreen extends Screen {

    private static final int AHEAD = 20;
    private static final int LINE = 11;
    private static final int TOP = 62;
    private static final int WIDTH = 320;
    private static final int PER_FACTOR = 10;
    private static final int SUGGESTIONS = 5;
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("d MMM yyyy HH:mm", Locale.ENGLISH);

    private static boolean searching = false;
    private static String typed = "";

    private EditBox search;
    private final List<Button> offered = new ArrayList<>();
    private int scroll = 0;

    public DyeRotationScreen() {
        super(Component.literal("Dye rotation"));
    }

    @Override
    protected void init() {
        offered.clear();
        search = null;
        int left = width / 2 - WIDTH / 2;
        addRenderableWidget(tab("Rotation", false, width / 2 - 102));
        addRenderableWidget(tab("Search", true, width / 2 + 2));
        if (searching) {
            search = new EditBox(font, width / 2 - 80, TOP - 16, 160, 18, Component.literal("Dye"));
            search.setValue(typed);
            search.setResponder(value -> {
                typed = value;
                scroll = 0;
                offer();
            });
            addRenderableWidget(search);
            setInitialFocus(search);
            offer();
        }
        addRenderableWidget(Button.builder(Component.literal("Done"), button -> onClose())
                .bounds(Math.min(width - 88, left + WIDTH - 80), height - 24, 80, 20).build());
    }

    private Button tab(String name, boolean search, int x) {
        Button button = Button.builder(Component.literal(name).withStyle(searching == search ? ChatFormatting.YELLOW : ChatFormatting.GRAY), b -> {
            searching = search;
            scroll = 0;
            rebuildWidgets();
        }).bounds(x, 22, 100, 20).build();
        return button;
    }

    /** The dye that the typed text names, or null while it is only the beginning of one */
    private static String chosen() {
        for (String dye : VincentRotation.DYES) {
            if (dye.equalsIgnoreCase(typed.trim())) return dye;
        }
        return null;
    }

    /** Autofill: the rest of the best match shows grey behind the cursor, and the matches are listed to click on */
    private void offer() {
        for (Button button : offered) removeWidget(button);
        offered.clear();
        List<String> matches = chosen() != null ? List.of() : VincentRotation.suggestions(typed);
        String best = matches.isEmpty() ? "" : matches.getFirst();
        search.setSuggestion(best.toLowerCase(Locale.ROOT).startsWith(typed.toLowerCase(Locale.ROOT)) && !typed.isEmpty()
                ? best.substring(typed.length()) : null);
        for (int i = 0; i < Math.min(SUGGESTIONS, matches.size()); i++) {
            String dye = matches.get(i);
            Button button = Button.builder(Component.literal(dye), b -> pick(dye)).bounds(width / 2 - 80, TOP + 6 + i * 20, 160, 20).build();
            offered.add(button);
            addRenderableWidget(button);
        }
    }

    private void pick(String dye) {
        search.setValue(dye);
        search.moveCursorToEnd(false);
        setFocused(search);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (searching && search != null && chosen() == null
                && (event.key() == InputConstants.KEY_RETURN || event.key() == InputConstants.KEY_TAB)) {
            List<String> matches = VincentRotation.suggestions(typed);
            if (!matches.isEmpty()) {
                pick(matches.getFirst());
                return true;
            }
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        scroll = Math.max(0, scroll - (int) Math.signum(scrollY) * 3);
        return true;
    }

    /** How many lines fit between the head of the table and the button */
    private int visible() {
        return Math.max(1, (height - 30 - (TOP + 14)) / LINE);
    }

    private static String starts(int year, int current) {
        if (year == current) return "now";
        return DATE.format(Instant.ofEpochMilli(SkyBlockYear.startOf(year)).atZone(ZoneId.systemDefault()));
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        graphics.centeredText(font, FensterText.gold("Dye rotation"), width / 2, 8, 0xFFFFAA00);
        int current = SkyBlockYear.yearOf(System.currentTimeMillis());
        if (searching) drawSearch(graphics, current);
        else drawRotation(graphics, current);
    }

    private void drawRotation(GuiGraphicsExtractor graphics, int current) {
        int left = width / 2 - WIDTH / 2;
        graphics.text(font, "Year", left, TOP - 12, 0xFF888888);
        graphics.text(font, "3x", left + 34, TOP - 12, 0xFFFFAA00);
        graphics.text(font, "2x", left + 122, TOP - 12, 0xFF55FFFF);
        graphics.text(font, "Starts", left + WIDTH - 100, TOP - 12, 0xFF888888);
        int lines = Math.max(1, (height - 40 - TOP) / LINE);
        scroll = Math.min(scroll, Math.max(0, AHEAD + 1 - lines));
        for (int i = 0; i < lines && scroll + i <= AHEAD; i++) {
            VincentRotation.Year year = VincentRotation.of(current + scroll + i);
            int y = TOP + i * LINE;
            int colour = year.year() == current ? 0xFF55FF55 : 0xFFFFFFFF;
            graphics.text(font, String.valueOf(year.year()), left, y, colour);
            graphics.text(font, year.triple(), left + 34, y, 0xFFFFAA00);
            graphics.text(font, year.first() + ", " + year.second(), left + 122, y, 0xFF55FFFF);
            graphics.text(font, starts(year.year(), current), left + WIDTH - 100, y, colour);
        }
        if (differsFromGame(current)) {
            graphics.centeredText(font, "The game shows other dyes for year " + current + ": the calculation may be outdated",
                    width / 2, height - 36, 0xFFFF5555);
        }
    }

    /** /dyes was read this year and names another dye than the calculation */
    private static boolean differsFromGame(int current) {
        Map<String, Integer> seen = ModConfig.INSTANCE.profit.dyeYears.get(current);
        if (seen == null) return false;
        VincentRotation.Year year = VincentRotation.of(current);
        for (Map.Entry<String, Integer> e : seen.entrySet()) {
            if (year.factor(e.getKey().replaceAll("(?i)\\s+Dye$", "")) != e.getValue()) return true;
        }
        return false;
    }

    private void drawSearch(GuiGraphicsExtractor graphics, int current) {
        String dye = chosen();
        if (dye == null) {
            if (offered.isEmpty()) {
                graphics.centeredText(font, typed.isBlank() ? "Type the name of a dye, e.g. Aq" : "No dye of the rotation is called like that",
                        width / 2, TOP + 12, 0xFFAAAAAA);
            }
            return;
        }
        column(graphics, dye, 3, current, width / 2 - 150, 0xFFFFAA00);
        column(graphics, dye, 2, current, width / 2 + 20, 0xFF55FFFF);
    }

    private void column(GuiGraphicsExtractor graphics, String dye, int factor, int current, int x, int colour) {
        graphics.text(font, dye + " " + factor + "x", x, TOP + 8, colour);
        List<Integer> years = VincentRotation.years(dye, factor, current, PER_FACTOR);
        int lines = Math.max(1, visible() - 1);
        scroll = Math.min(scroll, Math.max(0, PER_FACTOR - lines));
        for (int i = 0; i < lines && scroll + i < years.size(); i++) {
            int year = years.get(scroll + i);
            graphics.text(font, year + "  " + starts(year, current), x, TOP + 22 + i * LINE, year == current ? 0xFF55FF55 : 0xFFFFFFFF);
        }
    }
}
