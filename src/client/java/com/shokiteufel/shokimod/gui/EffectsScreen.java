package com.shokiteufel.shokimod.gui;

import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.data.ModConfig.EffectEntry;
import com.shokiteufel.shokimod.handler.EffectsTracker;
import com.shokiteufel.shokimod.render.hud.EffectsHud;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * The remembered effects, one per line: name, remaining time, and for each effect whether it is shown in the box
 * and whether it raises an alert. They are remembered as soon as you open /effects.
 *
 * To the right of Hide is "Map": on which maps the effect appears in the box (the same picker as
 * "Areas" in the HUD editor; with nothing selected, on every one). This only affects the box, not the alert.
 *
 * What is not needed can be hidden: A hidden effect is no longer in the
 * list or in the box and raises no alert - and it does not come back when /effects shows it the
 * next time. Under "Hidden" all of them can be brought back or forgotten entirely.
 */
public class EffectsScreen extends Screen {

    private static final int ROW_HEIGHT = 22;
    private static final int NAME_WIDTH = 156;
    private static final int TIME_WIDTH = 74;
    private static final int TOGGLE_WIDTH = 62;
    private static final int HIDE_WIDTH = 36;
    /** The Map button to the right of Hide: the areas in which the effect may appear in the box */
    private static final int MAP_WIDTH = 46;
    /**
     * Time, checkboxes and Map button when there is not enough room for the wide version. Together with Hide and the gaps this is
     * 250 pixels - exactly as much as the lines needed before the Map button: Where the list fitted before, it still fits.
     */
    private static final int TIME_WIDTH_TIGHT = 50;
    private static final int TOGGLE_WIDTH_TIGHT = 54;
    private static final int MAP_WIDTH_TIGHT = 36;
    /** What is to the right of the name, in the wide version: time, two checkboxes, Hide, Map and the gaps between them (8 + 8 + 4) */
    private static final int REST_WIDE = TIME_WIDTH + 2 * TOGGLE_WIDTH + HIDE_WIDTH + MAP_WIDTH + 20;
    /** How narrow the name column may get in the wide version; if there is not enough room for that, the rest moves closer together */
    private static final int NAME_MIN = 96;
    /** The tabs sit below the heading, the list below them */
    private static final int TAB_Y = 46;
    private static final int TAB_WIDTH = 84;
    private static final int LIST_TOP = 70;
    /** Two button bars are kept free at the bottom: selection and pages, below them the switches */
    private static final int BOTTOM_SPACE = 84;
    private static final int GRID_WIDTH = NAME_WIDTH + REST_WIDE;
    /** To the left of the list: the presets, one button per slot */
    private static final int PRESET_X = 6;
    private static final int PRESET_WIDTH = 80;
    private static final int PRESET_WIDTH_NARROW = 62;
    private static final int PRESET_GAP = 12;
    /** Narrower than this (in GUI pixels) everything moves closer together */
    private static final int NARROW_BELOW = 480;
    private static final int PRESET_TOP = 84;
    private static final int PRESET_STEP = 20;

    private final Screen parent;
    private static int page = 0;
    /** Does the list show the hidden effects instead of the remembered ones? */
    private static boolean showHidden = false;
    /** Which tab applies - survives closing, whoever was at the mixins wants to continue there */
    private static EffectsTracker.Tab tab = EffectsTracker.Tab.ALL;

    public EffectsScreen(Screen parent) {
        super(Component.literal("Effects"));
        this.parent = parent;
        showHidden = false;
        // The known mixins are listed in the tab before you have drunk them
        EffectsTracker.seedCatalogue();
    }

    private boolean narrow() {
        return width < NARROW_BELOW;
    }

    private int presetWidth() {
        return narrow() ? PRESET_WIDTH_NARROW : PRESET_WIDTH;
    }

    /** Where the list begins: in the middle, but never under the column of presets */
    private int left() {
        return Math.max(width / 2 - GRID_WIDTH / 2, PRESET_X + presetWidth() + (narrow() ? 8 : PRESET_GAP));
    }

    /**
     * Is there not enough room for the wide version with the name at full width? Then the rest moves closer together:
     * time, the two checkboxes and the Map button get narrower, Hide stays.
     */
    private boolean tight() {
        return narrow() || width - left() - 6 - REST_WIDE < NAME_MIN;
    }

