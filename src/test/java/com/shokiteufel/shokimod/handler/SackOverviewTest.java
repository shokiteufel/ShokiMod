package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.handler.SackOverview.Entry;
import com.shokiteufel.shokimod.handler.SackOverview.Parsed;
import com.shokiteufel.shokimod.handler.SackOverview.Row;
import com.shokiteufel.shokimod.handler.SackOverview.Tagged;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Sack overview: Rangfolge, Seiten, Tooltip, die einheitliche Liste mit Hypixels eigenen Posten (2.9.20), das Zusammenführen der Quellen (Säcke, Scan von /pv, Hypixel), der Fuß und der Cache.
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

    private static Tagged tag(Entry entry, long at, int source) {
        return new Tagged(entry, at, source);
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

    // ------------------------------------------------------------------ feste Werte von Hypixel

    @Test
    void hypixelsOwnValueCountsInInstaSell() {
        Entry hypixel = new Entry("Fine Ruby Gemstone", "§9", 100, List.of("A"), 5_000L);
        List<Row> insta = SackOverview.rank(List.of(hypixel), SackOverviewTest::price, true);
        assertEquals(5_000L, insta.get(0).value(), "Hypixels Wert, nicht 100 x 100");
        assertEquals(50.0, insta.get(0).unit());
    }

    @Test
    void sellOrderUsesTheOwnPriceWhereThereIsOne() {
        Entry hypixel = new Entry("Fine Ruby Gemstone", "§9", 100, List.of("A"), 5_000L);
        assertEquals(10_000L, SackOverview.rank(List.of(hypixel), SackOverviewTest::price, false).get(0).value());
    }

    @Test
    void sellOrderFallsBackToHypixelsValueWithoutAPrice() {
        Entry hypixel = new Entry("Mystery", "§f", 10, List.of("ZZZ"), 777L);
        assertEquals(777L, SackOverview.rank(List.of(hypixel), SackOverviewTest::price, false).get(0).value());
    }

    @Test
    void withoutAFixedValueBothWaysAreTheSame() {
        List<Entry> entries = List.of(entry("A item", 3, "A"));
        assertEquals(SackOverview.rank(entries, SackOverviewTest::price, true).get(0).value(), SackOverview.rank(entries, SackOverviewTest::price, false).get(0).value());
        assertEquals(-1L, entries.get(0).fixedValue());
    }

    // ------------------------------------------------------------------ Seiten

    @Test
    void thereAreTenItemsToAPage() {
        assertEquals(1, SackOverview.pageCount(0));
        assertEquals(1, SackOverview.pageCount(10));
        assertEquals(2, SackOverview.pageCount(11));
        assertEquals(29, SackOverview.pageCount(288));
        assertEquals(1, SackOverview.pageCount(-4));
    }

    @Test
    void aPageHasTheRightItemsAndTheFirstPageStartsWithTheBest() {
        List<Row> all = rows(25);
        assertEquals(10, SackOverview.slice(all, 0).size());
        assertEquals("Item 0", SackOverview.slice(all, 0).get(0).entry().name(), "Seite 1 beginnt beim besten Posten");
        assertEquals("Item 10", SackOverview.slice(all, 1).get(0).entry().name());
        assertEquals(5, SackOverview.slice(all, 2).size(), "die letzte Seite ist kuerzer");
        assertTrue(SackOverview.slice(List.of(), 0).isEmpty());
    }

    @Test
    void thePageStaysInsideTheList() {
        assertEquals(0, SackOverview.clampPage(-3, 25));
        assertEquals(2, SackOverview.clampPage(9, 25), "hinter der letzten Seite gilt die letzte");
        assertEquals(0, SackOverview.clampPage(5, 0));
        assertEquals("Item 20", SackOverview.slice(rows(25), 99).get(0).entry().name());
    }

    // ------------------------------------------------------------------ Posten je Seite einstellbar

    @Test
    void theNumberPerPageStaysBetweenFiveAndTwenty() {
        assertEquals(5, SackOverview.clampPageSize(1));
        assertEquals(5, SackOverview.clampPageSize(5));
        assertEquals(12, SackOverview.clampPageSize(12));
        assertEquals(20, SackOverview.clampPageSize(20));
        assertEquals(20, SackOverview.clampPageSize(99));
        assertEquals(5, SackOverview.clampPageSize(-3));
    }

    @Test
    void theNumberOfPagesFollowsTheNumberPerPage() {
        assertEquals(58, SackOverview.pageCount(288, 5));
        assertEquals(29, SackOverview.pageCount(288, 10));
        assertEquals(15, SackOverview.pageCount(288, 20));
        assertEquals(1, SackOverview.pageCount(0, 5));
        assertEquals(2, SackOverview.pageCount(21, 20));
        assertEquals(29, SackOverview.pageCount(288), "ohne Angabe zehn");
    }

    @Test
    void aPageHasAsManyItemsAsChosen() {
        List<Row> all = rows(45);
        assertEquals(5, SackOverview.slice(all, 0, 5).size());
        assertEquals("Item 5", SackOverview.slice(all, 1, 5).get(0).entry().name());
        assertEquals(20, SackOverview.slice(all, 0, 20).size());
        assertEquals("Item 40", SackOverview.slice(all, 2, 20).get(0).entry().name());
        assertEquals(5, SackOverview.slice(all, 2, 20).size(), "die letzte Seite ist kuerzer");
        assertEquals(5, SackOverview.slice(all, 0, 1).size(), "unter fuenf gilt fuenf");
    }

    @Test
    void thePageIsKeptInsideTheListForEverySize() {
        assertEquals(57, SackOverview.clampPage(99, 288, 5));
        assertEquals(14, SackOverview.clampPage(99, 288, 20));
        assertEquals(0, SackOverview.clampPage(-1, 288, 5));
    }

    @Test
    void theFootSaysThePageNumberOfTheChosenSize() {
        List<String> foot = SackOverview.footerLines(2, 288, false, 16, 1, 1, List.of(), 16, -1L, false, 5);
        assertTrue(foot.get(1).contains("page §e3§8/§e58"), foot.get(1));
        assertTrue(foot.get(1).contains("288 items"), foot.get(1));
    }

    // ------------------------------------------------------------------ Tooltip

    @Test
    void theOtherItemsLineIsFound() {
        List<String> lines = List.of("Sell Sacks Now", "Instantly sell everything in your sacks on the Bazaar.", "",
                "20,040x Fine Aquamarine Gemstone for 751,508,944 coins", "5,499,365x Other items for 5,178,250,806 coins", "", "You earn: 8,897,076,711 coins");
        assertEquals(4, SackOverview.otherLineIndex(lines));
        assertEquals(0, SackOverview.otherLineIndex(List.of("§f5,499,365x Other items for §65,178,250,806 coins")));
        assertEquals(-1, SackOverview.otherLineIndex(List.of("Other items for 5 coins")), "ohne Menge davor");
        assertEquals(-1, SackOverview.otherLineIndex(List.of()));
    }

    @Test
    void onlyTheButtonOfTheSacksIsMeant() {
        assertTrue(SackOverview.isSellSacks("Sell Sacks Now"));
        assertTrue(SackOverview.isSellSacks("§aSell Sacks Now"));
        assertFalse(SackOverview.isSellSacks("Sell Inventory Now"));
        assertFalse(SackOverview.isSellSacks(null));
    }

    @Test
    void theRowsAreIndentedLikeHypixelsLines() {
        assertEquals(" ", SackOverview.indentOf(" 5,643,965x Other items for 5 coins"));
        assertEquals("  ", SackOverview.indentOf("§r  5x Other items"));
        assertEquals("", SackOverview.indentOf("5x Other items"));
        assertEquals("", SackOverview.indentOf(null));
    }

    @Test
    void theRowsAreInHypixelsFormat() {
        List<String> lines = SackOverview.rowLines(SackOverview.slice(rows(25), 0), " ");
        assertEquals(10, lines.size(), "zehn je Seite");
        assertEquals(" §a1§7x §aItem 0 §7for §61,000 coins", lines.get(0));
        assertEquals(" §a1§7x §aItem 9 §7for §6991 coins", lines.get(9));
        List<Row> one = List.of(new Row(entry("Clay", 1_708, "A"), 75_809.0, 129_479_000L));
        assertEquals("§a1,708§7x §aClay §7for §6129,479,000 coins", SackOverview.rowLines(one, "").get(0), "alle Stellen");
    }

    @Test
    void aNameWithoutAColourIsWhite() {
        List<Row> one = List.of(new Row(new Entry("Hay Bale", null, 83_088, List.of("A")), 1.4, 117_000_000L));
        assertTrue(SackOverview.rowLines(one, "").get(0).contains("§7x §fHay Bale"));
        assertTrue(SackOverview.rowLines(List.of(), " ").isEmpty());
    }

    // ------------------------------------------------------------------ Hypixels Zeilen

    @Test
    void aLineOfHypixelsListIsParsed() {
        Parsed p = SackOverview.parseItemLine(" 20,040x Fine Aquamarine Gemstone for 751,504,319 coins");
        assertNotNull(p);
        assertEquals(20_040L, p.amount());
        assertEquals("Fine Aquamarine Gemstone", p.name());
        assertEquals(751_504_319L, p.value());
    }

    @Test
    void colourCodesAreIgnoredWhenParsing() {
        Parsed p = SackOverview.parseItemLine("§a 2,021§7x §5Precursor Apparatus §7for §6484,882,703 coins");
        assertNotNull(p);
        assertEquals("Precursor Apparatus", p.name());
        assertEquals(2_021L, p.amount());
    }

    @Test
    void aSignBeforeTheNameStaysInTheName() {
        Parsed p = SackOverview.parseItemLine("20,040x ⛁ Fine Aquamarine Gemstone for 5 coins");
        assertNotNull(p);
        assertEquals("⛁ Fine Aquamarine Gemstone", p.name());
    }

    @Test
    void otherItemsAndJunkAreNoItem() {
        assertNull(SackOverview.parseItemLine("5,647,195x Other items for 5,191,142,476 coins"));
        assertNull(SackOverview.parseItemLine("You earn: 8,914,285,290 coins"));
        assertNull(SackOverview.parseItemLine("Click to sell!"));
        assertNull(SackOverview.parseItemLine("0x Thing for 5 coins"), "Menge null");
        assertNull(SackOverview.parseItemLine(""));
        assertNull(SackOverview.parseItemLine(null));
    }

    @Test
    void theItemLinesAreFoundBackwardsFromOtherItems() {
        List<String> plain = List.of("Sell Sacks Now", "Instantly sell everything.", "", "20x A for 5 coins", "30x B for 6 coins", "40x Other items for 7 coins", "", "You earn: 8 coins");
        assertEquals(3, SackOverview.firstItemLine(plain, 5));
        assertEquals(3, SackOverview.firstItemLine(List.of("a", "b", "c", "10x Other items for 7 coins"), 3), "keine Posten davor");
        assertEquals(0, SackOverview.firstItemLine(List.of("10x A for 7 coins", "10x Other items for 7 coins"), 1), "bis zum Anfang");
    }

    @Test
    void aColourIsTurnedIntoItsCode() {
        assertEquals("§9", SackOverview.legacyCodeOfRgb(0x5555FF));
        assertEquals("§6", SackOverview.legacyCodeOfRgb(0xFFAA00));
        assertEquals("§c", SackOverview.legacyCodeOfRgb(0xFF5555));
        assertEquals("§a", SackOverview.legacyCodeOfRgb(0x55FF55));
        assertEquals("§0", SackOverview.legacyCodeOfRgb(0x000000));
        assertEquals("§f", SackOverview.legacyCodeOfRgb(0xFFFFFF));
        assertEquals("§e", SackOverview.legacyCodeOfRgb(0xFFFF55));
        assertEquals("§9", SackOverview.legacyCodeOfRgb(0xFF5555FF), "ein Alphawert davor stoert nicht");
        assertEquals("§f", SackOverview.legacyCodeOfRgb(0x123456), "keine der sechzehn");
    }

    @Test
    void theColourOfTheNameIsTheColourOfItsPiece() {
        Component line = Component.literal("20,040x ").withStyle(ChatFormatting.GREEN)
                .append(Component.literal("Fine Aquamarine Gemstone").withStyle(ChatFormatting.BLUE))
                .append(Component.literal(" for 751 coins").withStyle(ChatFormatting.GRAY));
        assertEquals("§9", SackOverview.nameColourOf(line, "Fine Aquamarine Gemstone"));
    }

    @Test
    void aSignInAnotherColourBeforeTheNameDoesNotDecide() {
        Component line = Component.literal("5x ").withStyle(ChatFormatting.GREEN)
                .append(Component.literal("⛁ ").withStyle(ChatFormatting.AQUA))
                .append(Component.literal("Fine Ruby Gemstone").withStyle(ChatFormatting.BLUE))
                .append(Component.literal(" for 5 coins").withStyle(ChatFormatting.GRAY));
        assertEquals("§9", SackOverview.nameColourOf(line, "⛁ Fine Ruby Gemstone"), "das letzte Zeichen entscheidet");
    }

    @Test
    void withoutAColourOrWithoutTheNameItIsWhite() {
        assertEquals("§f", SackOverview.nameColourOf(Component.literal("5x Thing for 5 coins"), "Thing"));
        assertEquals("§f", SackOverview.nameColourOf(Component.literal("5x Thing for 5 coins").withStyle(ChatFormatting.RED), "Other"));
        assertEquals("§f", SackOverview.nameColourOf(Component.literal("x"), ""));
    }

    @Test
    void hypixelsLinesBecomeEntriesWithTheirOwnValue() {
        Component first = Component.literal("20,040x ").withStyle(ChatFormatting.GREEN)
                .append(Component.literal("Fine Aquamarine Gemstone").withStyle(ChatFormatting.BLUE))
                .append(Component.literal(" for 751,504,319 coins").withStyle(ChatFormatting.GRAY));
        Component second = Component.literal("2,021x Precursor Apparatus for 484,882,703 coins");
        Component other = Component.literal("5,647,195x Other items for 5,191,142,476 coins");
        List<Entry> entries = SackOverview.hypixelEntries(List.of(first, second, other), 0, 2, name -> List.of("ID_" + name));
        assertEquals(2, entries.size(), "die Zeile Other items zaehlt nicht");
        assertEquals("Fine Aquamarine Gemstone", entries.get(0).name());
        assertEquals("§9", entries.get(0).colour());
        assertEquals(20_040L, entries.get(0).amount());
        assertEquals(751_504_319L, entries.get(0).fixedValue());
        assertEquals(List.of("ID_Fine Aquamarine Gemstone"), entries.get(0).ids());
        assertEquals(484_882_703L, entries.get(1).fixedValue());
    }

    @Test
    void theNameOfAGemGetsTheFineIdWithoutAnySignOrCode() {
        assertEquals("Fine Ruby Gemstone", SackOverview.plainName("§9⛁ Fine Ruby Gemstone"));
        assertEquals(List.of("FINE_RUBY_GEM"), SackOverview.idsOfName("⛁ Fine Ruby Gemstone"));
        assertEquals("", SackOverview.plainName(null));
    }

    // ------------------------------------------------------------------ Zusammenführen

    @Test
    void theNameKeyIgnoresCodesSignsAndCase() {
        assertEquals("finerubygemstone", SackOverview.itemKey("§9⛁ Fine Ruby Gemstone"));
        assertEquals(SackOverview.itemKey("Fine Ruby Gemstone"), SackOverview.itemKey("⛁ fine ruby gemstone"));
        assertEquals("", SackOverview.itemKey(null));
    }

    @Test
    void theSameItemInTwoSacksCountsOnceWithTheNewerAmount() {
        // Ein Gegenstand hat einen Bestand, auch wenn zwei Säcke ihn zeigen: nicht 5 + 7, sondern der zuletzt gelesene Stand
        List<Entry> merged = SackOverview.mergeSources(List.of(tag(entry("Raw Salmon", 5, "B"), 100, SackOverview.WINDOW), tag(entry("Raw Salmon", 7, "B"), 200, SackOverview.WINDOW)));
        assertEquals(1, merged.size());
        assertEquals(7L, merged.get(0).amount());
        // die Reihenfolge in der Liste ändert nichts, und ein neuerer kleinerer Stand schlägt den älteren größeren
        merged = SackOverview.mergeSources(List.of(tag(entry("Raw Salmon", 9, "B"), 100, SackOverview.WINDOW), tag(entry("Raw Salmon", 4, "B"), 200, SackOverview.WINDOW)));
        assertEquals(4L, merged.get(0).amount());
        merged = SackOverview.mergeSources(List.of(tag(entry("Raw Salmon", 4, "B"), 200, SackOverview.WINDOW), tag(entry("Raw Salmon", 9, "B"), 100, SackOverview.WINDOW)));
        assertEquals(4L, merged.get(0).amount());
    }

    @Test
    void hunkOfBlueIceInTheEventsAndTheWinterSackIsNotDoubled() {
        // sack-cache.json des Users (8.12.): Events Sack 1.926 (07:10), Winter Sack 1.921 (4.12.), Scan 1.926 (07:08) - die Liste zeigte 1.926 + 1.921 = 3.847
        List<Entry> merged = SackOverview.mergeSources(List.of(
                tag(entry("Hunk of Blue Ice", 1_921, "I"), 100, SackOverview.WINDOW),
                tag(entry("Hunk of Blue Ice", 1_926, "I"), 300, SackOverview.WINDOW),
                tag(entry("Hunk of Blue Ice", 1_926, "I"), 200, SackOverview.SCAN)));
        assertEquals(1, merged.size());
        assertEquals(1_926L, merged.get(0).amount());
    }

    @Test
    void redGiftLeftInAnOldWinterSackIsGoneOnceTheEventsSackSaysZero() {
        // Events Sack (neu): 0; Winter Sack (4.12., alt): 19.319; der Scan kennt keinen Red Gift
        List<Entry> merged = SackOverview.mergeSources(List.of(
                tag(entry("Red Gift", 19_319, "R"), 100, SackOverview.WINDOW),
                tag(entry("Red Gift", 0, "R"), 300, SackOverview.WINDOW),
                tag(entry("Green Gift", 20_097, "G"), 200, SackOverview.SCAN)));
        assertEquals(1, merged.size());
        assertEquals("Green Gift", merged.get(0).name());
    }

    @Test
    void anItemMissingFromANewerScanIsGone() {
        // Nur der Scan ist neu (der Winter Sack wurde nicht wieder geöffnet): was er nicht nennt, gibt es nicht mehr
        List<Entry> merged = SackOverview.mergeSources(List.of(
                tag(entry("Red Gift", 19_319, "R"), 100, SackOverview.WINDOW),
                tag(entry("Green Gift", 20_097, "G"), 200, SackOverview.SCAN)));
        assertEquals(1, merged.size());
        assertEquals("Green Gift", merged.get(0).name());
    }

    @Test
    void anItemMissingFromAnOlderScanStays() {
        // Der Sack wurde nach dem Scan geöffnet: sein Gegenstand fehlt im Scan, weil er neu dazukam
        List<Entry> merged = SackOverview.mergeSources(List.of(
                tag(entry("Red Gift", 5, "R"), 300, SackOverview.WINDOW),
                tag(entry("Green Gift", 20_097, "G"), 200, SackOverview.SCAN)));
        assertEquals(2, merged.size());
        assertEquals(5L, merged.get(0).amount());
    }

    @Test
    void withoutAnyScanAllSackItemsStay() {
        List<Entry> merged = SackOverview.mergeSources(List.of(tag(entry("Red Gift", 19_319, "R"), 100, SackOverview.WINDOW)));
        assertEquals(1, merged.size());
        assertEquals(19_319L, merged.get(0).amount());
    }

    @Test
    void theScanWinsWhenItIsNewerThanTheSack() {
        List<Entry> merged = SackOverview.mergeSources(List.of(tag(entry("Coal", 5, "B"), 100, SackOverview.WINDOW), tag(entry("Coal", 9, "B"), 200, SackOverview.SCAN)));
        assertEquals(9L, merged.get(0).amount());
    }

    @Test
    void aSackOpenedAfterTheScanWins() {
        List<Entry> merged = SackOverview.mergeSources(List.of(tag(entry("Coal", 5, "B"), 300, SackOverview.WINDOW), tag(entry("Coal", 9, "B"), 200, SackOverview.SCAN)));
        assertEquals(5L, merged.get(0).amount());
    }

    @Test
    void atTheSameTimeTheScanWins() {
        List<Entry> merged = SackOverview.mergeSources(List.of(tag(entry("Coal", 5, "B"), 200, SackOverview.WINDOW), tag(entry("Coal", 9, "B"), 200, SackOverview.SCAN)));
        assertEquals(9L, merged.get(0).amount());
    }

    @Test
    void itemsOfOnlyOneSourceAreAllListed() {
        List<Entry> merged = SackOverview.mergeSources(List.of(tag(entry("Only sack", 1, "A"), 1, SackOverview.WINDOW), tag(entry("Only scan", 2, "B"), 1, SackOverview.SCAN)));
        assertEquals(2, merged.size());
        assertEquals("Only sack", merged.get(0).name(), "in der Reihenfolge des Erscheinens");
        assertEquals("Only scan", merged.get(1).name());
    }

    @Test
    void hypixelsOwnLineBeatsBothAndKeepsItsValue() {
        Entry hypixel = new Entry("⛁ Fine Ruby Gemstone", "§9", 100, List.of("FINE_RUBY_GEM"), 5_000L);
        List<Entry> merged = SackOverview.mergeSources(List.of(
                tag(new Entry("Fine Ruby Gemstone", "§9", 90, List.of("FINE_RUBY_GEM")), 100, SackOverview.WINDOW),
                tag(new Entry("Fine Ruby Gemstone", "§9", 95, List.of("FINE_RUBY_GEM")), 200, SackOverview.SCAN),
                tag(hypixel, 300, SackOverview.HYPIXEL)));
        assertEquals(1, merged.size(), "ein Posten je Name, auch mit dem Zeichen davor");
        assertEquals(100L, merged.get(0).amount());
        assertEquals(5_000L, merged.get(0).fixedValue());
    }

    @Test
    void anEmptiedItemInASackOpenedAfterTheScanDropsTheScanAmount() {
        // Red Gift: der Scan von /pv nennt 19.319, der danach geöffnete Events Sack hat 0 ("Empty sack!")
        List<Entry> merged = SackOverview.mergeSources(List.of(tag(entry("Red Gift", 19_319, "R"), 200, SackOverview.SCAN), tag(entry("Red Gift", 0, "R"), 300, SackOverview.WINDOW)));
        assertTrue(merged.isEmpty());
    }

    @Test
    void anEmptyItemInASackOpenedBeforeTheScanLeavesTheScanAmount() {
        List<Entry> merged = SackOverview.mergeSources(List.of(tag(entry("Red Gift", 0, "R"), 100, SackOverview.WINDOW), tag(entry("Red Gift", 19_319, "R"), 200, SackOverview.SCAN)));
        assertEquals(1, merged.size());
        assertEquals(19_319L, merged.get(0).amount());
    }

    @Test
    void anEmptyItemInOneSackDoesNotHideTheSameItemInAnother() {
        List<Entry> merged = SackOverview.mergeSources(List.of(tag(entry("Raw Salmon", 0, "B"), 300, SackOverview.WINDOW), tag(entry("Raw Salmon", 5, "B"), 300, SackOverview.WINDOW)));
        assertEquals(1, merged.size());
        assertEquals(5L, merged.get(0).amount());
    }

    @Test
    void hypixelsOwnLineStillBeatsAnEmptyWindow() {
        Entry hypixel = new Entry("Red Gift", "§c", 100, List.of("R"), 5_000L);
        List<Entry> merged = SackOverview.mergeSources(List.of(tag(entry("Red Gift", 0, "R"), 400, SackOverview.WINDOW), tag(hypixel, 300, SackOverview.HYPIXEL)));
        assertEquals(1, merged.size());
        assertEquals(100L, merged.get(0).amount());
    }

    @Test
    void anEmptyLineFromHypixelOrTheScanIsLeftOut() {
        assertTrue(SackOverview.mergeSources(List.of(tag(entry("Zero", 0, "A"), 1, SackOverview.SCAN), tag(entry("Zero", 0, "A"), 1, SackOverview.HYPIXEL))).isEmpty());
    }

    @Test
    void emptyItemsAreLeftOut() {
        assertTrue(SackOverview.mergeSources(List.of(tag(entry("Zero", 0, "A"), 1, SackOverview.WINDOW), tag(entry("   ", 5, "A"), 1, SackOverview.WINDOW))).isEmpty());
    }

    @Test
    void oneListFromAllThreeSourcesIsSortedByValue() {
        List<Entry> merged = SackOverview.mergeSources(List.of(
                tag(entry("Item A", 3, "A"), 1, SackOverview.WINDOW),
                tag(entry("Item C", 5, "C"), 1, SackOverview.SCAN),
                tag(new Entry("Fine Ruby Gemstone", "§9", 100, List.of("A"), 5_000L), 1, SackOverview.HYPIXEL),
                tag(entry("Fine Ruby Gemstone", 50, "A"), 1, SackOverview.WINDOW)));
        List<Row> ranked = SackOverview.rank(merged, SackOverviewTest::price, true);
        assertEquals(3, ranked.size(), "der doppelte Edelstein zaehlt einmal");
        assertEquals("Fine Ruby Gemstone", ranked.get(0).entry().name());
        assertEquals("Item A", ranked.get(1).entry().name());
        assertEquals("Item C", ranked.get(2).entry().name());
        assertEquals(5_000L + 300L + 50L, SackOverview.total(ranked));
    }

    @Test
    void oldGemRowsInRoughOrFlawedAreLegacy() {
        SackOverview.Stored rough = new SackOverview.Stored();
        rough.ids = List.of("ROUGH_RUBY_GEM");
        SackOverview.Stored flawed = new SackOverview.Stored();
        flawed.ids = List.of("FLAWED_JADE_GEM");
        SackOverview.Stored fine = new SackOverview.Stored();
        fine.ids = List.of("FINE_RUBY_GEM");
        SackOverview.Stored none = new SackOverview.Stored();
        SackOverview.Stored empty = new SackOverview.Stored();
        empty.ids = List.of();
        assertTrue(SackOverview.isLegacyGem(rough));
        assertTrue(SackOverview.isLegacyGem(flawed));
        assertFalse(SackOverview.isLegacyGem(fine));
        assertFalse(SackOverview.isLegacyGem(none));
        assertFalse(SackOverview.isLegacyGem(empty));
    }

    // ------------------------------------------------------------------ Fuß

    @Test
    void theFootShowsPageKeysAndBothTotals() {
        List<String> foot = SackOverview.footerLines(0, 288, false, 16, 8_909_372_465L, 8_100_000_000L, List.of(), 16, -1L, false);
        assertEquals(" ", foot.get(0), "eine Leerzeile hinter Hypixels Zeile");
        assertTrue(foot.get(1).contains("page §e1§8/§e29"), foot.get(1));
        assertTrue(foot.get(1).contains("288 items"), foot.get(1));
        assertTrue(foot.get(2).contains("↑ ↓"), foot.get(2));
        assertEquals("§aAll sacks opened", foot.get(3));
        assertEquals("§7Total: Insta Sell §68,909,372,465 coins", foot.get(4));
        assertEquals("§7Total: Sell Order §68,100,000,000 coins", foot.get(5));
        assertEquals("§8From 16 of 16 sacks you opened", foot.get(6));
        assertEquals(7, foot.size());
    }

    @Test
    void theSecondPageIsNamedInTheFoot() {
        assertTrue(SackOverview.footerLines(1, 25, false, 3, 1, 1, List.of(), 0, -1L, false).get(1).contains("page §e2§8/§e3"));
    }

    @Test
    void theKeyLineMarksTheChosenPrice() {
        String insta = SackOverview.footerLines(0, 3, false, 1, 1, 1, List.of(), 0, -1L, false).get(2);
        String order = SackOverview.footerLines(0, 3, true, 1, 1, 1, List.of(), 0, -1L, false).get(2);
        assertTrue(insta.contains("§aInsta Sell §8/ §7Sell Order"), insta);
        assertTrue(order.contains("§7Insta Sell §8/ §aSell Order"), order);
    }

    @Test
    void oneSackIsNotPluralised() {
        List<String> foot = SackOverview.footerLines(0, 2, false, 1, 1, 1, List.of(), 0, -1L, false);
        assertTrue(foot.get(foot.size() - 1).contains("From 1 sack you opened"));
    }

    @Test
    void withNoSackReadAndNoScanTheTooltipSaysHowToFillIt() {
        List<String> foot = SackOverview.footerLines(0, 0, false, 0, 0, 0, List.of(), 0, -1L, false);
        assertEquals(2, foot.size(), "keine Totals ohne Daten");
        assertTrue(foot.get(1).contains("Open your sacks once"));
        List<String> withPv = SackOverview.footerLines(0, 0, false, 0, 0, 0, List.of(), 0, -1L, true);
        assertEquals(3, withPv.size());
        assertEquals(SackOverview.PV_HINT, withPv.get(2));
    }

    @Test
    void theHintOnPvIsOnlyThereWhenTheModIs() {
        assertTrue(SackOverview.footerLines(0, 10, false, 5, 1, 1, List.of(), 0, -1L, true).contains(SackOverview.PV_HINT));
        assertFalse(SackOverview.footerLines(0, 10, false, 5, 1, 1, List.of(), 0, -1L, false).stream().anyMatch(l -> l.contains("/pv")));
    }

    @Test
    void withAScanTheFootNamesItAndDropsTheMissingSacks() {
        List<String> foot = SackOverview.footerLines(0, 288, false, 16, 1, 1, List.of("A Sack"), 18, 180_000L, true);
        assertTrue(foot.contains("§aFull scan from /pv (3 min ago)"), foot.toString());
        assertFalse(foot.stream().anyMatch(l -> l.contains("Not opened yet")), "der Scan kennt alle Saecke");
        assertFalse(foot.contains(SackOverview.PV_HINT), "der Scan ist schon da");
        assertEquals("§8Sacks you open later replace the scan's items", foot.get(foot.size() - 1));
    }

    @Test
    void aScanWithoutAnySackOpenedStillShowsTheList() {
        List<String> foot = SackOverview.footerLines(0, 5, false, 0, 1, 1, List.of(), 0, 10_000L, true);
        assertTrue(foot.get(1).contains("page"), foot.toString());
        assertTrue(foot.contains("§aFull scan from /pv (just now)"));
        assertFalse(foot.stream().anyMatch(l -> l.contains("Open your sacks once")));
    }

    @Test
    void theAgeOfTheScanIsSaidInWords() {
        assertEquals("just now", SackOverview.ageText(5_000L));
        assertEquals("1 min ago", SackOverview.ageText(60_000L));
        assertEquals("59 min ago", SackOverview.ageText(3_599_999L));
        assertEquals("1 h ago", SackOverview.ageText(3_600_000L));
        assertEquals("2 h ago", SackOverview.ageText(7_300_000L));
    }

    @Test
    void theMissingSacksAreNamedInRedWithTheirNumber() {
        List<String> foot = SackOverview.footerLines(0, 10, false, 16, 1, 1, List.of("Mining Sack", "Dungeon Sack"), 18, -1L, false);
        assertTrue(foot.contains("§cNot opened yet (2):"), foot.toString());
        assertTrue(foot.contains("§c- Mining Sack"), foot.toString());
        assertEquals("§8From 16 of 18 sacks you opened", foot.get(foot.size() - 1));
    }

    @Test
    void onlyTheFirstFewMissingSacksAreNamedTheRestIsACount() {
        List<String> nine = List.of("A Sack", "B Sack", "C Sack", "D Sack", "E Sack", "F Sack", "G Sack", "H Sack", "I Sack");
        List<String> lines = SackOverview.missingLines(nine);
        assertEquals("§cNot opened yet (9):", lines.get(0));
        assertEquals(1 + SackOverview.MISSING_LINES + 1, lines.size());
        assertEquals("§c… and 3 more", lines.get(lines.size() - 1));
        assertEquals(2, SackOverview.missingLines(List.of("A Sack")).size());
        assertEquals(List.of("§aAll sacks opened"), SackOverview.missingLines(List.of()));
        assertEquals(List.of("§aAll sacks opened"), SackOverview.missingLines(null));
    }

    @Test
    void theMissingSacksShowEvenWhenNoSackIsReadYet() {
        List<String> foot = SackOverview.footerLines(0, 0, false, 0, 0, 0, List.of("Mining Sack"), 1, -1L, false);
        assertTrue(foot.get(1).contains("Open your sacks once"), foot.toString());
        assertTrue(foot.contains("§c- Mining Sack"), foot.toString());
        assertFalse(foot.stream().anyMatch(l -> l.contains("Total:")));
    }

    @Test
    void theTotalIsTheSumOfAllValues() {
        assertEquals(0L, SackOverview.total(List.of()));
        assertEquals(3_000L - 3L, SackOverview.total(SackOverview.slice(rows(3), 0)), "1000 + 999 + 998");
    }

    // ------------------------------------------------------------------ Säcke

    @Test
    void theNameOfASackHasNoPage() {
        assertEquals("Fishing Sack", SackOverview.sackName("Fishing Sack (Page 1/2)"));
        assertEquals("Mining Sack", SackOverview.sackName("Mining Sack (2/3)"));
        assertEquals("Gemstones Sack", SackOverview.sackName("§9Gemstones Sack"));
        assertEquals("", SackOverview.sackName(null));
    }

    @Test
    void thePagesOfOneSackCountAsOneSackAndTheScanIsNoSack() {
        Map<String, List<SackOverview.Stored>> sacks = new LinkedHashMap<>();
        sacks.put("Fishing Sack (Page 1/2)", List.of());
        sacks.put("Fishing Sack (Page 2/2)", List.of());
        sacks.put("Mining Sack", List.of());
        assertEquals(2, SackOverview.sacksRead(sacks));
        sacks.put(SackOverview.PV_KEY, List.of());
        assertEquals(2, SackOverview.sacksRead(sacks), "der Scan von /pv zaehlt nicht als Sack");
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

    @Test
    void theEntriesWithEmptyOnesKeepTheEmptyItemsToo() {
        List<SackValue.Stack> stacks = List.of(new SackValue.Stack(10, "Raw Salmon", "§f", 4096, List.of("RAW_SALMON")), new SackValue.Stack(11, "Red Gift", "§c", 0, List.of("RED_GIFT")));
        List<Entry> entries = SackOverview.entriesWithEmpty(stacks);
        assertEquals(2, entries.size());
        assertEquals("Red Gift", entries.get(1).name());
        assertEquals(0L, entries.get(1).amount());
    }

    // ------------------------------------------------------------------ Namen der Säcke

    @Test
    void aTierWordInFrontOfASackNameIsLeftOutWhenComparing() {
        assertEquals("mining sack", SackOverview.normalize("Large Mining Sack"));
        assertEquals("combat sack", SackOverview.normalize("§aMedium Combat Sack "));
        assertEquals("fishing sack", SackOverview.normalize("Small Fishing Sack"));
        assertEquals("mining sack", SackOverview.normalize("Mining Sack"));
        assertEquals("enchanted mining sack", SackOverview.normalize("Enchanted Mining Sack"), "Enchanted ist ein eigener Sack");
        assertEquals("largest sack", SackOverview.normalize("Largest Sack"), "nur das ganze Wort");
        assertEquals("", SackOverview.normalize(null));
    }

    @Test
    void aLargeSackOfTheMenuIsReadWhenItsWindowHasNoTier() {
        List<String> owned = List.of("Large Mining Sack", "Large Combat Sack", "Gemstones Sack");
        Set<String> read = Set.of(SackOverview.normalize("Mining Sack"), SackOverview.normalize("Gemstones Sack"));
        assertEquals(List.of("Large Combat Sack"), SackOverview.missingSacks(owned, read));
        assertEquals(owned, SackOverview.missingSacks(owned, Set.of()), "ohne ein gelesenes Fenster fehlen alle");
        assertTrue(SackOverview.missingSacks(List.of(), Set.of("x")).isEmpty());
        assertTrue(SackOverview.missingSacks(null, Set.of("x")).isEmpty());
    }

    @Test
    void aSackButtonIsRecognisedByItsName() {
        assertEquals("Large Mining Sack", SackOverview.sackButtonName("Large Mining Sack"));
        assertEquals("Mining Sack", SackOverview.sackButtonName("§aMining Sack"));
        assertEquals("Enchanted Agronomy Sack", SackOverview.sackButtonName("  §9Enchanted Agronomy Sack "));
        assertNull(SackOverview.sackButtonName("Sack of Sacks"));
        assertNull(SackOverview.sackButtonName("Insert Inventory"));
        assertNull(SackOverview.sackButtonName(" Sack"));
        assertNull(SackOverview.sackButtonName(null));
    }

    @Test
    void theMenuIsRecognisedByItsTitle() {
        assertTrue(SackOverview.isMenuTitle("Sack of Sacks"));
        assertTrue(SackOverview.isMenuTitle("§aSack of Sacks (1/2)"));
        assertFalse(SackOverview.isMenuTitle("Fishing Sack"));
        assertFalse(SackOverview.isMenuTitle(null));
    }

    @Test
    void theOwnedSacksAreMergedWithoutDuplicates() {
        assertEquals(List.of("A Sack", "B Sack", "C Sack"), SackOverview.mergeOwned(List.of("A Sack", "B Sack"), List.of("b sack", "C Sack", "C Sack")));
        assertEquals(List.of("A Sack"), SackOverview.mergeOwned(null, List.of("A Sack", " ", "")));
        assertTrue(SackOverview.mergeOwned(null, null).isEmpty());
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
        stored.at = 12_345L;
        Map<String, List<SackOverview.Stored>> sacks = new LinkedHashMap<>();
        sacks.put("Fishing Sack (Page 1/2)", List.of(stored));
        data.profiles.put("abc", sacks);
        data.owned.put("abc", List.of("Large Mining Sack"));
        data.scanAt.put("abc", 99_000L);

        SackOverview.Store again = SackOverview.fromJson(SackOverview.toJson(data));
        SackOverview.Stored back = again.profiles.get("abc").get("Fishing Sack (Page 1/2)").get(0);
        assertEquals("Raw Salmon", back.name);
        assertEquals(4096L, back.amount);
        assertEquals(List.of("RAW_SALMON"), back.ids);
        assertEquals(12_345L, back.at);
        assertEquals(List.of("Large Mining Sack"), again.owned.get("abc"));
        assertEquals(99_000L, again.scanAt.get("abc"));
    }

    @Test
    void aBrokenOrOldFileStillReads() {
        assertTrue(SackOverview.fromJson(null).profiles.isEmpty());
        assertTrue(SackOverview.fromJson("not json").profiles.isEmpty());
        assertTrue(SackOverview.fromJson("{\"profiles\":null}").profiles.isEmpty());
        SackOverview.Store old = SackOverview.fromJson("{\"profiles\":{\"abc\":{}}}");
        assertTrue(old.owned.isEmpty());
        assertTrue(old.scanAt.isEmpty(), "Dateien vor 2.9.20 haben keinen Scan");
        SackOverview.Store explicit = SackOverview.fromJson("{\"profiles\":{},\"owned\":null,\"scanAt\":null}");
        assertTrue(explicit.owned.isEmpty());
        assertTrue(explicit.scanAt.isEmpty());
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
