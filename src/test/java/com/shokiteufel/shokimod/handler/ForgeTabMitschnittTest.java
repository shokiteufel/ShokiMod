package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.handler.ForgeTab.Kind;
import com.shokiteufel.shokimod.handler.ForgeTab.Slot;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The Forge widget of the tab list the way Hypixel sent it on 09.11. (recording by Schiggy, 11:42 to 11:44 in the Dwarven Mines):
 * the heading "Forges:", below it seven lines. Until then the format had only been built from Skyblocker's source code.
 */
class ForgeTabMitschnittTest {

    /** 11:42:58, on entering the mines: all seven slots show "Ready!" (that is how it was in the tab before he collected them) */
    private static final List<String> BEIM_BETRETEN = List.of("Forges:",
            "1) Glacite Amalgamation: Ready!", "2) Glacite Amalgamation: Ready!", "3) Glacite Amalgamation: Ready!",
            "4) Glacite Amalgamation: Ready!", "5) Glacite Amalgamation: Ready!", "6) Glacite Amalgamation: Ready!",
            "7) Glacite Amalgamation: Ready!");

    /** 11:43:04, after "You have claimed 7 items from The Forge!" */
    private static final List<String> NACH_DEM_ABHOLEN = List.of("Forges:",
            "1) EMPTY", "2) EMPTY", "3) EMPTY", "4) EMPTY", "5) EMPTY", "6) EMPTY", "7) EMPTY");

    /** 11:43:10 to 11:43:25: one Glacite Amalgamation put into each slot, shown as "2h" - without minutes */
    private static final List<String> NACH_DEM_EINLEGEN = List.of("Forges:",
            "1) Glacite Amalgamation: 2h", "2) Glacite Amalgamation: 2h", "3) Glacite Amalgamation: 2h",
            "4) Glacite Amalgamation: 2h", "5) Glacite Amalgamation: 2h", "6) Glacite Amalgamation: 2h",
            "7) Glacite Amalgamation: 2h");

    @Test
    void sevenReadySlotsAreRead() {
        List<Slot> slots = ForgeTab.parse(BEIM_BETRETEN);
        assertEquals(7, slots.size());
        for (int i = 0; i < 7; i++) {
            assertEquals(i + 1, slots.get(i).number());
            assertEquals(Kind.READY, slots.get(i).kind());
            assertEquals("Glacite Amalgamation", slots.get(i).item());
        }
    }

    @Test
    void sevenEmptySlotsAreRead() {
        List<Slot> slots = ForgeTab.parse(NACH_DEM_ABHOLEN);
        assertEquals(7, slots.size());
        assertTrue(slots.stream().allMatch(s -> s.kind() == Kind.EMPTY));
    }

    @Test
    void twoHoursWithoutMinutesIsARunningSlot() {
        List<Slot> slots = ForgeTab.parse(NACH_DEM_EINLEGEN);
        assertEquals(7, slots.size());
        for (Slot s : slots) {
            assertEquals(Kind.RUNNING, s.kind());
            assertEquals("Glacite Amalgamation", s.item());
            assertEquals(2 * 3_600_000L, s.shownMs());
        }
    }

    @Test
    void aSingleLineOfTheWidgetAloneIsNotAWidget() {
        // Hypixel sends the lines individually; only the whole tab list with "Forges:" in front is the widget
        assertTrue(ForgeTab.parse(List.of("1) Glacite Amalgamation: 2h")).isEmpty());
    }

    private static final long MIN = 60_000L;

    @Test
    void theUnitOfADisplayedTimeIsTheStepOfItsLastDigit() {
        assertEquals(3_600_000L, ForgeTab.unitOf(2 * 60 * MIN), "from two hours on only full hours");
        assertEquals(3_600_000L, ForgeTab.unitOf(5 * 60 * MIN));
        assertEquals(60_000L, ForgeTab.unitOf(119 * MIN), "below that hour and minute again");
        assertEquals(60_000L, ForgeTab.unitOf(60 * MIN));
        assertEquals(60_000L, ForgeTab.unitOf(74 * MIN));
        assertEquals(60_000L, ForgeTab.unitOf(MIN));
        assertEquals(1000L, ForgeTab.unitOf(8_000L));
        assertEquals(1000L, ForgeTab.unitOf(MIN + 5_000L));
        assertEquals(3_600_000L, ForgeTab.unitOf(26 * 3_600_000L));
        assertEquals(86_400_000L, ForgeTab.unitOf(2 * 86_400_000L));
    }

