package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.handler.HuntingBoxValue.Page;
import com.shokiteufel.shokimod.handler.HuntingBoxValue.Report;
import com.shokiteufel.shokimod.handler.SackValue.Stack;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Hunting Box value: ob ein Fenster die Hunting Box ist, wie die Menge gelesen wird, wie die Summen ueber die Seiten entstehen und was in der Beschreibung steht */
class HuntingBoxValueTest {

    private static Stack shard(int slot, String name, long amount) {
        return new Stack(slot, name, "§f", amount, List.of(name));
    }

    private static SackValue.Prices prices(Map<String, Double> byName) {
        return ids -> {
            for (String id : ids) {
                Double price = byName.get(id);
                if (price != null) return price;
            }
            return 0;
        };
    }

    // ------------------------------------------------------------------ der Titel

    @Test
    void theTitleOfTheHuntingBoxIsRecognisedWithOrWithoutAPage() {
        assertTrue(HuntingBoxValue.isBoxTitle("Hunting Box"));
        assertTrue(HuntingBoxValue.isBoxTitle("(1/5) Hunting Box"));
        assertTrue(HuntingBoxValue.isBoxTitle("(5/5) Hunting Box "));
        assertTrue(HuntingBoxValue.isBoxTitle("hunting box"), "Gross und Klein egal");
    }

    @Test
    void otherWindowsAreNotTheHuntingBox() {
        assertFalse(HuntingBoxValue.isBoxTitle("Fusion Box"));
        assertFalse(HuntingBoxValue.isBoxTitle("Attribute Menu"));
        assertFalse(HuntingBoxValue.isBoxTitle("Fishing Sack"));
        assertFalse(HuntingBoxValue.isBoxTitle("Hunting Box Settings"));
        assertFalse(HuntingBoxValue.isBoxTitle("(a/b) Hunting Box"));
        assertFalse(HuntingBoxValue.isBoxTitle(""));
        assertFalse(HuntingBoxValue.isBoxTitle(null));
    }

    @Test
    void thePageAndTheNumberOfPagesComeFromTheTitle() {
        assertArrayEquals(new int[] {2, 5}, HuntingBoxValue.pagesOf("(2/5) Hunting Box"));
        assertArrayEquals(new int[] {1, 5}, HuntingBoxValue.pagesOf("(1/5) Hunting Box"));
        assertArrayEquals(new int[] {1, 0}, HuntingBoxValue.pagesOf("Hunting Box"), "ohne Angabe: eine Seite, die Zahl ist unbekannt");
        assertNull(HuntingBoxValue.pagesOf("Fusion Box"));
        assertNull(HuntingBoxValue.pagesOf(null));
    }

    // ------------------------------------------------------------------ die Menge

    @Test
    void theAmountIsTheNumberOfTheOwnedLine() {
        assertEquals(567L, HuntingBoxValue.ownedOf(List.of("Strongarm", "Arctic Family", "Owned: 567 Shards", "Attribute Maxed!")));
        assertEquals(1L, HuntingBoxValue.ownedOf(List.of("Owned: 1 Shard")));
        assertEquals(1_234L, HuntingBoxValue.ownedOf(List.of("Owned: 1,234 Shards")), "Tausenderkomma");
        assertEquals(0L, HuntingBoxValue.ownedOf(List.of("Owned: 0 Shards")));
    }

    @Test
    void withoutAnOwnedLineThereIsNoAmount() {
        assertEquals(-1L, HuntingBoxValue.ownedOf(List.of("Click to open!")));
        assertEquals(-1L, HuntingBoxValue.ownedOf(List.of()));
        assertEquals(-1L, HuntingBoxValue.ownedOf(null));
        assertEquals(-1L, HuntingBoxValue.ownedOf(List.of("Owned: many Shards")));
        assertEquals(-1L, HuntingBoxValue.ownedOf(List.of("Stored: 31,441/155.2k")), "die Zeile eines Sacks ist keine Shard-Menge");
        assertEquals(-1L, HuntingBoxValue.ownedOf(List.of("Owned: 99999999999999999999999 Shards")), "eine absurd lange Zahl gibt -1 statt eines Fehlers");
    }

    // ------------------------------------------------------------------ der Code und die Kennungen

