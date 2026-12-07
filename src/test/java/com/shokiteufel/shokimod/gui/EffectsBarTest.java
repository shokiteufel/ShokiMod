package com.shokiteufel.shokimod.gui;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Die Knopfleiste unten im Effects-Fenster: Breiten, die nie ueberlappen, und die Beschriftung von "Show panel" */
class EffectsBarTest {

    private static int used(int[] widths, boolean narrow) {
        int sum = 0;
        for (int w : widths) sum += w;
        return sum + 4 * EffectsBar.gap(narrow);
    }

    @Test
    void theWideListKeepsTheWishedWidthsAndEverythingFits() {
        // 456 = Namensspalte 156 + Rest 300: die Breite der Liste im breiten Fenster
        int[] w = EffectsBar.widths(456, false);
        assertArrayEquals(new int[] {110, 90, 80, 70, 80}, w);
        assertTrue(used(w, false) <= 456, "zwischen Sound und Done bleibt eine Luecke");
    }

    @Test
    void aNarrowListShrinksOpenFirstThenEnabledThenSoundAndStillFits() {
        int[] w = EffectsBar.widths(320, true);
        assertTrue(used(w, true) <= 320, "auch die schmalste Liste (320) hat Platz fuer alle fuenf: " + used(w, true));
        assertTrue(w[EffectsBar.OPEN] < 92, "Open /effects gibt zuerst nach");
        assertEquals(62, w[EffectsBar.PANEL], "Show panel behaelt seine Breite, solange die anderen noch nachgeben koennen");
    }

    @Test
    void noButtonGetsNarrowerThanItsMinimum() {
        int[] w = EffectsBar.widths(10, true);
        assertArrayEquals(new int[] {78, 62, 50, 40, 44}, w, "bei hoffnungslos wenig Platz bleiben die Mindestmasse");
    }

    @Test
    void moreRoomThanNeededChangesNothing() {
        assertArrayEquals(EffectsBar.widths(456, false), EffectsBar.widths(900, false));
        assertArrayEquals(new int[] {92, 76, 62, 52, 56}, EffectsBar.widths(900, true));
    }

    @Test
    void theWidthsNeverOverlapForAnyListWidthFromTheNarrowestUp() {
        for (int avail = 300; avail <= 600; avail += 7) {
            for (boolean narrow : new boolean[] {true, false}) {
                int[] w = EffectsBar.widths(avail, narrow);
                if (avail >= 290) assertTrue(used(w, narrow) <= Math.max(avail, used(EffectsBar.widths(10, narrow), narrow)), "avail " + avail + " narrow " + narrow);
                for (int width : w) assertTrue(width > 0);
            }
        }
    }

    @Test
    void theLabelUsesTheLongNameWhenItFitsAndTheCheckmarkSaysOnOrOff() {
        assertEquals("Show panel ☑", EffectsBar.panelLabel(80, true));
        assertEquals("Show panel ☐", EffectsBar.panelLabel(72, false));
        assertEquals("Panel ☑", EffectsBar.panelLabel(62, true));
        assertEquals("Panel ☐", EffectsBar.panelLabel(50, false));
    }
}
