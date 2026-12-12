package com.shokiteufel.shokimod.scanner;

import com.shokiteufel.shokimod.paket.kern.Ereignis;
import com.shokiteufel.shokimod.paket.kern.Kern;
import com.shokiteufel.shokimod.paket.kern.Stapel;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Schiggy 09.11., 19:37: 13 Lotus Gold taken from the sack, waited for the chat message of the withdrawal, put back in - and the tracker
 * showed the 13 as a find. The removal from the inventory was at the start of the message's five-second span and was just older than the window when it arrived.
 */
class SackRueckgabeTest {
    private static final long S = 1_000_000_000L;
    private Kern kern;
    private SackRueckgabe rueckgabe;

    @BeforeEach
    void aufbauen() {
        kern = new Kern();
        rueckgabe = new SackRueckgabe();
    }

    private static Stapel lotus(int menge) {
        return new Stapel("LOTUS_GOLD", "minecraft:gold_ingot", "Lotus Gold", menge, null, false);
    }

    /** The inventory with 13 Lotus Gold in slot 13, then at time {@code sekunden} the stack leaves the inventory without a step of its own. */
    private void lotusAbgang(long sekunden) {
        List<Stapel> l = new ArrayList<>(Collections.nCopies(Kern.PLAETZE, Stapel.LEER));
        l.set(13, lotus(13));
        kern.bei(new Ereignis.Welt(1L));
        kern.bei(new Ereignis.Inhalt(2L, 0, l));
        kern.uhr(sekunden * S);
        kern.bei(new Ereignis.Platz(100L, 0, 13, Stapel.LEER));
    }

    @Test
    void aReturnAfterTheRemovalMessageIsNotAFind() {
        rueckgabe.entnommen("LOTUS_GOLD", 13, 100 * S); // the "Removed items" message came, the player waited for it
        lotusAbgang(130);
        kern.uhr(136 * S); // the "+" message comes 6 s after the removal, its window is 5 s (too tight for the matching of the message)
        assertEquals(13, kern.abgangAbziehen("LOTUS_GOLD", 13, 5 * S), "without leeway the matching does not take effect: that is how it got into the tracker");
        assertEquals(0, rueckgabe.verrechnen(kern, "LOTUS_GOLD", 13, 136 * S), "the account of the withdrawals offsets the return");
    }

    @Test
    void theSpielraumCoversAnOutflowFromTheStartOfTheSpan() {
        lotusAbgang(130);
        kern.uhr(135_400_000_000L); // 5.4 s old with a window of 5 s
        assertEquals(0, kern.abgangAbziehen("LOTUS_GOLD", 13, 5 * S + SackRueckgabe.ABGANG_SPIELRAUM_NANOS));
    }

    @Test
    void withoutARemovalTheKontoDoesNothing() {
        // Loot that fell directly into the sack while the same stack happened to leave the inventory: no offsetting without a withdrawal
        lotusAbgang(130);
        kern.uhr(136 * S);
        assertEquals(13, rueckgabe.verrechnen(kern, "LOTUS_GOLD", 13, 136 * S));
    }

    @Test
    void withoutAnOutflowFromTheInventoryTheKontoDoesNothing() {
        // Withdrawn, but nothing leaves the inventory: what the sack gets afterwards is new (for example loot)
        rueckgabe.entnommen("LOTUS_GOLD", 13, 100 * S);
        kern.bei(new Ereignis.Welt(1L));
        kern.uhr(136 * S);
        assertEquals(13, rueckgabe.verrechnen(kern, "LOTUS_GOLD", 13, 136 * S));
        assertEquals(13, rueckgabe.entnommenOffen("LOTUS_GOLD", 136 * S), "nothing offset, the account stays");
    }

    @Test
    void onlyAsMuchAsWasTakenOutIsCreditedAndNeverTwice() {
        rueckgabe.entnommen("LOTUS_GOLD", 5, 100 * S);
        lotusAbgang(130);
        kern.uhr(136 * S);
        assertEquals(8, rueckgabe.verrechnen(kern, "LOTUS_GOLD", 13, 136 * S), "5 taken, 13 back: 8 are left over");
        assertEquals(0, rueckgabe.entnommenOffen("LOTUS_GOLD", 136 * S));
        assertEquals(13, rueckgabe.verrechnen(kern, "LOTUS_GOLD", 13, 137 * S), "the same 5 do not count twice");
    }

    @Test
    void aRemovalOlderThanTenMinutesNoLongerCounts() {
        rueckgabe.entnommen("LOTUS_GOLD", 13, 100 * S);
        lotusAbgang(100 + 601);
        kern.uhr((100 + 607) * S);
        assertEquals(13, rueckgabe.verrechnen(kern, "LOTUS_GOLD", 13, (100 + 607) * S));
    }

    @Test
    void anOtherWareIsNotAffected() {
        rueckgabe.entnommen("ENCHANTED_POTATO", 13, 100 * S);
        lotusAbgang(130);
        kern.uhr(136 * S);
        assertEquals(13, rueckgabe.verrechnen(kern, "LOTUS_GOLD", 13, 136 * S));
    }
}
