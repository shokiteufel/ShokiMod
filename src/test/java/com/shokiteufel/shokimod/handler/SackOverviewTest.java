package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.handler.SackOverview.Entry;
import com.shokiteufel.shokimod.handler.SackOverview.Row;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Sack overview (2.9.15, Wunsch des Users: "alle Items von Other anzeigen, 10 pro Seite, mit Pfeiltasten blaettern, Insta Sell und Sell Order umstellen"): Rangfolge, Seiten, der
 * Tooltip und der Cache.
 */
class SackOverviewTest {

    private static Entry entry(String name, long amount, String... ids) {
        return new Entry(name, "§a", amount, List.of(ids));
    }

    /** Preise je Kennung: "A" 100, "B" 50, "C" 10; sonst keiner */
    private static double price(List<String> ids) {
        for (String id : ids) {
            switch (id) {
                case "A": return 100.0;
                case "B": return 50.0;
                case "C": return 10.0;
                default: break;
            }
        }
        return -1;
    }

    private static List<Row> rows(int n) {
        List<Row> out = new ArrayList<>();
        for (int i = 0; i < n; i++) out.add(new Row(entry("Item " + i, 1, "A"), 1.0, 1000 - i));
        return out;
    }

    // ------------------------------------------------------------------ Rangfolge

    @Test
    void theRankingIsByTheValueOfTheWholeItemTheBestFirst() {
        List<Row> ranked = SackOverview.rank(List.of(entry("Rich", 10, "A"), entry("Middle", 100, "B"), entry("Cheap", 1000, "C")), SackOverviewTest::price);
        assertEquals("Cheap", ranked.get(0).entry().name(), "1000 x 10 = 10000: viele billige Stuecke schlagen wenige teure");
        assertEquals("Middle", ranked.get(1).entry().name(), "100 x 50 = 5000");
        assertEquals("Rich", ranked.get(2).entry().name(), "10 x 100 = 1000");
    }

    @Test
    void theValueIsThePriceTimesTheAmount() {
        List<Row> ranked = SackOverview.rank(List.of(entry("A item", 3, "A")), SackOverviewTest::price);
        assertEquals(300L, ranked.get(0).value());
        assertEquals(100.0, ranked.get(0).unit());
    }

    @Test
    void anItemWithoutAPriceIsNotListed() {
        List<Row> ranked = SackOverview.rank(List.of(entry("Priced", 1, "A"), entry("No price", 5, "ZZZ"), entry("No ids", 5)), SackOverviewTest::price);
        assertEquals(1, ranked.size());
        assertEquals("Priced", ranked.get(0).entry().name());
    }

    @Test
    void anEmptyItemIsNotListed() {
        assertTrue(SackOverview.rank(List.of(entry("Zero", 0, "A")), SackOverviewTest::price).isEmpty());
    }

    @Test
    void aTieIsOrderedByNameSoThePagesDoNotJump() {
        List<Row> ranked = SackOverview.rank(List.of(entry("Zeta", 1, "A"), entry("Alpha", 1, "A")), SackOverviewTest::price);
        assertEquals("Alpha", ranked.get(0).entry().name());
        assertEquals("Zeta", ranked.get(1).entry().name());
    }

    @Test
    void theOthersBeginWithTheEleventh() {
        assertEquals(0, SackOverview.others(rows(10)).size(), "bis zu zehn zeigt Hypixel selbst");
        assertEquals(0, SackOverview.others(rows(3)).size());
        assertEquals(1, SackOverview.others(rows(11)).size());
        assertEquals("Item 10", SackOverview.others(rows(25)).get(0).entry().name());
        assertEquals(15, SackOverview.others(rows(25)).size());
    }

    // ------------------------------------------------------------------ Seiten

    @Test
    void thereAreTenItemsToAPage() {
        assertEquals(1, SackOverview.pageCount(0));
        assertEquals(1, SackOverview.pageCount(10));
        assertEquals(2, SackOverview.pageCount(11));
        assertEquals(2, SackOverview.pageCount(20));
        assertEquals(3, SackOverview.pageCount(21));
        assertEquals(1, SackOverview.pageCount(-4));
    }

