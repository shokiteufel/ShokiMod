package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.data.RareLootParser.Drop;
import com.shokiteufel.shokimod.handler.CorpseReader.Loot;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The chat block of an opened corpse (format from Schiggy's latest.log, documented since 2.1.13): divider line, heading, blank line, "REWARDS", one
 * line per item, divider line.
 */
class CorpseReaderTest {

    private static final String BAR = "▬".repeat(64);
    private static final long T0 = 1_000_000_000_000L;
    /** The gemstone type's symbol from Hypixel's private-use area */
    private static final String GEM = "";

    private CorpseReader reader;

    @BeforeEach
    void fresh() {
        reader = new CorpseReader();
    }

    private Loot feedAll(long start, String... lines) {
        Loot last = null;
        long now = start;
        for (String line : lines) {
            Loot loot = reader.feed(line, now);
            if (loot != null) last = loot;
            now += 50;
        }
        return last;
    }

    private static Drop find(Loot loot, String name) {
        return loot.drops().stream().filter(d -> d.displayName().equals(name)).findFirst().orElse(null);
    }

    @Test
    void aWholeBlockGivesTheTypeAndTheItems() {
        Loot loot = feedAll(T0, BAR, "  UMBER CORPSE LOOT!  ", "", "REWARDS", GEM + " Flawless Onyx Gemstone x3", "Enchanted Glacite x20", BAR);
        assertNotNull(loot);
        assertEquals("UMBER", loot.type());
        assertFalse(loot.saved());
        assertNotNull(find(loot, "Flawless Onyx Gemstone"), loot.drops().toString());
        assertEquals(3, find(loot, "Flawless Onyx Gemstone").amount(), "symbol before it and amount after it");
        assertEquals(20, find(loot, "Enchanted Glacite").amount());
    }

    @Test
    void nothingIsReadBeforeTheHeadingAndTheBarBeforeItIsNoEnd() {
        assertNull(reader.feed(BAR, T0));
        assertFalse(reader.active());
        assertNull(reader.feed("Enchanted Glacite x20", T0 + 10));
        assertNull(reader.feed("UMBER CORPSE LOOT!", T0 + 20));
        assertTrue(reader.active());
    }

    @Test
    void theHeadingsAndTheBonusLineAreNoItems() {
        Loot loot = feedAll(T0, "LAPIS CORPSE LOOT!", "", "REWARDS", "+1 bonus drop!", "Enchanted Glacite x5", BAR);
        assertNotNull(loot);
        assertEquals(1, loot.drops().size(), loot.drops().toString());
    }

    @Test
    void aLineWithoutAnAmountIsOne() {
        Loot loot = feedAll(T0, "TUNGSTEN CORPSE LOOT!", "REWARDS", "Enchanted Glacite", BAR);
        assertNotNull(loot);
        assertEquals(1, find(loot, "Enchanted Glacite").amount());
    }

    @Test
    void thousandsSeparatorsAreRead() {
        Loot loot = feedAll(T0, "UMBER CORPSE LOOT!", "REWARDS", "Glacite Powder x1,234", BAR);
        assertNotNull(loot);
        assertEquals(1_234, find(loot, "Glacite Powder").amount());
    }

    @Test
    void theHotmXpLineIsNoItem() {
        Loot loot = feedAll(T0, "UMBER CORPSE LOOT!", "REWARDS", "+500 HotM XP", "Enchanted Glacite x1", BAR);
        assertNotNull(loot);
        assertEquals(1, loot.drops().size(), loot.drops().toString());
    }

    @Test
    void aSaveBeforeTheEndIsRemembered() {
        Loot loot = feedAll(T0, "UMBER CORPSE LOOT!", "REWARDS", "Enchanted Glacite x1",
                "LUCKY! Your Resourceful perk saved your key from being consumed!", BAR);
        assertNotNull(loot);
        assertTrue(loot.saved());
        assertEquals(1, loot.drops().size(), "the rescue message is not an item");
    }

    @Test
    void aSaveOutsideABlockIsRecognisedForTheLateCase() {
        assertTrue(CorpseReader.isSaved("LUCKY! Your Resourceful perk saved your key from being consumed!"));
        assertTrue(CorpseReader.isSaved("  LUCKY! Your Resourceful perk saved your key from being consumed!  "));
        assertFalse(CorpseReader.isSaved("Your key was consumed"));
        assertFalse(CorpseReader.isSaved(null));
    }

    @Test
    void linesFromAChatInBetweenAreNotLoot() {
        Loot loot = feedAll(T0, "UMBER CORPSE LOOT!", "REWARDS", "Party > Someone: Enchanted Glacite x50", "Guild > Other: Enchanted Umber x5", "Enchanted Glacite x1", BAR);
        assertNotNull(loot);
        assertEquals(1, loot.drops().size(), loot.drops().toString());
    }

    @Test
    void aBlockWithoutAnEndGivesUpAfterTheTimeout() {
        reader.feed("UMBER CORPSE LOOT!", T0);
        assertTrue(reader.active());
        // The block stays open and a much later divider line no longer belongs to it
        assertNull(reader.feed(BAR, T0 + CorpseReader.TIMEOUT_MS + 1));
        assertFalse(reader.active());
    }

    @Test
    void aNewHeadingDropsAHalfReadBlock() {
        reader.feed("UMBER CORPSE LOOT!", T0);
        reader.feed("Enchanted Glacite x99", T0 + 10);
        Loot loot = feedAll(T0 + 20, "LAPIS CORPSE LOOT!", "Enchanted Umber x1", BAR);
        assertNotNull(loot);
        assertEquals("LAPIS", loot.type());
        assertEquals(1, loot.drops().size(), "nothing from the aborted block: " + loot.drops());
    }

    @Test
    void everySortIsRecognised() {
        for (String type : List.of("LAPIS", "UMBER", "TUNGSTEN", "VANGUARD")) {
            CorpseReader r = new CorpseReader();
            r.feed(type + " CORPSE LOOT!", T0);
            Loot loot = r.feed(BAR, T0 + 10);
            assertNotNull(loot, type);
            assertEquals(type, loot.type());
            assertTrue(loot.drops().isEmpty());
        }
    }

    @Test
    void anUnknownSortIsNotACorpseWeKnow() {
        reader.feed("EMERALD CORPSE LOOT!", T0);
        assertFalse(reader.active());
    }
}
