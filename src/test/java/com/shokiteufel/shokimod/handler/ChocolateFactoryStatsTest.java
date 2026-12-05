package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.handler.ChocolateFactoryStats.Data;
import com.shokiteufel.shokimod.handler.ChocolateFactoryStats.Groups;
import com.shokiteufel.shokimod.handler.ChocolateFactoryStats.Window;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Chocolate Factory stats (2.10.17): Die Zeilen der Beschreibungen sind die Beispiele aus SkyHannis Mustern ("REGEX-TEST"), ohne Farbcodes; der Wortlaut im Spiel ist hier nicht gesehen.
 * Das Zeichnen braucht das Spiel und ist hier nicht pruefbar.
 */
class ChocolateFactoryStatsTest {

    private static final long NOW = 1_000_000_000_000L;
    private static final Window F = Window.FACTORY;

    // ---- Fenster

    @Test
    void theWindowsAreToldApartByTheirTitle() {
        assertEquals(Window.FACTORY, ChocolateFactoryStats.windowOf("Chocolate Factory"));
        assertEquals(Window.FACTORY, ChocolateFactoryStats.windowOf("§aChocolate Factory "));
        assertEquals(Window.PAUSED, ChocolateFactoryStats.windowOf("Hoppity"));
        assertEquals(Window.PAUSED, ChocolateFactoryStats.windowOf("Chocolate Factory Milestones"));
        assertEquals(Window.HITMAN, ChocolateFactoryStats.windowOf("Rabbit Hitman"));
        assertEquals(Window.NONE, ChocolateFactoryStats.windowOf("Skyblock Menu"));
        assertEquals(Window.NONE, ChocolateFactoryStats.windowOf("Chocolate"));
        assertEquals(Window.NONE, ChocolateFactoryStats.windowOf(null));
    }

    // ---- Zahlen und Zeiten

    @Test
    void amountsWithSuffixesAreRead() {
        assertEquals(4_000_000_000L, ChocolateFactoryStats.parseAmount("4B"));
        assertEquals(60_000_000_000L, ChocolateFactoryStats.parseAmount("60B"));
        assertEquals(150_000_000L, ChocolateFactoryStats.parseAmount("150M"));
        assertEquals(1_500_000L, ChocolateFactoryStats.parseAmount("1.5M"));
        assertEquals(12_000L, ChocolateFactoryStats.parseAmount("12k"));
        assertEquals(7_645_879_859L, ChocolateFactoryStats.parseAmount("7,645,879,859"));
        assertEquals(-1L, ChocolateFactoryStats.parseAmount("lots"));
        assertEquals(-1L, ChocolateFactoryStats.parseAmount(""));
        assertEquals(-1L, ChocolateFactoryStats.parseAmount(null));
    }

    @Test
    void durationsAreReadWithAndWithoutSpaces() {
        assertEquals((7 * 3600 + 59 * 60 + 58) * 1000L, ChocolateFactoryStats.parseDuration("7h59m58s"));
        assertEquals((8 * 3600 + 8 * 60 + 6) * 1000L, ChocolateFactoryStats.parseDuration("8h 8m 6s"));
        assertEquals((59 * 60 + 58) * 1000L, ChocolateFactoryStats.parseDuration("59m58s"));
        assertEquals((86400 + 2 * 3600) * 1000L, ChocolateFactoryStats.parseDuration("1d 2h"));
        assertEquals(-1L, ChocolateFactoryStats.parseDuration("soon"));
        assertEquals(-1L, ChocolateFactoryStats.parseDuration(null));
    }

    // ---- Plaetze lesen

    @Test
    void theChocolateItemGivesTheAmountTheProductionAndTheAllTime() {
        Data d = new Data();
        assertTrue(ChocolateFactoryStats.apply(d, F, "§65,272,230 Chocolate", List.of("74.15 per second", "", "All-time Chocolate: 7,645,879,859"), NOW));
        assertEquals(5_272_230L, d.chocolate);
        assertEquals(74.15, d.perSecond, 1e-9);
        assertEquals(7_645_879_859L, d.allTime);
        assertEquals(NOW, d.readAt);
    }

    @Test
    void theLinesOfTheChocolateItemCountOnlyUnderItsName() {
        Data d = new Data();
        assertFalse(ChocolateFactoryStats.apply(d, F, "Rabbit Bro - [14] Employee", List.of("74.15 per second", "All-time Chocolate: 5"), NOW));
        assertEquals(-1.0, d.perSecond);
        assertEquals(-1L, d.allTime);
    }

