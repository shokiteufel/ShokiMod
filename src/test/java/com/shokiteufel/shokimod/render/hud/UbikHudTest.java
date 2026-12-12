package com.shokiteufel.shokimod.render.hud;

import com.shokiteufel.shokimod.handler.UbikReminder.Phase;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The box for Ubik's Cube: always with remaining time or only when the cube is playable */
class UbikHudTest {

    private static final long NOW = 1_800_000_000_000L;
    private static final long MIN = 60_000L;
    private static final long HOUR = 60 * MIN;

    private static String valueOf(HudPanel panel) {
        panel.contentWidth(String::length);
        return panel.shownValue(0);
    }

    @Test
    void alwaysShowsInEveryPhase() {
        for (Phase phase : Phase.values()) {
            assertTrue(UbikHud.shownAt(false, phase, false), "\"always\": " + phase);
        }
    }

    @Test
    void onlyWhenReadyShowsOnlyInTheReadyPhase() {
        assertFalse(UbikHud.shownAt(true, Phase.UNKNOWN, false));
        assertFalse(UbikHud.shownAt(true, Phase.WAITING, false));
        assertTrue(UbikHud.shownAt(true, Phase.READY, false));
    }

    @Test
    void theHudEditorAlwaysShowsItSoItCanBePlaced() {
        for (Phase phase : Phase.values()) {
            assertTrue(UbikHud.shownAt(true, phase, true), "also with \"only when ready\": " + phase);
        }
    }

    @Test
    void waitingShowsTheTimeLeft() {
        HudPanel panel = UbikHud.build(NOW, NOW + HOUR + 23 * MIN + 45_000L, false);
        assertEquals(1, panel.rowCount());
        assertEquals("1h 23m 45s", valueOf(panel));
    }

    @Test
    void readyShowsReady() {
        assertEquals("READY", valueOf(UbikHud.build(NOW, NOW - 5 * MIN, false)));
        assertEquals("READY", valueOf(UbikHud.build(NOW, NOW, false)), "exactly on time");
    }

    @Test
    void unknownSaysSoOutsideTheEditorAndShowsAnExampleInside() {
        assertEquals("unknown", valueOf(UbikHud.build(NOW, 0L, false)));
        assertEquals("1h 23m 45s", valueOf(UbikHud.build(NOW, 0L, true)), "an example so that the box can be placed");
    }

    @Test
    void theEditorShowsTheRealStateWhenOneIsKnown() {
        assertEquals("READY", valueOf(UbikHud.build(NOW, NOW - MIN, true)));
    }

    @Test
    void theNumberTurnsRedInTheLastMinute() {
        assertEquals(HudColours.WHITE, UbikHud.colourFor(90 * MIN));
        assertEquals(HudColours.YELLOW, UbikHud.colourFor(30 * MIN));
        assertEquals(HudColours.GOLD, UbikHud.colourFor(5 * MIN));
        assertEquals(HudColours.RED, UbikHud.colourFor(59_000L));
    }

    @Test
    void theBoxIsAPanelOfItsOwnWithItsOwnPlace() {
        assertEquals("Ubik's Cube", SafariHud.Panel.UBIK.settingsSearch());
        assertFalse(SafariHud.Panel.UBIK.from263(), "a function of its own, not of the 26.3 transition");
        assertTrue(SafariHud.Panel.UBIK.editable());
    }
}