    private int timeWidth() {
        return tight() ? TIME_WIDTH_TIGHT : TIME_WIDTH;
    }

    private int toggleWidth() {
        return tight() ? TOGGLE_WIDTH_TIGHT : TOGGLE_WIDTH;
    }

    private int mapWidth() {
        return tight() ? MAP_WIDTH_TIGHT : MAP_WIDTH;
    }

    /** What is to the right of the name, including the gaps: time, two checkboxes, Hide, Map */
    private int restWidth() {
        return timeWidth() + 2 * toggleWidth() + HIDE_WIDTH + mapWidth() + 20;
    }

    /** The column with the names gives way when the window is too narrow for the whole list - the rest stays as it is */
    private int nameWidth() {
        return Math.clamp(width - left() - (narrow() ? 4 : 6) - restWidth(), narrow() ? 70 : NAME_MIN, NAME_WIDTH);
    }

    private int tabWidth() {
        return narrow() ? 70 : TAB_WIDTH;
    }

    private int gridWidth() {
        return nameWidth() + restWidth();
    }

    private int rowsPerPage() {
        return Math.max(1, (height - BOTTOM_SPACE - LIST_TOP) / ROW_HEIGHT);
    }

    /**
     * One line of the list: either the heading of a group or an effect - together with the texts the frame draws (shortened name,
     * remaining time with color). The texts are built with the line, not in every frame.
     */
    private static final class Row {
        private final String header;
        private final EffectEntry entry;
        /** The name, shortened to the column width (only for effects) */
        String name = "";
        /** The remaining time as text and its color */
        String time = "";
        int timeColour = 0xFFAAAAAA;
        /** Which second of the remaining time {@link #time} belongs to; Long.MIN_VALUE: not built yet */
        private long timeKey = Long.MIN_VALUE;

        Row(String header, EffectEntry entry) {
            this.header = header;
            this.entry = entry;
        }

        String header() {
            return header;
        }

        EffectEntry entry() {
            return entry;
        }

        /**
         * The remaining time as text, rebuilt only when its second changes (or the effect runs out) - not in every frame. The same
         * calculation as {@code EffectsTracker.remaining}: without an end "?", from 0 on "off", otherwise the remaining time; without the Long that remaining
         * boxed anew every frame.
         */
        void timeUpdate(long now) {
            long rest = entry.expiry - now;
            long key = entry.expiry <= 0L ? -2L : rest <= 0L ? -1L : rest / 1000L;
            if (key == timeKey) return;
            timeKey = key;
            if (key == -2L) {
                time = "?";
                timeColour = 0xFFAAAAAA;
            } else if (key == -1L) {
                time = "off";
                timeColour = 0xFFFF5555;
            } else {
                time = EffectsHud.format(rest);
                timeColour = 0xFF55FF55;
            }
        }
    }

    private List<EffectEntry> shown() {
        return showHidden ? EffectsTracker.hiddenEntries() : EffectsTracker.entries();
    }

    // The pages of the list, built once and kept. Rebuilt on every init() (button, tab, resize - every input of the list
    // goes through rebuild()), when the number of remembered effects or lines per page changes, and otherwise at the latest after one second: The
    // tracker reads /effects and the tab list in the background and can give a mixin its real name while running (sorting, name).
    private List<List<Row>> pagesCache;
    private int pagesListSize = -1;
    private int pagesPer = -1;
    private long pagesAt;
    private static final long PAGES_MILLIS = 1_000L;
    /** How many effects the chosen tab shows (instead of EffectsTracker.count in every frame) - counted together with the pages */
    private int pagesEntries;
    /** What is shown when the list is empty - chosen together with the pages */
    private String emptyText = "";

    /**
     * The pages of the list. "All" shows two groups (without God Potion, God Potion), each with its heading; the other tabs
     * show one kind (mixins, the rest, God Potion). A heading is never the last line of a page, and a group that continues on the
     * next page gets its heading there once more.
     */
    private List<List<Row>> pages() {
        long now = System.currentTimeMillis();
        if (pagesCache == null || pagesPer != rowsPerPage() || pagesListSize != ModConfig.INSTANCE.effects.list.size()
                || now - pagesAt >= PAGES_MILLIS) {
            pagesBauen(now);
        }
        return pagesCache;
    }