    @Test
    void thePrestigeItemGivesTheLevelTheAmountsAndTheCost() {
        Data d = new Data();
        assertTrue(ChocolateFactoryStats.apply(d, F, "Chocolate Factory III",
                List.of("Chocolate this Prestige: 330,382,389", "Max Chocolate: 60B", "", "Requires 4B Chocolate this Prestige!"), NOW));
        assertEquals(3, d.prestige);
        assertEquals(330_382_389L, d.thisPrestige);
        assertEquals(60_000_000_000L, d.maxChocolate);
        assertEquals(4_000_000_000L, d.forPrestige);
    }

    @Test
    void theMultiplierTheBarnAndTheLeaderboardAreRead() {
        Data d = new Data();
        assertTrue(ChocolateFactoryStats.apply(d, F, "Chocolate Production", List.of("Total Multiplier: 1.399x"), NOW));
        assertEquals(1.399, d.multiplier, 1e-9);
        assertTrue(ChocolateFactoryStats.apply(d, F, "Rabbit Barn", List.of("Your Barn: 16/450 Rabbits"), NOW));
        assertEquals(16, d.barnCurrent);
        assertEquals(450, d.barnMax);
        assertTrue(ChocolateFactoryStats.apply(d, F, "Leaderboard", List.of("You are #114", "You are in the top 5.06% of players!"), NOW));
        assertEquals(114, d.leaderboard);
        assertEquals(5.06, d.percentile, 1e-9);
    }

    @Test
    void aLeaderboardPlaceWithoutAPercentileDropsTheOldPercentile() {
        Data d = new Data();
        ChocolateFactoryStats.apply(d, F, "Leaderboard", List.of("You are #114", "You are in the top 5.06% of players!"), NOW);
        ChocolateFactoryStats.apply(d, F, "Leaderboard", List.of("You are #5,139 in all-time Chocolate."), NOW);
        assertEquals(5_139, d.leaderboard);
        assertEquals(-1.0, d.percentile, "ohne Zeile kein Prozentsatz");
    }

    @Test
    void theTimeTowerGivesTheChargesTheLevelAndTheTimes() {
        Data d = new Data();
        assertTrue(ChocolateFactoryStats.apply(d, F, "Time Tower III", List.of("Charges: 2/3", "Status: ACTIVE 59m58s", "Next Charge: 7h59m58s"), NOW));
        assertEquals(2, d.towerCharges);
        assertEquals(3, d.towerMax);
        assertEquals(3, d.towerLevel);
        assertEquals(NOW + (59 * 60 + 58) * 1000L, d.towerEndsAt);
        assertEquals(NOW + (7 * 3600 + 59 * 60 + 58) * 1000L, d.towerNextAt);
        ChocolateFactoryStats.apply(d, F, "Time Tower III", List.of("Charges: 2/3", "Status: INACTIVE", "Next Charge: 7h"), NOW);
        assertEquals(0L, d.towerEndsAt, "nicht mehr aktiv");
    }

    @Test
    void aTimeTowerNobodyKnowsHasNoCharges() {
        Data d = new Data();
        assertTrue(ChocolateFactoryStats.apply(d, F, "Time Tower", List.of("What does it do? Nobody knows...")  , NOW));
        assertEquals(0, d.towerCharges);
        assertEquals(0, d.towerMax);
    }

    @Test
    void aStatusLineOfAnotherItemIsIgnored() {
        Data d = new Data();
        assertFalse(ChocolateFactoryStats.apply(d, F, "Rabbit Shrine", List.of("Status: ACTIVE 5m"), NOW));
        assertEquals(0L, d.towerEndsAt);
    }

    @Test
    void theHitmanGivesEggsSlotsAndCooldowns() {
        Data d = new Data();
        assertTrue(ChocolateFactoryStats.apply(d, F, "Rabbit Hitman", List.of("Available eggs: 3", "Purchased slots: 28/28", "Slot cooldown: 8m 6s", "All slots in: 8h 8m 6s"), NOW));
        assertTrue(d.hitmanSeen);
        assertEquals(3, d.eggs);
        assertEquals(28, d.purchased);
        assertEquals(NOW + (8 * 60 + 6) * 1000L, d.slotCooldownAt);
        assertEquals(NOW + (8 * 3600 + 8 * 60 + 6) * 1000L, d.allSlotsAt);
    }

