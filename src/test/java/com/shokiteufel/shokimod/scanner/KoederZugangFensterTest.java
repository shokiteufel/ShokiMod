package com.shokiteufel.shokimod.scanner;

import com.shokiteufel.shokimod.paket.kern.Ereignis;
import com.shokiteufel.shokimod.paket.kern.Kern;
import com.shokiteufel.shokimod.paket.kern.Stapel;
import java.util.ArrayList;
import java.util.Collections;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The case from the log of 12.11. (21:28:45 to 21:29:16): four times 1,408 Whale Bait taken from the sack and sold at the Bazaar. The
 * sack message came with "Last 30s", the first withdrawal was a good 31 s before it and fell out of the window - 1,408 pieces counted as used up
 * while fishing ("-1415" in the tracker).
 */
class KoederZugangFensterTest {
    private static final long S = 1_000_000_000L;

    private static Stapel bait(int menge) {
        return new Stapel("WHALE_BAIT", "minecraft:lime_dye", "Whale Bait", menge, null);
    }

    /** A withdrawal from the sack: command, then the item arrives in the inventory (slot {@code platz}) */
    private static void holen(Kern kern, long nanos, long nr, int platz, int menge) {
        kern.uhr(nanos);
        kern.bei(new Ereignis.Befehl(nr));
        kern.bei(new Ereignis.Platz(nr + 4, 0, platz, bait(menge)));
    }

    private static Kern vierEntnahmen() {
        Kern kern = new Kern();
        kern.bei(new Ereignis.Welt(1L));
        kern.bei(new Ereignis.Inhalt(2L, 0, new ArrayList<>(Collections.nCopies(Kern.PLAETZE, Stapel.LEER))));
        // 21:28:45, :50, :53, :56 - as seconds from the first withdrawal
        holen(kern, 100 * S, 1_000L, 12, 64);
        holen(kern, 105 * S, 2_000L, 13, 64);
        holen(kern, 108 * S, 3_000L, 14, 64);
        holen(kern, 111 * S, 4_000L, 15, 64);
        return kern;
    }

    @Test
    void theFirstOfFourWithdrawalsLiesJustOutsideTheNamedWindowButInsideTheOneUsed() {
        Kern kern = vierEntnahmen();
        // 21:29:16: 31 s after the first, "Last 30s"; the message names 4 x 64 + 7 used up
        kern.uhr(131 * S);
        assertEquals(7, kern.zugangAbziehen("WHALE_BAIT", 4 * 64 + 7, ItemChanges.zugangsFenster(30 * S)),
                "all four withdrawals are explained, only the 7 from fishing remain");
    }

    @Test
    void theNamedWindowAloneWouldHaveMissedTheFirstOne() {
        Kern kern = vierEntnahmen();
        kern.uhr(131 * S);
        assertEquals(64 + 7, kern.zugangAbziehen("WHALE_BAIT", 4 * 64 + 7, 30 * S), "this is how it was: the first withdrawal fell out");
    }

    @Test
    void aWithdrawalFarOlderThanTheWindowIsStillNotUsed() {
        Kern kern = new Kern();
        kern.bei(new Ereignis.Welt(1L));
        kern.bei(new Ereignis.Inhalt(2L, 0, new ArrayList<>(Collections.nCopies(Kern.PLAETZE, Stapel.LEER))));
        holen(kern, 100 * S, 1_000L, 12, 64);
        kern.uhr(160 * S);
        assertEquals(64, kern.zugangAbziehen("WHALE_BAIT", 64, ItemChanges.zugangsFenster(30 * S)), "60 s old: belongs to an earlier message");
    }

    @Test
    void theUsedWindowIsWiderThanTheNamedOneAndNotByMuch() {
        long w = ItemChanges.zugangsFenster(30 * S);
        assertTrue(w > 33 * S, "more than the 3 s that the removal gets");
        assertTrue(w <= 45 * S, "but no free pass: " + w / S + " s");
    }
}
