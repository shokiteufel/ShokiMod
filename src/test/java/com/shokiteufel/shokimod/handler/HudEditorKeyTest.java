package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.data.ModConfig;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The key for the HUD editor (HUD > Editor key, 29.11.2026): no key by default, once per press, only without an open window, and not a feature of the 26.3 transition */
class HudEditorKeyTest {

    @AfterEach
    void reset() {
        ModConfig.INSTANCE = new ModConfig();
    }

    // ------------------------------------------------------------------ once per press

    @Test
    void theEditorOpensOnlyWhenTheKeyGoesDown() {
        assertTrue(HudEditorKey.pressed(true, false), "just pressed");
        assertFalse(HudEditorKey.pressed(true, true), "held: no second opening");
        assertFalse(HudEditorKey.pressed(false, true), "losgelassen");
        assertFalse(HudEditorKey.pressed(false, false), "nothing pressed");
    }

    // ------------------------------------------------------------------ when it applies

    @Test
    void itWorksWithNoWindowInTheInventoryAndInChestWindowsLikeSkyHanni() {
        assertTrue(HudEditorKey.mayOpen(true, HudEditorKey.Where.NO_SCREEN));
        assertTrue(HudEditorKey.mayOpen(true, HudEditorKey.Where.INVENTORY), "in the own inventory");
        assertTrue(HudEditorKey.mayOpen(true, HudEditorKey.Where.CONTAINER), "in Hypixel's menus (Bazaar, sack, Hunting Box ...)");
    }

    @Test
    void itDoesNothingInOtherWindows() {
        assertFalse(HudEditorKey.mayOpen(true, HudEditorKey.Where.OTHER), "chat, sign, menu, windows with an input field and the editor itself");
    }

    @Test
    void itDoesNothingWithoutAPlayer() {
        for (HudEditorKey.Where where : HudEditorKey.Where.values()) {
            assertFalse(HudEditorKey.mayOpen(false, where), "no player: title screen or loading - " + where);
        }
    }

    @Test
    void theWhereOfNoWindowIsNoScreen() {
        assertEquals(HudEditorKey.Where.NO_SCREEN, HudEditorKey.whereOf(null));
    }

    @Test
    void aSecondPressWithinHalfASecondIsTooSoon() {
        assertTrue(HudEditorKey.tooSoon(1_000L, 700L), "300 ms after opening");
        assertTrue(HudEditorKey.tooSoon(1_199L, 700L), "499 ms");
        assertFalse(HudEditorKey.tooSoon(1_200L, 700L), "exactly half a second: allowed again");
        assertFalse(HudEditorKey.tooSoon(5_000L, 700L));
        assertFalse(HudEditorKey.tooSoon(1_000L, 0L), "never opened yet");
        assertEquals(500L, HudEditorKey.DEBOUNCE_MILLIS);
    }

    @Test
    void enterIsTheOneKeyThatIsNotAllowed() {
        assertEquals(257, HudEditorKey.KEY_ENTER, "GLFW_KEY_ENTER, as in SkyHanni");
    }

    // ------------------------------------------------------------------ setting

    @Test
    void thereIsNoKeyFromTheStartSoTheFunctionIsOff() {
        ModConfig c = new ModConfig();
        assertEquals(-1, c.hud.editorKey);
        assertFalse(c.hud.hasEditorKey());
        ModConfig.INSTANCE = c;
        assertFalse(FeatureGate.hudEditorKey(), "without a key the tick asks for nothing");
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
            assertFalse(c.hud.hasEditorKey(), "value " + value);
        }
        c.hud.editorKey = 32;
        assertTrue(c.hud.hasEditorKey());
    }

    // ------------------------------------------------------------------ not a 26.3 feature

    @Test
    void theSwitchOf263DoesNotTouchIt() {
        ModConfig c = new ModConfig();
        c.hud.editorKey = 72;
        c.update263.enabled = false;
        ModConfig.INSTANCE = c;
        assertTrue(FeatureGate.hudEditorKey(), "with the 26.3 switch off the key stays active");
        c.update263.enabled = true;
        assertTrue(FeatureGate.hudEditorKey());
    }
}
