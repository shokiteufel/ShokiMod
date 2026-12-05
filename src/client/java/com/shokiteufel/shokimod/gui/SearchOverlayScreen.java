package com.shokiteufel.shokimod.gui;

import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.handler.SearchOverlay;
import com.shokiteufel.shokimod.util.ItemIcons;
import com.shokiteufel.shokimod.util.ItemNames;
import com.shokiteufel.shokimod.util.SearchOverlayRules;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Inventory > Search overlay: das Fenster, das statt des Schildes aufgeht (siehe {@link SearchOverlay}) - oben das Eingabefeld mit dem Knopf zum Fertigmachen, darunter die
 * Vorschlaege zur Eingabe, darunter die letzten Suchen mit je einem Knopf zum Loeschen. Ein Klick auf einen Namen setzt ihn ein und macht fertig.
 *
 * <p>Herkunft der Idee: Skyblockers {@code OverlayScreen} (LGPL-3.0, am Klon gelesen, Stand 23.11.2026). Aufbau und Zeichnung sind eigene Arbeit; das Bild vor jedem Namen kommt
 * aus {@link ItemIcons}. Enter macht fertig, Escape bricht ab.
 *
 * <p>Gezeichnet wird nur, was fertig in Feldern steht: Namen, Beschriftungen und Bilder werden gebaut, wenn sich die Eingabe oder der Verlauf aendert ({@link #showSuggestions},
 * {@link #showHistory}), nie im Zeichenaufruf.
 */
public class SearchOverlayScreen extends Screen {

    private static final int ROW = 20;
    private static final int PAD = 8;
    private static final int BACKGROUND = 0xE0101010;
    private static final int BORDER = 0xFF555555;
    /** Links im Knopf bleibt Platz fuer das Bild des Gegenstands */
    private static final int ICON_SPACE = 20;
    private static final Component HISTORY_LABEL = Component.literal("Recent searches");

    private EditBox field;
    private Button[] suggestionButtons = new Button[0];
    private Button[] historyButtons = new Button[0];
    private Button[] deleteButtons = new Button[0];
    /** Das Bild zu jedem Knopf (null: keines); gesetzt, wenn der Name gesetzt wird, im Bild nur gelesen */
    private ItemStack[] suggestionIcons = new ItemStack[0];
    private ItemStack[] historyIcons = new ItemStack[0];
    /** Die Bilder zu den Namen, die schon gesucht wurden: nicht bei jeder Eingabe neu gebaut */
    private final Map<String, ItemStack> icons = new HashMap<>();
    private int boxLeft;
    private int boxTop;
    private int boxWidth;
    private int boxHeight;
    private int historyLabelY;
    private int historyLabelX;
    private boolean closing;

    public SearchOverlayScreen() {
        super(Component.literal("Search"));
    }

    @Override
    protected void init() {
        ModConfig.SearchOverlayCategory c = ModConfig.INSTANCE.inventory.bazaarAuction.searchOverlay;
        int rowWidth = Math.max(220, (int) (width * 0.4));
        int left = (width - rowWidth) / 2;
        int suggestionCount = Math.max(0, c.maxSuggestions);
        int historyCount = Math.max(0, c.historyLength);
        int labelSpace = historyCount > 0 ? ROW * 3 / 4 : 0;
        int totalHeight = ROW * (1 + suggestionCount + historyCount) + labelSpace;
        int top = Math.max(PAD + 4, (height - totalHeight) / 2);

        boxLeft = left - PAD;
        boxTop = top - PAD;
        boxWidth = rowWidth + 2 * PAD;
        boxHeight = totalHeight + 2 * PAD;

        // Eingabefeld und Knopf zum Fertigmachen
        field = new EditBox(font, left, top, rowWidth - ROW - 2, ROW, Component.literal("Search"));
        field.setMaxLength(SearchOverlayRules.MAX_SEARCH);
        field.setValue(SearchOverlay.search());
        field.setHint(Component.literal("Search..."));
        field.setResponder(text -> {
            SearchOverlay.setSearch(text);
            showSuggestions();
        });
        addRenderableWidget(field);
        Button go = Button.builder(Component.literal(">"), button -> onClose()).bounds(left + rowWidth - ROW, top, ROW, ROW).build();
        go.setTooltip(Tooltip.create(Component.literal("Search (Enter). Escape closes without searching.")));
        addRenderableWidget(go);

        // Vorschlaege
        suggestionButtons = new Button[suggestionCount];
        suggestionIcons = new ItemStack[suggestionCount];
        for (int i = 0; i < suggestionCount; i++) {
            Button button = Button.builder(Component.empty(), b -> {
                SearchOverlay.setSearch(b.getMessage().getString());
                onClose();
            }).bounds(left, top + ROW * (1 + i), rowWidth, ROW).build();
            button.visible = false;
            suggestionButtons[i] = button;
            addRenderableWidget(button);
        }

        // Verlauf: je Zeile ein Knopf mit dem Namen und ein kleiner zum Loeschen
        int historyTop = top + ROW * (1 + suggestionCount) + labelSpace;
        historyLabelX = left + 2;
        historyLabelY = historyTop - labelSpace + 2;
        historyButtons = new Button[historyCount];
        deleteButtons = new Button[historyCount];
        historyIcons = new ItemStack[historyCount];
        for (int i = 0; i < historyCount; i++) {
            int y = historyTop + ROW * i;
            Button entry = Button.builder(Component.empty(), b -> {
                SearchOverlay.setSearch(b.getMessage().getString());
                onClose();
            }).bounds(left, y, rowWidth - ROW, ROW).build();
            entry.visible = false;
            historyButtons[i] = entry;
            addRenderableWidget(entry);

            int index = i;
            Button delete = Button.builder(Component.literal("x").withStyle(ChatFormatting.RED), b -> {
                SearchOverlay.removeHistory(index);
                showHistory();
            }).bounds(left + rowWidth - ROW, y, ROW, ROW).build();
            delete.setTooltip(Tooltip.create(Component.literal("Remove from the list")));
            delete.visible = false;
            deleteButtons[i] = delete;
            addRenderableWidget(delete);
        }

        showSuggestions();
        showHistory();
        setInitialFocus(field);
    }

    /** Aus der Eingabe oder beim Aufbau: die Namen und Bilder der Vorschlaege setzen */
    private void showSuggestions() {
        List<String> names = SearchOverlay.suggestions();
        for (int i = 0; i < suggestionButtons.length; i++) {
            boolean there = i < names.size();
            suggestionButtons[i].visible = there;
            suggestionIcons[i] = there ? iconFor(names.get(i)) : null;
            if (there) suggestionButtons[i].setMessage(Component.literal(names.get(i)));
        }
    }

    /** Beim Aufbau und nach dem Loeschen eines Eintrags: die Namen und Bilder des Verlaufs setzen */
    private void showHistory() {
        List<String> names = SearchOverlay.history();
        for (int i = 0; i < historyButtons.length; i++) {
            boolean there = i < names.size();
            historyButtons[i].visible = there;
            deleteButtons[i].visible = there;
            historyIcons[i] = there ? iconFor(names.get(i)) : null;
            if (there) historyButtons[i].setMessage(Component.literal(names.get(i)));
        }
    }

    /** Das Bild zum Namen: das erste Item der Liste, das so heisst; null, wo die Liste keines kennt */
    private ItemStack iconFor(String name) {
        if (name == null || name.isEmpty()) return null;
        ItemStack cached = icons.get(name);
        if (cached == null) {
            List<String> ids = ItemNames.idsFor(name);
            cached = ids.isEmpty() ? ItemStack.EMPTY : ItemIcons.stackFor(ids.get(0));
            // Auch "keines" wird gemerkt: dieselben Namen kommen bei jeder Eingabe wieder
            icons.put(name, cached);
        }
        return cached.isEmpty() ? null : cached;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractBackground(graphics, mouseX, mouseY, partialTick);
        graphics.fill(boxLeft - 1, boxTop - 1, boxLeft + boxWidth + 1, boxTop + boxHeight + 1, BORDER);
        graphics.fill(boxLeft, boxTop, boxLeft + boxWidth, boxTop + boxHeight, BACKGROUND);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        if (historyButtons.length > 0 && historyButtons[0].visible) {
            graphics.text(font, HISTORY_LABEL, historyLabelX, historyLabelY, 0xFFAAAAAA, true);
        }
        for (int i = 0; i < suggestionButtons.length; i++) drawIcon(graphics, suggestionButtons[i], suggestionIcons[i]);
        for (int i = 0; i < historyButtons.length; i++) drawIcon(graphics, historyButtons[i], historyIcons[i]);
    }

    private static void drawIcon(GuiGraphicsExtractor graphics, Button button, ItemStack icon) {
        if (icon == null || !button.visible) return;
        graphics.fakeItem(icon, button.getX() + (ICON_SPACE - 16) / 2, button.getY() + (ROW - 16) / 2);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.isEscape()) {
            closing = true;
            SearchOverlay.finish(true);
            if (minecraft != null) minecraft.setScreenAndShow(null);
            return true;
        }
        if (event.isConfirmation() && field != null && field.canConsumeInput()) {
            onClose();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    /** Fertig: der Text geht auf das Schild */
    @Override
    public void onClose() {
        if (closing) return;
        closing = true;
        SearchOverlay.finish(false);
        if (minecraft != null) minecraft.setScreenAndShow(null);
    }
}
