package com.shokiteufel.shokimod.chat;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Odin > Hide Players > Only party members fragt die Party, wer drin ist */
class PartyRosterContainsTest {

    private static final String SELF = "Me";

    private static PartyRoster with(String... lines) {
        PartyRoster r = new PartyRoster();
        for (String line : lines) r.onLine(line, SELF);
        return r;
    }

    @Test
    void aMemberIsFoundWhateverTheSpelling() {
        PartyRoster r = with("You have joined [MVP+] Throwpo's party!", "[VIP] Second joined the party.");
        assertTrue(r.contains("Throwpo"));
        assertTrue(r.contains("throwpo"));
        assertTrue(r.contains("SECOND"));
    }

    @Test
    void someoneWhoIsNotInThePartyIsNotFound() {
        PartyRoster r = with("[VIP] Second joined the party.");
        assertFalse(r.contains("Stranger"));
        assertFalse(r.contains("Secon"), "ein Name ist kein Teilwort");
    }

    @Test
    void youAreNotInYourOwnList() {
        assertFalse(with("[VIP] Second joined the party.").contains(SELF));
    }

    @Test
    void nobodyIsFoundWithoutAPartyOrWithoutAName() {
        PartyRoster r = new PartyRoster();
        assertFalse(r.contains("Anyone"));
        assertFalse(r.contains(null));
        assertFalse(with("[VIP] Second joined the party.").contains(null));
    }

    @Test
    void someoneWhoLeftIsGone() {
        PartyRoster r = with("[VIP] Second joined the party.", "[VIP] Second has left the party.");
        assertFalse(r.contains("Second"));
    }

    @Test
    void afterTheEndOfThePartyNobodyIsFound() {
        PartyRoster r = with("[VIP] Second joined the party.", "You left the party.");
        assertFalse(r.contains("Second"));
    }
}