    private void pagesBauen(long now) {
        List<EffectsTracker.Group> groups = EffectsTracker.groups(showHidden, tab);
        int per = rowsPerPage();
        int nameMax = nameWidth() - 8;

        List<List<Row>> pages = new ArrayList<>();
        List<Row> page = new ArrayList<>();
        int entries = 0;
        for (EffectsTracker.Group group : groups) {
            if (page.size() >= per - 1 && per > 1) {
                pages.add(page);
                page = new ArrayList<>();
            }
            page.add(new Row(group.name(), null));
            for (EffectEntry e : group.entries()) {
                if (page.size() >= per) {
                    pages.add(page);
                    page = new ArrayList<>();
                    if (per > 1) page.add(new Row(group.name() + " (cont.)", null));
                }
                Row row = new Row(null, e);
                row.name = font.plainSubstrByWidth(e.name, nameMax);
                page.add(row);
                entries++;
            }
        }
        if (!page.isEmpty() || pages.isEmpty()) pages.add(page);

        // The sentence for an empty list: only needed then, and only chosen here instead of in every frame
        String empty = "";
        if (entries == 0) {
            empty = showHidden ? "Nothing hidden"
                    : tab != EffectsTracker.Tab.ALL && EffectsTracker.count(false, EffectsTracker.Tab.ALL) > 0 ? "Nothing in this tab"
                    : EffectsTracker.hiddenEntries().isEmpty() ? "Nothing remembered yet"
                    : "Everything is hidden - see Hidden below";
        }

        pagesCache = pages;
        pagesEntries = entries;
        emptyText = empty;
        pagesListSize = ModConfig.INSTANCE.effects.list.size();
        pagesPer = per;
        pagesAt = now;
    }

    private int pageCount() {
        return Math.max(1, pages().size());
    }

    private void rebuild() {
        clearWidgets();
        init();
    }

    private static Button withTip(Button button, String tip) {
        button.setTooltip(Tooltip.create(Component.literal(tip)));
        return button;
    }

    /** The selection of an effect's maps: the same picker as "Areas" in the HUD editor, saved on every click */
    private void openMaps(EffectEntry e) {
        if (minecraft == null) return;
        minecraft.setScreenAndShow(new AreaPickerScreen(this, "Map: " + e.name, EffectsTracker.areasOf(e),
                "Nothing selected - the effect shows on every map", ModConfig.INSTANCE::saveNow));
    }

    /** What the Map button says: where the effect is shown, and that only the box is meant, not the alert */
    private static String mapTip(List<String> maps) {
        String where;
        if (maps.isEmpty()) {
            where = "Nothing selected: it shows on every map.";
        } else {
            int shown = Math.min(maps.size(), 6);
            where = "Shows only on: " + String.join(", ", maps.subList(0, shown))
                    + (maps.size() > shown ? " (+" + (maps.size() - shown) + " more)" : "") + ".";
        }
        return "The maps where this effect may appear in the panel. " + where + " The alert is not affected.";
    }

