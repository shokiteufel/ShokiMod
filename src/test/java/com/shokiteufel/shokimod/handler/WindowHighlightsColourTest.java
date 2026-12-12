package com.shokiteufel.shokimod.handler;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The free colours of the highlights (Inventory > Auction house): besides green and gold, a slot can also carry a colour from the colour picker. The fixed colours
 * and their counter stay as they were ({@link WindowHighlightsTest}), and a helper never deletes the colours of the others with {@code clear()}.
 */
class WindowHighlightsColourTest {

    @BeforeEach
    @AfterEach
    void leer() {
        WindowHighlights.clear();
        WindowHighlights.clearColours();
    }

    @Test
    void aSlotKeepsItsFreeColour() {
        WindowHighlights.markColour(12, 0xFF112233);
        WindowHighlights.markColour(13, 0x80ABCDEF);
        assertEquals(0xFF112233, WindowHighlights.colourOf(12));
        assertEquals(0x80ABCDEF, WindowHighlights.colourOf(13));
        assertEquals(0, WindowHighlights.colourOf(14));
        assertEquals(2, WindowHighlights.colourCount());
    }

    @Test
    void markingTwiceDoesNotCountTwiceAndTheLastColourWins() {
        WindowHighlights.markColour(5, 0xFF000001);
        WindowHighlights.markColour(5, 0xFF000002);
        assertEquals(1, WindowHighlights.colourCount());
        assertEquals(0xFF000002, WindowHighlights.colourOf(5));
    }

    @Test
    void clearingTheColoursRemovesThemAndOnlyThem() {
        WindowHighlights.mark(1, WindowHighlights.GREEN);
        WindowHighlights.markColour(2, 0xFF00FF00);
        WindowHighlights.clearColours();
        assertEquals(0, WindowHighlights.colourCount());
        assertEquals(0, WindowHighlights.colourOf(2));
        assertEquals(1, WindowHighlights.count(), "the fixed colours stay");
        assertEquals(WindowHighlights.GREEN, WindowHighlights.kindOf(1));
    }

    @Test
    void clearingTheFixedKindsKeepsTheFreeColours() {
        WindowHighlights.mark(1, WindowHighlights.GOLD);
        WindowHighlights.markColour(2, 0xFFFFAA00);
        // This is how the Bazaar clears in every tick in which it sees no Bazaar window: the auction house colours must not disappear in the process
        WindowHighlights.clear();
        assertEquals(0, WindowHighlights.count());
        assertEquals(0, WindowHighlights.kindOf(1));
        assertEquals(1, WindowHighlights.colourCount());
        assertEquals(0xFFFFAA00, WindowHighlights.colourOf(2));
    }

    @Test
    void theFixedKindsDoNotCountTheFreeColours() {
        WindowHighlights.markColour(7, 0xFF123456);
        assertEquals(0, WindowHighlights.count(), "the Bazaar asks count(): a free colour does not count there");
        assertEquals(0, WindowHighlights.kindOf(7));
        WindowHighlights.mark(7, WindowHighlights.GREEN);
        assertEquals(1, WindowHighlights.count());
        assertEquals(0xFF123456, WindowHighlights.colourOf(7), "both on one slot: both stay stored");
    }

    @Test
    void impossibleSlotsAndColoursWithoutOpacityAreIgnored() {
        WindowHighlights.markColour(-1, 0xFFFFFFFF);
        WindowHighlights.markColour(500, 0xFFFFFFFF);
        WindowHighlights.markColour(3, 0x00FF0000);
        WindowHighlights.markColour(3, 0);
        assertEquals(0, WindowHighlights.colourCount());
        assertEquals(0, WindowHighlights.colourOf(-1));
        assertEquals(0, WindowHighlights.colourOf(500));
        assertEquals(0, WindowHighlights.colourOf(3));
    }

    @Test
    void aFreeColourFillsTheSlotEvenlyAndOpaqueLikeGreenAndGold() {
        // Since 2.7.14 (request of the user: the auction house should look like the Bazaar): no one-third opacity, no border - the colour itself, fully opaque
        assertEquals(0xFF55FF55, WindowHighlights.fillOfColour(0xFF55FF55));
        assertEquals(0xFFFFAA00, WindowHighlights.fillOfColour(0xFFFFAA00));
        assertEquals(0xFF, WindowHighlights.fillOfColour(0xFFFF5555) >>> 24, "opaque, not translucent");
        // The same colours as the fixed ones: Sold (55FF55) = green, Underbid (FFAA00) = gold
        assertEquals(WindowHighlights.fillOfKind(WindowHighlights.GREEN), WindowHighlights.fillOfColour(0xFF000000 | 0x55FF55));
        assertEquals(WindowHighlights.fillOfKind(WindowHighlights.GOLD), WindowHighlights.fillOfColour(0xFF000000 | 0xFFAA00));
    }

    @Test
    void aChosenTranslucentColourIsKeptAsChosen() {
        assertEquals(0x80112233, WindowHighlights.fillOfColour(0x80112233));
    }

    @Test
    void theOldConstantsAreUnchanged() {
        assertEquals(1, WindowHighlights.GREEN);
        assertEquals(2, WindowHighlights.GOLD);
    }
}