    @Test
    void theHitmanOfTheMainWindowStartsFreshSoAnExpiredCooldownIsGone() {
        Data d = new Data();
        ChocolateFactoryStats.apply(d, F, "Rabbit Hitman", List.of("Available eggs: 3", "Purchased slots: 28/28", "Slot cooldown: 8m 6s", "All slots in: 8h 8m 6s"), NOW);
        ChocolateFactoryStats.apply(d, F, "Rabbit Hitman", List.of("Available eggs: 4", "Purchased slots: 28/28"), NOW + 1000);
        assertEquals(4, d.eggs);
        assertEquals(0L, d.slotCooldownAt, "die Zeile fehlt, der Zeitgeber ist abgelaufen");
        assertEquals(0L, d.allSlotsAt);
    }

    @Test
    void theHitmanWindowOnlyRefreshesTheEggs() {
        Data d = new Data();
        ChocolateFactoryStats.apply(d, F, "Rabbit Hitman", List.of("Available eggs: 3", "Purchased slots: 28/28", "Slot cooldown: 8m 6s"), NOW);
        ChocolateFactoryStats.apply(d, Window.HITMAN, "Rabbit Hitman", List.of("Available eggs: 5", "Purchased slots: 1/9"), NOW + 1000);
        assertEquals(5, d.eggs);
        assertEquals(28, d.purchased, "die gekauften Plaetze liest nur das Hauptfenster");
        assertEquals(NOW + (8 * 60 + 6) * 1000L, d.slotCooldownAt);
    }

    @Test
    void theLinesAreReadWhateverTheCase() {
        Data d = new Data();
        assertTrue(ChocolateFactoryStats.apply(d, F, "Rabbit Hitman", List.of("Available Eggs: 3", "PURCHASED SLOTS: 28/28", "slot cooldown: 8m 6s", "All Slots In: 8h 8m 6s"), NOW));
        assertEquals(3, d.eggs);
        assertEquals(28, d.purchased);
        assertEquals(NOW + (8 * 60 + 6) * 1000L, d.slotCooldownAt);
        Data t = new Data();
        assertTrue(ChocolateFactoryStats.apply(t, F, "Time Tower II", List.of("charges: 1/3", "Status: Active 10m", "next charge: 2h"), NOW));
        assertEquals(1, t.towerCharges);
        assertEquals(NOW + 600_000L, t.towerEndsAt, "auch klein geschriebenes Active zaehlt");
        Data b = new Data();
        assertTrue(ChocolateFactoryStats.apply(b, F, "Rabbit Barn", List.of("your barn: 5/10 rabbits"), NOW));
        assertEquals(5, b.barnCurrent);
    }

    @Test
    void anUnrelatedItemOrAWindowOfNoInterestReadsNothing() {
        Data d = new Data();
        assertFalse(ChocolateFactoryStats.apply(d, F, "Back", List.of("Click to go back!"), NOW));
        assertFalse(ChocolateFactoryStats.apply(d, F, null, null, NOW));
        assertFalse(ChocolateFactoryStats.apply(d, Window.NONE, "Rabbit Barn", List.of("Your Barn: 1/2 Rabbits"), NOW));
        assertFalse(ChocolateFactoryStats.apply(null, F, "Rabbit Barn", List.of("Your Barn: 1/2 Rabbits"), NOW));
        assertFalse(d.any());
    }

    // ---- Rechnen

    @Test
    void theChocolateRunsOnAfterTheReadButNotAtTheMaximum() {
        Data d = new Data();
        d.chocolate = 1_000;
        d.perSecond = 100;
        d.readAt = NOW;
        assertEquals(1_000L, ChocolateFactoryStats.sinceRead(d, NOW + 10_500) , "zehn volle Sekunden");
        d.maxChocolate = 1_000;
        assertEquals(0L, ChocolateFactoryStats.sinceRead(d, NOW + 10_500), "auf dem Hoechststand waechst nichts");
    }

    @Test
    void theRawProductionIsTheProductionWithoutTheMultiplier() {
        Data d = new Data();
        d.perSecond = 3780.72;
        d.multiplier = 1.77;
        assertEquals(2136, ChocolateFactoryStats.rawPerSecond(d));
        d.multiplier = 0;
        assertEquals(0, ChocolateFactoryStats.rawPerSecond(d));
    }

    private static Data producing(double perSecond, double multiplier, long thisPrestige, long readAt) {
        Data d = new Data();
        d.perSecond = perSecond;
        d.multiplier = multiplier;
        d.thisPrestige = thisPrestige;
        d.readAt = readAt;
        return d;
    }

    @Test
    void theTimeToAGoalWithoutTheTimeTowerIsTheRestOverTheProduction() {
        Data d = producing(100, 1.0, 0, NOW);
        assertEquals(10.0, ChocolateFactoryStats.secondsUntil(d, 1_000, NOW), 1e-9);
        assertEquals(5.0, ChocolateFactoryStats.secondsUntil(d, 1_000, NOW + 5_000), 1e-9, "was seit dem Lesen verging, ist abgezogen");
    }