    @Override
    protected void init() {
        // Every rebuild means: button, tab or size has changed - have the pages rebuilt
        pagesCache = null;
        List<List<Row>> pages = pages();
        page = Math.clamp(page, 0, pages.size() - 1);
        List<Row> rows = pages.get(page);
        int left = left();

        // The tabs: the button that currently applies is disabled; the number says how many effects are in it
        int tabX = left;
        for (EffectsTracker.Tab eintrag : EffectsTracker.Tab.values()) {
            Button knopf = Button.builder(
                    Component.literal(eintrag.label + " (" + EffectsTracker.count(showHidden, eintrag) + ")"),
                    button -> {
                        tab = eintrag;
                        page = 0;
                        rebuild();
                    }).bounds(tabX, TAB_Y, tabWidth(), 18).build();
            knopf.active = tab != eintrag;
            addRenderableWidget(knopf);
            tabX += tabWidth() + 4;
        }

        for (int i = 0; i < rows.size(); i++) {
            EffectEntry e = rows.get(i).entry();
            // A heading has no buttons
            if (e == null) continue;
            int y = LIST_TOP + i * ROW_HEIGHT;
            int x = left + nameWidth() + timeWidth() + 8;
            int toggle = toggleWidth();

            if (showHidden) {
                addRenderableWidget(withTip(Button.builder(Component.literal("Show").withStyle(ChatFormatting.GREEN),
                        button -> {
                            EffectsTracker.unhide(e);
                            rebuild();
                        }).bounds(x, y, toggle, 20).build(),
                        "Brings the effect back into the list. HUD and Alert stay off until you tick them."));
                addRenderableWidget(withTip(Button.builder(Component.literal("Forget").withStyle(ChatFormatting.RED),
                        button -> {
                            EffectsTracker.remove(e);
                            rebuild();
                        }).bounds(x + toggle + 4, y, toggle, 20).build(),
                        "Deletes the entry. It is remembered again the next time /effects lists it."));
                continue;
            }

            addRenderableWidget(Button.builder(
                    Component.literal(e.hud ? "HUD ☑" : "HUD ☐")
                            .withStyle(e.hud ? ChatFormatting.GREEN : ChatFormatting.DARK_GRAY),
                    button -> {
                        EffectsTracker.toggleHud(e);
                        rebuild();
                    }).bounds(x, y, toggle, 20).build());
            addRenderableWidget(Button.builder(
                    Component.literal(e.alert ? "Alert ☑" : "Alert ☐")
                            .withStyle(e.alert ? ChatFormatting.GOLD : ChatFormatting.DARK_GRAY),
                    button -> {
                        EffectsTracker.toggleAlert(e);
                        rebuild();
                    }).bounds(x + toggle + 4, y, toggle, 20).build());
            int hideX = x + 2 * toggle + 8;
            addRenderableWidget(withTip(Button.builder(Component.literal("Hide").withStyle(ChatFormatting.RED),
                    button -> {
                        EffectsTracker.hide(e);
                        rebuild();
                    }).bounds(hideX, y, HIDE_WIDTH, 20).build(),
                    "Hides the effect: no list entry, no panel row, no alert - and it stays hidden when /effects lists it again."));

            // On which maps the effect is shown in the box - the same picker as "Areas" in the HUD editor
            List<String> maps = EffectsTracker.areasOf(e);
            addRenderableWidget(withTip(Button.builder(
                    Component.literal(maps.isEmpty() ? "Map" : "Map " + maps.size())
                            .withStyle(maps.isEmpty() ? ChatFormatting.GRAY : ChatFormatting.GREEN),
                    button -> openMaps(e)).bounds(hideX + HIDE_WIDTH + 4, y, mapWidth(), 20).build(),
                    mapTip(maps)));
        }

        // Selection: clear away what is not needed, and look at the hidden ones
        int barY = height - 52;
        if (showHidden) {
            addRenderableWidget(Button.builder(Component.literal("◀ Back to the list"), button -> {
                showHidden = false;
                page = 0;
                rebuild();
            }).bounds(left, barY, 110, 20).build());
        } else {
            addRenderableWidget(withTip(Button.builder(Component.literal("Hide unused"), button -> {
                EffectsTracker.hideUnused();
                page = 0;
                rebuild();
            }).bounds(left, barY, 90, 20).build(),
                    "Hides every effect that has neither HUD nor Alert ticked. You can bring them back under Hidden."));

            int hidden = EffectsTracker.hiddenEntries().size();
            Button hiddenButton = Button.builder(Component.literal("Hidden (" + hidden + ")"), button -> {
                showHidden = true;
                page = 0;
                rebuild();
            }).bounds(left + 96, barY, 90, 20).build();
            hiddenButton.active = hidden > 0;
            addRenderableWidget(hiddenButton);
        }

        if (pageCount() > 1) {
            addRenderableWidget(Button.builder(Component.literal("◀"), button -> {
                page = (page - 1 + pageCount()) % pageCount();
                rebuild();
            }).bounds(left + gridWidth() - 96, barY, 20, 20).build());
            addRenderableWidget(Button.builder(Component.literal("▶"), button -> {
                page = (page + 1) % pageCount();
                rebuild();
            }).bounds(left + gridWidth() - 20, barY, 20, 20).build());
        }

        // The switches at the bottom: Open /effects, Enabled, Show panel, Sound - Done on the right; the widths depend on the space (EffectsBar)
        int gap = EffectsBar.gap(narrow());
        int[] barWidths = EffectsBar.widths(gridWidth(), narrow());
        int openW = barWidths[EffectsBar.OPEN];
        int enabledW = barWidths[EffectsBar.ENABLED];
        int panelW = barWidths[EffectsBar.PANEL];
        int soundW = barWidths[EffectsBar.SOUND];
        int doneW = barWidths[EffectsBar.DONE];
        // Opens /effects so the mod reads it - without typing the command yourself
        addRenderableWidget(Button.builder(Component.literal("Open /effects"), button -> {
            if (minecraft != null && minecraft.getConnection() != null) {
                minecraft.setScreenAndShow(null);
                minecraft.getConnection().sendCommand("effects");
            }
        }).bounds(left, height - 28, openW, 20).build());

        addRenderableWidget(Button.builder(
                Component.literal(ModConfig.INSTANCE.effects.enabled ? "Enabled ☑" : "Enabled ☐")
                        .withStyle(ModConfig.INSTANCE.effects.enabled ? ChatFormatting.GREEN : ChatFormatting.RED),
                button -> {
                    ModConfig.INSTANCE.effects.enabled = !ModConfig.INSTANCE.effects.enabled;
                    ModConfig.INSTANCE.saveNow();
                    rebuild();
                }).bounds(left + openW + gap, height - 28, enabledW, 20).build());

        // Turns the box with the times on and off (the same choice as "Show panel" in the menu) - without having to open /shoki hud or the menu
        boolean panelOn = ModConfig.INSTANCE.effects.showHud;
        addRenderableWidget(withTip(Button.builder(
                Component.literal(EffectsBar.panelLabel(panelW, panelOn)).withStyle(panelOn ? ChatFormatting.GREEN : ChatFormatting.RED),
                button -> {
                    ModConfig.INSTANCE.effects.showHud = !ModConfig.INSTANCE.effects.showHud;
                    ModConfig.INSTANCE.saveNow();
                    rebuild();
                }).bounds(left + openW + gap + enabledW + gap, height - 28, panelW, 20).build(),
                "Shows or hides the panel with the remaining times on screen. Move it with /shoki hud. The panel only shows while Enabled is on."));

        // The alert sound: your own file from config/shokimod/sounds, empty means silent
        boolean hasSound = ModConfig.INSTANCE.effects.sound != null && !ModConfig.INSTANCE.effects.sound.isBlank();
        addRenderableWidget(Button.builder(
                Component.literal(hasSound ? "Sound ♪" : "Sound").withStyle(
                        hasSound ? ChatFormatting.GREEN : ChatFormatting.GRAY),
                button -> {
                    if (minecraft != null) {
                        minecraft.setScreenAndShow(new SoundPickerScreen(this,
                                () -> ModConfig.INSTANCE.effects.sound,
                                picked -> ModConfig.INSTANCE.effects.sound = picked,
                                1.0f));
                    }
                }).bounds(left + openW + gap + enabledW + gap + panelW + gap, height - 28, soundW, 20).build());

        addRenderableWidget(Button.builder(Component.literal("Done"), button -> onClose())
                .bounds(left + gridWidth() - doneW, height - 28, doneW, 20).build());

        addPresetColumn();
    }

