package com.shokiteufel.shokimod.chat;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Chat > Tab Complete > /gfs Sack: the items that fit into a sack, and what their names look like. */
class SackItemsTest {

    // ---- the bundled list

    @Test
    void theBundledListHoldsEveryItemOfTheSacks() {
        List<String> ids = SackItems.bundledIds();
        assertEquals(681, ids.size(), "Stand 28.11.2026: 681 Gegenstaende in 34 Sacks (NotEnoughUpdates)");
        assertEquals(new ArrayList<>(new TreeSet<>(ids)), ids, "sorted and without duplicates");
        for (String id : List.of("COAL", "ENCHANTED_COAL", "OIL_BARREL", "UMBER_KEY", "TUNGSTEN_KEY", "MITHRIL_ORE", "CARROT_ITEM", "INK_SACK-3")) {
            assertTrue(ids.contains(id), id + " is missing");
        }
        for (String id : ids) {
            assertFalse(id.startsWith("#") || id.isBlank(), "comments and blank lines are not read: '" + id + "'");
            assertEquals(id.trim(), id, id);
        }
    }

    // ---- from the network

    @Test
    void theDownloadYieldsTheIdsOfAllSacksOnce() {
        JsonObject root = JsonParser.parseString("{\"sacks\":{\"Agronomy\":{\"item\":\"LARGE_AGRONOMY_SACK\",\"contents\":[\"CACTUS\",\"CARROT_ITEM\"]},"
                + "\"Enchanted Agronomy\":{\"contents\":[\"CARROT_ITEM\",\"ENCHANTED_CACTUS\"]},\"Broken\":{\"contents\":5},\"Empty\":{},\"Text\":\"x\"}}").getAsJsonObject();
        Map<String, Boolean> ids = SackItems.parse(root);
        assertEquals(Set.of("CACTUS", "CARROT_ITEM", "ENCHANTED_CACTUS"), ids.keySet());
    }

    @Test
    void anUnexpectedAnswerYieldsNothingSoTheCopyInsideTheModStays() {
        assertTrue(SackItems.parse(JsonParser.parseString("{}").getAsJsonObject()).isEmpty());
        assertTrue(SackItems.parse(JsonParser.parseString("{\"sacks\":[]}").getAsJsonObject()).isEmpty());
        assertTrue(SackItems.parse(JsonParser.parseString("{\"sacks\":{\"A\":{\"contents\":[\"\",\"  \",null]}}}").getAsJsonObject()).isEmpty());
    }

    // ---- the names

    @Test
    void theNameIsTheDisplayNameInCapitalsWithoutSpecialCharacters() {
        // Hypixel's list writes "INK_SACK:3", the NEU data "INK_SACK-3": both are asked
        Map<String, String> shown = Map.of("INK_SACK:3", "Cocoa Beans", "ENCHANTED_COAL", "Enchanted Coal", "WEIRD", "⚚ Odd  ❤Item ");
        assertEquals("COCOA BEANS", SackItems.realName("INK_SACK-3", shown::get));
        assertEquals("ENCHANTED COAL", SackItems.realName("ENCHANTED_COAL", shown::get));
        assertEquals("ODD ITEM", SackItems.realName("WEIRD", shown::get), "ASCII only, single spaces, as in SkyHanni");
    }

    @Test
    void withoutADisplayNameTheIdStandsInItsPlace() {
        // As long as Hypixel's item list is not loaded: "MITHRIL ORE" instead of "MITHRIL" - Hypixel accepts both
        assertEquals("MITHRIL ORE", SackItems.realName("MITHRIL_ORE", id -> null));
        assertEquals("INK SACK 3", SackItems.realName("INK_SACK-3", id -> ""));
    }

    @Test
    void theNamesAreSortedWithoutDuplicatesAndTheSuggestionsUseUnderscores() {
        List<String> ids = List.of("OIL_BARREL", "ENCHANTED_COAL", "COAL", "COAL_ALIAS");
        Map<String, String> shown = Map.of("COAL_ALIAS", "Coal");
        Set<String> real = SackItems.realNames(ids, shown::get);
        assertEquals(List.of("COAL", "ENCHANTED COAL", "OIL BARREL"), new ArrayList<>(real), "two items with the same name: one name");
        assertEquals(List.of("COAL", "ENCHANTED_COAL", "OIL_BARREL"), SackItems.suggestionNames(real));
    }

    @Test
    void everyBundledItemGetsANameWithoutTheHelpOfTheNetwork() {
        Set<String> real = SackItems.realNames(SackItems.bundledIds(), id -> null);
        assertTrue(real.size() > 600, "around 680 names: " + real.size());
        for (String name : real) {
            assertFalse(name.isBlank());
            assertEquals(name, name.toUpperCase(java.util.Locale.ROOT), name);
            assertFalse(name.contains("_") || name.contains("  ") || name.startsWith(" ") || name.endsWith(" "), "'" + name + "'");
        }
        assertTrue(real.contains("ENCHANTED COAL"));
        List<String> suggestions = SackItems.suggestionNames(real);
        assertTrue(suggestions.contains("ENCHANTED_COAL"));
        assertFalse(suggestions.stream().anyMatch(s -> s.contains(" ")), "there is no space in the suggestions");
    }

    @Test
    void theLiveListWorksEvenWhenTheDownloadSideCannotRun() {
        // No Fabric runs in the test: the cache of the network list and Hypixel's name list cannot be read (no config folder). The bundled
        // list has to apply anyway - and right on the first call, not only on the second
        Set<String> real = SackItems.realNames();
        assertTrue(real.size() > 600, "around 680 names: " + real.size());
        assertTrue(real.contains("ENCHANTED COAL"));
        assertTrue(real.contains("OIL BARREL"));
        assertTrue(SackItems.suggestionNames().contains("OIL_BARREL"));
    }

    @Test
    void theOldBugIsGone() {
        // 2.6.6 and before: "ench" also matched BEAR_BENCH, because all 5,655 items were searched. No sack takes a bench
        List<String> suggestions = SackItems.suggestionNames(SackItems.realNames(SackItems.bundledIds(), id -> null));
        assertFalse(suggestions.contains("BEAR_BENCH"));
        assertFalse(suggestions.contains("CARPENTRY_BENCH"));
        assertTrue(suggestions.contains("ENCHANTED_COAL"));
    }
}