    @Test
    void theTimeToAGoalUsesTheTowerRateWhileItRunsAndTheBaseRateAfterwards() {
        // Multiplikator 1.2 mit dem Tower der Stufe 2 (+0.2): Ohne ihn 1.0; er laeuft noch 3 Sekunden
        Data d = producing(120, 1.2, 0, NOW);
        d.towerLevel = 2;
        d.towerEndsAt = NOW + 3_000;
        assertEquals(100, ChocolateFactoryStats.rawPerSecond(d));
        // 600 noetig: 3 s mit 120/s = 360, Rest 240 mit 100/s = 2.4 s
        assertEquals(5.4, ChocolateFactoryStats.secondsUntil(d, 600, NOW), 1e-9);
        // 60 noetig: schon in 0.5 s, noch waehrend der Tower laeuft
        assertEquals(0.5, ChocolateFactoryStats.secondsUntil(d, 60, NOW), 1e-9);
    }

    @Test
    void withoutProductionTheGoalIsNeverReached() {
        assertTrue(Double.isInfinite(ChocolateFactoryStats.secondsUntil(producing(0, 1.0, 0, NOW), 1_000, NOW)));
        assertEquals("§cNever", ChocolateFactoryStats.goalText(Double.POSITIVE_INFINITY));
        assertEquals("§aNow", ChocolateFactoryStats.goalText(0));
        assertEquals("§aNow", ChocolateFactoryStats.goalText(-5));
        assertEquals("§b1h 2m 5s", ChocolateFactoryStats.goalText(3725));
    }

    @Test
    void theChargesGrowWhenTheNextChargeHasPassed() {
        Data d = new Data();
        d.towerCharges = 2;
        d.towerMax = 3;
        d.towerNextAt = NOW + 1_000;
        assertEquals(2, ChocolateFactoryStats.chargesNow(d, NOW));
        assertEquals(3, ChocolateFactoryStats.chargesNow(d, NOW + 2_000), "die naechste Ladung ist da");
        d.towerCharges = 0;
        assertEquals(3, ChocolateFactoryStats.chargesNow(d, NOW + 100 * 3_600_000L), "hoechstens bis zum Maximum");
        d.towerCharges = -1;
        assertEquals(-1, ChocolateFactoryStats.chargesNow(d, NOW));
    }

    @Test
    void theTowerIsFullAfterTheNextChargeAndTheOnesBehindIt() {
        Data d = new Data();
        d.towerCharges = 1;
        d.towerMax = 3;
        d.towerNextAt = NOW + 3_600_000L;
        assertEquals(NOW + 3_600_000L + ChocolateFactoryStats.CHARGE_MILLIS, ChocolateFactoryStats.towerFullAt(d, NOW), "die naechste in 1 h, dann eine weitere in 8 h");
        d.towerCharges = 3;
        assertEquals(0L, ChocolateFactoryStats.towerFullAt(d, NOW), "voll");
    }

    @Test
    void theOpenHitmanSlotsAreTheBoughtOnesMinusEggsAndCooldowns() {
        Data d = new Data();
        d.purchased = 28;
        d.eggs = 3;
        assertEquals(25, ChocolateFactoryStats.openSlots(d, NOW));
        d.allSlotsAt = NOW + (8 * 3600 + 8 * 60 + 6) * 1000L;
        assertEquals(0, ChocolateFactoryStats.openSlots(d, NOW), "488 Minuten sind 25 Plaetze zu je 20 Minuten");
        d.purchased = 5;
        d.eggs = 10;
        d.allSlotsAt = 0;
        assertEquals(0, ChocolateFactoryStats.openSlots(d, NOW), "nie unter null");
    }

    // ---- Schreiben

    @Test
    void numbersAreWrittenLikeSkyHanniWritesThem() {
        assertEquals("5,272,230", ChocolateFactoryStats.separated(5_272_230L));
        assertEquals("3,780.72", ChocolateFactoryStats.number(3780.72));
        assertEquals("226,843.2", ChocolateFactoryStats.number(3780.72 * 60));
        assertEquals("13,610,592", ChocolateFactoryStats.number(3780.72 * 3600));
        assertEquals("1.399", ChocolateFactoryStats.multiplierText(1.399));
        assertEquals("1.77", ChocolateFactoryStats.multiplierText(1.77));
        assertEquals("2", ChocolateFactoryStats.multiplierText(2.0));
    }

