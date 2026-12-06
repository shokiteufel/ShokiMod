package com.shokiteufel.shokimod.chat;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Die Namen hinter /ahs und /bz: wie aus Kennungen tippbare, sortierte Namen ohne Doppelte werden */
class SearchNamesTest {

    // ------------------------------------------------------------------ ein Name

    @Test
    void aNameLosesColourCodesAndSymbolsThatCannotBeTyped() {
        assertEquals("Glowstone Dust", SearchNames.clean("§aGlowstone Dust"));
        assertEquals("Flawed Citrine Gemstone", SearchNames.clean("⛚ Flawed Citrine Gemstone"), "Hypixel stellt manchen Namen ein Zeichen voran");
        assertEquals("Hyperion", SearchNames.clean("  Hyperion  "));
        assertEquals("Aspect of the End", SearchNames.clean("Aspect   of  the End"), "einfache Leerzeichen");
    }

    @Test
    void noNameGivesAnEmptyOne() {
        assertEquals("", SearchNames.clean(null));
        assertEquals("", SearchNames.clean(""));
        assertEquals("", SearchNames.clean("§a§l"));
        assertEquals("", SearchNames.clean("✪"));
    }

    // ------------------------------------------------------------------ die Liste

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
        // D ist gar nicht in der Tabelle: get gibt null
        assertEquals(List.of("Hyperion"), SearchNames.namesOf(List.of("A", "B", "C", "D"), names::get));
    }

    @Test
    void noIdsGiveNoNames() {
        assertTrue(SearchNames.namesOf(List.of(), id -> id).isEmpty());
    }

    // ------------------------------------------------------------------ Auktionshaus ohne die Ware des Basars (6.12.)

    @Test
    void whatTheBazaarSellsIsNotAnAuctionItem() {
        List<String> ids = List.of("ENCHANTED_BONE", "HYPERION", "ENCHANTED_COAL", "ASPECT_OF_THE_END");
        List<String> bazaar = List.of("ENCHANTED_BONE", "ENCHANTED_COAL");
        assertEquals(List.of("HYPERION", "ASPECT_OF_THE_END"), SearchNames.auctionIdsOf(ids, bazaar), "die Reihenfolge der Item-Liste bleibt");
    }

    @Test
    void theAuctionNamesLeaveOutEveryBazaarGood() {
        Map<String, String> names = Map.of("ENCHANTED_BONE", "Enchanted Bone", "HYPERION", "Hyperion", "ENCHANTED_COAL", "Enchanted Coal", "ASPECT_OF_THE_END", "Aspect of the End");
        List<String> out = SearchNames.auctionNamesOf(List.of("ENCHANTED_BONE", "HYPERION", "ENCHANTED_COAL", "ASPECT_OF_THE_END"),
                List.of("ENCHANTED_BONE", "ENCHANTED_COAL"), names::get, List.of("Enchanted Bone", "Enchanted Coal"));
        assertEquals(List.of("Aspect of the End", "Hyperion"), out, "im Auktionshaus keine Ware des Basars, sortiert wie sonst");
    }

    @Test
    void aBazaarNameIsLeftOutEvenIfTheItemListGivesItAnotherId() {
        // Die Item-Liste fuehrt die Ware unter einer Kennung, die der Basar nicht kennt; der Name ist derselbe
        Map<String, String> names = Map.of("ENCHANTED_RABBIT_FOOT_ITEM", "Enchanted Rabbit Foot", "HYPERION", "Hyperion");
        List<String> out = SearchNames.auctionNamesOf(List.of("ENCHANTED_RABBIT_FOOT_ITEM", "HYPERION"), List.of("ENCHANTED_RABBIT_FOOT"), names::get,
                List.of("enchanted rabbit foot"));
        assertEquals(List.of("Hyperion"), out, "Gross und Klein egal");
    }

    @Test
    void withoutTheBazaarListNothingCanBeTakenAway() {
        Map<String, String> names = Map.of("ENCHANTED_BONE", "Enchanted Bone", "HYPERION", "Hyperion");
        List<String> out = SearchNames.auctionNamesOf(List.of("ENCHANTED_BONE", "HYPERION"), List.of(), names::get, List.of());
        assertEquals(List.of("Enchanted Bone", "Hyperion"), out, "solange der Basar nicht geladen ist, steht die ganze Liste da");
    }

    @Test
    void theAuctionNamesOfNothingAreNothing() {
        assertTrue(SearchNames.auctionNamesOf(List.of(), List.of("ENCHANTED_BONE"), id -> id, List.of("Enchanted Bone")).isEmpty());
        assertTrue(SearchNames.auctionIdsOf(List.of(), List.of()).isEmpty());
    }

    @Test
    void theBazaarNamesStayTheOnesOfTheBazaarAlone() {
        // Die Liste des Basars wird aus den Kennungen des Basars gebaut und von der des Auktionshauses nicht beruehrt
        Map<String, String> names = Map.of("ENCHANTED_BONE", "Enchanted Bone", "ENCHANTED_COAL", "Enchanted Coal");
        assertEquals(List.of("Enchanted Bone", "Enchanted Coal"), SearchNames.namesOf(List.of("ENCHANTED_BONE", "ENCHANTED_COAL"), names::get));
    }

    @Test
    void theListIsACopyThatCanBeKept() {
        List<String> out = SearchNames.namesOf(List.of("A"), id -> "Hyperion");
        out.add("Other");   // eine eigene Liste: darf man aendern, ohne dass die Quelle sich aendert
        assertEquals(2, out.size());
    }
}
