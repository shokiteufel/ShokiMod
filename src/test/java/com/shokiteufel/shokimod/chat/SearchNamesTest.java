package com.shokiteufel.shokimod.chat;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The names behind /ahs and /bz: how typeable, sorted names without duplicates are made from IDs */
class SearchNamesTest {

    // ------------------------------------------------------------------ a name

    @Test
    void aNameLosesColourCodesAndSymbolsThatCannotBeTyped() {
        assertEquals("Glowstone Dust", SearchNames.clean("§aGlowstone Dust"));
        assertEquals("Flawed Citrine Gemstone", SearchNames.clean("⛚ Flawed Citrine Gemstone"), "Hypixel puts a symbol in front of some names");
        assertEquals("Hyperion", SearchNames.clean("  Hyperion  "));
        assertEquals("Aspect of the End", SearchNames.clean("Aspect   of  the End"), "single spaces");
    }

    @Test
    void noNameGivesAnEmptyOne() {
        assertEquals("", SearchNames.clean(null));
        assertEquals("", SearchNames.clean(""));
        assertEquals("", SearchNames.clean("§a§l"));
        assertEquals("", SearchNames.clean("✪"));
    }

    // ------------------------------------------------------------------ the list

    @Test
    void theNamesAreSortedIgnoringCase() {
        Map<String, String> names = Map.of("A", "hyperion", "B", "Aspect of the End", "C", "Glowstone Dust");
        assertEquals(List.of("Aspect of the End", "Glowstone Dust", "hyperion"), SearchNames.namesOf(List.of("A", "B", "C"), names::get));
    }

    @Test
    void doubleNamesAppearOnceAndKeepTheFirstSpelling() {
        Map<String, String> names = Map.of("A", "Glowstone Dust", "B", "glowstone dust", "C", "Hyperion");
        List<String> out = SearchNames.namesOf(List.of("A", "B", "C"), names::get);
        assertEquals(2, out.size());
        assertEquals("Glowstone Dust", out.get(0));
    }

    @Test
    void anIdWithoutANameOrAnEmptyOneIsLeftOut() {
        Map<String, String> names = new java.util.HashMap<>();
        names.put("A", "Hyperion");
        names.put("B", "   ");
        names.put("C", null);
        // D is not in the table at all: get returns null
        assertEquals(List.of("Hyperion"), SearchNames.namesOf(List.of("A", "B", "C", "D"), names::get));
    }

    @Test
    void noIdsGiveNoNames() {
        assertTrue(SearchNames.namesOf(List.of(), id -> id).isEmpty());
    }

    // ------------------------------------------------------------------ Auction House without the Bazaar's goods (6.12.)

    @Test
    void whatTheBazaarSellsIsNotAnAuctionItem() {
        List<String> ids = List.of("ENCHANTED_BONE", "HYPERION", "ENCHANTED_COAL", "ASPECT_OF_THE_END");
        List<String> bazaar = List.of("ENCHANTED_BONE", "ENCHANTED_COAL");
        assertEquals(List.of("HYPERION", "ASPECT_OF_THE_END"), SearchNames.auctionIdsOf(ids, bazaar), "the order of the item list stays");
    }

    @Test
    void theAuctionNamesLeaveOutEveryBazaarGood() {
        Map<String, String> names = Map.of("ENCHANTED_BONE", "Enchanted Bone", "HYPERION", "Hyperion", "ENCHANTED_COAL", "Enchanted Coal", "ASPECT_OF_THE_END", "Aspect of the End");
        List<String> out = SearchNames.auctionNamesOf(List.of("ENCHANTED_BONE", "HYPERION", "ENCHANTED_COAL", "ASPECT_OF_THE_END"),
                List.of("ENCHANTED_BONE", "ENCHANTED_COAL"), names::get, List.of("Enchanted Bone", "Enchanted Coal"));
        assertEquals(List.of("Aspect of the End", "Hyperion"), out, "no Bazaar goods in the Auction House, sorted as usual");
    }

    @Test
    void aBazaarNameIsLeftOutEvenIfTheItemListGivesItAnotherId() {
        // The item list has the product under an ID that the Bazaar does not know; the name is the same
        Map<String, String> names = Map.of("ENCHANTED_RABBIT_FOOT_ITEM", "Enchanted Rabbit Foot", "HYPERION", "Hyperion");
        List<String> out = SearchNames.auctionNamesOf(List.of("ENCHANTED_RABBIT_FOOT_ITEM", "HYPERION"), List.of("ENCHANTED_RABBIT_FOOT"), names::get,
                List.of("enchanted rabbit foot"));
        assertEquals(List.of("Hyperion"), out, "case does not matter");
    }

    @Test
    void withoutTheBazaarListNothingCanBeTakenAway() {
        Map<String, String> names = Map.of("ENCHANTED_BONE", "Enchanted Bone", "HYPERION", "Hyperion");
        List<String> out = SearchNames.auctionNamesOf(List.of("ENCHANTED_BONE", "HYPERION"), List.of(), names::get, List.of());
        assertEquals(List.of("Enchanted Bone", "Hyperion"), out, "as long as the Bazaar is not loaded, the whole list is shown");
    }

    @Test
    void theAuctionNamesOfNothingAreNothing() {
        assertTrue(SearchNames.auctionNamesOf(List.of(), List.of("ENCHANTED_BONE"), id -> id, List.of("Enchanted Bone")).isEmpty());
        assertTrue(SearchNames.auctionIdsOf(List.of(), List.of()).isEmpty());
    }

    @Test
    void theBazaarNamesStayTheOnesOfTheBazaarAlone() {
        // The Bazaar's list is built from the Bazaar's IDs and is not touched by that of the Auction House
        Map<String, String> names = Map.of("ENCHANTED_BONE", "Enchanted Bone", "ENCHANTED_COAL", "Enchanted Coal");
        assertEquals(List.of("Enchanted Bone", "Enchanted Coal"), SearchNames.namesOf(List.of("ENCHANTED_BONE", "ENCHANTED_COAL"), names::get));
    }

    @Test
    void theListIsACopyThatCanBeKept() {
        List<String> out = SearchNames.namesOf(List.of("A"), id -> "Hyperion");
        out.add("Other");   // a list of its own: it may be changed without the source changing
        assertEquals(2, out.size());
    }
}