    @Test
    void durationsAndRomanNumbersAreWritten() {
        assertEquals("1d 13h 59m 4s", ChocolateFactoryStats.duration((86_400 + 13 * 3_600 + 59 * 60 + 4) * 1000L));
        assertEquals("59m 4s", ChocolateFactoryStats.duration((59 * 60 + 4) * 1000L));
        assertEquals("1h", ChocolateFactoryStats.duration(3_600_000L));
        assertEquals("0s", ChocolateFactoryStats.duration(0));
        assertEquals("0s", ChocolateFactoryStats.duration(-5));
        assertEquals("IV", ChocolateFactoryStats.roman(4));
        assertEquals("VI", ChocolateFactoryStats.roman(6));
        assertEquals("XIV", ChocolateFactoryStats.roman(14));
    }

    // ---- Die Zeilen

    /** Ein Stand wie in SkyHannis Beispielen, durch denselben Weg gelesen wie im Spiel */
    private static Data readSample() {
        Data d = new Data();
        ChocolateFactoryStats.apply(d, F, "5,272,230 Chocolate", List.of("3780.72 per second", "All-time Chocolate: 641,119,115"), NOW);
        ChocolateFactoryStats.apply(d, F, "Chocolate Factory IV", List.of("Chocolate this Prestige: 483,023,853", "Max Chocolate: 60B", "Requires 4B Chocolate this Prestige!"), NOW);
        ChocolateFactoryStats.apply(d, F, "Chocolate Production", List.of("Total Multiplier: 1.77x"), NOW);
        ChocolateFactoryStats.apply(d, F, "Rabbit Barn", List.of("Your Barn: 171/190 Rabbits"), NOW);
        ChocolateFactoryStats.apply(d, F, "Time Tower II", List.of("Charges: 2/3", "Status: INACTIVE", "Next Charge: 5h"), NOW);
        ChocolateFactoryStats.apply(d, F, "Leaderboard", List.of("You are #103", "You are in the top 0.87% of players!"), NOW);
        ChocolateFactoryStats.apply(d, F, "Rabbit Hitman", List.of("Available eggs: 3", "Purchased slots: 28/28", "Slot cooldown: 8m 6s", "All slots in: 8h 8m 6s"), NOW);
        return d;
    }

    private static boolean has(List<String> lines, String start) {
        return lines.stream().anyMatch(l -> l.startsWith(start));
    }

    @Test
    void anEmptyStateGivesNoLines() {
        assertTrue(ChocolateFactoryStats.lines(new Data(), NOW, Groups.ALL).isEmpty());
        assertTrue(ChocolateFactoryStats.lines(null, NOW, Groups.ALL).isEmpty());
    }

    @Test
    void theFullListFollowsSkyHannisOrder() {
        List<String> lines = ChocolateFactoryStats.lines(readSample(), NOW, Groups.ALL);
        assertEquals("§6§lChocolate Factory IV", lines.get(0));
        assertEquals("§eCurrent Chocolate: §65,272,230", lines.get(1));
        assertEquals("§eThis Prestige: §6483,023,853", lines.get(2));
        assertEquals("§eAll-time: §6641,119,115", lines.get(3));
        assertTrue(lines.get(4).startsWith("§eTime To Prestige: §b"), lines.get(4));
        assertEquals("", lines.get(5));
        assertEquals("§ePer Second: §63,780.72", lines.get(6));
        assertEquals("§ePer Minute: §6226,843.2", lines.get(7));
        assertEquals("§ePer Hour: §613,610,592", lines.get(8));
        assertEquals("§ePer Day: §6326,654,208", lines.get(9));
        assertEquals("", lines.get(10));
        assertEquals("§eChocolate Multiplier: §61.77", lines.get(11));
        assertEquals("§eBarn: §6171/190 Rabbits", lines.get(12));
        assertEquals("§eTime Tower: §62/3 Charges", lines.get(13));
        assertTrue(lines.get(14).startsWith("§eFull Tower Charges: §b"), lines.get(14));
        assertTrue(lines.get(15).startsWith("§eHappens at: §b"), lines.get(15));
        assertEquals("§ePosition: §b#103 §7Top §a0.87%", lines.get(16));
    }

