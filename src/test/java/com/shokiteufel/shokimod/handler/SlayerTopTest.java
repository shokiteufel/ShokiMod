package com.shokiteufel.shokimod.handler;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** {@code /shoki topslayer}: the three fastest boss times per slayer (and tier), in the order of the game. */
class SlayerTopTest {

    /** A mutable list; unlike List.of it allows null (that is how broken a file edited by hand can be) */
    private static List<Long> times(Long... millis) {
        return new ArrayList<>(java.util.Arrays.asList(millis));
    }

    @Test
    void eachBossShowsItsThreeFastestTimes() {
        Map<String, List<Long>> records = new LinkedHashMap<>();
        records.put("Revenant Horror V", times(1_030L, 1_100L, 1_120L, 1_300L, 9_000L));
        List<SlayerKillStats.Top> top = SlayerKillStats.top(records, 3);
        assertEquals(1, top.size());
        assertEquals("Revenant Horror V", top.get(0).key());
        assertEquals(List.of(1_030L, 1_100L, 1_120L), top.get(0).best());
    }

    @Test
    void fewerThanThreeTimesShowAsManyAsThereAre() {
        Map<String, List<Long>> records = new LinkedHashMap<>();
        records.put("Sven Packmaster IV", times(20_000L));
        records.put("Voidgloom Seraph IV", times(30_000L, 31_000L));
        List<SlayerKillStats.Top> top = SlayerKillStats.top(records, 3);
        assertEquals(List.of(20_000L), top.get(0).best());
        assertEquals(List.of(30_000L, 31_000L), top.get(1).best());
    }

    @Test
    void theSlayersComeInTheOrderOfTheGame() {
        Map<String, List<Long>> records = new HashMap<>();
        records.put("Voidgloom Seraph IV", times(5L));
        records.put("Revenant Horror V", times(5L));
        records.put("Tarantula Broodfather V", times(5L));
        records.put("Sven Packmaster III", times(5L));
        records.put("Inferno Demonlord II", times(5L));
        records.put("Riftstalker Bloodfiend IV", times(5L));
        List<String> keys = SlayerKillStats.top(records, 3).stream().map(SlayerKillStats.Top::key).toList();
        assertEquals(List.of("Revenant Horror V", "Tarantula Broodfather V", "Sven Packmaster III",
                "Voidgloom Seraph IV", "Inferno Demonlord II", "Riftstalker Bloodfiend IV"), keys);
    }

    private static List<String> keys(Map<String, List<Long>> records) {
        return SlayerKillStats.top(records, 3).stream().map(SlayerKillStats.Top::key).toList();
    }

    // ---- since 2.6.9: only the highest tier per slayer (report of the user 28.11.)

    @Test
    void onlyTheHighestTierOfASlayerIsShownOnceItIsDone() {
        // The case from the picture: Sven Packmaster IV and V were both listed; with V only V should be listed
        Map<String, List<Long>> records = new LinkedHashMap<>();
        records.put("Revenant Horror V", times(600L, 610L, 720L));
        records.put("Sven Packmaster IV", times(910L, 1_199L, 1_200L));
        records.put("Sven Packmaster V", times(11_160L, 11_660L, 11_905L));
        List<SlayerKillStats.Top> top = SlayerKillStats.top(records, 3);
        assertEquals(List.of("Revenant Horror V", "Sven Packmaster V"), top.stream().map(SlayerKillStats.Top::key).toList());
        assertEquals(List.of(11_160L, 11_660L, 11_905L), top.get(1).best(), "the times of tier V, not mixed");
    }

    @Test
    void aSlayerWithoutTheHighestTierYetShowsItsHighestOne() {
        Map<String, List<Long>> records = new LinkedHashMap<>();
        records.put("Sven Packmaster III", times(5_000L));
        records.put("Sven Packmaster IV", times(9_000L));
        assertEquals(List.of("Sven Packmaster IV"), keys(records), "no V yet: then IV is listed, not nothing");
    }