    @Test
    void theCodeIsTheIdInTheLastLineOfTheDescription() {
        assertEquals("C14", HuntingBoxValue.codeOf(List.of("Bogged", "Owned: 4,924 Shards", "COMMON WATER SHARD (ID C14)")), "das Bild des Users: Bogged");
        assertEquals("E20", HuntingBoxValue.codeOf(List.of("EPIC WATER SHARD (ID E20)")));
        assertEquals("L9", HuntingBoxValue.codeOf(List.of("LEGENDARY END SHARD (ID l9)")), "Gross und Klein egal, immer gross zurueck");
    }

    @Test
    void withoutAnIdLineThereIsNoCode() {
        assertNull(HuntingBoxValue.codeOf(List.of("Owned: 567 Shards", "Attribute Maxed!")));
        assertNull(HuntingBoxValue.codeOf(List.of()));
        assertNull(HuntingBoxValue.codeOf(null));
        assertNull(HuntingBoxValue.codeOf(List.of("(ID C)")), "kein Code ohne Ziffern");
    }

    @Test
    void theIdFromTheDataComesBeforeTheGuessedOnes() {
        // Bogged: Der Basar fuehrt SHARD_SEA_ARCHER; SHARD_BOGGED gibt es dort nicht und kommt nur als Reserve
        List<String> ids = HuntingBoxValue.shardIds("SHARD_SEA_ARCHER", List.of("ATTRIBUTE_SHARD_X"), List.of("SHARD_BOGGED", "BOGGED_SHARD"));
        assertEquals(List.of("SHARD_SEA_ARCHER", "ATTRIBUTE_SHARD_X", "SHARD_BOGGED", "BOGGED_SHARD"), ids);
    }

    @Test
    void withoutDataTheGuessedIdsAreAllThereIs() {
        assertEquals(List.of("SHARD_BOGGED"), HuntingBoxValue.shardIds(null, List.of(), List.of("SHARD_BOGGED")));
        assertEquals(List.of("SHARD_BOGGED"), HuntingBoxValue.shardIds("  ", null, List.of("SHARD_BOGGED")));
    }

    @Test
    void anIdThatIsInSeveralListsComesOnce() {
        assertEquals(List.of("SHARD_FLY", "SHARD_X"), HuntingBoxValue.shardIds("SHARD_FLY", List.of("SHARD_FLY"), List.of("SHARD_FLY", "SHARD_X")));
    }

    // ------------------------------------------------------------------ der Name

    @Test
    void theShardNameLosesTheTierAndAnAppendedShard() {
        assertEquals("Strongarm", HuntingBoxValue.shardNameOf("Strongarm"));
        assertEquals("Abyssal Miner", HuntingBoxValue.shardNameOf("Abyssal Miner IV"));
        assertEquals("Sprawl", HuntingBoxValue.shardNameOf("Sprawl Shard"));
        assertEquals("Sprawl", HuntingBoxValue.shardNameOf("Sprawl Shard IV"));
        assertEquals("Sun Fish", HuntingBoxValue.shardNameOf("  Sun Fish  "));
    }

    @Test
    void aSingleWordOrNothingStaysAsItIs() {
        assertEquals("V", HuntingBoxValue.shardNameOf("V"), "ein einziges Wort ist ein Name, keine Stufe");
        assertEquals("Mix", HuntingBoxValue.shardNameOf("Mix"));
        assertEquals("", HuntingBoxValue.shardNameOf(null));
        assertEquals("", HuntingBoxValue.shardNameOf(""));
    }

    // ------------------------------------------------------------------ die Summen

    @Test
    void thePageListsEveryShardAndTheTotalCountsAllOfThem() {
        List<Stack> current = List.of(shard(10, "Strongarm", 10), shard(11, "Ghost", 5), shard(12, "Sprawl", 2));
        Report report = HuntingBoxValue.report(current, new TreeMap<>(), 0, 1_000L, prices(Map.of("Strongarm", 100.0, "Ghost", 50.0, "Sprawl", 500.0)));
        // 10 * 100 = 1 000; 5 * 50 = 250; 2 * 500 = 1 000
        assertEquals(3, report.page().rows().size(), "alle Shards der Seite, keine Kuerzung");
        assertEquals(2_250L, report.page().total());
        assertEquals(List.of("Ghost"), report.page().rows().stream().filter(r -> r.value() == 250L).map(r -> r.stack().name()).toList());
    }

