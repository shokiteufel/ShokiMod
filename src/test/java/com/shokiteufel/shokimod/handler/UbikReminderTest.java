package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.data.ModConfig;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UbikReminderTest {

    private static final long MINUTE = 60_000L;
    private static final long HOUR = 60 * MINUTE;

    @Test
    void theWaitLineGivesTheExactRemainingTime() {
        // The example lines are the REGEX-TEST lines from SkyHanni's UbikReminder
        assertEquals(HOUR + 23 * MINUTE + 45_000L, UbikReminder.waitOf("SPLIT! You need to wait 1h 23m 45s before you can play again."));
        assertEquals(HOUR + 23 * MINUTE, UbikReminder.waitOf("SPLIT! You need to wait 1h 23m before you can play again."));
        assertEquals(12 * MINUTE + 34_000L, UbikReminder.waitOf("SPLIT! You need to wait 12m 34s before you can play again."));
        assertEquals(12 * MINUTE, UbikReminder.waitOf("SPLIT! You need to wait 12m before you can play again."));
        assertEquals(12_000L, UbikReminder.waitOf("SPLIT! You need to wait 12s before you can play again."));
    }

    @Test
    void otherLinesAreNoWaitLines() {
        assertEquals(-1L, UbikReminder.waitOf("SPLIT! You and Someone both chose to split and earned 100 coins."));
        assertEquals(-1L, UbikReminder.waitOf("[MVP+] Someone: SPLIT! You need to wait 1h before you can play again."));
        assertEquals(-1L, UbikReminder.waitOf("SPLIT! You need to wait soon before you can play again."), "no time without a unit");
        assertEquals(-1L, UbikReminder.waitOf("SPLIT! You need to wait 0s before you can play again."), "zero seconds are not a waiting time");
        assertEquals(-1L, UbikReminder.waitOf(""));
        assertEquals(-1L, UbikReminder.waitOf(null));
    }

    @Test
    void theGameWindowIsTheOneCalledSplitOrSteal() {
        assertTrue(UbikReminder.isGameTitle("Split or Steal"));
        assertTrue(UbikReminder.isGameTitle("§aSplit or Steal"), "colour codes do not count");
        assertTrue(UbikReminder.isGameTitle("  split or steal "), "upper and lower case and whitespace do not count");
        assertFalse(UbikReminder.isGameTitle("Split or Steal Rewards"), "only the window itself, no other one with the name in it");
        assertFalse(UbikReminder.isGameTitle("The Forge"));
        assertFalse(UbikReminder.isGameTitle(""));
        assertFalse(UbikReminder.isGameTitle(null));
    }

    @Test
    void theReminderIsDueOnceTheTimeIsOver() {
        long ready = 10 * HOUR;
        assertFalse(UbikReminder.due(ready, ready - 1L), "one millisecond too early");
        assertTrue(UbikReminder.due(ready, ready), "exactly on time");
        assertTrue(UbikReminder.due(ready, ready + HOUR), "whoever comes to SkyBlock later gets it then");
    }

    @Test
    void nothingRememberedMeansNothingIsDue() {
        assertFalse(UbikReminder.due(0L, 10 * HOUR), "0: nothing remembered or already reported");
        assertFalse(UbikReminder.due(-5L, 10 * HOUR));
    }

    @Test
    void theWaitFromTheWindowIsTwoHours() {
        assertEquals(2 * HOUR, UbikReminder.COOLDOWN_MILLIS);
    }

    @Test
    void theReminderIsOffFromTheStartAndRemembersNothing() {
        ModConfig fresh = new ModConfig();
        assertFalse(fresh.chat.reminder.ubikAlert, "new features are off by default");
        assertTrue(fresh.chat.reminder.ubikSound);
        assertEquals(0L, fresh.chat.reminder.ubikReadyAt);
    }

}