    @Test
    void everySlayerKeepsItsOwnHighestTier() {
        Map<String, List<Long>> records = new HashMap<>();
        records.put("Revenant Horror III", times(5L));
        records.put("Revenant Horror V", times(5L));
        records.put("Tarantula Broodfather IV", times(5L));
        records.put("Tarantula Broodfather II", times(5L));
        records.put("Voidgloom Seraph I", times(5L));
        assertEquals(List.of("Revenant Horror V", "Tarantula Broodfather IV", "Voidgloom Seraph I"), keys(records));
    }

    @Test
    void theVampireSlayerShowsTierFourAndFive() {
        Map<String, List<Long>> records = new LinkedHashMap<>();
        records.put("Riftstalker Bloodfiend V", times(30_000L));
        records.put("Riftstalker Bloodfiend IV", times(20_000L));
        records.put("Riftstalker Bloodfiend III", times(10_000L));
        records.put("Sven Packmaster IV", times(5L));
        records.put("Sven Packmaster V", times(5L));
        assertEquals(List.of("Sven Packmaster V", "Riftstalker Bloodfiend IV", "Riftstalker Bloodfiend V"), keys(records),
                "the Vampire with IV and V (ascending), not tier III; Sven only V");
    }

    @Test
    void theVampireSlayerWithOnlyTierFourShowsFour() {
        Map<String, List<Long>> records = new LinkedHashMap<>();
        records.put("Riftstalker Bloodfiend IV", times(20_000L));
        records.put("Riftstalker Bloodfiend II", times(10_000L));
        assertEquals(List.of("Riftstalker Bloodfiend IV"), keys(records));
    }

    @Test
    void theVampireSlayerWithOnlyLowTiersShowsItsHighestSoNothingDisappears() {
        Map<String, List<Long>> records = new LinkedHashMap<>();
        records.put("Riftstalker Bloodfiend III", times(10_000L));
        records.put("Riftstalker Bloodfiend I", times(8_000L));
        assertEquals(List.of("Riftstalker Bloodfiend III"), keys(records));
    }

    @Test
    void theVampireSlayerWithOnlyTierFiveShowsFive() {
        Map<String, List<Long>> records = new LinkedHashMap<>();
        records.put("Riftstalker Bloodfiend V", times(30_000L));
        assertEquals(List.of("Riftstalker Bloodfiend V"), keys(records));
    }

    @Test
    void aKeyWithoutATierIsItsOwnSlayerAndStays() {
        // "Atoned Horror" is in the data without a tier; the mod cannot know which slayer it belongs to - it stays as it is
        Map<String, List<Long>> records = new LinkedHashMap<>();
        records.put("Revenant Horror V", times(600L));
        records.put("Atoned Horror", times(500L));
        assertEquals(List.of("Revenant Horror V", "Atoned Horror"), keys(records));
    }

    @Test
    void theSlayerIsTheNameWithoutTheTier() {
        assertEquals("Sven Packmaster", SlayerKillStats.slayerOf("Sven Packmaster V"));
        assertEquals("Riftstalker Bloodfiend", SlayerKillStats.slayerOf("Riftstalker Bloodfiend IV"));
        assertEquals("Atoned Horror", SlayerKillStats.slayerOf("Atoned Horror"));
        assertEquals("V", SlayerKillStats.slayerOf("V"));
        assertEquals("", SlayerKillStats.slayerOf(null));
        assertEquals("Revenant Horror", SlayerKillStats.slayerOf("  Revenant Horror III  "));
    }

    @Test
    void theLowerTiersStayStoredAndComeBackWhenTheHigherOnesAreGone() {
        Map<String, List<Long>> records = new LinkedHashMap<>();
        records.put("Sven Packmaster IV", times(900L));
        records.put("Sven Packmaster V", times(11_000L));
        assertEquals(List.of("Sven Packmaster V"), keys(records));
        // The times themselves are not touched: after deleting V, IV is listed again
        records.remove("Sven Packmaster V");
        assertEquals(List.of("Sven Packmaster IV"), keys(records));
        assertEquals(List.of(900L), SlayerKillStats.top(records, 3).get(0).best());
    }