    @Test
    void theHitmanComesLastWithTheNumbersTheUserAskedFor() {
        List<String> lines = ChocolateFactoryStats.lines(readSample(), NOW, Groups.ALL);
        int at = lines.indexOf("§c§lRabbit Hitman");
        assertTrue(at > 0);
        assertEquals("", lines.get(at - 1));
        assertEquals("§eAvailable Hitman Eggs: §63", lines.get(at + 1));
        // 28 gekaufte Plaetze - 3 Eier zum Abholen - 25 auf Wartezeit (488 Minuten zu je 20) = 0
        assertEquals("§eOpen Hitman Slots: §60", lines.get(at + 2));
        assertEquals("§eHitman Slot Cooldown: §b8m 6s", lines.get(at + 3));
        assertEquals("§eAll Hitman Slots Cooldown: §b8h 8m 6s", lines.get(at + 4));
    }

    @Test
    void theTimeTowerShowsTheChargesAlsoWhileItRuns() {
        Data d = readSample();
        d.towerEndsAt = NOW + 600_000L;
        List<String> lines = ChocolateFactoryStats.lines(d, NOW, Groups.ALL);
        assertTrue(lines.contains("§eTime Tower: §d§lActive §6(2/3 Charges)"), lines.toString());
    }

    @Test
    void aFullTowerSaysNow() {
        Data d = readSample();
        d.towerCharges = 3;
        List<String> lines = ChocolateFactoryStats.lines(d, NOW, Groups.ALL);
        assertTrue(lines.contains("§eFull Tower Charges: §a§lNow"));
        assertTrue(lines.contains("§eHappens at: §a§lNow"));
    }

    @Test
    void theGroupsCanBeSwitchedOffAndTheirBlankLinesGoWithThem() {
        Data d = readSample();
        List<String> none = ChocolateFactoryStats.lines(d, NOW, new Groups(false, false, false, false, false));
        assertFalse(has(none, "§ePer Second"));
        assertFalse(has(none, "§eBarn"));
        assertFalse(has(none, "§eTime Tower"));
        assertFalse(has(none, "§ePosition"));
        assertFalse(has(none, "§eAvailable Hitman Eggs"));
        assertTrue(has(none, "§eChocolate Multiplier"), "der Multiplikator gehoert zu keiner Gruppe");
        for (int i = 0; i < none.size(); i++) {
            if (none.get(i).isEmpty()) {
                assertTrue(i > 0 && i < none.size() - 1, "keine Leerzeile am Rand");
                assertFalse(none.get(i + 1).isEmpty(), "nie zwei Leerzeilen hintereinander");
            }
        }
    }

    @Test
    void theFirstPrestigeHasNoThisPrestigeLineAndTheLastNoTimeToPrestige() {
        Data first = readSample();
        first.prestige = 1;
        assertFalse(has(ChocolateFactoryStats.lines(first, NOW, Groups.ALL), "§eThis Prestige"));
        Data last = readSample();
        last.prestige = ChocolateFactoryStats.MAX_PRESTIGE;
        List<String> lines = ChocolateFactoryStats.lines(last, NOW, Groups.ALL);
        assertFalse(has(lines, "§eTime To Prestige"));
        assertEquals("§6§lChocolate Factory VI", lines.get(0));
    }

    @Test
    void theMaximumIsMarkedAndTheHitmanBlockNeedsAHitman() {
        Data d = readSample();
        d.maxChocolate = d.chocolate;
        assertTrue(ChocolateFactoryStats.lines(d, NOW, Groups.ALL).contains("§eCurrent Chocolate: §65,272,230 §cMax!"));
        d.resetHitman();
        assertFalse(has(ChocolateFactoryStats.lines(d, NOW, Groups.ALL), "§c§lRabbit Hitman"));
    }

    @Test
    void theChocolateKeepsRunningBetweenReads() {
        Data d = readSample();
        List<String> lines = ChocolateFactoryStats.lines(d, NOW + 10_000, Groups.ALL);
        long expected = 5_272_230L + (long) (3780.72 * 10);
        assertEquals("§eCurrent Chocolate: §6" + ChocolateFactoryStats.separated(expected), lines.get(1));
    }

    // ---- Zahlen auf den Icons

    private static List<String> costing(String amount) {
        return List.of("Some text", "", "Cost", amount + " Chocolate", "", "Click to upgrade!");
    }

    private static final List<String> MAXED_LORE = List.of("Some text", "", "Maxed out!");