    @Test
    void aPageHasTheRightItems() {
        List<Row> others = rows(25);
        assertEquals(10, SackOverview.slice(others, 0).size());
        assertEquals("Item 0", SackOverview.slice(others, 0).get(0).entry().name());
        assertEquals("Item 10", SackOverview.slice(others, 1).get(0).entry().name());
        assertEquals(5, SackOverview.slice(others, 2).size(), "die letzte Seite ist kuerzer");
        assertTrue(SackOverview.slice(List.of(), 0).isEmpty());
    }

    @Test
    void thePageStaysInsideTheList() {
        assertEquals(0, SackOverview.clampPage(-3, 25));
        assertEquals(2, SackOverview.clampPage(9, 25), "hinter der letzten Seite gilt die letzte");
        assertEquals(0, SackOverview.clampPage(5, 0));
        assertEquals("Item 20", SackOverview.slice(rows(25), 99).get(0).entry().name());
    }

    // ------------------------------------------------------------------ Tooltip

    @Test
    void theLinesGoRightBehindHypixelsLineOfTheOtherItems() {
        List<String> lines = List.of("Sell Sacks Now", "Instantly sell everything in your sacks on the Bazaar.", "",
                "20,040x Fine Aquamarine Gemstone for 751,508,944 coins", "5,499,365x Other items for 5,178,250,806 coins", "", "You earn: 8,897,076,711 coins");
        assertEquals(5, SackOverview.insertIndex(lines));
    }

    @Test
    void theLineIsFoundWithColourCodes() {
        assertEquals(1, SackOverview.insertIndex(List.of("§f5,499,365x Other items for §65,178,250,806 coins")));
        assertEquals(2, SackOverview.insertIndex(List.of("x", "§7§f5x Other items for 5 coins")));
    }

    @Test
    void withoutThatLineThereIsNoPlace() {
        assertEquals(-1, SackOverview.insertIndex(List.of("Sell Sacks Now", "20,040x Fine Aquamarine Gemstone for 751,508,944 coins")));
        assertEquals(-1, SackOverview.insertIndex(List.of()));
        assertEquals(-1, SackOverview.insertIndex(List.of("Other items for 5 coins")), "ohne Menge davor");
    }

    @Test
    void onlyTheButtonOfTheSacksIsMeant() {
        assertTrue(SackOverview.isSellSacks("Sell Sacks Now"));
        assertTrue(SackOverview.isSellSacks("§aSell Sacks Now"));
        assertTrue(SackOverview.isSellSacks("  sell sacks now  "));
        assertFalse(SackOverview.isSellSacks("Sell Inventory Now"));
        assertFalse(SackOverview.isSellSacks("Sacks"));
        assertFalse(SackOverview.isSellSacks(null));
    }

    @Test
    void thePageLinesShowRankAmountNameAndValue() {
        List<Row> page = SackOverview.slice(rows(25), 0);
        List<String> lines = SackOverview.pageLines(page, 11, 0, 25, false, 18);
        assertEquals(" ", lines.get(0), "eine leere Zeile davor");
        assertTrue(lines.get(1).contains("page §e1§8/§e3"), lines.get(1));
        assertTrue(lines.get(1).contains("25 items"), lines.get(1));
        assertTrue(lines.get(2).contains("#11"), lines.get(2));
        assertTrue(lines.get(2).contains("Item 0"), lines.get(2));
        assertTrue(lines.get(11).contains("#20"), lines.get(11));
        assertEquals(1 + 1 + 10 + 2, lines.size(), "leer, Ueberschrift, zehn Posten, Tasten, Herkunft");
        assertTrue(lines.get(lines.size() - 1).contains("From 18 sacks"), lines.get(lines.size() - 1));
    }

    @Test
    void theSecondPageStartsAtRankTwentyOne() {
        List<String> lines = SackOverview.pageLines(SackOverview.slice(rows(25), 1), 21, 1, 25, false, 3);
        assertTrue(lines.get(2).contains("#21"));
        assertTrue(lines.get(1).contains("page §e2§8/§e3"));
    }

    @Test
    void theKeyLineMarksTheChosenPrice() {
        List<String> insta = SackOverview.pageLines(rows(3), 11, 0, 3, false, 1);
        List<String> order = SackOverview.pageLines(rows(3), 11, 0, 3, true, 1);
        String instaKeys = insta.get(insta.size() - 2);
        String orderKeys = order.get(order.size() - 2);
        assertTrue(instaKeys.contains("§aInsta Sell §8/ §7Sell Order"), instaKeys);
        assertTrue(orderKeys.contains("§7Insta Sell §8/ §aSell Order"), orderKeys);
    }