    /**
     * The presets: one button per slot (five from the start, up to eight with "+ New"), above them the name of the chosen one. Choosing another
     * slot saves the previous one and gets that slot's checkboxes - so for farming the box shows different effects than for mining.
     */
    private void addPresetColumn() {
        java.util.List<ModConfig.EffectPreset> slots = EffectsTracker.presets();
        int active = EffectsTracker.activePreset();

        // The name of the chosen slot: typing changes it, it is saved on closing
        EditBox nameBox = new EditBox(font, PRESET_X, PRESET_TOP - 22, presetWidth(), 16, Component.literal("Preset name"));
        nameBox.setMaxLength(EffectsTracker.PRESET_NAME_MAX);
        nameBox.setValue(slots.get(active).name);
        nameBox.setTooltip(Tooltip.create(Component.literal("The name of the selected preset - type to change it")));
        nameBox.setResponder(text -> EffectsTracker.renamePreset(active, text));
        addRenderableWidget(nameBox);

        for (int i = 0; i < slots.size(); i++) {
            final int slot = i;
            ModConfig.EffectPreset p = slots.get(i);
            String label = font.plainSubstrByWidth((i + 1) + " " + p.name, presetWidth() - 8);
            Button button = Button.builder(Component.literal(label)
                            .withStyle(i == active ? ChatFormatting.GOLD : p.used ? ChatFormatting.WHITE : ChatFormatting.GRAY),
                    b -> {
                        EffectsTracker.selectPreset(slot);
                        page = 0;
                        rebuild();
                    }).bounds(PRESET_X, PRESET_TOP + i * PRESET_STEP, presetWidth(), 18).build();
            button.active = i != active;
            button.setTooltip(Tooltip.create(Component.literal(p.name + (p.used
                    ? ": " + p.hud.size() + " in the panel, " + p.alert.size() + " with alert"
                    : ": empty - choosing it switches everything off, so you can pick what this one should show"))));
            addRenderableWidget(button);
        }
        if (slots.size() < EffectsTracker.PRESET_MAX) {
            addRenderableWidget(withTip(Button.builder(Component.literal("+ New"), b -> {
                EffectsTracker.addPreset();
                page = 0;
                rebuild();
            }).bounds(PRESET_X, PRESET_TOP + slots.size() * PRESET_STEP, presetWidth(), 18).build(),
                    "Adds a preset (up to " + EffectsTracker.PRESET_MAX + ") and switches to it - empty at first"));
        }
    }

