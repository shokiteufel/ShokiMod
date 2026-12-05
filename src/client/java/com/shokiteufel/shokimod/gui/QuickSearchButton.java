package com.shokiteufel.shokimod.gui;

import com.shokiteufel.shokimod.handler.MouseButtons;
import com.shokiteufel.shokimod.handler.QuickSearch;
import com.shokiteufel.shokimod.util.QuickSearchRules;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/**
 * Inventory > Quick search: ein Knopf ueber dem Fenster des Basars oder des Auktionshauses (siehe {@link QuickSearch}). Mit Namen traegt er das Bild des Gegenstands (kennt die Liste
 * ihn nicht, den ersten Buchstaben); ohne Namen ist er ein "+", das einen neuen anlegt. Linksklick sucht, Rechtsklick aendert oder loescht.
 *
 * <p>Alles, was gezeichnet wird, steht beim Bau fertig in Feldern (Bild, Zeichen, Lage, Hinweis) - im Zeichenaufruf wird nichts gebaut.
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

    /** Das Bild des Gegenstands, oder null (dann steht {@link #glyph} da) */
    private final ItemStack icon;
    /** Das Zeichen auf dem Knopf ohne Bild: das "+" oder der erste Buchstabe */
    private final Component glyph;
    private final int glyphX;
    private final int glyphY;
    private final int glyphColour;
    /** Was ein Linksklick tut; null beim "+": Dort aendern beide Tasten */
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
        // Die Schrift ist acht Punkte hoch; ein Punkt tiefer sieht in der Mitte besser aus
        this.glyphY = (QuickSearchRules.SIZE - 8) / 2 + 1;
    }

    /** Ein Knopf mit einem gespeicherten Namen */
    public static QuickSearchButton filled(int x, int y, String name, ItemStack icon, Runnable onSearch, Runnable onEdit) {
        QuickSearchButton button = new QuickSearchButton(x, y, Component.literal(name), icon,
                Component.literal(QuickSearchRules.letterOf(name)), LETTER_COLOUR, onSearch, onEdit);
        button.setTooltip(Tooltip.create(Component.literal(name).withStyle(ChatFormatting.WHITE)
                .append(Component.literal("\nClick: search").withStyle(ChatFormatting.GRAY))
                .append(Component.literal("\nRight-click: change or remove").withStyle(ChatFormatting.GRAY))));
        return button;
    }

    /** Der Knopf ohne Namen: ein "+", das einen neuen anlegt */
    public static QuickSearchButton empty(int x, int y, Runnable onEdit) {
        QuickSearchButton button = new QuickSearchButton(x, y, Component.literal("Add a quick search"), null, PLUS, PLUS_COLOUR, null, onEdit);
        button.setTooltip(Tooltip.create(ADD_HINT));
        return button;
    }

    // ------------------------------------------------------------------ Klick

    /** Links und rechts sind Klicks dieses Knopfes (der Standard nimmt nur links) */
    @Override
    protected boolean isValidClickButton(MouseButtonInfo info) {
        return MouseButtons.isLeft(info.button()) || MouseButtons.isRight(info.button());
    }

    @Override
    public void onClick(MouseButtonEvent event, boolean doubleClick) {
        if (onSearch == null || MouseButtons.isRight(event.button())) onEdit.run();
        else onSearch.run();
    }

    // ------------------------------------------------------------------ Zeichnen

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
