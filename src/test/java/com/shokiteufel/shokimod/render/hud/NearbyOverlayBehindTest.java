package com.shokiteufel.shokimod.render.hud;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Welches Fenster bricht den gewöhnlichen Zeichenweg ab (Skysofts Lager-Übersicht)? Bei ihm liegen die Kästen hinter der Übersicht und nehmen keine Klicks. Das Merken ist rein - hier mit
 * gewöhnlichen Objekten statt Fenstern geprüft.
 */
class NearbyOverlayBehindTest {

    @BeforeEach
    @AfterEach
    void clean() {
        NearbyOverlay.forgetOverlay();
    }

    @Test
    void withoutANoteNoWindowIsBehind() {
        assertFalse(NearbyOverlay.behindOverlay(new Object()));
        assertFalse(NearbyOverlay.behindOverlay(null));
    }

    @Test
    void aRememberedWindowIsBehindAndNoOtherOne() {
        Object storage = new Object();
        NearbyOverlay.rememberOverlay(storage);
        assertTrue(NearbyOverlay.behindOverlay(storage));
        assertFalse(NearbyOverlay.behindOverlay(new Object()), "ein anderes Fenster, etwa eine Kiste danach, ist nicht gemeint");
        assertFalse(NearbyOverlay.behindOverlay(null));
    }

    @Test
    void rememberingTheSameWindowAgainChangesNothing() {
        Object storage = new Object();
        NearbyOverlay.rememberOverlay(storage);
        NearbyOverlay.rememberOverlay(storage);
        assertTrue(NearbyOverlay.behindOverlay(storage));
    }

    @Test
    void aNewWindowReplacesTheOldOne() {
        Object first = new Object();
        Object second = new Object();
        NearbyOverlay.rememberOverlay(first);
        NearbyOverlay.rememberOverlay(second);
        assertFalse(NearbyOverlay.behindOverlay(first), "ein Fenster zur Zeit");
        assertTrue(NearbyOverlay.behindOverlay(second));
    }

    @Test
    void forgettingEndsIt() {
        Object storage = new Object();
        NearbyOverlay.rememberOverlay(storage);
        NearbyOverlay.forgetOverlay();
        assertFalse(NearbyOverlay.behindOverlay(storage), "der gewoehnliche Weg lief wieder: die Kaesten liegen wie sonst");
    }

    @Test
    void nothingIsRememberedForNull() {
        NearbyOverlay.rememberOverlay(null);
        assertFalse(NearbyOverlay.behindOverlay(null));
    }
}
