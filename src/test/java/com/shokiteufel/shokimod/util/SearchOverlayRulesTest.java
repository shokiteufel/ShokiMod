package com.shokiteufel.shokimod.util;

import com.shokiteufel.shokimod.util.SearchOverlayRules.Place;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Search overlay: the pure rules - sign, place, suggestions, lines, history */
class SearchOverlayRulesTest {

    // ------------------------------------------------------------------ Sign

    @Test
    void aSearchSignCarriesEnterQueryInTheFourthLine() {
        assertTrue(SearchOverlayRules.isSearchSign(new String[] {"", "", "^^^^^^^^^^^^^^^", "Enter query"}));
        assertTrue(SearchOverlayRules.isSearchSign(new String[] {"glow", "", "^^^^^^^^^^^^^^^", "enter query"}), "case does not matter");
        assertTrue(SearchOverlayRules.isSearchSign(new String[] {"", "", "^^^^^^^^^^^^^^^", " Enter query "}), "edges do not matter");
    }

    @Test
    void otherSignsAreNotSearchSigns() {
        assertFalse(SearchOverlayRules.isSearchSign(new String[] {"", "^^^^^^^^^^^^^^^", "Enter price", "per unit"}), "a price sign");
        assertFalse(SearchOverlayRules.isSearchSign(new String[] {"", "^^^^^^^^^^^^^^^", "Enter your", "query"}), "a different search sign (/recipes, /shards): not this one");
        assertFalse(SearchOverlayRules.isSearchSign(new String[] {"", "", "Enter query", ""}), "the line is in the wrong position");
        assertFalse(SearchOverlayRules.isSearchSign(new String[] {"", "", "^^^^^^^^^^^^^^^", null}));
        assertFalse(SearchOverlayRules.isSearchSign(new String[] {"a", "b"}));
        assertFalse(SearchOverlayRules.isSearchSign(null));
    }

    // ------------------------------------------------------------------ Place

    @Test
    void theTitleOfTheWindowDecidesWhereTheSignWasOpened() {
        assertEquals(Place.BAZAAR, SearchOverlayRules.placeFor("Bazaar", true, true, true));
        assertEquals(Place.AUCTION, SearchOverlayRules.placeFor("Auctions Browser", true, true, false));
        assertEquals(Place.AUCTION, SearchOverlayRules.placeFor("Cosmetics", false, false, true), "the title of the Cosmetics auction house is unknown; the word is what counts");
    }

    @Test
    void aPlaceThatIsSwitchedOffLeavesTheSignAlone() {
        assertNull(SearchOverlayRules.placeFor("Bazaar", false, true, true));
        assertNull(SearchOverlayRules.placeFor("Auctions Browser", true, false, true));
        assertNull(SearchOverlayRules.placeFor("Cosmetics", true, true, false), "Cosmetics only counts with its own switch");
    }

    @Test
    void aWindowThatIsNeitherLeavesTheSignAlone() {
        assertNull(SearchOverlayRules.placeFor("Museum", true, true, true), "the mod cannot do the Museum");
        assertNull(SearchOverlayRules.placeFor("", true, true, true));
        assertNull(SearchOverlayRules.placeFor(null, true, true, true));
    }

    // ------------------------------------------------------------------ Suggestions

    private static final List<String> NAMES = List.of("Enchanted Glowstone", "Glowstone", "Glowstone Dust", "Hyper Glowing Orb", "Super Glowworm", "Stone");

    @Test
    void namesThatStartWithTheInputComeFirstThenWordsThenTheRest() {
        assertEquals(List.of("Glowstone", "Glowstone Dust", "Enchanted Glowstone", "Hyper Glowing Orb", "Super Glowworm"),
                SearchOverlayRules.suggestions(NAMES, "glow", 10));
    }

    @Test
    void aNameThatOnlyContainsTheInputInsideAWordComesLast() {
        assertEquals(List.of("Enchanted Glowstone", "Glowstone", "Glowstone Dust", "Stone"), SearchOverlayRules.suggestions(NAMES, "one", 10));
        // Even if the name with the match inside a word is listed before the one that starts with it, the one that starts with it still comes first
        assertEquals(List.of("Stone", "Enchanted Glowstone"), SearchOverlayRules.suggestions(List.of("Enchanted Glowstone", "Stone"), "sto", 10));
    }

    @Test
    void theNumberOfSuggestionsIsLimited() {
        assertEquals(List.of("Glowstone", "Glowstone Dust"), SearchOverlayRules.suggestions(NAMES, "glow", 2));
        assertEquals(List.of(), SearchOverlayRules.suggestions(NAMES, "glow", 0), "zero suggestions: nothing");
        assertEquals(List.of(), SearchOverlayRules.suggestions(NAMES, "glow", -1));
    }

    @Test
    void anEmptyOrUnknownInputSuggestsNothing() {
        assertEquals(List.of(), SearchOverlayRules.suggestions(NAMES, "", 5));
        assertEquals(List.of(), SearchOverlayRules.suggestions(NAMES, "   ", 5));
        assertEquals(List.of(), SearchOverlayRules.suggestions(NAMES, "zzz", 5));
        assertEquals(List.of(), SearchOverlayRules.suggestions(null, "glow", 5));
        assertEquals(List.of(), SearchOverlayRules.suggestions(NAMES, null, 5));
    }