    @Test
    void oneSackIsNotPluralised() {
        List<String> lines = SackOverview.pageLines(rows(2), 11, 0, 2, false, 1);
        assertTrue(lines.get(lines.size() - 1).contains("From 1 sack you opened"));
    }

    @Test
    void withNothingListedTheTooltipSaysHowToFillIt() {
        List<String> lines = SackOverview.pageLines(List.of(), 11, 0, 0, false, 0);
        assertTrue(lines.get(1).contains("open your sacks once"));
        assertEquals(2, lines.size());
        List<String> some = SackOverview.pageLines(List.of(), 11, 0, 0, false, 5);
        assertTrue(some.get(2).contains("5 read so far"));
    }

    // ------------------------------------------------------------------ Saecke

    @Test
    void theNameOfASackHasNoPage() {
        assertEquals("Fishing Sack", SackOverview.sackName("Fishing Sack (Page 1/2)"));
        assertEquals("Mining Sack", SackOverview.sackName("Mining Sack (2/3)"));
        assertEquals("Gemstones Sack", SackOverview.sackName("Gemstones Sack"));
        assertEquals("Gemstones Sack", SackOverview.sackName("§9Gemstones Sack"));
        assertEquals("", SackOverview.sackName(null));
    }

    @Test
    void thePagesOfOneSackCountAsOneSack() {
        Map<String, List<SackOverview.Stored>> sacks = new LinkedHashMap<>();
        sacks.put("Fishing Sack (Page 1/2)", List.of());
        sacks.put("Fishing Sack (Page 2/2)", List.of());
        sacks.put("Mining Sack", List.of());
        assertEquals(2, SackOverview.sacksRead(sacks));
        assertEquals(0, SackOverview.sacksRead(new LinkedHashMap<>()));
    }

    @Test
    void theEntriesOfAWindowLeaveOutEmptyOnes() {
        List<SackValue.Stack> stacks = List.of(new SackValue.Stack(10, "Raw Salmon", "§f", 4096, List.of("RAW_SALMON")), new SackValue.Stack(11, "Empty", "§f", 0, List.of("X")));
        List<Entry> entries = SackOverview.entriesOf(stacks);
        assertEquals(1, entries.size());
        assertEquals("Raw Salmon", entries.get(0).name());
        assertEquals(4096L, entries.get(0).amount());
    }

    // ------------------------------------------------------------------ Datei

    @Test
    void theCacheSurvivesWritingAndReading() {
        SackOverview.Store data = new SackOverview.Store();
        SackOverview.Stored stored = new SackOverview.Stored();
        stored.name = "Raw Salmon";
        stored.colour = "§f";
        stored.amount = 4096;
        stored.ids = List.of("RAW_SALMON");
        Map<String, List<SackOverview.Stored>> sacks = new LinkedHashMap<>();
        sacks.put("Fishing Sack (Page 1/2)", List.of(stored));
        data.profiles.put("abc", sacks);

        SackOverview.Store again = SackOverview.fromJson(SackOverview.toJson(data));
        SackOverview.Stored back = again.profiles.get("abc").get("Fishing Sack (Page 1/2)").get(0);
        assertEquals("Raw Salmon", back.name);
        assertEquals(4096L, back.amount);
        assertEquals(List.of("RAW_SALMON"), back.ids);
    }

    @Test
    void aBrokenOrEmptyFileGivesAnEmptyCache() {
        assertTrue(SackOverview.fromJson(null).profiles.isEmpty());
        assertTrue(SackOverview.fromJson("").profiles.isEmpty());
        assertTrue(SackOverview.fromJson("   ").profiles.isEmpty());
        assertTrue(SackOverview.fromJson("not json").profiles.isEmpty());
        assertTrue(SackOverview.fromJson("[1,2]").profiles.isEmpty());
        assertTrue(SackOverview.fromJson("{}").profiles.isEmpty());
        assertTrue(SackOverview.fromJson("{\"profiles\":null}").profiles.isEmpty());
    }

    // ------------------------------------------------------------------ Tasten

    @Test
    void aKeyCountsOnceWhenItGoesDown() {
        assertTrue(SackOverview.pressed(true, false));
        assertFalse(SackOverview.pressed(true, true), "gehalten zaehlt nicht");
        assertFalse(SackOverview.pressed(false, true));
        assertFalse(SackOverview.pressed(false, false));
    }
}
