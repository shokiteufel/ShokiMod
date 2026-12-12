package com.shokiteufel.shokimod.scanner;

import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Merging drop lines and finds (chat line against slot update), in both orders, and the stash window. */
class FundBuchTest {
    private static final List<String> FLASH = List.of("ENCHANTMENT_FLASH_1", "ENCHANTMENT_ULTIMATE_FLASH_1");

    private FundBuch buch;

    @BeforeEach
    void aufbauen() {
        buch = new FundBuch(19, 78);
    }

    @Test
    void theLineFirstAndTheInventoryWithinTheWindowCountsOnceWithItsExactId() {
        assertEquals(0, buch.dropZeile(FLASH, 1, 1_000L));
        assertEquals(1, buch.wartend());
        assertEquals(1, buch.fund("ENCHANTMENT_ULTIMATE_FLASH_1", 1, 1_006L), "the find counts, with the ID from the inventory");
        assertEquals(0, buch.wartend(), "the line is claimed");
        assertTrue(buch.takt(2_000L).isEmpty(), "nothing to backfill");
    }

    @Test
    void theInventoryFirstAndTheLineWithinTheLookBackNeedsNoRescue() {
        assertEquals(1, buch.fund("REVENANT_FLESH", 1, 1_000L));
        assertEquals(1, buch.dropZeile(List.of("REVENANT_FLESH"), 1, 1_008L), "the find came first");
        assertEquals(0, buch.wartend());
        assertTrue(buch.takt(5_000L).isEmpty());
    }

    @Test
    void aLineWithoutAnyInventoryUpdateIsTakenFromTheChatAfterTheWindow() {
        buch.dropZeile(FLASH, 1, 1_000L);
        assertTrue(buch.takt(1_019L).isEmpty(), "19 packets are still within the window");
        List<FundBuch.Rettung> r = buch.takt(1_020L);
        assertEquals(1, r.size());
        assertEquals(FLASH, r.get(0).ids());
        assertEquals(1, r.get(0).menge());
        assertEquals(1_000L, r.get(0).zeilenNr());
        assertEquals(0, buch.wartend());
    }

    @Test
    void aLateInventoryUpdateAfterTheRescueDoesNotCountAgainAndWidensTheWindow() {
        buch.dropZeile(FLASH, 1, 1_000L);
        buch.takt(1_030L); // backfilled
        assertEquals(19, buch.fenster());
        assertEquals(0, buch.fund("ENCHANTMENT_FLASH_1", 1, 1_050L), "already booked from the line");
        assertEquals(50, buch.fenster(), "the slot update came 50 packets after the line: the window grows to match");

        // the next line waits correspondingly longer
        buch.dropZeile(FLASH, 1, 2_000L);
        assertTrue(buch.takt(2_050L).isEmpty());
        assertEquals(1, buch.takt(2_051L).size());
    }

    /** Schiggy capture 08.11., "Clipped Wings": slot update 84 packets after the line, with a fixed window of 19/78 the drop counted twice. */
    @Test
    void theMeasuredLongestDelayOf84PacketsIsPairedNotCountedTwice() {
        FundBuch echt = new FundBuch(com.shokiteufel.shokimod.paket.kern.Kern.DROP_FENSTER_STANDARD,
                com.shokiteufel.shokimod.paket.kern.Kern.KLICK_FENSTER_STANDARD);
        echt.dropZeile(List.of("CLIPPED_WINGS"), 1, 1_000L);
        assertTrue(echt.takt(1_084L).isEmpty(), "84 packets are still within the window");
        assertEquals(1, echt.fund("CLIPPED_WINGS", 1, 1_084L), "the find claims the line and counts once");
        assertEquals(0, echt.wartend());

        // and if the update came even later, after the backfill: what is booked is booked
        echt.dropZeile(List.of("CLIPPED_WINGS"), 1, 5_000L);
        assertEquals(1, echt.takt(5_085L).size(), "nachgetragen");
        assertEquals(0, echt.fund("CLIPPED_WINGS", 1, 5_150L), "65 packets after the backfill: already booked");
    }

