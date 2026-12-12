package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.handler.ChestValue.Item;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Chest value (2.9.6, the user's request: "when an Ender Chest is open, you should see the chest's total value ... only the active chest page"): which window counts, and the
 * list and total of the open page.
 */
class ChestValueTest {

    private static Item item(int slot, String name, long amount, double unit) {
        return new Item(slot, name, "§f", amount, unit);
    }

    // ------------------------------------------------------------------ which window counts

    @Test
    void thePagesOfTheEnderChestCount() {
        assertTrue(ChestValue.isStorageTitle("Ender Chest (1/9)"));
        assertTrue(ChestValue.isStorageTitle("Ender Chest (9/9)"));
        assertTrue(ChestValue.isStorageTitle("Ender Chest (3/12)"));
        assertTrue(ChestValue.isStorageTitle("  Ender Chest (2/9)  "), "whitespace at the edges does not count");
    }

    @Test
    void aPageWithASymbolBeforeTheBracketCounts() {
        // Skysoft's storage overview reads these titles (enderChestTitlePattern, backpackTitlePattern); up to 2.9.9 they were missing here
        assertTrue(ChestValue.isStorageTitle("Ender Chest ✦ (3/9)"));
        assertTrue(ChestValue.isStorageTitle("Ender Chest ✦ (1/9)"));
        assertTrue(ChestValue.isStorageTitle("Greater Backpack ✦ (Slot #3)"));
        assertTrue(ChestValue.isStorageTitle("Jumbo Backpack ✦ (Slot #12)"));
    }

    @Test
    void theTitleIsReadLikeSkyblockerReadsIt() {
        // The same patterns as in Skyblocker (BackpackPreview): something between name and parenthesis, case-insensitive
        assertTrue(ChestValue.isStorageTitle("Ender Chest [Page] (3/9)"));
        assertTrue(ChestValue.isStorageTitle("ender chest (1/9)"));
        assertTrue(ChestValue.isStorageTitle("greater backpack (slot #3)"));
        assertTrue(ChestValue.isStorageTitle("Backpack Large (Slot #12)"));
    }

    @Test
    void aTitleThatLooksLikeStorageIsNoted() {
        assertTrue(ChestValue.looksLikeStorage("Storage"));
        assertTrue(ChestValue.looksLikeStorage("Ender Chest"));
        assertTrue(ChestValue.looksLikeStorage("Greater Backpack"));
        assertTrue(ChestValue.looksLikeStorage("Ender Chest (3/9)"));
        assertFalse(ChestValue.looksLikeStorage("Large Chest"));
        assertFalse(ChestValue.looksLikeStorage("Fishing Sack"));
        assertFalse(ChestValue.looksLikeStorage(null));
        assertFalse(ChestValue.looksLikeStorage(""));
    }

    @Test
    void theBackpacksCount() {
        assertTrue(ChestValue.isStorageTitle("Greater Backpack (Slot #3)"));
        assertTrue(ChestValue.isStorageTitle("Jumbo Backpack (Slot #1)"));
        assertTrue(ChestValue.isStorageTitle("Large Gray Backpack (Slot #10)"));
    }

    @Test
    void otherWindowsDoNot() {
        assertFalse(ChestValue.isStorageTitle(null));
        assertFalse(ChestValue.isStorageTitle(""));
        assertFalse(ChestValue.isStorageTitle("Ender Chest"), "the window with the pages to choose from, without a parenthesis");
        assertFalse(ChestValue.isStorageTitle("Chest"));
        assertFalse(ChestValue.isStorageTitle("Large Chest"));
        assertFalse(ChestValue.isStorageTitle("Greater Backpack"), "without a slot number it is not a page");
        assertFalse(ChestValue.isStorageTitle("Backpack Slot 3"));
        assertFalse(ChestValue.isStorageTitle("Fishing Sack"));
        assertFalse(ChestValue.isStorageTitle("Your Skills"));
        assertFalse(ChestValue.isStorageTitle("Bazaar"));
        assertFalse(ChestValue.isStorageTitle("Not an Ender Chest (1/9)"), "the title starts with Ender Chest");
    }

    // ------------------------------------------------------------------ list and total

    @Test
    void theListIsSortedByTheValueOfTheLineAndTheTotalCountsEverything() {
        SackValue.Result r = ChestValue.rank(List.of(
                item(0, "Hyperion", 1, 800_000_000.0),
                item(1, "Enchanted Diamond", 64, 1_000.0),
                item(2, "Terminator", 1, 300_000_000.0)), 10);
        assertEquals(3, r.rows().size());
        assertEquals("Hyperion", r.rows().get(0).stack().name());
        assertEquals("Terminator", r.rows().get(1).stack().name());
        assertEquals("Enchanted Diamond", r.rows().get(2).stack().name());
        assertEquals(800_000_000L + 300_000_000L + 64_000L, r.total());
        assertEquals(0, r.unpriced());
        assertEquals(3, r.stored());
    }

    @Test
    void theValueOfALineIsTheUnitPriceTimesTheAmount() {
        SackValue.Result r = ChestValue.rank(List.of(item(5, "Enchanted Coal", 160, 1_250.5)), 10);
        assertEquals(1, r.rows().size());
        assertEquals(Math.round(1_250.5 * 160), r.rows().get(0).value());
        assertEquals(160, r.rows().get(0).stack().amount());
        assertEquals(5, r.rows().get(0).stack().slot());
    }

    @Test
    void theSameItemAtTheSameValueInSeveralSlotsIsOneLineWithTheTotalAmount() {
        SackValue.Result r = ChestValue.rank(List.of(
                item(3, "Enchanted Diamond", 64, 1_000.0),
                item(9, "Enchanted Diamond", 64, 1_000.0),
                item(12, "Enchanted Diamond", 10, 1_000.0)), 10);
        assertEquals(1, r.rows().size());
        assertEquals(138, r.rows().get(0).stack().amount());
        assertEquals(138_000L, r.rows().get(0).value());
        assertEquals(138_000L, r.total());
        assertEquals(3, r.rows().get(0).stack().slot(), "the first slot stays");
        assertEquals(1, r.stored());
    }

    @Test
    void theSameNameAtAnotherValueStaysASeparateLine() {
        // Two swords of the same name, one with enchantments: do not lump them together
        SackValue.Result r = ChestValue.rank(List.of(
                item(0, "Aspect of the End", 1, 5_000.0),
                item(1, "Aspect of the End", 1, 4_000_000.0)), 10);
        assertEquals(2, r.rows().size());
        assertEquals(4_005_000L, r.total());
        assertEquals(4_000_000L, r.rows().get(0).value());
    }

    @Test
    void anItemWithoutAPriceIsCountedButNotInTheListOrTheTotal() {
        SackValue.Result r = ChestValue.rank(List.of(
                item(0, "Hyperion", 1, 800_000_000.0),
                item(1, "Mystery Item", 1, 0.0),
                item(2, "Other Mystery", 3, -1.0)), 10);
        assertEquals(1, r.rows().size());
        assertEquals(800_000_000L, r.total());
        assertEquals(2, r.unpriced(), "the box says how many were left without a price");
        assertEquals(3, r.stored());
    }

    @Test
    void theListIsCutAtTheLimitButTheTotalCountsAll() {
        SackValue.Result r = ChestValue.rank(List.of(
                item(0, "A", 1, 100.0), item(1, "B", 1, 200.0), item(2, "C", 1, 300.0), item(3, "D", 1, 400.0)), 2);
        assertEquals(2, r.rows().size());
        assertEquals("D", r.rows().get(0).stack().name());
        assertEquals("C", r.rows().get(1).stack().name());
        assertEquals(1_000L, r.total(), "the total counts all items on the page");
    }

    @Test
    void aLimitOfZeroShowsOnlyTheTotal() {
        SackValue.Result r = ChestValue.rank(List.of(item(0, "A", 2, 500.0)), 0);
        assertTrue(r.rows().isEmpty());
        assertEquals(1_000L, r.total());
        SackValue.Result negative = ChestValue.rank(List.of(item(0, "A", 2, 500.0)), -5);
        assertTrue(negative.rows().isEmpty());
        assertEquals(1_000L, negative.total());
    }

    @Test
    void aTieIsOrderedByNameSoTheOrderDoesNotJumpFromFrameToFrame() {
        SackValue.Result r = ChestValue.rank(List.of(item(0, "Zeta", 1, 500.0), item(1, "Alpha", 1, 500.0)), 10);
        assertEquals("Alpha", r.rows().get(0).stack().name());
        assertEquals("Zeta", r.rows().get(1).stack().name());
    }

    @Test
    void anEmptyPageHasNothingStored() {
        SackValue.Result r = ChestValue.rank(List.of(), 10);
        assertTrue(r.rows().isEmpty());
        assertEquals(0L, r.total());
        assertEquals(0, r.stored());
        assertEquals(0, r.unpriced());
    }

    @Test
    void aSlotWithoutAnAmountIsLeftOut() {
        SackValue.Result r = ChestValue.rank(List.of(item(0, "Ghost", 0, 100.0), item(1, "Real", 2, 100.0)), 10);
        assertEquals(1, r.rows().size());
        assertEquals(200L, r.total());
        assertEquals(1, r.stored());
    }

    // ------------------------------------------------------------------ without a window

    @Test
    void withoutAWindowThereIsNoResultAndNothingIsActive() {
        assertFalse(ChestValue.active());
        assertNull(ChestValue.result());
        assertEquals("", ChestValue.pageTitle());
    }
}
