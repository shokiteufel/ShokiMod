package com.shokiteufel.shokimod.handler;

import com.mojang.blaze3d.platform.InputConstants;

/**
 * Welche Maustasten gerade unten sind - fuer Shortcuts, die auf einer Maustaste liegen (seit 2.9.4).
 *
 * <p>Wunsch eines Nutzers (Discord): "bei den Shortcuts von Shoki kann ich meine Maus nicht als Key belegen". Das Spiel merkt sich nur links, Mitte und rechts
 * ({@code MouseHandler.isLeftPressed} ...) und fragt die Seitentasten nirgends ab; eine Abfrage wie {@code InputConstants.isKeyDown} gibt es fuer die Maus nicht. Darum
 * ruft {@code MouseButtonStateMixin} bei jedem Druck und jedem Loslassen {@link #onButton} - hier steht je Taste ein Bit, und {@link ShortcutHandler#isDown} fragt es ab.
 *
 * <p>Die Tasten zaehlt das Spiel auf 26.3 nach SDL (1 = links ... 8); die Grenzen kommen aus den Konstanten des Spiels, nicht aus dem Kopf (siehe {@link MouseButtons}).
 * Alles laeuft im Haupt-Thread des Spiels: Das Mixin und die Abfrage der Shortcuts.
 */
public final class MouseButtonState {

    /** Je Taste ein Bit (Taste 1 = Bit 1 ...): die Tasten, die gerade unten sind */
    private static int down = 0;

    private MouseButtonState() {
    }

    /** Ist das eine Maustaste, die das Spiel kennt (links bis Taste 8)? */
    static boolean isKnown(int button) {
        return button >= InputConstants.MOUSE_BUTTON_LEFT && button <= InputConstants.MOUSE_BUTTON_8;
    }

    /** Vom Mixin gerufen: eine Taste wurde gedrueckt oder losgelassen. Das Wiederholen ({@code REPEAT}) und jede unbekannte Taste aendern nichts. */
    public static void onButton(int button, int action) {
        if (!isKnown(button)) return;
        if (action == InputConstants.PRESS) down |= 1 << button;
        else if (action == InputConstants.RELEASE) down &= ~(1 << button);
    }

    /** Ist die Taste jetzt unten? Eine unbekannte Taste ist nie unten. */
    public static boolean isDown(int button) {
        return isKnown(button) && (down & (1 << button)) != 0;
    }

    /** Alles vergessen: Verliert das Fenster den Fokus, kommt das Loslassen dort nicht an - sonst bliebe eine Taste "unten" */
    public static void clear() {
        down = 0;
    }
}
