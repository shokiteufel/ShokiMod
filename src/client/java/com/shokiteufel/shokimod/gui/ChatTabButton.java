package com.shokiteufel.shokimod.gui;

import com.shokiteufel.shokimod.handler.MouseButtons;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ComponentPath;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.navigation.FocusNavigationEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.function.BooleanSupplier;

/**
 * The button of a tab above the chat (Chat > Chat Tabs, see {@code ChatTabs}). Drawn like the buttons of Quick search (frame, dark background); the selected tab has a
 * light frame and light text, the one under the mouse a lighter background.
 *
 * <p><b>A click does not take the focus away from the chat's input field:</b> {@link #mouseClicked} does what the button is supposed to do and then reports the click as not handled - that way the window does not set the
 * focus to the button, and whoever is typing keeps typing (Skysoft needs its own injection point for this).
 *
 * <p>Everything that is drawn is ready in fields at construction time - nothing is built in the draw call.
 */
public class ChatTabButton extends AbstractWidget {

    private static final int BORDER = 0xFF555555;
    private static final int BORDER_SELECTED = 0xFFFFAA00;
    private static final int BACK = 0xC0101010;
    private static final int BACK_LIT = 0xC0383838;
    private static final int BACK_SELECTED = 0xE0402800;
    private static final int TEXT = 0xFFAAAAAA;
    private static final int TEXT_LIT = 0xFFFFFFFF;
    private static final int TEXT_SELECTED = 0xFFFFAA00;

    private final Component label;
    private final int labelX;
    private final int labelY;
    private final BooleanSupplier selected;
    private final Runnable onSelect;

    public ChatTabButton(int x, int y, int width, int height, String label, BooleanSupplier selected, Runnable onSelect) {
        super(x, y, width, height, Component.literal(label));
        this.label = Component.literal(label);
        this.selected = selected;
        this.onSelect = onSelect;
        this.labelX = (width - Minecraft.getInstance().font.width(label)) / 2;
        // The font is eight points high
        this.labelY = (height - 8) / 2 + 1;
    }

    /**
     * The arrow and Tab keys never lead to this button (report from the user 11.12.: "arrow up works for the previously sent messages, but you can no longer
     * edit them"). In 26.3, {@code Screen.keyPressed} moves the focus on arrow up/down to the next focusable component and still reports the key as not handled
     * (seen in the bytecode: {@code iconst_0; ireturn} after {@code changeFocus}); {@code ChatScreen.keyPressed} then continues and writes the old message into the
     * field with {@code moveInHistory}. If there was only the input field, the focus stayed there; with these buttons it jumped to a button, and the field got no more characters. A button that never delivers a path
     * is skipped during navigation - the focus stays in the input field, the mouse operates the buttons as before.
     */
    @Override
    public ComponentPath nextFocusPath(FocusNavigationEvent event) {
        return null;
    }

    /** The click: do what the button is supposed to do, and tell the window that it is not handled (see above) */
    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (!active || !visible || !MouseButtons.isLeft(event.button()) || !isMouseOver(event.x(), event.y())) return false;
        playDownSound(Minecraft.getInstance().getSoundManager());
        onSelect.run();
        return false;
    }

    @Override
    protected void extractWidgetRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        int x = getX();
        int y = getY();
        boolean chosen = selected.getAsBoolean();
        boolean lit = isHovered();
        graphics.fill(x, y, x + width, y + height, chosen ? BORDER_SELECTED : BORDER);
        graphics.fill(x + 1, y + 1, x + width - 1, y + height - 1, chosen ? BACK_SELECTED : lit ? BACK_LIT : BACK);
        graphics.text(Minecraft.getInstance().font, label, x + labelX, y + labelY, chosen ? TEXT_SELECTED : lit ? TEXT_LIT : TEXT, true);
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput output) {
        defaultButtonNarrationText(output);
    }
}
