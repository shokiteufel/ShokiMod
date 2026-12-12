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
 * Inventory > Quick search: the window in which you create or edit a button (see {@link QuickSearch}) - the input field at the top, below it suggestions to click (from
 * Hypixel's item list, those starting with the input first - the same as in Search overlay), at the bottom Save, Remove (only for an existing button) and
 * Cancel. A click on a suggestion saves right away. Enter saves, Escape cancels.
 *
 * <p>It lays itself over the window of the Bazaar or the Auction House and returns to it afterwards ({@link QuickSearch#returnTarget}); the window stays open with the server meanwhile.
 * An empty input saves nothing - for deleting there is "Remove".
 *
 * <p>Only what is stored ready in fields is drawn: names, labels and pictures are built when the input changes, never in the draw call.
 */
public class QuickSearchEditScreen extends Screen {

    private static final int ROW = 20;
    private static final int PAD = 8;
    private static final int GAP = 4;
    private static final int BACKGROUND = 0xE0101010;
    private static final int BORDER = 0xFF555555;
    /** On the left in the button there is room for the picture of the item */
    private static final int ICON_SPACE = 20;

    private final Screen parent;
    private final Place place;
    /** Which button is being edited; -1: a new one */
    private final int index;

    private String search;
    private List<String> suggestions = List.of();
    private EditBox field;
    private Button[] suggestionButtons = new Button[0];
    private ItemStack[] suggestionIcons = new ItemStack[0];
    /** The pictures for the names that have already been looked up: not rebuilt on every input */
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
     * @param parent the window it returns to
     * @param place  Bazaar or Auction House
     * @param index  which button is edited; outside the list (or -1): a new one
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

        // At the bottom: Save, for an existing button also Remove, and Cancel - equally wide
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

    // ------------------------------------------------------------------ Suggestions

    /** From the input: suggest anew (the names from the Bazaar list or Hypixel's item list that start with the input first) */
    private void refresh() {
        suggestions = search.isBlank() ? List.of()
                : SearchOverlayRules.suggestions(place == Place.BAZAAR ? SearchNames.bazaar() : SearchNames.auction(), search, maxSuggestions());
    }

    /** Put the names and pictures of the suggestions into the buttons */
    private void showSuggestions() {
        for (int i = 0; i < suggestionButtons.length; i++) {
            boolean there = i < suggestions.size();
            suggestionButtons[i].visible = there;
            suggestionIcons[i] = there ? iconFor(suggestions.get(i)) : null;
            if (there) suggestionButtons[i].setMessage(Component.literal(suggestions.get(i)));
        }
    }

    /** The picture for the name: the first item of the list with that name; null where the list knows none */
    private ItemStack iconFor(String name) {
        if (name == null || name.isEmpty()) return null;
        ItemStack cached = icons.get(name);
        if (cached == null) {
            ItemStack stack = QuickSearch.iconFor(name);
            // "None" is remembered too: the same names come again on every input
            cached = stack == null ? ItemStack.EMPTY : stack;
            icons.put(name, cached);
        }
        return cached.isEmpty() ? null : cached;
    }

    // ------------------------------------------------------------------ Drawing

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

    // ------------------------------------------------------------------ Input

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

    /** Save (the name is in {@link #search}); an empty input changes nothing. Then back to the window */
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

    /** Cancel (Escape, "Cancel", any other way in which the window closes): change nothing, back to the window */
    @Override
    public void onClose() {
        back();
    }

    /** Back to the Bazaar window if the server still keeps it open, otherwise to none */
    private void back() {
        if (done) return;
        done = true;
        if (minecraft != null) minecraft.setScreenAndShow(QuickSearch.returnTarget(parent));
    }
}
