package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.data.RareLootParser;
import com.shokiteufel.shokimod.handler.TreasureTracker.Catch;
import com.shokiteufel.shokimod.handler.TreasureTracker.Tier;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Fishing > Treasure: which line is a treasure catch, what goes into the counts, and when a hook counts */
class TreasureTrackerTest {

    @Test
    void offFromTheStart() {
        assertFalse(new ModConfig().fishing.treasure.enabled);
    }

    @Test
    void theLinesFromTheUsersLog() {
        assertEquals(new Catch(Tier.GOOD, "an Enchanted Lily Pad x2"), TreasureTracker.catchIn(" GOOD CATCH! You caught an Enchanted Lily Pad x2!"));
        assertEquals(new Catch(Tier.GREAT, "a Busted Belt Buckle"), TreasureTracker.catchIn(" GREAT JUNK CATCH! You caught a Busted Belt Buckle!"));
        assertEquals(new Catch(Tier.GOOD, "an Enchanted Lily Pad"), TreasureTracker.catchIn(" GOOD CATCH! You caught an Enchanted Lily Pad! (2)"));
        assertEquals(new Catch(Tier.GREAT, "a Wet Book"), TreasureTracker.catchIn(" GREAT CATCH! You caught a Wet Book!"));
        assertEquals(Tier.OUTSTANDING, TreasureTracker.catchIn("OUTSTANDING CATCH! You caught 750,000 Coins!").tier());
    }

    @Test
    void otherLinesAreNoTreasure() {
        assertNull(TreasureTracker.catchIn("Party > [MVP+] Anti161: GREAT CATCH! You caught a [Lvl 1] RARE Squid!"));
        assertNull(TreasureTracker.catchIn("[347] [MVP+] GemTheCat: GREAT CATCH! You caught a Fiery Kuudra Key!"));
        assertNull(TreasureTracker.catchIn("You caught a Dumpster Diver!"));
        assertNull(TreasureTracker.catchIn("DOUBLE HOOK! You caught a Dumpster Diver!"));
        assertNull(TreasureTracker.catchIn(null));
    }

    @Test
    void coins() {
        assertEquals(25_000L, TreasureTracker.coinsIn("25,000 Coins"));
        assertEquals(1L, TreasureTracker.coinsIn("1 Coin"));
        assertEquals(-1L, TreasureTracker.coinsIn("an Enchanted Lily Pad x2"));
    }

    private static void feed(ModConfig.TreasureCategory c, String line) {
        TreasureTracker.record(c, TreasureTracker.catchIn(line), RareLootParser.parse(line.trim()));
    }

    @Test
    void theCountsAndTheLoot() {
        ModConfig.TreasureCategory c = new ModConfig().fishing.treasure;
        feed(c, " GOOD CATCH! You caught an Enchanted Lily Pad x2!");
        feed(c, " GOOD CATCH! You caught an Enchanted Lily Pad!");
        feed(c, " GREAT CATCH! You caught an Enchanted Lily Pad x15!");
        feed(c, " GREAT CATCH! You caught a Wet Book!");
        feed(c, " OUTSTANDING CATCH! You caught 750,000 Coins!");
        assertEquals(2, c.good);
        assertEquals(2, c.great);
        assertEquals(1, c.outstanding);
        assertEquals(750_000L, c.coins);
        assertEquals(18L, c.loot.get("Enchanted Lily Pad"));
        assertEquals(1L, c.loot.get("Wet Book"));
        // Without the name list of the game (not loaded in a test) the ID is the one formed from the name; in the game ENCHANTED_WATER_LILY comes first
        assertTrue(c.lootIds.get("Enchanted Lily Pad").contains("ENCHANTED_LILY_PAD"));

        TreasureTracker.clear(c);
        assertEquals(0, c.good + c.great + c.outstanding);
        assertTrue(c.loot.isEmpty());
        assertEquals(0L, c.coins);
    }

    @Test
    void aHookCountsWhenItGoesRightAfterTheBite() {
        TreasureTracker.HookWatch watch = new TreasureTracker.HookWatch();
        assertFalse(watch.observe(7, false, 0));
        assertFalse(watch.observe(7, false, 1_000));
        assertFalse(watch.observe(7, true, 3_000));
        assertFalse(watch.observe(7, true, 3_050));
        // Reeled in: the hook is gone 100 ms after the last "!!!"
        assertTrue(watch.observe(-1, false, 3_150));
        // And only once
        assertFalse(watch.observe(-1, false, 3_200));
    }

    @Test
    void castingAgainRightAwayCountsTheOldHook() {
        TreasureTracker.HookWatch watch = new TreasureTracker.HookWatch();
        watch.observe(7, true, 1_000);
        // The next hook is already out in the tick in which the old one is gone
        assertTrue(watch.observe(8, false, 1_050));
        assertFalse(watch.observe(8, false, 1_100));
    }

    @Test
    void noBiteNoHook() {
        TreasureTracker.HookWatch watch = new TreasureTracker.HookWatch();
        watch.observe(7, false, 0);
        assertFalse(watch.observe(-1, false, 500), "pulled in without a bite");
        watch.observe(9, true, 1_000);
        watch.observe(9, false, 1_500);
        assertFalse(watch.observe(-1, false, 6_000), "the bite had passed long before");
    }

    @Test
    void theItemListComesBeforeTheGuess() {
        // "Enchanted Lily Pad" is ENCHANTED_WATER_LILY at Hypixel; the ID guessed from the name has no price
        assertEquals(java.util.List.of("ENCHANTED_WATER_LILY", "ENCHANTED_LILY_PAD"),
                TreasureTracker.candidates(java.util.List.of("ENCHANTED_WATER_LILY"), java.util.List.of("ENCHANTED_LILY_PAD")));
        assertEquals(java.util.List.of("WET_BOOK"), TreasureTracker.candidates(java.util.List.of("WET_BOOK"), java.util.List.of("WET_BOOK")));
        assertEquals(java.util.List.of("X"), TreasureTracker.candidates(null, java.util.List.of("X")));
        assertEquals(java.util.List.of(), TreasureTracker.candidates(java.util.List.of(), null));
    }
}
