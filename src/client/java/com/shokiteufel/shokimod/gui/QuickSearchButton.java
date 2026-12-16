package com.shokiteufel.shokimod.gui;

import com.shokiteufel.shokimod.handler.MouseButtons;
import com.shokiteufel.shokimod.handler.QuickSearch;
import com.shokiteufel.shokimod.util.QuickSearchRules;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ComponentPath;
import net.minecraft.client.gui.navigation.FocusNavigationEvent;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/**
 * Inventory > Quick search: a button above the window of the Bazaar or the Auction House (see {@link QuickSearch}). With a name it carries the picture of the item (if the list
 * does not know it, the first letter); without a name it is a "+" that creates a new one. Left click searches, right click edits or deletes.
 *
 * <p>Everything that is drawn is stored ready in fields at construction (picture, glyph, position, hint) - nothing is built in the draw call.
 */
public class QuickSearchButton extends AbstractWidget {

    private static final int BORDER = 0xFF555555;
    private static final int BORDER_LIT = 0xFFFFFFFF;
    private static final int BACK = 0xE0101010;
    private static final int BACK_LIT = 0xE0383838;
    private static final int PLUS_COLOUR = 0xFF55FF55;
    private static final int LETTER_COLOUR = 0xFFFFFFFF;
    private static final Component PLUS = Component.literal("+");
    private static final Component ADD_HINT = Component.literal("Add a quick search").withStyle(ChatFormatting.GREEN)
            .append(Component.literal("\nClick: choose an item name").withStyle(ChatFormatting.GRAY));

    /** The picture of the item, or null (then {@link #glyph} is shown) */
    private final ItemStack icon;
    /** The glyph on the button without a picture: the "+" or the first letter */
    private final Component glyph;
    private final int glyphX;
    private final int glyphY;
    private final int glyphColour;
    /** What a left click does; null for the "+": There both mouse buttons edit */
    private final Runnable onSearch;
    private final Runnable onEdit;

    private QuickSearchButton(int x, int y, Component message, ItemStack icon, Component glyph, int glyphColour, Runnable onSearch, Runnable onEdit) {
        super(x, y, QuickSearchRules.SIZE, QuickSearchRules.SIZE, message);
        this.icon = icon;
        this.glyph = glyph;
        this.glyphColour = glyphColour;
        this.onSearch = onSearch;
        this.onEdit = onEdit;
        this.glyphX = (QuickSearchRules.SIZE - Minecraft.getInstance().font.width(glyph)) / 2;
        // The font is eight points high; one point lower looks better in the middle
        this.glyphY = (QuickSearchRules.SIZE - 8) / 2 + 1;
    }

    /** A button with a saved name */
    public static QuickSearchButton filled(int x, int y, String name, ItemStack icon, Runnable onSearch, Runnable onEdit) {
        QuickSearchButton button = new QuickSearchButton(x, y, Component.literal(name), icon,
                Component.literal(QuickSearchRules.letterOf(name)), LETTER_COLOUR, onSearch, onEdit);
        button.setTooltip(Tooltip.create(Component.literal(name).withStyle(ChatFormatting.WHITE)
                .append(Component.literal("\nClick: search").withStyle(ChatFormatting.GRAY))
                .append(Component.literal("\nRight-click: change or remove").withStyle(ChatFormatting.GRAY))));
        return button;
    }

    /** The button without a name: a "+" that creates a new one */
    public static QuickSearchButton empty(int x, int y, Runnable onEdit) {
        QuickSearchButton button = new QuickSearchButton(x, y, Component.literal("Add a quick search"), null, PLUS, PLUS_COLOUR, null, onEdit);
        button.setTooltip(Tooltip.create(ADD_HINT));
        return button;
    }

    /** Not reachable with the arrow keys or Tab: in a Bazaar window they belong to other things, and a marked button would put its description over the window */
    @Override
    public ComponentPath nextFocusPath(FocusNavigationEvent event) {
        return null;
    }

    // ------------------------------------------------------------------ Click

    /** Left and right are clicks of this button (the default only takes left) */
    @Override
    protected boolean isValidClickButton(MouseButtonInfo info) {
        return MouseButtons.isLeft(info.button()) || MouseButtons.isRight(info.button());
    }

    @Override
    public void onClick(MouseButtonEvent event, boolean doubleClick) {
        if (onSearch == null || MouseButtons.isRight(event.button())) onEdit.run();
        else onSearch.run();
    }

    // ------------------------------------------------------------------ Drawing

    @Override
    protected void extractWidgetRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        int x = getX();
        int y = getY();
        boolean lit = isHovered();
        graphics.fill(x, y, x + width, y + height, lit ? BORDER_LIT : BORDER);
        graphics.fill(x + 1, y + 1, x + width - 1, y + height - 1, lit ? BACK_LIT : BACK);
        if (icon != null) graphics.fakeItem(icon, x + (width - 16) / 2, y + (height - 16) / 2);
        else graphics.text(Minecraft.getInstance().font, glyph, x + glyphX, y + glyphY, glyphColour, true);
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput output) {
        defaultButtonNarrationText(output);
    }
}
