package com.shokiteufel.shokimod.util;

import com.shokiteufel.shokimod.util.BazaarIconRules.Info;
import com.shokiteufel.shokimod.util.BazaarIconRules.Kind;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Custom icons (Bazaar): which slot in the Bazaar window gets a different image */
class BazaarIconRulesTest {

    private static Info map(int index, String name) {
        return new Info(index, true, false, name);
    }

    private static Info torch(int index) {
        return new Info(index, false, true, "Bazaar Notifications");
    }

    private static Info other(int index, String name) {
        return new Info(index, false, false, name);
    }

    // ------------------------------------------------------------------ Title

    @Test
    void everyPageOfTheBazaarIsABazaarWindow() {
        assertTrue(BazaarIconRules.isBazaarTitle("Bazaar ➜ Farming"), "Kategorie");
        assertTrue(BazaarIconRules.isBazaarTitle("Shards ➜ Abyssal Miner Shard"), "Produktseite");
        assertTrue(BazaarIconRules.isBazaarTitle("Bazaar"), "Hauptseite");
        assertTrue(BazaarIconRules.isBazaarTitle("Your Bazaar Orders"));
        assertTrue(BazaarIconRules.isBazaarTitle("§aBazaar ➜ Mining"), "with color code");
    }

    @Test
    void otherWindowsAreNot() {
        assertFalse(BazaarIconRules.isBazaarTitle("Chest"));
        assertFalse(BazaarIconRules.isBazaarTitle("Auction House"));
        assertFalse(BazaarIconRules.isBazaarTitle("SkyBlock Menu"));
        assertFalse(BazaarIconRules.isBazaarTitle(""));
        assertFalse(BazaarIconRules.isBazaarTitle(null));
    }

    // ------------------------------------------------------------------ Name

    @Test
    void theTwoOrderButtonsAreRecognizedByName() {
        assertEquals(Kind.BUY, BazaarIconRules.kindOfName("Create Buy Order"));
        assertEquals(Kind.SELL, BazaarIconRules.kindOfName("Create Sell Offer"));
        assertEquals(Kind.BUY, BazaarIconRules.kindOfName("§aCreate Buy Order"), "with color code");
        assertEquals(Kind.SELL, BazaarIconRules.kindOfName("  create sell offer "), "case does not matter, edges removed");
    }

    @Test
    void aNameWithHistoryIsTheHistoryButton() {
        assertEquals(Kind.HISTORY, BazaarIconRules.kindOfName("Order History"));
        assertEquals(Kind.HISTORY, BazaarIconRules.kindOfName("§6Bazaar history"));
        assertEquals(Kind.HISTORY, BazaarIconRules.kindOfName("History"));
    }

    @Test
    void otherButtonsAndOtherNamesStayAsTheyAre() {
        assertEquals(Kind.NONE, BazaarIconRules.kindOfName("Buy Instantly"));
        assertEquals(Kind.NONE, BazaarIconRules.kindOfName("Sell Instantly"));
        assertEquals(Kind.NONE, BazaarIconRules.kindOfName("Manage Orders"));
        assertEquals(Kind.NONE, BazaarIconRules.kindOfName("Create Buy Order for Later"), "only the whole name");
        assertEquals(Kind.NONE, BazaarIconRules.kindOfName(""));
        assertEquals(Kind.NONE, BazaarIconRules.kindOfName(null));
    }

    // ------------------------------------------------------------------ Slots

    @Test
    void theTwoButtonsRightOfTheProductOfAProductPage() {
        // The user's picture: a product page, to the right of the product the filled map (Buy) and the empty one (Sell)
        Map<Integer, Kind> kinds = BazaarIconRules.kinds(List.of(
                other(11, "Buy Instantly"), other(12, "Sell Instantly"), other(13, "Abyssal Miner Shard"),
                map(15, "Create Buy Order"), map(16, "Create Sell Offer")));
        assertEquals(Map.of(15, Kind.BUY, 16, Kind.SELL), kinds);
    }

    @Test
    void theMapLeftOfTheTorchIsTheHistoryButton() {
        // The user's picture: bottom row of a category, the map is to the left of the torch
        Map<Integer, Kind> kinds = BazaarIconRules.kinds(List.of(
                other(45, "Search"), other(47, "Sell Inventory Now"), other(48, "Sell Sacks Now"), other(49, "Close"),
                other(50, "Go Back"), map(51, "Manage Orders"), torch(52)));
        assertEquals(Map.of(51, Kind.HISTORY), kinds);
    }

    @Test
    void aMapWithoutATorchBesideItStaysAMap() {
        assertTrue(BazaarIconRules.kinds(List.of(map(51, "Manage Orders"), other(52, "Something"))).isEmpty());
        assertTrue(BazaarIconRules.kinds(List.of(map(51, "Manage Orders"))).isEmpty());
        // The torch is on the left instead of the right
        assertTrue(BazaarIconRules.kinds(List.of(torch(50), map(51, "Manage Orders"))).isEmpty());
    }

    @Test
    void onlyAMapCountsByPosition() {
        assertTrue(BazaarIconRules.kinds(List.of(other(51, "Go Back"), torch(52))).isEmpty());
    }

    @Test
    void theTorchMustBeInTheSameRow() {
        // 53 is the end of the row; 54 is already the next one
        assertTrue(BazaarIconRules.kinds(List.of(map(53, "Manage Orders"), torch(54))).isEmpty());
        assertEquals(Map.of(52, Kind.HISTORY), BazaarIconRules.kinds(List.of(map(52, "Manage Orders"), torch(53))));
        assertEquals(Map.of(0, Kind.HISTORY), BazaarIconRules.kinds(List.of(map(0, "X"), torch(1))));
    }

    @Test
    void theNameBeatsThePosition() {
        // A "Create Buy Order" map next to a torch remains a Buy slip
        assertEquals(Map.of(51, Kind.BUY), BazaarIconRules.kinds(List.of(map(51, "Create Buy Order"), torch(52))));
    }

    @Test
    void aHistoryNameCountsForEveryItem() {
        assertEquals(Map.of(50, Kind.HISTORY), BazaarIconRules.kinds(List.of(other(50, "Order History"))));
    }

    @Test
    void noSlotsGiveNothing() {
        assertTrue(BazaarIconRules.kinds(List.of()).isEmpty());
        assertTrue(BazaarIconRules.kinds(null).isEmpty());
        List<Info> withNull = new ArrayList<>();
        withNull.add(null);
        withNull.add(map(15, "Create Buy Order"));
        assertEquals(Map.of(15, Kind.BUY), BazaarIconRules.kinds(withNull));
    }
}