    @Test
    void theAllPagesTotalAddsTheReadPagesAndDropsTheOldOnes() {
        long now = 1_000_000_000L;
        List<Stack> current = List.of(shard(10, "Strongarm", 10), shard(11, "Ghost", 5));
        Map<Integer, Page> seen = new TreeMap<>();
        seen.put(1, new Page(current, now));
        seen.put(2, new Page(List.of(shard(10, "Sprawl", 2)), now - 1_000L));
        seen.put(3, new Page(List.of(shard(10, "Old", 1)), now - HuntingBoxValue.PAGE_KEEP_MILLIS - 1L));
        Report report = HuntingBoxValue.report(current, seen, 5, now,
                prices(Map.of("Strongarm", 100.0, "Ghost", 50.0, "Sprawl", 500.0, "Old", 99_999.0)));
        assertEquals(1_250L, report.page().total());
        assertEquals(2_250L, report.allTotal(), "Seite 1 (1 250) und Seite 2 (1 000); Seite 3 ist zu alt");
        assertEquals(2, report.pagesRead());
        assertEquals(5, report.pagesTotal(), "die Box hat fuenf Seiten, laut Titel");
    }

    @Test
    void shardsWithoutAPriceAreCountedOnThePageAndOnAllPages() {
        long now = 1_000L;
        List<Stack> current = List.of(shard(10, "Strongarm", 10), shard(11, "Unknown", 7));
        Map<Integer, Page> seen = new TreeMap<>();
        seen.put(1, new Page(current, now));
        seen.put(2, new Page(List.of(shard(10, "Other", 3), shard(11, "Sprawl", 2)), now));
        Report report = HuntingBoxValue.report(current, seen, 2, now, prices(Map.of("Strongarm", 100.0, "Sprawl", 500.0)));
        assertEquals(1, report.page().unpriced());
        assertEquals(2, report.allUnpriced(), "Unknown auf Seite 1 und Other auf Seite 2");
        assertEquals(2_000L, report.allTotal(), "1 000 von Seite 1 und 1 000 von Seite 2; was keinen Preis hat, zaehlt nicht");
    }

    @Test
    void withoutATitlePageCountTheNumberOfReadPagesIsTheTotal() {
        List<Stack> current = List.of(shard(10, "Strongarm", 1));
        Map<Integer, Page> seen = new TreeMap<>();
        seen.put(1, new Page(current, 5L));
        Report report = HuntingBoxValue.report(current, seen, 0, 5L, prices(Map.of("Strongarm", 10.0)));
        assertEquals(1, report.pagesRead());
        assertEquals(1, report.pagesTotal(), "die Zahl der Seiten ist unbekannt: mindestens die gelesenen");
    }

    @Test
    void anEmptyBoxHasATotalOfZero() {
        Report report = HuntingBoxValue.report(List.of(), new TreeMap<>(), 0, 0L, prices(Map.of()));
        assertTrue(report.page().rows().isEmpty());
        assertEquals(0L, report.page().total());
        assertEquals(0L, report.allTotal());
        assertEquals(0, report.pagesRead());
    }

    // ------------------------------------------------------------------ die Beschreibung

    @Test
    void thePriceLinesShowBothKindsEachAndForAllOfThem() {
        List<String> lines = HuntingBoxValue.tooltipLines(567, 1_500.0, 1_600.5);
        assertEquals(3, lines.size());
        assertEquals("", lines.get(0), "eine leere Zeile trennt von der Beschreibung");
        assertEquals("§6Insta Sell: §e1,500 coins §7each §8(§6850.5k §7for 567§8)", lines.get(1));
        assertEquals("§6Sell Order: §e1,600.5 coins §7each §8(§6907.5k §7for 567§8)", lines.get(2));
    }

    @Test
    void aKindWithoutAPriceSaysSo() {
        List<String> lines = HuntingBoxValue.tooltipLines(10, 0.0, 250.0);
        assertEquals("§6Insta Sell: §cno price", lines.get(1));
        assertEquals("§6Sell Order: §e250 coins §7each §8(§62.5k §7for 10§8)", lines.get(2));
    }

    @Test
    void thePriceIsWrittenLikeTheBazaarWritesIt() {
        assertEquals("5,671.4", HuntingBoxValue.exact(5_671.4));
        assertEquals("6,741", HuntingBoxValue.exact(6_741.0));
        assertEquals("4.5", HuntingBoxValue.exact(4.5));
        assertEquals("1,234,567.9", HuntingBoxValue.exact(1_234_567.89));
    }

    @Test
    void theAmountInTheLineHasThousandsCommas() {
        List<String> lines = HuntingBoxValue.tooltipLines(31_441, 2.0, 3.0);
        assertTrue(lines.get(1).contains("for 31,441"), lines.get(1));
    }
}
