package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.data.ModConfig;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Die Taste fuer den HUD-Editor (HUD > Editor key, 29.11.2026): von Haus aus keine Taste, einmal je Druck, nur ohne offenes Fenster, und keine Funktion der 26.3-Umstellung */
class HudEditorKeyTest {

    @AfterEach
    void reset() {
        ModConfig.INSTANCE = new ModConfig();
    }

    // ------------------------------------------------------------------ einmal je Druck

    @Test
    void theEditorOpensOnlyWhenTheKeyGoesDown() {
        assertTrue(HudEditorKey.pressed(true, false), "gerade gedrueckt");
        assertFalse(HudEditorKey.pressed(true, true), "gehalten: kein zweites Oeffnen");
        assertFalse(HudEditorKey.pressed(false, true), "losgelassen");
        assertFalse(HudEditorKey.pressed(false, false), "nichts gedrueckt");
    }

    // ------------------------------------------------------------------ wann sie gilt

    @Test
    void itWorksWithNoWindowInTheInventoryAndInChestWindowsLikeSkyHanni() {
        assertTrue(HudEditorKey.mayOpen(true, HudEditorKey.Where.NO_SCREEN));
        assertTrue(HudEditorKey.mayOpen(true, HudEditorKey.Where.INVENTORY), "im eigenen Inventar");
        assertTrue(HudEditorKey.mayOpen(true, HudEditorKey.Where.CONTAINER), "in den Menues von Hypixel (Basar, Sack, Hunting Box ...)");
    }

    @Test
    void itDoesNothingInOtherWindows() {
        assertFalse(HudEditorKey.mayOpen(true, HudEditorKey.Where.OTHER), "Chat, Schild, Menue, Fenster mit einem Eingabefeld und der Editor selbst");
    }

    @Test
    void itDoesNothingWithoutAPlayer() {
        for (HudEditorKey.Where where : HudEditorKey.Where.values()) {
            assertFalse(HudEditorKey.mayOpen(false, where), "kein Spieler: Titelbild oder Laden - " + where);
        }
    }

    @Test
    void theWhereOfNoWindowIsNoScreen() {
        assertEquals(HudEditorKey.Where.NO_SCREEN, HudEditorKey.whereOf(null));
    }

    @Test
    void aSecondPressWithinHalfASecondIsTooSoon() {
        assertTrue(HudEditorKey.tooSoon(1_000L, 700L), "300 ms nach dem Oeffnen");
        assertTrue(HudEditorKey.tooSoon(1_199L, 700L), "499 ms");
        assertFalse(HudEditorKey.tooSoon(1_200L, 700L), "genau eine halbe Sekunde: wieder erlaubt");
        assertFalse(HudEditorKey.tooSoon(5_000L, 700L));
        assertFalse(HudEditorKey.tooSoon(1_000L, 0L), "noch nie geoeffnet");
        assertEquals(500L, HudEditorKey.DEBOUNCE_MILLIS);
    }

    @Test
    void enterIsTheOneKeyThatIsNotAllowed() {
        assertEquals(257, HudEditorKey.KEY_ENTER, "GLFW_KEY_ENTER, wie bei SkyHanni");
    }

    // ------------------------------------------------------------------ Einstellung

    @Test
    void thereIsNoKeyFromTheStartSoTheFunctionIsOff() {
        ModConfig c = new ModConfig();
        assertEquals(-1, c.hud.editorKey);
        assertFalse(c.hud.hasEditorKey());
        ModConfig.INSTANCE = c;
        assertFalse(FeatureGate.hudEditorKey(), "ohne Taste fragt der Tick nach nichts");
    }

    @Test
    void anyRealKeyTurnsItOn() {
        ModConfig c = new ModConfig();
        c.hud.editorKey = 72;
        ModConfig.INSTANCE = c;
        assertTrue(c.hud.hasEditorKey());
        assertTrue(FeatureGate.hudEditorKey());
    }

    @Test
    void valuesBelowThirtyTwoAreNoKeys() {
        ModConfig c = new ModConfig();
        for (int value : new int[] {-1, 0, 1, 31}) {
            c.hud.editorKey = value;
            assertFalse(c.hud.hasEditorKey(), "Wert " + value);
        }
        c.hud.editorKey = 32;
        assertTrue(c.hud.hasEditorKey());
    }

    // ------------------------------------------------------------------ keine 26.3-Funktion

    @Test
    void theSwitchOf263DoesNotTouchIt() {
        ModConfig c = new ModConfig();
        c.hud.editorKey = 72;
        c.update263.enabled = false;
        ModConfig.INSTANCE = c;
        assertTrue(FeatureGate.hudEditorKey(), "mit dem 26.3-Schalter aus bleibt die Taste an");
        c.update263.enabled = true;
        assertTrue(FeatureGate.hudEditorKey());
    }
}
