package com.shokiteufel.shokimod.handler;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** The highlights behind individual slots (Purchase helper, Order helper). */
class WindowHighlightsTest {

    @BeforeEach
    @AfterEach
    void leer() {
        WindowHighlights.clear();
    }

    @Test
    void aMarkedSlotKeepsItsKind() {
        WindowHighlights.mark(12, WindowHighlights.GREEN);
        WindowHighlights.mark(13, WindowHighlights.GOLD);
        assertEquals(WindowHighlights.GREEN, WindowHighlights.kindOf(12));
        assertEquals(WindowHighlights.GOLD, WindowHighlights.kindOf(13));
        assertEquals(0, WindowHighlights.kindOf(14));
        assertEquals(2, WindowHighlights.count());
    }

    @Test
    void markingTwiceDoesNotCountTwice() {
        WindowHighlights.mark(5, WindowHighlights.GREEN);
        WindowHighlights.mark(5, WindowHighlights.GOLD);
        assertEquals(1, WindowHighlights.count());
        assertEquals(WindowHighlights.GOLD, WindowHighlights.kindOf(5), "the last colour applies");
    }

    @Test
    void clearingRemovesEverything() {
        WindowHighlights.mark(1, WindowHighlights.GREEN);
        WindowHighlights.mark(2, WindowHighlights.GOLD);
        WindowHighlights.clear();
        assertEquals(0, WindowHighlights.count());
        assertEquals(0, WindowHighlights.kindOf(1));
        assertEquals(0, WindowHighlights.kindOf(2));
    }

    // ---- since 2.6.10: filled evenly and opaquely (report of the user 28.11.: the glow is not liked)

    @Test
    void theFixedColoursFillTheSlotEvenlyAndOpaque() {
        int green = WindowHighlights.fillOfKind(WindowHighlights.GREEN);
        int gold = WindowHighlights.fillOfKind(WindowHighlights.GOLD);
        assertEquals(0xFF, green >>> 24, "opaque, not translucent");
        assertEquals(0xFF, gold >>> 24, "opaque, not translucent");
        // The colours of SkyHanni: LorenzColor.GREEN (85, 255, 85) and GOLD (255, 170, 0)
        assertEquals(0x55FF55, green & 0xFFFFFF);
        assertEquals(0xFFAA00, gold & 0xFFFFFF);
        assertEquals(0, WindowHighlights.fillOfKind(0));
        assertEquals(0, WindowHighlights.fillOfKind(7));
    }

    @Test
    void theFreeColoursOfTheAuctionHouseFillTheSlotJustAsEvenlyAndOpaque() {
        // Since 2.7.14 also the free colours (auctions): the same even, opaque fill without a border as the fixed ones
        assertEquals(0xFF, WindowHighlights.fillOfColour(0xFF55FF55) >>> 24);
        assertEquals(WindowHighlights.fillOfKind(WindowHighlights.GREEN), WindowHighlights.fillOfColour(0xFF55FF55));
    }

    // ---- symbols (Order icons)

    @Test
    void aMarkedSlotKeepsItsIcon() {
        WindowHighlights.markIcon(12, WindowHighlights.ICON_PART);
        WindowHighlights.markIcon(13, WindowHighlights.ICON_FULL);
        WindowHighlights.markIcon(14, WindowHighlights.ICON_EXPIRING);
        WindowHighlights.markIcon(15, WindowHighlights.ICON_EXPIRED);
        assertEquals(WindowHighlights.ICON_PART, WindowHighlights.iconOf(12));
        assertEquals(WindowHighlights.ICON_FULL, WindowHighlights.iconOf(13));
        assertEquals(WindowHighlights.ICON_EXPIRING, WindowHighlights.iconOf(14));
        assertEquals(WindowHighlights.ICON_EXPIRED, WindowHighlights.iconOf(15));
        assertEquals(0, WindowHighlights.iconOf(16));
        assertEquals(4, WindowHighlights.iconCount());
    }

    @Test
    void anIconDoesNotCountAsAColourAndTheOtherWayRound() {
        WindowHighlights.markIcon(3, WindowHighlights.ICON_FULL);
        assertEquals(0, WindowHighlights.count(), "a symbol is not a colour");
        assertEquals(0, WindowHighlights.kindOf(3));
        WindowHighlights.mark(4, WindowHighlights.GREEN);
        assertEquals(0, WindowHighlights.iconOf(4), "a colour is not a symbol");
        // Both on one slot works: the field is filled, the symbol is at the top left
        WindowHighlights.mark(3, WindowHighlights.GOLD);
        assertEquals(WindowHighlights.GOLD, WindowHighlights.kindOf(3));
        assertEquals(WindowHighlights.ICON_FULL, WindowHighlights.iconOf(3));
    }

    @Test
    void markingAnIconTwiceDoesNotCountTwice() {
        WindowHighlights.markIcon(5, WindowHighlights.ICON_PART);
        WindowHighlights.markIcon(5, WindowHighlights.ICON_EXPIRED);
        assertEquals(1, WindowHighlights.iconCount());
        assertEquals(WindowHighlights.ICON_EXPIRED, WindowHighlights.iconOf(5), "the last symbol applies");
    }

    @Test
    void clearingRemovesTheIconsToo() {
        WindowHighlights.markIcon(1, WindowHighlights.ICON_FULL);
        WindowHighlights.mark(2, WindowHighlights.GREEN);
        WindowHighlights.clear();
        assertEquals(0, WindowHighlights.iconCount());
        assertEquals(0, WindowHighlights.iconOf(1));
        assertEquals(0, WindowHighlights.count());
        // Deleting only the symbols works too, and the colours stay
        WindowHighlights.markIcon(1, WindowHighlights.ICON_FULL);
        WindowHighlights.mark(2, WindowHighlights.GREEN);
        WindowHighlights.clearIcons();
        assertEquals(0, WindowHighlights.iconCount());
        assertEquals(WindowHighlights.GREEN, WindowHighlights.kindOf(2));
    }

    @Test
    void impossibleIconsAndSlotsAreIgnored() {
        WindowHighlights.markIcon(-1, WindowHighlights.ICON_FULL);
        WindowHighlights.markIcon(500, WindowHighlights.ICON_FULL);
        WindowHighlights.markIcon(3, 0);
        WindowHighlights.markIcon(3, 9);
        assertEquals(0, WindowHighlights.iconCount());
        assertEquals(0, WindowHighlights.iconOf(-1));
        assertEquals(0, WindowHighlights.iconOf(500));
    }

    @Test
    void impossibleSlotsAndKindsAreIgnored() {
        WindowHighlights.mark(-1, WindowHighlights.GREEN);
        WindowHighlights.mark(500, WindowHighlights.GREEN);
        WindowHighlights.mark(3, 0);
        WindowHighlights.mark(3, 7);
        assertEquals(0, WindowHighlights.count());
        assertEquals(0, WindowHighlights.kindOf(-1));
        assertEquals(0, WindowHighlights.kindOf(500));
    }
}
