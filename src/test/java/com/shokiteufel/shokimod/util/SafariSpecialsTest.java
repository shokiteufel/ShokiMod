package com.shokiteufel.shokimod.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The Safari special items: never in the tracker without a price, with a price (also a self-entered one) like any item */
class SafariSpecialsTest {

    @Test
    void theEightItemsFromTheTrackerBoxAreSpecialsOnAnyIsland() {
        for (String name : new String[] {"Critter Capsule", "Masterful Critter Capsule", "Icebreaker", "Lime Gem", "Orange Gem",
                "Purple Gem", "Shining Coin", "Soothing Incense"}) {
            assertTrue(SafariSpecials.keinFund("X", name, false, false, true), name);
            assertTrue(SafariSpecials.keinFund("X", name, false, false, false), name + " - the name list needs no price lists");
        }
    }

    @Test
    void theNameIsMatchedWithoutRegardToCaseAndSpaces() {
        assertTrue(SafariSpecials.keinFund("X", " shining COIN ", false, false, true));
    }

    @Test
    void anItemWithAPriceIsAlwaysAFind() {
        // Even a name from the list: whoever enters a price themselves wants to have the item in the tracker
        assertFalse(SafariSpecials.keinFund("X", "Critter Capsule", true, true, true));
        assertFalse(SafariSpecials.keinFund("ESSENCE_SAFARI", "Safari Essence", true, true, true));
    }

    @Test
    void onTheSafariIslandEveryItemWithoutAPriceIsASpecial() {
        // Even an item that is not yet in the list
        assertTrue(SafariSpecials.keinFund("NEW_SAFARI_THING", "New Safari Thing", true, false, true));
    }

    @Test
    void elsewhereAnUnknownItemWithoutAPriceStaysSoItCanGetItsOwnPrice() {
        assertFalse(SafariSpecials.keinFund("NEW_THING", "New Thing", false, false, true));
    }

    @Test
    void beforeThePriceListsAreLoadedNothingOnTheSafariIsHidden() {
        // Without price lists every item would have "no price" - the Essence too
        assertFalse(SafariSpecials.keinFund("ESSENCE_SAFARI", "Safari Essence", true, false, false));
    }

    @Test
    void aPetIsNeverASpecial() {
        assertFalse(SafariSpecials.keinFund("MOSQUITO;4", "Mosquito", true, false, true));
    }

    @Test
    void aShardOrEssenceIsNeverASpecialEvenWithoutAPrice() {
        // A Safari catch brings shards; if the Bazaar does not list one, it is in the tracker with "?" - but it is there
        assertFalse(SafariSpecials.keinFund("SHARD_BLOODBAT", "Bloodbat Shard", true, false, true));
        assertFalse(SafariSpecials.keinFund("ATTRIBUTE_SHARD_FISHING_SPEED", "Fishing Speed Shard", true, false, true));
        assertFalse(SafariSpecials.keinFund("ESSENCE_SAFARI", "Safari Essence", true, false, true));
    }

    @Test
    void withoutAnIdThereIsNothingToHide() {
        assertFalse(SafariSpecials.keinFund(null, "Critter Capsule", true, false, true));
    }
}
