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

/** Hunting Box value: whether a window is the Hunting Box, how the amount is read, how the totals across pages come about and what is in the description */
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

    // ------------------------------------------------------------------ the title

    @Test
    void theTitleOfTheHuntingBoxIsRecognisedWithOrWithoutAPage() {
        assertTrue(HuntingBoxValue.isBoxTitle("Hunting Box"));
        assertTrue(HuntingBoxValue.isBoxTitle("(1/5) Hunting Box"));
        assertTrue(HuntingBoxValue.isBoxTitle("(5/5) Hunting Box "));
        assertTrue(HuntingBoxValue.isBoxTitle("hunting box"), "upper and lower case do not matter");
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
        assertArrayEquals(new int[] {1, 0}, HuntingBoxValue.pagesOf("Hunting Box"), "without indication: one page, the number is unknown");
        assertNull(HuntingBoxValue.pagesOf("Fusion Box"));
        assertNull(HuntingBoxValue.pagesOf(null));
    }

    // ------------------------------------------------------------------ the amount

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
        assertEquals(-1L, HuntingBoxValue.ownedOf(List.of("Stored: 31,441/155.2k")), "the line of a sack is not a shard amount");
        assertEquals(-1L, HuntingBoxValue.ownedOf(List.of("Owned: 99999999999999999999999 Shards")), "an absurdly long number gives -1 instead of an error");
    }

    // ------------------------------------------------------------------ the code and the IDs

    @Test
    void theCodeIsTheIdInTheLastLineOfTheDescription() {
        assertEquals("C14", HuntingBoxValue.codeOf(List.of("Bogged", "Owned: 4,924 Shards", "COMMON WATER SHARD (ID C14)")), "the user's picture: Bogged");
        assertEquals("E20", HuntingBoxValue.codeOf(List.of("EPIC WATER SHARD (ID E20)")));
        assertEquals("L9", HuntingBoxValue.codeOf(List.of("LEGENDARY END SHARD (ID l9)")), "upper and lower case do not matter, always returned in upper case");
    }

    @Test
    void withoutAnIdLineThereIsNoCode() {
        assertNull(HuntingBoxValue.codeOf(List.of("Owned: 567 Shards", "Attribute Maxed!")));
        assertNull(HuntingBoxValue.codeOf(List.of()));
        assertNull(HuntingBoxValue.codeOf(null));
        assertNull(HuntingBoxValue.codeOf(List.of("(ID C)")), "no code without digits");
    }

    @Test
    void theIdFromTheDataComesBeforeTheGuessedOnes() {
        // Bogged: the Bazaar lists SHARD_SEA_ARCHER; SHARD_BOGGED does not exist there and only comes as a fallback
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

    // ------------------------------------------------------------------ the name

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
        assertEquals("V", HuntingBoxValue.shardNameOf("V"), "a single word is a name, not a level");
        assertEquals("Mix", HuntingBoxValue.shardNameOf("Mix"));
        assertEquals("", HuntingBoxValue.shardNameOf(null));
        assertEquals("", HuntingBoxValue.shardNameOf(""));
    }

    // ------------------------------------------------------------------ the totals

    @Test
    void thePageListsEveryShardAndTheTotalCountsAllOfThem() {
        List<Stack> current = List.of(shard(10, "Strongarm", 10), shard(11, "Ghost", 5), shard(12, "Sprawl", 2));
        Report report = HuntingBoxValue.report(current, new TreeMap<>(), 0, 1_000L, prices(Map.of("Strongarm", 100.0, "Ghost", 50.0, "Sprawl", 500.0)));
        // 10 * 100 = 1 000; 5 * 50 = 250; 2 * 500 = 1 000
        assertEquals(3, report.page().rows().size(), "all shards of the page, no truncation");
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
        assertEquals(2_250L, report.allTotal(), "page 1 (1 250) and page 2 (1 000); page 3 is too old");
        assertEquals(2, report.pagesRead());
        assertEquals(5, report.pagesTotal(), "the box has five pages, according to the title");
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
        assertEquals(2, report.allUnpriced(), "Unknown on page 1 and Other on page 2");
        assertEquals(2_000L, report.allTotal(), "1 000 from page 1 and 1 000 from page 2; what has no price does not count");
    }

    @Test
    void withoutATitlePageCountTheNumberOfReadPagesIsTheTotal() {
        List<Stack> current = List.of(shard(10, "Strongarm", 1));
        Map<Integer, Page> seen = new TreeMap<>();
        seen.put(1, new Page(current, 5L));
        Report report = HuntingBoxValue.report(current, seen, 0, 5L, prices(Map.of("Strongarm", 10.0)));
        assertEquals(1, report.pagesRead());
        assertEquals(1, report.pagesTotal(), "the number of pages is unknown: at least the ones read");
    }

    @Test
    void anEmptyBoxHasATotalOfZero() {
        Report report = HuntingBoxValue.report(List.of(), new TreeMap<>(), 0, 0L, prices(Map.of()));
        assertTrue(report.page().rows().isEmpty());
        assertEquals(0L, report.page().total());
        assertEquals(0L, report.allTotal());
        assertEquals(0, report.pagesRead());
    }

    // ------------------------------------------------------------------ the description

    @Test
    void thePriceLinesShowBothKindsEachAndForAllOfThem() {
        List<String> lines = HuntingBoxValue.tooltipLines(567, 1_500.0, 1_600.5);
        assertEquals(3, lines.size());
        assertEquals("", lines.get(0), "an empty line separates it from the description");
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