    @Test
    void theInputIsMatchedWithoutRegardToCase() {
        assertEquals(List.of("Glowstone", "Glowstone Dust"), SearchOverlayRules.suggestions(NAMES, "GLOWSTONE", 5).subList(0, 2));
    }

    @Test
    void aNameWithNullInTheListIsPassedOver() {
        List<String> withNull = new ArrayList<>();
        withNull.add(null);
        withNull.add("Stone");
        assertEquals(List.of("Stone"), SearchOverlayRules.suggestions(withNull, "stone", 5));
    }

    // ------------------------------------------------------------------ Lines

    @Test
    void aShortSearchFitsTheFirstLine() {
        assertArrayEquals(new String[] {"Glowstone", ""}, SearchOverlayRules.splitForSign("Glowstone"));
        assertArrayEquals(new String[] {"123456789012345", ""}, SearchOverlayRules.splitForSign("123456789012345"), "exactly fifteen");
        assertArrayEquals(new String[] {"", ""}, SearchOverlayRules.splitForSign(""));
        assertArrayEquals(new String[] {"", ""}, SearchOverlayRules.splitForSign(null));
    }

    @Test
    void aLongSearchIsSplitAtTheLastSpaceNeverInsideAWord() {
        assertArrayEquals(new String[] {"Enchanted", "Glowstone Dust"}, SearchOverlayRules.splitForSign("Enchanted Glowstone Dust"));
        assertArrayEquals(new String[] {"Hyper Glowing", "Orb"}, SearchOverlayRules.splitForSign("Hyper Glowing Orb"));
    }

    @Test
    void aLongWordWithoutASpaceIsCutAtFifteen() {
        assertArrayEquals(new String[] {"abcdefghijklmno", ""}, SearchOverlayRules.splitForSign("abcdefghijklmnopqrstu"));
    }

    @Test
    void whatDoesNotFitTheSecondLineIsLeftOut() {
        String[] lines = SearchOverlayRules.splitForSign("Enchanted Superlongwordthatdoesnotfit");
        assertEquals("Enchanted", lines[0]);
        assertEquals(15, lines[1].length());
    }

    @Test
    void aSearchStartingWithNullIsQuoted() {
        assertEquals("\"Null Ovoid\"", SearchOverlayRules.forSign("Null Ovoid"));
        assertEquals("\"null\"", SearchOverlayRules.forSign("null"));
        assertEquals("Glowstone", SearchOverlayRules.forSign("Glowstone"));
        assertEquals("Annulled", SearchOverlayRules.forSign("Annulled"), "only at the start");
        assertEquals("", SearchOverlayRules.forSign(null));
    }

    @Test
    void theTwoLinesOfASignAreJoinedWithASpace() {
        assertEquals("Enchanted Glowstone", SearchOverlayRules.previousSearch("Enchanted", "Glowstone"));
        assertEquals("Enchanted Glowstone", SearchOverlayRules.previousSearch("Enchanted ", "Glowstone"), "no double space");
        assertEquals("Glowstone", SearchOverlayRules.previousSearch("Glowstone", ""));
        assertEquals("", SearchOverlayRules.previousSearch(null, null));
    }

    // ------------------------------------------------------------------ History

    @Test
    void aNewSearchGoesToTheFront() {
        assertEquals(List.of("c", "b", "a"), SearchOverlayRules.addToHistory(List.of("b", "a"), "c", 5));
    }

    @Test
    void aSearchThatIsAlreadyThereMovesToTheFrontInsteadOfStandingTwice() {
        assertEquals(List.of("a", "c", "b"), SearchOverlayRules.addToHistory(List.of("c", "b", "a"), "a", 5));
    }

    @Test
    void theHistoryIsNotLongerThanTheSetting() {
        assertEquals(List.of("d", "c"), SearchOverlayRules.addToHistory(List.of("c", "b", "a"), "d", 2));
        assertEquals(List.of(), SearchOverlayRules.addToHistory(List.of("c"), "d", 0), "length zero: nothing is remembered");
    }

    @Test
    void anEmptySearchChangesNothingButStillTrimsTheList() {
        assertEquals(List.of("b", "a"), SearchOverlayRules.addToHistory(List.of("b", "a"), "", 5));
        assertEquals(List.of("b", "a"), SearchOverlayRules.addToHistory(List.of("b", "a"), "   ", 5));
        assertEquals(List.of("b"), SearchOverlayRules.addToHistory(List.of("b", "a"), null, 1));
    }

    @Test
    void theOldListIsNotChanged() {
        List<String> old = new ArrayList<>(List.of("b", "a"));
        SearchOverlayRules.addToHistory(old, "c", 5);
        assertEquals(List.of("b", "a"), old);
        assertEquals(List.of("x"), SearchOverlayRules.addToHistory(null, "x", 3));
    }
}
