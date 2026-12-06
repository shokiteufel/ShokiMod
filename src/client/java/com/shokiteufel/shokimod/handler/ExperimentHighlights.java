package com.shokiteufel.shokimod.handler;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;

import java.util.Arrays;

/**
 * Die Markierungen der Plaetze in den Fenstern des Experimentation Table (Chronomatron, Ultrasequencer, Superpairs): ein Untergrund hinter dem Stueck, so wie bei
 * {@link WindowHighlights}. Eigene Liste, damit die Helfer hier nicht die der Auktionen und des Basars stoeren und umgekehrt - beide Listen sind global und werden von ihren
 * Funktionen jeweils geleert.
 *
 * Gezeichnet wird aus {@code SlotBackgroundMixin} (vor dem Stueck, damit es oben liegt); gesetzt und geleert von {@link ExperimentTable}.
 */
public final class ExperimentHighlights {

    /** Gruen (wie bei den festen Farben der Fenster): das gesuchte Stueck */
    public static final int GREEN = 0xFF55FF55;
    /** Gelb: ein bekanntes Paar (Superpairs) */
    public static final int YELLOW = 0xFFFFFF55;
    /** Rot: gesehen, aber der Partner fehlt noch (Superpairs) */
    public static final int RED = 0xFFFF5555;
    /** Mehr Plaetze hat auch die groesste Kiste nicht (sechs Reihen und das Inventar) */
    private static final int MAX_SLOTS = 128;

    private static final int[] fills = new int[MAX_SLOTS];
    private static int count = 0;

    private ExperimentHighlights() {
    }

    /** Einen Platz in einer Farbe (ARGB) markieren; Nummern ausserhalb des Fensters und Farben ohne Deckkraft werden uebergangen */
    public static void mark(int slotIndex, int argb) {
        if (slotIndex < 0 || slotIndex >= MAX_SLOTS || (argb >>> 24) == 0) return;
        if (fills[slotIndex] == 0) count++;
        fills[slotIndex] = argb;
    }

    /** Alle Markierungen loeschen */
    public static void clear() {
        if (count == 0) return;
        Arrays.fill(fills, 0);
        count = 0;
    }

    /** Wie viele Plaetze gerade markiert sind */
    public static int count() {
        return count;
    }

    /** Die Farbe eines Platzes (ARGB) oder 0 */
    public static int colourOf(int slotIndex) {
        return slotIndex >= 0 && slotIndex < MAX_SLOTS ? fills[slotIndex] : 0;
    }

    /** Vom Einsprung gerufen, kurz bevor das Stueck im Platz gezeichnet wird: das ganze Feld gleichmaessig gefuellt, ohne Rand */
    public static void onSlot(GuiGraphicsExtractor graphics, Slot slot) {
        if (count == 0 || slot.container instanceof Inventory) return;
        int fill = colourOf(slot.index);
        if (fill != 0) graphics.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, fill);
    }
}