    @Test
    void theSpanOfADisplayedTimeIsOneUnitBelowIt() {
        // "1h 14m" means: more than 1h 13m, at most 1h 14m
        assertEquals(74 * MIN - MIN, ForgeTab.spanne(74 * MIN)[0]);
        assertEquals(74 * MIN, ForgeTab.spanne(74 * MIN)[1]);
        assertEquals(3_000L, ForgeTab.spanne(4_000L)[0], "under a minute the second counts");
    }

    @Test
    void fromTwoHoursOnTheTabShowsWholeHoursRoundedDown() {
        // Recording 09.11., 17:03 to 17:19: the tab showed "2h" the whole time, the forge window said "Time Remaining: 2h 20m 24s" at 17:18
        long h2 = 120 * MIN;
        assertTrue(ForgeTab.nurStunden(h2));
        assertTrue(ForgeTab.nurStunden(180 * MIN));
        assertTrue(!ForgeTab.nurStunden(119 * MIN), "under two hours minutes");
        assertTrue(!ForgeTab.nurStunden(130 * MIN), "not a full hour value");
        assertEquals(h2, ForgeTab.spanne(h2)[0], "rounded down: at least two hours");
        assertEquals(h2 + 60 * MIN, ForgeTab.spanne(h2)[1], "and less than three");
        long wahr = 2 * 60 * MIN + 20 * MIN + 24_000L;
        long[] g = ForgeTab.spanne(h2);
        assertTrue(wahr >= g[0] && wahr < g[1], "the real remaining time lies within the range");
    }

    @Test
    void theFirstEstimateOfAnHourOnlyDisplayIsTheMiddleOfItsHour() {
        long h2 = 120 * MIN;
        assertEquals(h2 + 30 * MIN, ForgeTab.erstSchaetzung(0L, h2), "nothing known: the middle of the hour");
        assertEquals(h2 + 20 * MIN, ForgeTab.erstSchaetzung(h2 + 20 * MIN, h2), "a fitting estimate stays");
        assertEquals(h2 + 60 * MIN - 1L, ForgeTab.erstSchaetzung(h2 + 5 * 60 * MIN, h2), "above it: the upper limit");
        assertEquals(h2 + 30 * MIN, ForgeTab.erstSchaetzung(h2 - 10 * MIN, h2), "below it: the middle");
    }

    @Test
    void aFlipBetweenTwoHourDisplaysHappensAtTheHourAboveTheNewOne() {
        // "3h" becomes "2h" when the remaining time drops below three hours
        assertEquals(180 * MIN - 1500L, ForgeTab.nachWechsel(180 * MIN, 120 * MIN));
        // the change from "2h" to "1h 59m" follows the minute rule
        assertEquals(119 * MIN - 1500L, ForgeTab.nachWechsel(120 * MIN, 119 * MIN));
    }

    @Test
    void theFirstEstimateKeepsAFittingEarlierOneAndOtherwiseTakesTheMiddle() {
        long shown = 56 * MIN;
        assertEquals(shown - 30_000L, ForgeTab.erstSchaetzung(0L, shown), "nothing known: the middle");
        assertEquals(shown - 20_000L, ForgeTab.erstSchaetzung(shown - 20_000L, shown), "a fitting estimate stays");
        assertEquals(shown, ForgeTab.erstSchaetzung(shown + 5 * MIN, shown), "above it: the upper limit");
        assertEquals(shown - 30_000L, ForgeTab.erstSchaetzung(shown - 5 * MIN, shown), "below it: the middle");
    }

    @Test
    void afterAFlipTheTimeIsTheDisplayedOneMinusTheDelayOfTheTab() {
        assertEquals(55 * MIN - 1500L, ForgeTab.nachWechsel(55 * MIN));
        assertEquals(10_000L - 500L, ForgeTab.nachWechsel(10_000L), "with a seconds display the half second");
    }
}