    @Test
    void anEmployeeShowsItsLevelInTheColourOfItsRank() {
        assertEquals(new ChocolateFactoryStats.Tip("5", 0xFFFFFFFF), ChocolateFactoryStats.stackTip("Rabbit Bro - [5] Employee", costing("1,000")));
        assertEquals(new ChocolateFactoryStats.Tip("14", 0xFF55FF55), ChocolateFactoryStats.stackTip("Rabbit Bro - [14] Employee", costing("1,000")));
        assertEquals(new ChocolateFactoryStats.Tip("100", 0xFF5555FF), ChocolateFactoryStats.stackTip("§9Rabbit Cousin§8 - §7[100] §9Manager", costing("1,000")));
        assertEquals(new ChocolateFactoryStats.Tip("150", 0xFFAA00AA), ChocolateFactoryStats.stackTip("Rabbit Sis - [150] Director", costing("1,000")));
        assertEquals(new ChocolateFactoryStats.Tip("190", 0xFFFFAA00), ChocolateFactoryStats.stackTip("Rabbit Dog - [190] Director", costing("1,000")));
        assertEquals(new ChocolateFactoryStats.Tip("210", 0xFFFF55FF), ChocolateFactoryStats.stackTip("Rabbit Daddy - [210] Executive", costing("1,000")));
        assertEquals(new ChocolateFactoryStats.Tip("225", 0xFF55FFFF), ChocolateFactoryStats.stackTip("Rabbit Bro - [225] Board Member", costing("1.5M")));
        assertEquals(new ChocolateFactoryStats.Tip("230", 0xFFFF5555), ChocolateFactoryStats.stackTip("Rabbit Bro - [230] Board Member", costing("1,000")));
    }

    @Test
    void theColoursChangeAtTheEdgesOfTheRanks() {
        assertEquals(0xFFFFFFFF, ChocolateFactoryStats.employeeColour(9));
        assertEquals(0xFF55FF55, ChocolateFactoryStats.employeeColour(10));
        assertEquals(0xFF55FF55, ChocolateFactoryStats.employeeColour(74));
        assertEquals(0xFF5555FF, ChocolateFactoryStats.employeeColour(75));
        assertEquals(0xFF5555FF, ChocolateFactoryStats.employeeColour(124));
        assertEquals(0xFFAA00AA, ChocolateFactoryStats.employeeColour(125));
        assertEquals(0xFFAA00AA, ChocolateFactoryStats.employeeColour(174));
        assertEquals(0xFFFFAA00, ChocolateFactoryStats.employeeColour(175));
        assertEquals(0xFFFFAA00, ChocolateFactoryStats.employeeColour(199));
        assertEquals(0xFFFF55FF, ChocolateFactoryStats.employeeColour(200));
        assertEquals(0xFFFF55FF, ChocolateFactoryStats.employeeColour(219));
        assertEquals(0xFF55FFFF, ChocolateFactoryStats.employeeColour(220));
        assertEquals(0xFF55FFFF, ChocolateFactoryStats.employeeColour(225));
        assertEquals(0xFFFF5555, ChocolateFactoryStats.employeeColour(226));
    }

    @Test
    void anEmployeeOnTheHighestLevelShowsATickInsteadOfTheNumber() {
        assertEquals(ChocolateFactoryStats.MAXED, ChocolateFactoryStats.stackTip("Rabbit Bro - [225] Board Member", MAXED_LORE));
        assertEquals("✔", ChocolateFactoryStats.MAXED.text());
        assertEquals(0xFF55FF55, ChocolateFactoryStats.MAXED.colour());
    }

    @Test
    void aRabbitWithoutALevelShowsNothing() {
        assertNull(ChocolateFactoryStats.stackTip("Rabbit Bro - Unemployed", costing("1,000")));
        assertNull(ChocolateFactoryStats.stackTip("Rabbit Bro - [0] Employee", costing("1,000")));
    }

    @Test
    void anUpgradeShowsItsTierAndATickWhenItCostsNothingMore() {
        assertEquals(new ChocolateFactoryStats.Tip("3", 0xFFFFFFFF), ChocolateFactoryStats.stackTip("Time Tower III", costing("50,000,000")));
        assertEquals(new ChocolateFactoryStats.Tip("221", 0xFFFFFFFF), ChocolateFactoryStats.stackTip("§aRabbit Barn CCXXI", costing("1.2B")));
        assertEquals(ChocolateFactoryStats.MAXED, ChocolateFactoryStats.stackTip("Time Tower X", MAXED_LORE));
    }

    @Test
    void thePrestigeShowsItsLevelWhileThereIsARequirementAndATickOtherwise() {
        List<String> going = List.of("Chocolate this Prestige: 1,000", "", "Requires 4B Chocolate this Prestige!");
        assertEquals(new ChocolateFactoryStats.Tip("4", 0xFFFFFFFF), ChocolateFactoryStats.stackTip("Chocolate Factory IV", going));
        assertEquals(ChocolateFactoryStats.MAXED, ChocolateFactoryStats.stackTip("Chocolate Factory VI", List.of("Chocolate this Prestige: 9,999")));
    }