    @Override
    public void onClose() {
        // Name and checkboxes of the chosen slot stay as they are
        EffectsTracker.captureActive();
        if (minecraft != null) minecraft.setScreenAndShow(parent);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        int centerX = width / 2;
        graphics.text(font, "Presets", PRESET_X + 2, PRESET_TOP - 36, 0xFFFFAA00, false);
        // Fixed texts: built once per string and shared, not in every frame
        graphics.centeredText(font, FensterText.gold(showHidden ? "Effects - hidden" : "Effects"), centerX, 14, 0xFFFFAA00);
        graphics.centeredText(font, FensterText.dunkelgrau(showHidden
                        ? "Hidden effects stay out of the list, the panel and the alerts"
                        : "Tabs sort the list - the known Mixins are listed before you have used them"),
                centerX, 26, 0xFF888888);
        if (!ModConfig.INSTANCE.effects.enabled) {
            graphics.centeredText(font, FensterText.rot("Panel and alerts are off - switch Enabled on below"),
                    centerX, 38, 0xFFFF5555);
        }

        // The kept pages (rebuilt only on change, see pages()); the number of effects and the sentence for an empty list come with them
        List<List<Row>> pages = pages();
        if (pagesEntries == 0) {
            graphics.centeredText(font, FensterText.grau(emptyText), centerX, LIST_TOP + 20, 0xFFAAAAAA);
            return;
        }
        int left = left();
        int nameW = nameWidth();
        int gridW = gridWidth();
        long now = System.currentTimeMillis();
        List<Row> rows = pages.get(Math.clamp(page, 0, pages.size() - 1));
        for (int i = 0; i < rows.size(); i++) {
            Row row = rows.get(i);
            int y = LIST_TOP + i * ROW_HEIGHT + 6;
            if (row.entry() == null) {
                // The heading of a group, with a line under it
                graphics.text(font, row.header(), left, y, 0xFFFFAA00, false);
                graphics.fill(left, y + 10, left + gridW, y + 11, 0x66FFAA00);
                continue;
            }
            // Name and remaining time are stored in the line; the remaining time is only rebuilt when a second has passed
            row.timeUpdate(now);
            graphics.text(font, row.name, left + 6, y, 0xFFFFFFFF, false);
            graphics.text(font, row.time, left + nameW + 4, y, row.timeColour, false);
        }
        int pageTotal = Math.max(1, pages.size());
        if (pageTotal > 1) {
            graphics.centeredText(font, FensterText.seite(page, pageTotal), left + gridW - 48, height - 46, 0xFFAAAAAA);
        }
    }
}