    @Test
    void anUnknownBossComesLastAndTheTiersOfOneBossAreNotMixed() {
        Map<String, List<Long>> records = new LinkedHashMap<>();
        records.put("Zorg The New One V", times(5L));
        records.put("Revenant Horror IV", times(9_000L));
        records.put("Revenant Horror V", times(1_000L));
        List<SlayerKillStats.Top> top = SlayerKillStats.top(records, 3);
        assertEquals(2, top.size(), "tier IV is dropped as soon as there is tier V");
        assertEquals("Revenant Horror V", top.get(0).key());
        assertEquals(List.of(1_000L), top.get(0).best(), "tier 5 stays with its own times, not mixed with those of tier 4");
        assertEquals("Zorg The New One V", top.get(1).key(), "an unknown boss comes last");
    }

    @Test
    void anUnsortedListIsStillSortedAndBadEntriesAreSkipped() {
        Map<String, List<Long>> records = new LinkedHashMap<>();
        records.put("Revenant Horror V", times(5_000L, 1_000L, null, 3_000L, 0L, -5L, 2_000L));
        List<SlayerKillStats.Top> top = SlayerKillStats.top(records, 3);
        assertEquals(List.of(1_000L, 2_000L, 3_000L), top.get(0).best());
    }

    @Test
    void emptyAndBrokenRecordsGiveNothing() {
        assertTrue(SlayerKillStats.top(null, 3).isEmpty());
        assertTrue(SlayerKillStats.top(new HashMap<>(), 3).isEmpty());
        Map<String, List<Long>> records = new LinkedHashMap<>();
        records.put("Revenant Horror V", new ArrayList<>());
        records.put("Sven Packmaster IV", null);
        records.put("", times(5L));
        records.put(null, times(5L));
        assertTrue(SlayerKillStats.top(records, 3).isEmpty(), "a boss without times is not listed");
        assertTrue(SlayerKillStats.top(Map.of("Revenant Horror V", times(5L)), 0).isEmpty());
    }

    @Test
    void theTierIsTheRomanNumberAtTheEnd() {
        assertEquals(5, SlayerKillStats.tierOf("Tarantula Broodfather V"));
        assertEquals(4, SlayerKillStats.tierOf("Revenant Horror IV"));
        assertEquals(3, SlayerKillStats.tierOf("Revenant Horror III"));
        assertEquals(1, SlayerKillStats.tierOf("Revenant Horror I"));
        assertEquals(0, SlayerKillStats.tierOf("Slayer boss"));
        assertEquals(0, SlayerKillStats.tierOf(""));
        assertEquals(0, SlayerKillStats.tierOf(null));
    }

    @Test
    void theLineListsTheRanksWithTheTimesOfTheGame() {
        SlayerKillStats.Top top = new SlayerKillStats.Top("Revenant Horror V", List.of(1_030L, 1_100L, 1_120L));
        assertEquals("Revenant Horror V: #1 1,03Sec  #2 1,10Sec  #3 1,12Sec", SlayerKillStats.topLine(top, Locale.GERMANY));
        assertEquals("Revenant Horror V: #1 1.03Sec  #2 1.10Sec  #3 1.12Sec", SlayerKillStats.topLine(top, Locale.US));
        SlayerKillStats.Top one = new SlayerKillStats.Top("Sven Packmaster IV", List.of(83_450L));
        assertEquals("Sven Packmaster IV: #1 1m 23,45Sec", SlayerKillStats.topLine(one, Locale.GERMANY));
    }

    @Test
    void theRecordsOfTheGameAreReadAsTheyAreStored() {
        // This is how record() stores the times: ascending, the fastest first
        List<Long> stored = new ArrayList<>();
        SlayerKillStats.record(stored, 9_000L);
        SlayerKillStats.record(stored, 1_030L);
        SlayerKillStats.record(stored, 1_120L);
        SlayerKillStats.record(stored, 1_100L);
        SlayerKillStats.record(stored, 4_000L);
        Map<String, List<Long>> records = new HashMap<>();
        records.put("Revenant Horror V", stored);
        assertEquals(List.of(1_030L, 1_100L, 1_120L), SlayerKillStats.top(records, SlayerKillStats.TOP_COUNT).get(0).best());
    }
}