    @Test
    void everythingElseShowsNothing() {
        assertNull(ChocolateFactoryStats.stackTip("Back", List.of("Click to go back!")));
        assertNull(ChocolateFactoryStats.stackTip("Rabbit Hitman", List.of("Click to open!")), "der Hitman zeigt nur Eier, wenn die Zeile da ist");
        assertNull(ChocolateFactoryStats.stackTip("Hand-Baked Chocolate", costing("1,000")));
        assertNull(ChocolateFactoryStats.stackTip("Coach Jackrabbit", costing("1,000")));
        assertNull(ChocolateFactoryStats.stackTip("Rabbit Shrine", costing("1,000")));
        assertNull(ChocolateFactoryStats.stackTip("Chocolate Production", List.of("Total Multiplier: 1.77x")));
        assertNull(ChocolateFactoryStats.stackTip("", List.of()));
        assertNull(ChocolateFactoryStats.stackTip(null, null));
    }

    @Test
    void romanNumbersAreReadOnlyInTheUsualSpelling() {
        assertEquals(221, ChocolateFactoryStats.romanToInt("CCXXI"));
        assertEquals(4, ChocolateFactoryStats.romanToInt("IV"));
        assertEquals(42, ChocolateFactoryStats.romanToInt("XLII"));
        assertEquals(1994, ChocolateFactoryStats.romanToInt("MCMXCIV"));
        assertEquals(0, ChocolateFactoryStats.romanToInt("IIII"), "IV ist die Schreibweise");
        assertEquals(0, ChocolateFactoryStats.romanToInt("VX"));
        assertEquals(0, ChocolateFactoryStats.romanToInt("IC"));
        assertEquals(0, ChocolateFactoryStats.romanToInt("ABC"));
        assertEquals(0, ChocolateFactoryStats.romanToInt(""));
        assertEquals(0, ChocolateFactoryStats.romanToInt(null));
    }

    @Test
    void aChocolateCostIsFoundWhateverItsFormat() {
        assertTrue(ChocolateFactoryStats.hasChocolateCost(costing("1,234,567")));
        assertTrue(ChocolateFactoryStats.hasChocolateCost(costing("1.5M")));
        assertFalse(ChocolateFactoryStats.hasChocolateCost(MAXED_LORE));
        assertFalse(ChocolateFactoryStats.hasChocolateCost(List.of("Cost", "250 Copper")));
        assertFalse(ChocolateFactoryStats.hasChocolateCost(List.of()));
    }

    @Test
    void theTimeTowerShowsItsChargesGreenWhileItRunsAndRedOtherwise() {
        assertEquals(new ChocolateFactoryStats.Tip("1/3", 0xFF55FF55),
                ChocolateFactoryStats.stackTip("Time Tower III", List.of("Charges: 1/3", "Status: ACTIVE 59m58s", "Next Charge: 7h59m58s")));
        assertEquals(new ChocolateFactoryStats.Tip("2/3", 0xFFFF5555),
                ChocolateFactoryStats.stackTip("Time Tower III", List.of("Charges: 2/3", "Status: INACTIVE", "Next Charge: 7h")));
        assertEquals(new ChocolateFactoryStats.Tip("0/3", 0xFFFF5555), ChocolateFactoryStats.stackTip("Time Tower III", List.of("Charges: 0/3")), "ohne Zeile Status: nicht aktiv");
    }

    @Test
    void theChargesComeBeforeTheTickOfTheHighestLevel() {
        List<String> maxedTower = List.of("Charges: 3/3", "Status: INACTIVE", "Maxed out!");
        assertEquals(new ChocolateFactoryStats.Tip("3/3", 0xFFFF5555), ChocolateFactoryStats.stackTip("Time Tower X", maxedTower));
    }

    @Test
    void aTimeTowerNobodyKnowsShowsNothing() {
        assertNull(ChocolateFactoryStats.stackTip("Time Tower", List.of("What does it do? Nobody knows...")));
    }

    @Test
    void theHitmanShowsTheEggsToCollectOnlyWhenThereAreSome() {
        assertEquals(new ChocolateFactoryStats.Tip("9", 0xFF55FF55), ChocolateFactoryStats.stackTip("Rabbit Hitman", List.of("Available eggs: 9", "Purchased slots: 28/28")));
        assertNull(ChocolateFactoryStats.stackTip("Rabbit Hitman", List.of("Available eggs: 0", "Purchased slots: 28/28")));
    }
}
