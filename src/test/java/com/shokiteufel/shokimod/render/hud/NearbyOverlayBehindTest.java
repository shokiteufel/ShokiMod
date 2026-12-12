package com.shokiteufel.shokimod.render.hud;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Which window cancels the usual drawing path (Skysoft's storage overview)? With it the boxes lie behind the overview and take no clicks. The remembering is pure - checked here with
 * ordinary objects instead of windows.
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
        assertFalse(NearbyOverlay.behindOverlay(new Object()), "another window, such as a chest afterwards, is not meant");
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
        assertFalse(NearbyOverlay.behindOverlay(first), "one window at a time");
        assertTrue(NearbyOverlay.behindOverlay(second));
    }

    @Test
    void forgettingEndsIt() {
        Object storage = new Object();
        NearbyOverlay.rememberOverlay(storage);
        NearbyOverlay.forgetOverlay();
        assertFalse(NearbyOverlay.behindOverlay(storage), "the usual path ran again: the boxes lie as usual");
    }

    @Test
    void nothingIsRememberedForNull() {
        NearbyOverlay.rememberOverlay(null);
        assertFalse(NearbyOverlay.behindOverlay(null));
    }
}
