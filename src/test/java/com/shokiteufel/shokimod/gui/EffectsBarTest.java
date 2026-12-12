package com.shokiteufel.shokimod.gui;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The button bar at the bottom of the Effects window: widths that never overlap, and the label of "Show panel" */
class EffectsBarTest {

    private static int used(int[] widths, boolean narrow) {
        int sum = 0;
        for (int w : widths) sum += w;
        return sum + 4 * EffectsBar.gap(narrow);
    }

    @Test
    void theWideListKeepsTheWishedWidthsAndEverythingFits() {
        // 456 = name column 156 + rest 300: the width of the list in the wide window
        int[] w = EffectsBar.widths(456, false);
        assertArrayEquals(new int[] {110, 90, 80, 70, 80}, w);
        assertTrue(used(w, false) <= 456, "a gap remains between Sound and Done");
    }

    @Test
    void aNarrowListShrinksOpenFirstThenEnabledThenSoundAndStillFits() {
        int[] w = EffectsBar.widths(320, true);
        assertTrue(used(w, true) <= 320, "even the narrowest list (320) has room for all five: " + used(w, true));
        assertTrue(w[EffectsBar.OPEN] < 92, "Open /effects gives way first");
        assertEquals(62, w[EffectsBar.PANEL], "Show panel keeps its width as long as the others can still give way");
    }

    @Test
    void noButtonGetsNarrowerThanItsMinimum() {
        int[] w = EffectsBar.widths(10, true);
        assertArrayEquals(new int[] {78, 62, 50, 40, 44}, w, "with hopelessly little room the minimum sizes stay");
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
