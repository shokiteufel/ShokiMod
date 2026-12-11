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
 * Der Knopf eines Reiters über dem Chat (Chat > Chat Tabs, siehe {@code ChatTabs}). Gezeichnet wie die Knöpfe von Quick search (Rahmen, dunkler Grund); der gewählte Reiter hat einen
 * hellen Rahmen und eine helle Schrift, der unter der Maus einen helleren Grund.
 *
 * <p><b>Ein Klick nimmt dem Eingabefeld des Chats den Fokus nicht:</b> {@link #mouseClicked} tut, was der Knopf soll, und meldet den Klick dann als nicht behandelt - so setzt das Fenster den
 * Fokus nicht auf den Knopf, und wer gerade tippt, tippt weiter (bei Skysoft ist dafür ein eigener Einsprung nötig).
 *
 * <p>Alles, was gezeichnet wird, steht beim Bau fertig in Feldern - im Zeichenaufruf wird nichts gebaut.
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
        // Die Schrift ist acht Punkte hoch
        this.labelY = (height - 8) / 2 + 1;
    }

    /**
     * Die Pfeil- und die Tab-Taste führen nie auf diesen Knopf (Meldung des Users 11.12.: "pfeil nach oben geht für die vorher geschickten Nachrichten, aber man kann sie nicht mehr
     * bearbeiten"). In 26.3 verschiebt {@code Screen.keyPressed} bei Pfeil hoch/runter den Fokus zum nächsten fokussierbaren Bauteil und meldet die Taste trotzdem als nicht behandelt
     * (am Bytecode: {@code iconst_0; ireturn} nach {@code changeFocus}); {@code ChatScreen.keyPressed} läuft danach weiter und schreibt mit {@code moveInHistory} die alte Nachricht ins
     * Feld. Gab es nur das Eingabefeld, blieb der Fokus dort; mit diesen Knöpfen sprang er auf einen Knopf, und das Feld bekam keine Zeichen mehr. Ein Knopf, der nie einen Pfad
     * liefert, wird bei der Navigation übergangen - der Fokus bleibt im Eingabefeld, die Maus bedient die Knöpfe wie bisher.
     */
    @Override
    public ComponentPath nextFocusPath(FocusNavigationEvent event) {
        return null;
    }

    /** Der Klick: tun, was der Knopf soll, und dem Fenster sagen, dass er nicht behandelt ist (siehe oben) */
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
