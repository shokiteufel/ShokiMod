package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.handler.SackOverview.Entry;
import com.shokiteufel.shokimod.handler.SackOverview.Row;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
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
    void theRowsGoRightBeforeHypixelsLineOfTheOtherItems() {
        List<String> lines = List.of("Sell Sacks Now", "Instantly sell everything in your sacks on the Bazaar.", "",
                "20,040x Fine Aquamarine Gemstone for 751,508,944 coins", "5,499,365x Other items for 5,178,250,806 coins", "", "You earn: 8,897,076,711 coins");
        assertEquals(4, SackOverview.otherLineIndex(lines));
    }

    @Test
    void theLineIsFoundWithColourCodes() {
        assertEquals(0, SackOverview.otherLineIndex(List.of("§f5,499,365x Other items for §65,178,250,806 coins")));
        assertEquals(1, SackOverview.otherLineIndex(List.of("x", "§7§f5x Other items for 5 coins")));
    }

    @Test
    void withoutThatLineThereIsNoPlace() {
        assertEquals(-1, SackOverview.otherLineIndex(List.of("Sell Sacks Now", "20,040x Fine Aquamarine Gemstone for 751,508,944 coins")));
        assertEquals(-1, SackOverview.otherLineIndex(List.of()));
        assertEquals(-1, SackOverview.otherLineIndex(List.of("Other items for 5 coins")), "ohne Menge davor");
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
    void theRowsAreIndentedLikeHypixelsLines() {
        assertEquals(" ", SackOverview.indentOf(" 5,643,965x Other items for 5 coins"));
        assertEquals("  ", SackOverview.indentOf("§r  5x Other items"));
        assertEquals("", SackOverview.indentOf("5x Other items"));
        assertEquals("", SackOverview.indentOf(null));
        assertEquals("", SackOverview.indentOf(""));
    }

    @Test
    void theRowsContinueHypixelsListInItsFormat() {
        List<String> lines = SackOverview.rowLines(SackOverview.slice(rows(25), 0), " ");
        assertEquals(10, lines.size(), "zehn je Seite");
        assertEquals(" §a1§7x §aItem 0 §7for §61,000 coins", lines.get(0), "Menge, Name in der Farbe, Wert mit allen Stellen");
        assertEquals(" §a1§7x §aItem 9 §7for §6991 coins", lines.get(9));
    }

    @Test
    void theValueHasAllItsDigitsNotAnAbbreviation() {
        List<Row> one = List.of(new Row(entry("Clay", 1_708, "A"), 75_809.0, 129_479_000L));
        assertEquals("§a1,708§7x §aClay §7for §6129,479,000 coins", SackOverview.rowLines(one, "").get(0));
    }

    @Test
    void aNameWithoutAColourIsWhite() {
        List<Row> one = List.of(new Row(new Entry("Hay Bale", null, 83_088, List.of("A")), 1.4, 117_000_000L));
        assertTrue(SackOverview.rowLines(one, "").get(0).contains("§7x §fHay Bale"), SackOverview.rowLines(one, "").get(0));
        List<Row> blank = List.of(new Row(new Entry("Hay Bale", " ", 83_088, List.of("A")), 1.4, 117_000_000L));
        assertTrue(SackOverview.rowLines(blank, "").get(0).contains("§7x §fHay Bale"));
    }

    @Test
    void anEmptyPageGivesNoRows() {
        assertTrue(SackOverview.rowLines(List.of(), " ").isEmpty());
    }

    @Test
    void theFootShowsPageKeysAndBothTotals() {
        List<String> foot = SackOverview.footerLines(0, 279, false, 16, 8_909_372_465L, 8_100_000_000L, List.of(), 16);
        assertEquals(" ", foot.get(0), "eine Leerzeile hinter Hypixels Zeile");
        assertTrue(foot.get(1).contains("page §e1§8/§e28"), foot.get(1));
        assertTrue(foot.get(1).contains("279 more items"), foot.get(1));
        assertTrue(foot.get(2).contains("↑ ↓"), foot.get(2));
        assertEquals("§aAll sacks opened", foot.get(3));
        assertEquals("§7Total: Insta Sell §68,909,372,465 coins", foot.get(4));
        assertEquals("§7Total: Sell Order §68,100,000,000 coins", foot.get(5));
        assertEquals("§8From 16 of 16 sacks you opened", foot.get(6));
        assertEquals(7, foot.size());
    }

    @Test
    void theSecondPageIsNamedInTheFoot() {
        assertTrue(SackOverview.footerLines(1, 25, false, 3, 1, 1, List.of(), 0).get(1).contains("page §e2§8/§e3"));
    }

    @Test
    void theKeyLineMarksTheChosenPrice() {
        String insta = SackOverview.footerLines(0, 3, false, 1, 1, 1, List.of(), 0).get(2);
        String order = SackOverview.footerLines(0, 3, true, 1, 1, 1, List.of(), 0).get(2);
        assertTrue(insta.contains("§aInsta Sell §8/ §7Sell Order"), insta);
        assertTrue(order.contains("§7Insta Sell §8/ §aSell Order"), order);
    }

    @Test
    void oneSackIsNotPluralised() {
        List<String> foot = SackOverview.footerLines(0, 2, false, 1, 1, 1, List.of(), 0);
        assertTrue(foot.get(foot.size() - 1).contains("From 1 sack you opened"));
    }

    @Test
    void withNoSackReadTheTooltipSaysHowToFillIt() {
        List<String> foot = SackOverview.footerLines(0, 0, false, 0, 0, 0, List.of(), 0);
        assertEquals(2, foot.size(), "keine Totals ohne gelesenen Sack");
        assertTrue(foot.get(1).contains("Open your sacks once"));
    }

    @Test
    void withNothingBeyondTheTenTheTotalsStillShow() {
        List<String> foot = SackOverview.footerLines(0, 0, false, 5, 7, 6, List.of(), 0);
        assertTrue(foot.get(1).contains("Nothing beyond the best 10"), foot.get(1));
        assertTrue(foot.stream().anyMatch(l -> l.contains("Total: Insta Sell §67 coins")));
        assertTrue(foot.stream().anyMatch(l -> l.contains("Total: Sell Order §66 coins")));
        assertFalse(foot.stream().anyMatch(l -> l.contains("↑ ↓")), "ohne Posten gibt es nichts umzustellen");
    }

    // ------------------------------------------------------------------ fehlende Saecke

    @Test
    void theMissingSacksAreNamedInRedWithTheirNumber() {
        List<String> foot = SackOverview.footerLines(0, 10, false, 16, 1, 1, List.of("Mining Sack", "Dungeon Sack"), 18);
        assertTrue(foot.contains("§cNot opened yet (2):"), foot.toString());
        assertTrue(foot.contains("§c- Mining Sack"), foot.toString());
        assertTrue(foot.contains("§c- Dungeon Sack"), foot.toString());
        assertEquals("§8From 16 of 18 sacks you opened", foot.get(foot.size() - 1));
        assertFalse(foot.contains("§aAll sacks opened"));
    }

    @Test
    void onlyTheFirstFewMissingSacksAreNamedTheRestIsACount() {
        List<String> nine = List.of("A Sack", "B Sack", "C Sack", "D Sack", "E Sack", "F Sack", "G Sack", "H Sack", "I Sack");
        List<String> lines = SackOverview.missingLines(nine);
        assertEquals("§cNot opened yet (9):", lines.get(0));
        assertEquals(1 + SackOverview.MISSING_LINES + 1, lines.size());
        assertEquals("§c- F Sack", lines.get(SackOverview.MISSING_LINES));
        assertEquals("§c… and 3 more", lines.get(lines.size() - 1));
        assertEquals(2, SackOverview.missingLines(List.of("A Sack")).size(), "ein fehlender: Ueberschrift und ein Name, keine Restzeile");
    }

    @Test
    void withNothingMissingAGreenLineSaysSo() {
        assertEquals(List.of("§aAll sacks opened"), SackOverview.missingLines(List.of()));
        assertEquals(List.of("§aAll sacks opened"), SackOverview.missingLines(null));
    }

    @Test
    void withoutTheMenuReadTheTooltipSaysHowToSeeWhichAreMissing() {
        List<String> foot = SackOverview.footerLines(0, 10, false, 5, 1, 1, List.of(), 0);
        assertTrue(foot.stream().anyMatch(l -> l.contains("Open /sacks once")), foot.toString());
        assertFalse(foot.contains("§aAll sacks opened"), "ohne Menue weiss man nicht, ob alle gelesen sind");
    }

    @Test
    void theMissingSacksShowEvenWhenNoSackIsReadYet() {
        List<String> foot = SackOverview.footerLines(0, 0, false, 0, 0, 0, List.of("Mining Sack"), 1);
        assertTrue(foot.get(1).contains("Open your sacks once"), foot.toString());
        assertTrue(foot.contains("§c- Mining Sack"), foot.toString());
        assertFalse(foot.stream().anyMatch(l -> l.contains("Total:")), "keine Totals ohne gelesenen Sack");
    }

    @Test
    void aSackButtonIsRecognisedByItsName() {
        assertEquals("Mining Sack", SackOverview.sackButtonName("Mining Sack"));
        assertEquals("Mining Sack", SackOverview.sackButtonName("§aMining Sack"));
        assertEquals("Enchanted Agronomy Sack", SackOverview.sackButtonName("  §9Enchanted Agronomy Sack "));
        assertEquals("Gemstones Sack", SackOverview.sackButtonName("Gemstones Sack"));
    }

    @Test
    void otherButtonsAreNoSack() {
        assertNull(SackOverview.sackButtonName("Sack of Sacks"));
        assertNull(SackOverview.sackButtonName("Insert Inventory"));
        assertNull(SackOverview.sackButtonName("Close"));
        assertNull(SackOverview.sackButtonName(" Sack"), "nur das Wort, kein Name");
        assertNull(SackOverview.sackButtonName("Sack"));
        assertNull(SackOverview.sackButtonName(null));
    }

    @Test
    void theMenuIsRecognisedByItsTitle() {
        assertTrue(SackOverview.isMenuTitle("Sack of Sacks"));
        assertTrue(SackOverview.isMenuTitle("§aSack of Sacks"));
        assertTrue(SackOverview.isMenuTitle("Sack of Sacks (1/2)"));
        assertFalse(SackOverview.isMenuTitle("Fishing Sack"));
        assertFalse(SackOverview.isMenuTitle("Sacks"));
        assertFalse(SackOverview.isMenuTitle(null));
    }

    @Test
    void namesAreComparedWithoutCaseOrCodes() {
        assertEquals("mining sack", SackOverview.normalize("§aMining Sack "));
        assertEquals("", SackOverview.normalize(null));
    }

    @Test
    void aSackIsMissingUntilItsWindowWasRead() {
        List<String> owned = List.of("Mining Sack", "Dungeon Sack", "Fishing Sack");
        assertEquals(List.of("Dungeon Sack"), SackOverview.missingSacks(owned, Set.of("mining sack", "fishing sack")));
        assertEquals(owned, SackOverview.missingSacks(owned, Set.of()), "ohne ein gelesenes Fenster fehlen alle");
        assertTrue(SackOverview.missingSacks(owned, Set.of("mining sack", "dungeon sack", "fishing sack")).isEmpty());
        assertTrue(SackOverview.missingSacks(List.of(), Set.of("x")).isEmpty());
        assertTrue(SackOverview.missingSacks(null, Set.of("x")).isEmpty());
    }

    @Test
    void thePagesOfAReadSackCountAsRead() {
        Map<String, List<SackOverview.Stored>> sacks = new LinkedHashMap<>();
        sacks.put("Fishing Sack (Page 1/2)", List.of());
        Set<String> read = new java.util.HashSet<>();
        for (String key : sacks.keySet()) read.add(SackOverview.normalize(SackOverview.sackName(key)));
        assertTrue(SackOverview.missingSacks(List.of("Fishing Sack"), read).isEmpty());
    }

    @Test
    void theOwnedSacksAreMergedWithoutDuplicates() {
        assertEquals(List.of("A Sack", "B Sack", "C Sack"), SackOverview.mergeOwned(List.of("A Sack", "B Sack"), List.of("b sack", "C Sack", "C Sack")));
        assertEquals(List.of("A Sack"), SackOverview.mergeOwned(null, List.of("A Sack", " ", "")));
        assertEquals(List.of("A Sack"), SackOverview.mergeOwned(List.of("A Sack"), null));
        assertTrue(SackOverview.mergeOwned(null, null).isEmpty());
    }

    @Test
    void theOwnedSacksSurviveWritingAndReading() {
        SackOverview.Store data = new SackOverview.Store();
        data.owned.put("abc", List.of("Mining Sack", "Fishing Sack"));
        SackOverview.Store again = SackOverview.fromJson(SackOverview.toJson(data));
        assertEquals(List.of("Mining Sack", "Fishing Sack"), again.owned.get("abc"));
    }

    @Test
    void aFileFromBeforeHasNoOwnedSacksButStillReads() {
        SackOverview.Store old = SackOverview.fromJson("{\"profiles\":{\"abc\":{}}}");
        assertTrue(old.owned.isEmpty());
        SackOverview.Store explicit = SackOverview.fromJson("{\"profiles\":{},\"owned\":null}");
        assertTrue(explicit.owned.isEmpty());
    }

    @Test
    void theTotalIsTheSumOfAllValues() {
        assertEquals(0L, SackOverview.total(List.of()));
        assertEquals(3_000L - 3L, SackOverview.total(SackOverview.slice(rows(3), 0)), "1000 + 999 + 998");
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
