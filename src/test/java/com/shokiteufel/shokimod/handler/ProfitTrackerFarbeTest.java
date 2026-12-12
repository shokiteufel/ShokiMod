package com.shokiteufel.shokimod.handler;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Report of the user (20.11.): "the rarity of the items looks wrong - with Gold Ingot it is red and Divine colour, but I think it is
 * grey and green". Hypixel's item list has GOLD_INGOT without a rarity (common) and ENCHANTED_GOLD (Enchanted Gold Ingot) as UNCOMMON.
 */
class ProfitTrackerFarbeTest {

    private static final int WEISS = 0xFFFFFFFF;
    private static final int GRUEN = 0xFF55FF55;
    private static final int BLAU = 0xFF5555FF;
    private static final int LILA = 0xFFAA00AA;
    private static final int GOLD = 0xFFFFAA00;
    private static final int HELLLILA = 0xFFFF55FF;
    private static final int CYAN = 0xFF55FFFF;
    private static final int ROT = 0xFFFF5555;

    @Test
    void theListBeatsAColourSeenInAMenu() {
        // Enchanted Gold Ingot: UNCOMMON in the list, seen red in a menu -> green
        assertEquals(GRUEN, ProfitTracker.farbeAus(true, "UNCOMMON", ROT, ROT));
        assertEquals(GRUEN, ProfitTracker.farbeAus(true, "UNCOMMON", null, ROT));
        // Gold Ingot: in the list without a rarity, seen cyan in a menu -> white
        assertEquals(WEISS, ProfitTracker.farbeAus(true, null, CYAN, CYAN));
        assertEquals(WEISS, ProfitTracker.farbeAus(true, null, null, CYAN));
    }

    @Test
    void everyRarityGetsItsOwnColour() {
        assertEquals(WEISS, ProfitTracker.farbeAus(true, "COMMON", null, 0));
        assertEquals(GRUEN, ProfitTracker.farbeAus(true, "UNCOMMON", null, 0));
        assertEquals(BLAU, ProfitTracker.farbeAus(true, "RARE", null, 0));
        assertEquals(LILA, ProfitTracker.farbeAus(true, "EPIC", null, 0));
        assertEquals(GOLD, ProfitTracker.farbeAus(true, "LEGENDARY", null, 0));
        assertEquals(HELLLILA, ProfitTracker.farbeAus(true, "MYTHIC", null, 0));
        assertEquals(ROT, ProfitTracker.farbeAus(true, "SPECIAL", null, 0));
    }

    @Test
    void whatTheListDoesNotKnowKeepsItsOwnColour() {
        // Shards, books, runes: not in the list. The remembered colour takes precedence over the seen one
        assertEquals(BLAU, ProfitTracker.farbeAus(false, null, BLAU, GRUEN));
        assertEquals(GRUEN, ProfitTracker.farbeAus(false, null, null, GRUEN));
        assertEquals(WEISS, ProfitTracker.farbeAus(false, null, null, 0), "nobody knows anything: white");
        assertEquals(WEISS, ProfitTracker.farbeAus(false, null, 0, 0), "a stored zero does not count");
    }

    @Test
    void aTierThatIsNoColourWordSaysNothing() {
        // UNOBTAINABLE has no colour in the mapping: then whatever else is known decides
        assertEquals(BLAU, ProfitTracker.farbeAus(true, "UNOBTAINABLE", BLAU, 0));
        assertEquals(WEISS, ProfitTracker.farbeAus(true, "UNOBTAINABLE", null, 0));
    }

    @Test
    void thetierIsReadWithoutRegardToCase() {
        assertEquals(GRUEN, ProfitTracker.farbeAus(true, "uncommon", null, 0));
    }
}
