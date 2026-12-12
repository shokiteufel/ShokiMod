package com.shokiteufel.shokimod.scanner;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A corpse key is only a find as loot from a corpse. Until 2.3.7 the Skeleton Key was not in the filter: a gain in the shaft
 * counted as profit and cancelled out the deduction at the Vanguard corpse (user 16.11.: "with Skeleton it looks as if nothing is deducted").
 */
class SchluesselKeinFundTest {

    @Test
    void allThreeCorpseKeysAreNoFindOutsideACorpse() {
        for (String key : new String[] {"UMBER_KEY", "TUNGSTEN_KEY", "SKELETON_KEY"}) {
            assertTrue(ItemChanges.schluesselKeinFund(key, "sacks"), key + " from the sack is not a find");
            assertTrue(ItemChanges.schluesselKeinFund(key, "server (source unknown)"), key + " from the inventory is not a find");
        }
    }

    @Test
    void aKeyFromACorpsesOwnLootStillCounts() {
        for (String key : new String[] {"UMBER_KEY", "TUNGSTEN_KEY", "SKELETON_KEY"}) {
            assertFalse(ItemChanges.schluesselKeinFund(key, "corpse loot"), key + " from the loot of a corpse is a find");
        }
    }

    @Test
    void otherWaresAreNotAffected() {
        assertFalse(ItemChanges.schluesselKeinFund("FINE_JADE_GEM", "sacks"));
        assertFalse(ItemChanges.schluesselKeinFund("JUNGLE_KEY", "sacks"));
        assertFalse(ItemChanges.schluesselKeinFund(null, "sacks"));
    }
}
