package com.shokiteufel.shokimod.gui;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.navigation.FocusNavigationEvent;
import net.minecraft.client.gui.navigation.ScreenDirection;
import net.minecraft.network.chat.Component;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * Die Reiter-Knöpfe über dem Chat dürfen den Fokus nie über die Tasten bekommen (Meldung des Users 11.12.: Pfeil hoch holt die alte Nachricht, aber sie lässt sich nicht mehr bearbeiten).
 *
 * <p>Ohne laufendes Spiel lässt sich ein Knopf nicht bauen (der Bau liest die Schrift des Spiels). Hier wird er deshalb ohne Konstruktor angelegt; für die Frage "führt eine Taste auf
 * ihn" reichen {@code active} und {@code visible}. Als Gegenprobe dient ein gewöhnliches Bauteil: Es liefert den Pfad - so hätte sich der Knopf ohne die Überschreibung verhalten.
 */
class ChatTabButtonFokusTest {

    /** Ein gewöhnliches Bauteil, wie es ChatTabButton ohne die Überschreibung wäre */
    private static final class PlainWidget extends AbstractWidget {
        PlainWidget() {
            super(0, 0, 10, 10, Component.empty());
        }

        @Override
        protected void extractWidgetRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput output) {
        }
    }

    private static <T extends AbstractWidget> T bare(Class<T> type) throws Exception {
        Field theUnsafe = Class.forName("sun.misc.Unsafe").getDeclaredField("theUnsafe");
        theUnsafe.setAccessible(true);
        Object unsafe = theUnsafe.get(null);
        Object widget = unsafe.getClass().getMethod("allocateInstance", Class.class).invoke(unsafe, type);
        T w = type.cast(widget);
        w.active = true;
        w.visible = true;
        return w;
    }

    @Test
    void anOrdinaryWidgetTakesTheFocusFromAnArrowKey() throws Exception {
        PlainWidget plain = bare(PlainWidget.class);
        assertNotNull(plain.nextFocusPath(new FocusNavigationEvent.ArrowNavigation(ScreenDirection.UP)),
                "ohne die Überschreibung führt Pfeil hoch auf das Bauteil - das war der Fehler");
    }

    @Test
    void noArrowKeyLeadsToATabButton() throws Exception {
        ChatTabButton button = bare(ChatTabButton.class);
        for (ScreenDirection direction : ScreenDirection.values()) {
            assertNull(button.nextFocusPath(new FocusNavigationEvent.ArrowNavigation(direction)), "Pfeil " + direction + " darf den Fokus nicht auf den Knopf setzen");
        }
    }

    @Test
    void theTabKeyDoesNotLeadToATabButtonEither() throws Exception {
        ChatTabButton button = bare(ChatTabButton.class);
        assertNull(button.nextFocusPath(new FocusNavigationEvent.TabNavigation(true)));
        assertNull(button.nextFocusPath(new FocusNavigationEvent.TabNavigation(false)));
    }
}
