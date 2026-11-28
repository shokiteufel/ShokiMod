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
    void itWorksOnlyWithAPlayerAndNoWindowOpen() {
        assertTrue(HudEditorKey.mayOpen(true, false));
        assertFalse(HudEditorKey.mayOpen(true, true), "ein offenes Fenster (Chat, Inventar, Menue): nichts tun");
        assertFalse(HudEditorKey.mayOpen(false, false), "kein Spieler: Titelbild oder Laden");
        assertFalse(HudEditorKey.mayOpen(false, true));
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
