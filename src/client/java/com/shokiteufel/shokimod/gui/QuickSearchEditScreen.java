package com.shokiteufel.shokimod.gui;

import com.shokiteufel.shokimod.chat.SearchNames;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.handler.QuickSearch;
import com.shokiteufel.shokimod.util.QuickSearchRules;
import com.shokiteufel.shokimod.util.SearchOverlayRules;
import com.shokiteufel.shokimod.util.SearchOverlayRules.Place;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Inventory > Quick search: das Fenster, in dem man einen Knopf anlegt oder aendert (siehe {@link QuickSearch}) - oben das Eingabefeld, darunter Vorschlaege zum Anklicken (aus
 * der Item-Liste von Hypixel, die mit der Eingabe beginnen, zuerst - dieselben wie bei Search overlay), unten Speichern, Entfernen (nur bei einem vorhandenen Knopf) und
 * Abbrechen. Ein Klick auf einen Vorschlag speichert gleich. Enter speichert, Escape bricht ab.
 *
 * <p>Es legt sich ueber das Fenster des Basars oder des Auktionshauses und kehrt danach zu ihm zurueck ({@link QuickSearch#returnTarget}); das Fenster bleibt dabei beim Server offen.
 * Eine leere Eingabe speichert nichts - zum Loeschen gibt es "Remove".
 *
 * <p>Gezeichnet wird nur, was fertig in Feldern steht: Namen, Beschriftungen und Bilder werden gebaut, wenn sich die Eingabe aendert, nie im Zeichenaufruf.
 */
public class QuickSearchEditScreen extends Screen {

    private static final int ROW = 20;
    private static final int PAD = 8;
    private static final int GAP = 4;
    private static final int BACKGROUND = 0xE0101010;
    private static final int BORDER = 0xFF555555;
    /** Links im Knopf bleibt Platz fuer das Bild des Gegenstands */
    private static final int ICON_SPACE = 20;

    private final Screen parent;
    private final Place place;
    /** Welcher Knopf geaendert wird; -1: ein neuer */
    private final int index;

    private String search;
    private List<String> suggestions = List.of();
    private EditBox field;
    private Button[] suggestionButtons = new Button[0];
    private ItemStack[] suggestionIcons = new ItemStack[0];
    /** Die Bilder zu den Namen, die schon gesucht wurden: nicht bei jeder Eingabe neu gebaut */
    private final Map<String, ItemStack> icons = new HashMap<>();
    private Component heading = Component.empty();
    private int headingX;
    private int headingY;
    private int boxLeft;
    private int boxTop;
    private int boxWidth;
    private int boxHeight;
    private boolean done;

    /**
     * @param parent das Fenster, zu dem es zurueckkehrt
     * @param place  Basar oder Auktionshaus
     * @param index  welcher Knopf geaendert wird; ausserhalb der Liste (oder -1): ein neuer
     */
    public QuickSearchEditScreen(Screen parent, Place place, int index) {
        super(Component.literal("Quick search"));
        this.parent = parent;
        this.place = place;
        List<String> names = QuickSearch.names(place);
        this.index = index >= 0 && index < names.size() ? index : -1;
        this.search = this.index >= 0 ? names.get(this.index) : "";
    }

    private int maxSuggestions() {
        return Math.clamp(ModConfig.INSTANCE.inventory.bazaarAuction.quickSearch.maxSuggestions, 1, 10);
    }

    @Override
    protected void init() {
        int rowWidth = Math.max(220, (int) (width * 0.4));
        int left = (width - rowWidth) / 2;
        int suggestionCount = maxSuggestions();
        int headingSpace = ROW * 3 / 4;
        int totalHeight = headingSpace + ROW * (1 + suggestionCount) + GAP + ROW;
        int top = Math.max(PAD + 4, (height - totalHeight) / 2);

        boxLeft = left - PAD;
        boxTop = top - PAD;
        boxWidth = rowWidth + 2 * PAD;
        boxHeight = totalHeight + 2 * PAD;

        heading = Component.literal((index >= 0 ? "Change quick search - " : "New quick search - ") + (place == Place.BAZAAR ? "Bazaar" : "Auction House"));
        headingX = left + 2;
        headingY = top + 2;
        int fieldTop = top + headingSpace;

        field = new EditBox(font, left, fieldTop, rowWidth, ROW, Component.literal("Name"));
        field.setMaxLength(QuickSearchRules.MAX_NAME);
        field.setValue(search);
        field.setHint(Component.literal("Item name..."));
        field.setResponder(text -> {
            search = text == null ? "" : text;
            refresh();
            showSuggestions();
        });
        addRenderableWidget(field);

        suggestionButtons = new Button[suggestionCount];
        suggestionIcons = new ItemStack[suggestionCount];
        for (int i = 0; i < suggestionCount; i++) {
            Button button = Button.builder(Component.empty(), b -> {
                search = b.getMessage().getString();
                save();
            }).bounds(left, fieldTop + ROW * (1 + i), rowWidth, ROW).build();
            button.visible = false;
            suggestionButtons[i] = button;
            addRenderableWidget(button);
        }

        // Unten: Speichern, bei einem vorhandenen Knopf auch Entfernen, und Abbrechen - gleich breit
        int buttonTop = fieldTop + ROW * (1 + suggestionCount) + GAP;
        int count = index >= 0 ? 3 : 2;
        int buttonWidth = (rowWidth - GAP * (count - 1)) / count;
        int x = left;
        addRenderableWidget(Button.builder(Component.literal("Save"), b -> save()).bounds(x, buttonTop, buttonWidth, ROW).build());
        x += buttonWidth + GAP;
        if (index >= 0) {
            addRenderableWidget(Button.builder(Component.literal("Remove").withStyle(ChatFormatting.RED), b -> remove()).bounds(x, buttonTop, buttonWidth, ROW).build());
            x += buttonWidth + GAP;
        }
        addRenderableWidget(Button.builder(Component.literal("Cancel"), b -> onClose()).bounds(x, buttonTop, buttonWidth, ROW).build());

        refresh();
        showSuggestions();
        setInitialFocus(field);
    }

    // ------------------------------------------------------------------ Vorschlaege

    /** Aus der Eingabe: neu vorschlagen (die Namen aus der Liste des Basars oder der Item-Liste von Hypixel, die mit der Eingabe beginnen, zuerst) */
    private void refresh() {
        suggestions = search.isBlank() ? List.of()
                : SearchOverlayRules.suggestions(place == Place.BAZAAR ? SearchNames.bazaar() : SearchNames.auction(), search, maxSuggestions());
    }

    /** Die Namen und Bilder der Vorschlaege in die Knoepfe setzen */
    private void showSuggestions() {
        for (int i = 0; i < suggestionButtons.length; i++) {
            boolean there = i < suggestions.size();
            suggestionButtons[i].visible = there;
            suggestionIcons[i] = there ? iconFor(suggestions.get(i)) : null;
            if (there) suggestionButtons[i].setMessage(Component.literal(suggestions.get(i)));
        }
    }

    /** Das Bild zum Namen: das erste Item der Liste, das so heisst; null, wo die Liste keines kennt */
    private ItemStack iconFor(String name) {
        if (name == null || name.isEmpty()) return null;
        ItemStack cached = icons.get(name);
        if (cached == null) {
            ItemStack stack = QuickSearch.iconFor(name);
            // Auch "keines" wird gemerkt: dieselben Namen kommen bei jeder Eingabe wieder
            cached = stack == null ? ItemStack.EMPTY : stack;
            icons.put(name, cached);
        }
        return cached.isEmpty() ? null : cached;
    }

    // ------------------------------------------------------------------ Zeichnen

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractBackground(graphics, mouseX, mouseY, partialTick);
        graphics.fill(boxLeft - 1, boxTop - 1, boxLeft + boxWidth + 1, boxTop + boxHeight + 1, BORDER);
        graphics.fill(boxLeft, boxTop, boxLeft + boxWidth, boxTop + boxHeight, BACKGROUND);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        graphics.text(font, heading, headingX, headingY, 0xFFAAAAAA, true);
        for (int i = 0; i < suggestionButtons.length; i++) {
            Button button = suggestionButtons[i];
            if (suggestionIcons[i] != null && button.visible) graphics.fakeItem(suggestionIcons[i], button.getX() + (ICON_SPACE - 16) / 2, button.getY() + (ROW - 16) / 2);
        }
    }

    // ------------------------------------------------------------------ Eingabe

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.isEscape()) {
            onClose();
            return true;
        }
        if (event.isConfirmation() && field != null && field.canConsumeInput()) {
            save();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    /** Speichern (der Name steht in {@link #search}); eine leere Eingabe aendert nichts. Dann zurueck zum Fenster */
    private void save() {
        if (done) return;
        if (!QuickSearchRules.cleanName(search).isEmpty()) QuickSearch.save(place, index, search);
        back();
    }

    private void remove() {
        if (done) return;
        if (index >= 0) QuickSearch.remove(place, index);
        back();
    }

    /** Abbrechen (Escape, "Cancel", jeder andere Weg, auf dem das Fenster zugeht): nichts aendern, zurueck zum Fenster */
    @Override
    public void onClose() {
        back();
    }

    /** Zurueck zum Fenster des Basars, wenn der Server es noch offen haelt, sonst zu keinem */
    private void back() {
        if (done) return;
        done = true;
        if (minecraft != null) minecraft.setScreenAndShow(QuickSearch.returnTarget(parent));
    }
}
