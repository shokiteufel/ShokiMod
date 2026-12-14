package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.data.ModConfig;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Guild / Party > Party > !sprofit: which line is the command, whose command counts, and the answer */
class ProfitPartyCommandTest {

    @Test
    void theCommandIsOnFromTheStartAnsweringOthersIsNot() {
        ModConfig c = new ModConfig();
        assertTrue(c.guild.party.sprofit);
        assertFalse(c.guild.party.profitCommandOthers);
    }

    @Test
    void theTopItemComesLast() {
        String answer = ProfitPartyCommand.answer(30_000_000d, 150 * 60_000L);
        assertEquals("Session Profit: 30m | Profit/h: 12m | Active: 2h 30m | Top: x11 Emperor's Skull",
                ProfitPartyCommand.withTop(answer, 11, "§6Emperor's Skull"));
        assertEquals(answer, ProfitPartyCommand.withTop(answer, 0, "Emperor's Skull"));
        assertEquals(answer, ProfitPartyCommand.withTop(answer, 3, null));
        assertEquals(answer, ProfitPartyCommand.withTop(answer, 3, " "));
    }

    @Test
    void upperAndLowerCaseDoNotMatter() {
        assertEquals("Shoki", ProfitPartyCommand.senderOf("Party > [MVP+] Shoki: !sprofit"));
        assertEquals("Shoki", ProfitPartyCommand.senderOf("Party > [MVP+] Shoki: !SProfit"));
        assertEquals("Shoki", ProfitPartyCommand.senderOf("Party > Shoki: !SPROFIT "));
    }

    @Test
    void onlyThePartyChatAndOnlyTheWordAlone() {
        assertNull(ProfitPartyCommand.senderOf("Guild > [MVP+] Shoki: !sprofit"));
        assertNull(ProfitPartyCommand.senderOf("Co-op > Shoki: !sprofit"));
        assertNull(ProfitPartyCommand.senderOf("[424] [MVP+] Shoki: !sprofit"));
        assertNull(ProfitPartyCommand.senderOf("From [MVP+] Shoki: !sprofit"));
        assertNull(ProfitPartyCommand.senderOf("Party > [MVP+] Shoki: try !sprofit"));
        assertNull(ProfitPartyCommand.senderOf("Party > [MVP+] Shoki: !sprofit now"));
        // Someone quoting a party line in another channel
        assertNull(ProfitPartyCommand.senderOf("[424] Shoki: Party > Shoki: !sprofit"));
        assertNull(ProfitPartyCommand.senderOf(null));
    }

    @Test
    void anotherMembersCommandOnlyCountsWithTheSwitch() {
        assertTrue(ProfitPartyCommand.counts("Shoki", "shoki", false));
        assertFalse(ProfitPartyCommand.counts("Other", "Shoki", false));
        assertTrue(ProfitPartyCommand.counts("Other", "Shoki", true));
        assertFalse(ProfitPartyCommand.counts(null, "Shoki", true));
    }

    @Test
    void theAnswerNamesTotalPerHourAndActiveTime() {
        // 30m profit in two and a half hours: 12m per hour
        assertEquals("Session Profit: 30m | Profit/h: 12m | Active: 2h 30m",
                ProfitPartyCommand.answer(30_000_000d, 150 * 60_000L));
        assertEquals("Session Profit: 500k | Profit/h: 1m | Active: 30m",
                ProfitPartyCommand.answer(500_000d, 30 * 60_000L));
        // No clock: only the total
        assertEquals("Session Profit: 1.5m", ProfitPartyCommand.answer(1_500_000d, 0L));
    }

    @Test
    void theDuration() {
        assertEquals("0m", ProfitPartyCommand.duration(59_000L));
        assertEquals("59m", ProfitPartyCommand.duration(59 * 60_000L));
        assertEquals("1h 0m", ProfitPartyCommand.duration(60 * 60_000L));
        assertEquals("12h 5m", ProfitPartyCommand.duration((12 * 60 + 5) * 60_000L));
    }
}
