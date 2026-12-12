package com.shokiteufel.shokimod.render.hud;

import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.handler.FireVeil;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The time box of the Fire Veil: the timer shows it even without the overlay, the overlay keeps its way via "Ability countdown" */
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
                "\"Ability countdown\" is on by default: without the overlay this must not produce a box");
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
            assertFalse(FireVeilHud.shownAt(now, false), "no box without a cast");
            FireVeil.recordCast(now);
            assertTrue(FireVeilHud.shownAt(now + 1_000L, false), "in the middle of the spell");
            assertTrue(FireVeilHud.shownAt(now + 6_000L, false), "READY after the end");
            assertFalse(FireVeilHud.shownAt(now + 8_000L, false), "gone after that");
            assertTrue(FireVeilHud.shownAt(now + 8_000L, true), "always there in the HUD editor, otherwise it could never be placed");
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
