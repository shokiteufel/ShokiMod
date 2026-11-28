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

    @Test
    void theListIsACopyThatCanBeKept() {
        List<String> out = SearchNames.namesOf(List.of("A"), id -> "Hyperion");
        out.add("Other");   // eine eigene Liste: darf man aendern, ohne dass die Quelle sich aendert
        assertEquals(2, out.size());
    }
}
