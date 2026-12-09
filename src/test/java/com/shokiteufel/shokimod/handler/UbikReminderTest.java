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
        // Die Beispielzeilen sind die REGEX-TEST-Zeilen aus SkyHannis UbikReminder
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
        assertEquals(-1L, UbikReminder.waitOf("SPLIT! You need to wait soon before you can play again."), "ohne Einheit keine Zeit");
        assertEquals(-1L, UbikReminder.waitOf("SPLIT! You need to wait 0s before you can play again."), "null Sekunden sind keine Wartezeit");
        assertEquals(-1L, UbikReminder.waitOf(""));
        assertEquals(-1L, UbikReminder.waitOf(null));
    }

    @Test
    void theGameWindowIsTheOneCalledSplitOrSteal() {
        assertTrue(UbikReminder.isGameTitle("Split or Steal"));
        assertTrue(UbikReminder.isGameTitle("§aSplit or Steal"), "Farbcodes zählen nicht");
        assertTrue(UbikReminder.isGameTitle("  split or steal "), "Groß- und Kleinschreibung und Leerraum zählen nicht");
        assertFalse(UbikReminder.isGameTitle("Split or Steal Rewards"), "nur das Fenster selbst, kein anderes mit dem Namen darin");
        assertFalse(UbikReminder.isGameTitle("The Forge"));
        assertFalse(UbikReminder.isGameTitle(""));
        assertFalse(UbikReminder.isGameTitle(null));
    }

    @Test
    void theReminderIsDueOnceTheTimeIsOver() {
        long ready = 10 * HOUR;
        assertFalse(UbikReminder.due(ready, ready - 1L), "eine Millisekunde zu früh");
        assertTrue(UbikReminder.due(ready, ready), "genau zur Zeit");
        assertTrue(UbikReminder.due(ready, ready + HOUR), "wer später nach SkyBlock kommt, bekommt sie dann");
    }

    @Test
    void nothingRememberedMeansNothingIsDue() {
        assertFalse(UbikReminder.due(0L, 10 * HOUR), "0: nichts gemerkt oder schon gemeldet");
        assertFalse(UbikReminder.due(-5L, 10 * HOUR));
    }

    @Test
    void theWaitFromTheWindowIsTwoHours() {
        assertEquals(2 * HOUR, UbikReminder.COOLDOWN_MILLIS);
    }

    @Test
    void theReminderIsOffFromTheStartAndRemembersNothing() {
        ModConfig fresh = new ModConfig();
        assertFalse(fresh.chat.reminder.ubikAlert, "neue Funktionen sind von Haus aus aus");
        assertTrue(fresh.chat.reminder.ubikSound);
        assertEquals(0L, fresh.chat.reminder.ubikReadyAt);
    }

}
