package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.handler.ItemSearch.Search;
import com.shokiteufel.shokimod.handler.ItemSearch.Where;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;
import java.util.function.UnaryOperator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Die Suche nach einem Gegenstand (28.11.2026, Wunsch des Users: "wenn man im Craft cost auf den Item-Namen klickt, oeffnet sich der Basar oder das Auktionshaus damit, je
 * nachdem, wo es drin ist"): wo gesucht wird und mit welchem Namen. Das Schicken des Befehls und die Listen brauchen das Spiel.
 */
class ItemSearchTest {

    private static final UnaryOperator<String> SAME = id -> id;

    // ------------------------------------------------------------------ Namen fuer Befehle

    @Test
    void aNameForACommandHasNoColourCodesNoControlCharactersAndOneSpaceBetweenWords() {
        assertEquals("Enchanted Ice", ItemSearch.sanitize("§aEnchanted   Ice"));
        assertEquals("Enchanted Ice", ItemSearch.sanitize("  Enchanted\tIce\n"));
        assertEquals("Enchanted Ice", ItemSearch.sanitize("Enchanted\u0000Ice"));
        assertEquals("", ItemSearch.sanitize("§a§l"));
        assertEquals("", ItemSearch.sanitize(null));
        assertEquals("", ItemSearch.sanitize("   "));
    }

    @Test
    void aVeryLongNameIsCut() {
        String name = "A".repeat(500);
        assertEquals(ItemSearch.MAX_NAME, ItemSearch.sanitize(name).length());
        assertTrue(ItemSearch.sanitize("word ".repeat(100)).length() <= ItemSearch.MAX_NAME);
        assertEquals(Math.min(ItemSearch.MAX_NAME, ItemSearch.sanitize("x ".repeat(100)).length()), ItemSearch.sanitize("x ".repeat(100)).length());
    }

    @Test
    void aNewLineCannotSmuggleASecondCommandIn() {
        String name = ItemSearch.sanitize("Ice\n/pay someone 1000000");
        assertTrue(!name.contains("\n"));
        assertEquals("Ice /pay someone 1000000", name, "es bleibt ein Name hinter /bz oder /ahs - ein Zeilenumbruch beginnt keinen zweiten Befehl");
    }

    // ------------------------------------------------------------------ Wo gesucht wird

    @Test
    void anItemTheBazaarSellsIsSearchedAtTheBazaar() {
        Search search = ItemSearch.plan(List.of("ENCHANTED_ICE"), Set.of("ENCHANTED_ICE")::contains, id -> "Enchanted Ice", "Enchanted Ice");
        assertEquals(Where.BAZAAR, search.where());
        assertEquals("bz Enchanted Ice", search.command());
    }

    @Test
    void anItemTheBazaarDoesNotSellIsSearchedAtTheAuctionHouse() {
        Search search = ItemSearch.plan(List.of("HYPERION"), id -> false, SAME, "Hyperion");
        assertEquals(Where.AUCTION_HOUSE, search.where());
        assertEquals("ahs Hyperion", search.command());
    }

    @Test
    void theBazaarUsesItsOwnNameNotTheShownOne() {
        // "Sunset 1" in der Anzeige, aber der Basar kennt die Ware unter einem anderen Namen
        Search search = ItemSearch.plan(List.of("ENCHANTMENT_SUNSET_1"), id -> true, id -> "Sunset I", "Sunset 1");
        assertEquals("bz Sunset I", search.command());
    }

    @Test
    void theFirstCandidateTheBazaarSellsWins() {
        Search search = ItemSearch.plan(List.of("NOT_SOLD", "FIRST_SOLD", "SECOND_SOLD"), Set.of("FIRST_SOLD", "SECOND_SOLD")::contains, id -> "name of " + id, "shown");
        assertEquals("bz name of FIRST_SOLD", search.command());
    }

    @Test
    void anItemWithNoIdAtAllIsSearchedByItsNameAtTheAuctionHouse() {
        Search search = ItemSearch.plan(List.of(), id -> true, SAME, "Mystery Thing");
        assertEquals("ahs Mystery Thing", search.command());
    }

    @Test
    void blankOrNullCandidatesAreSkipped() {
        java.util.List<String> candidates = new java.util.ArrayList<>();
        candidates.add(null);
        candidates.add(" ");
        candidates.add("REAL");
        Search search = ItemSearch.plan(candidates, id -> true, SAME, "Real");
        assertEquals("bz REAL", search.command());
    }

    @Test
    void aBazaarNameThatComesOutEmptyFallsBackToTheAuctionHouse() {
        Search search = ItemSearch.plan(List.of("X"), id -> true, id -> "§a ", "Shown");
        assertEquals(Where.AUCTION_HOUSE, search.where());
        assertEquals("ahs Shown", search.command());
    }

    @Test
    void withoutAnyNameThereIsNothingToSearch() {
        assertNull(ItemSearch.plan(List.of("X"), id -> false, SAME, ""));
        assertNull(ItemSearch.plan(List.of(), id -> false, SAME, null));
        assertNull(ItemSearch.plan(List.of(), id -> false, SAME, "§c"));
    }

    @Test
    void theCommandsCarryNoSlash() {
        Search bazaar = ItemSearch.plan(List.of("A"), id -> true, SAME, "A");
        Search auction = ItemSearch.plan(List.of("A"), id -> false, SAME, "A");
        assertTrue(bazaar.command().startsWith("bz "));
        assertTrue(auction.command().startsWith("ahs "));
    }
}
