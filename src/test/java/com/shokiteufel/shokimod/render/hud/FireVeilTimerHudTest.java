package com.shokiteufel.shokimod.render.hud;

import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.handler.FireVeil;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Der Zeitkasten des Fire Veil: der Timer zeigt ihn auch ohne das Overlay, das Overlay behält seinen Weg über "Ability countdown" */
class FireVeilTimerHudTest {

    @Test
    void theTimerAloneShowsTheBox() {
        assertTrue(FireVeilHud.timerOn(true, false, false));
        assertTrue(FireVeilHud.timerOn(true, false, true));
    }

    @Test
    void theOverlayNeedsItsOwnCountdownSwitch() {
        assertTrue(FireVeilHud.timerOn(false, true, true));
        assertFalse(FireVeilHud.timerOn(false, true, false));
    }

    @Test
    void theOldCountdownSwitchAloneShowsNothing() {
        assertFalse(FireVeilHud.timerOn(false, false, true),
                "\"Ability countdown\" steht von Haus aus an: ohne Overlay darf das keinen Kasten erzeugen");
        assertFalse(FireVeilHud.timerOn(false, false, false));
    }

    @Test
    void afterACastTheTimerBoxCountsWithoutAnyOverlay() {
        ModConfig saved = ModConfig.INSTANCE;
        try {
            ModConfig.INSTANCE = new ModConfig();
            ModConfig.INSTANCE.iq.fireVeilTimer = true;
            FireVeil.reset();
            long now = 1_000_000L;
            assertFalse(FireVeilHud.shownAt(now, false), "ohne Wurf kein Kasten");
            FireVeil.recordCast(now);
            assertTrue(FireVeilHud.shownAt(now + 1_000L, false), "mitten im Zauber");
            assertTrue(FireVeilHud.shownAt(now + 6_000L, false), "READY nach dem Ende");
            assertFalse(FireVeilHud.shownAt(now + 8_000L, false), "danach weg");
            assertTrue(FireVeilHud.shownAt(now + 8_000L, true), "im HUD-Editor immer da, sonst liesse er sich nie setzen");
        } finally {
            FireVeil.reset();
            ModConfig.INSTANCE = saved;
        }
    }

    @Test
    void withEverythingOffNoBoxEvenAfterACast() {
        ModConfig saved = ModConfig.INSTANCE;
        try {
            ModConfig.INSTANCE = new ModConfig();
            FireVeil.reset();
            FireVeil.recordCast(5_000L);
            assertFalse(FireVeilHud.shownAt(6_000L, false));
        } finally {
            FireVeil.reset();
            ModConfig.INSTANCE = saved;
        }
    }
}