    /** The window learns, but the retention of the backfills has to grow with it, otherwise learning stops at {@code spaet}. */
    @Test
    void theKeepTimeOfARescueGrowsWithTheLearnedWindow() {
        buch.dropZeile(FLASH, 1, 1_000L);
        buch.takt(1_030L); // backfilled
        assertEquals(0, buch.fund("ENCHANTMENT_FLASH_1", 1, 1_070L), "70 packets: still within the retention of 78");
        assertEquals(70, buch.fenster());

        // now twice as long as the window applies: an update 130 packets after the line is still recognized (with a fixed 78 it was lost)
        buch.dropZeile(FLASH, 1, 2_000L);
        buch.takt(2_071L); // backfilled
        assertEquals(0, buch.fund("ENCHANTMENT_FLASH_1", 1, 2_130L), "130 packets after the line: already booked, not twice");
        assertEquals(130, buch.fenster(), "the window keeps learning");
    }

    private static final long SEKUNDE = 1_000_000_000L;
    private static final long T = 100 * SEKUNDE;

    /**
     * Slayer, capture 20.11. (Severed Hand): The gain was in the inventory, the line "CRAZY RARE DROP!" came 566 packets and a good second
     * later. The packet window (84) had long closed, the line no longer found its find, waited in vain and was backfilled: two Severed Hands.
     */
    @Test
    void aFindAFullSecondBeforeTheLineInADensePacketStreamStillCoversIt() {
        assertEquals(1, buch.fund("SEVERED_HAND", 1, 1_000L, T));
        assertEquals(1, buch.dropZeile(List.of("SEVERED_HAND"), 1, 1_566L, T + SEKUNDE), "566 packets, but only 1 s: the find claims the line");
        assertEquals(0, buch.wartend());
        assertTrue(buch.takt(1_700L, T + SEKUNDE + 200_000_000L).isEmpty(), "nothing to backfill");
    }

    /** Vial of Venom, second capture 20.11.: 1,791 packets between find and line (Tarantula area), under two seconds. */
    @Test
    void theMeasured1791PacketsUnderTwoSecondsArePairedToo() {
        assertEquals(1, buch.fund("VIAL_OF_VENOM", 1, 5_000L, T));
        assertEquals(1, buch.dropZeile(List.of("VIAL_OF_VENOM"), 1, 6_791L, T + 1_900_000_000L));
        assertEquals(0, buch.wartend());
    }

    @Test
    void aLineWaitsForItsFindForTheTimeWindowNotJustThePacketWindow() {
        buch.dropZeile(List.of("SEVERED_HAND"), 1, 1_000L, T);
        assertTrue(buch.takt(1_566L, T + SEKUNDE).isEmpty(), "the packets are used up (566 > 19), the time is not yet: it keeps waiting");
        assertEquals(1, buch.fund("SEVERED_HAND", 1, 1_700L, T + 2 * SEKUNDE), "the find comes after 2 s: claims the line, counts once");
        assertEquals(0, buch.wartend());
        assertTrue(buch.takt(1_800L, T + 5 * SEKUNDE).isEmpty(), "nothing was backfilled");
    }

    @Test
    void aLineIsOnlyRescuedWhenPacketsAndTimeAreBothUp() {
        buch.dropZeile(List.of("SEVERED_HAND"), 1, 1_000L, T);
        assertTrue(buch.takt(1_015L, T + 10 * SEKUNDE).isEmpty(), "a lot of time, but only 15 packets (window 19): still within the packet window as before");
        assertTrue(buch.takt(1_600L, T + 2 * SEKUNDE).isEmpty(), "many packets, but only 2 s");
        List<FundBuch.Rettung> r = buch.takt(1_600L, T + 3 * SEKUNDE + 1);
        assertEquals(1, r.size(), "both used up: backfilled from chat");
        assertEquals(0, buch.wartend());
    }

    @Test
    void aFindOlderThanBothWindowsIsForgottenAndCannotCoverALaterLine() {
        buch.fund("SEVERED_HAND", 1, 1_000L, T);
        assertEquals(0, buch.dropZeile(List.of("SEVERED_HAND"), 1, 1_600L, T + 4 * SEKUNDE), "4 s and 600 packets: a different drop");
        assertEquals(1, buch.wartend());
    }

    /** A sack find comes from a summary message ("Last 21s"); it gets no clock and does not claim a later, independent line. */
    @Test
    void aFindWithoutAClockKeepsOnlyThePacketWindow() {
        buch.fund("ENCHANTED_STRING", 1, 1_000L, 0L);
        assertEquals(0, buch.dropZeile(List.of("ENCHANTED_STRING"), 1, 1_200L, T + SEKUNDE), "200 packets, no clock: forgotten");
        assertEquals(1, buch.wartend());
    }

    @Test
    void aRescueIsRememberedAsLongAsTwiceTheTimeWindowToo() {
        buch.dropZeile(List.of("SEVERED_HAND"), 1, 1_000L, T);
        assertEquals(1, buch.takt(1_600L, T + 4 * SEKUNDE).size(), "nachgetragen");
        assertEquals(0, buch.fund("SEVERED_HAND", 1, 2_500L, T + 5 * SEKUNDE), "the update comes late: already booked, not twice");
    }

    @Test
    void anUnrelatedFindDoesNotCloseALine() {
        buch.dropZeile(FLASH, 1, 1_000L);
        assertEquals(3, buch.fund("ROTTEN_FLESH", 3, 1_004L));
        assertEquals(1, buch.wartend(), "a different item does not claim the line");
    }

    @Test
    void anOldUnmatchedFindIsForgottenAndCannotCoverALaterLine() {
        buch.fund("REVENANT_FLESH", 1, 1_000L);
        assertEquals(0, buch.dropZeile(List.of("REVENANT_FLESH"), 1, 1_500L), "the find is far outside the lookback");
        assertEquals(1, buch.wartend());
    }

    @Test
    void theAmountIsDrawnDownNotJustTicked() {
        buch.dropZeile(List.of("ENCHANTED_DIAMOND"), 3, 1_000L);
        assertEquals(2, buch.fund("ENCHANTED_DIAMOND", 2, 1_003L));
        assertEquals(1, buch.wartend(), "one piece of the line is still missing");
        List<FundBuch.Rettung> r = buch.takt(1_100L);
        assertEquals(1, r.get(0).menge(), "only what is missing gets backfilled");
    }

    @Test
    void closingTheWorldRescuesWhatWasStillWaiting() {
        buch.dropZeile(FLASH, 1, 1_000L);
        List<FundBuch.Rettung> r = buch.alleSchliessen(1_002L);
        assertEquals(1, r.size());
        assertEquals(0, buch.wartend());
    }

    @Test
    void theSackMessageBelongsToTheStashOnlyIfTheStashLineLiesInItsOwnWindow() {
        buch.stashZeile(100_000_000_000L);
        assertTrue(buch.stashGehoert(103_000_000_000L, 5_000_000_000L), "the message sums up the last 5 s, the line is 3 s before it");
        assertFalse(buch.stashGehoert(110_000_000_000L, 5_000_000_000L), "10 s later, outside the period of the message");
        assertFalse(buch.stashGehoert(99_000_000_000L, 5_000_000_000L), "a message before the stash line cannot contain the stash");
    }

    @Test
    void withoutAStashLineNoSackMessageBelongsToTheStash() {
        assertFalse(buch.stashGehoert(1L, 30_000_000_000L));
        buch.stashZeile(10L);
        buch.leeren();
        assertFalse(buch.stashGehoert(20L, 30_000_000_000L));
    }
}
