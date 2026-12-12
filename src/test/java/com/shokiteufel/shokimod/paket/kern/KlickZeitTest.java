package com.shokiteufel.shokimod.paket.kern;

import com.shokiteufel.shokimod.paket.kern.Ereignis.Kurz;
import com.shokiteufel.shokimod.paket.kern.Kern.Ursache;
import com.shokiteufel.shokimod.paket.kern.Kern.Zugang;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A click counts as evidence as long as it is within the packet window or within the time. The case from the recording of 12.11. (Schiggy, Glacite Mineshaft):
 * click in the Bazaar menu (window 3, slot 16) at 17:37:47.112, window 4 opened and closed again, at 17:37:47.590 there are 10 Plasma
 * from the sack in the inventory (container 0, slot 11) - 0.48 s and 344 packets after the click. The packet window (78) was too narrow, the Plasma came as a find.
 */
class KlickZeitTest {
    private static final long MS = 1_000_000L;
    private Kern kern;
    private List<Zugang> zugaenge;

    @BeforeEach
    void aufbauen() {
        kern = new Kern();
        zugaenge = new ArrayList<>();
        kern.hoeren(new Kern.Hoerer() {
            @Override
            public void zugang(Zugang z) {
                zugaenge.add(z);
            }
        });
    }

    private static Stapel plasma(int menge) {
        return new Stapel("PLASMA", "minecraft:paper", "Plasma", menge, null);
    }

    private static List<Stapel> leer(int n) {
        return new ArrayList<>(Collections.nCopies(n, Stapel.LEER));
    }

    /** Container 0 empty as the starting state */
    private void ausgang() {
        kern.bei(new Ereignis.Welt(1L));
        kern.bei(new Ereignis.Inhalt(2L, 0, leer(Kern.PLAETZE)));
        zugaenge.clear();
    }

    /** Window 3 open and loaded, one click in it, then window 4 open and closed - as in the recording; the time is then at {@code t0} */
    private void klickImBazaar(long t0) {
        kern.uhr(t0 - 700 * MS);
        kern.bei(new Ereignis.MenueAuf(33_504L, 3, "Bazaar"));
        kern.bei(new Ereignis.Inhalt(33_698L, 3, leer(90)));
        kern.uhr(t0 - 478 * MS);
        kern.bei(new Ereignis.Klick(34_078L, 3, 16, "PICKUP", Map.of(16, Kurz.LEER), Kurz.LEER));
        kern.bei(new Ereignis.MenueAuf(34_126L, 4, "Sell Offer"));
        kern.uhr(t0 - 150 * MS);
        kern.bei(new Ereignis.MenueZu(34_269L, 4));
    }

    private Zugang einziger() {
        assertEquals(1, zugaenge.size(), () -> "expected exactly one addition: " + zugaenge);
        return zugaenge.get(0);
    }

    @Test
    void itemsArrivingHalfASecondAfterAClickAreItsAnswerEvenAfter344Packets() {
        ausgang();
        long t0 = 50_000L * MS;
        klickImBazaar(t0);
        kern.uhr(t0);
        kern.bei(new Ereignis.Platz(34_422L, 0, 11, plasma(10)));

        Zugang z = einziger();
        assertEquals(Ursache.KLICK_ANTWORT, z.ursache());
        assertTrue(z.beleg().contains("344 packets before") && z.beleg().contains("ms"), z.beleg());
        assertFalse(FundRegel.istFund(z), "fetched from the sack is not a find");
    }

    @Test
    void aSecondAndALittleLaterIsNoLongerTheAnswerAndStaysAFind() {
        ausgang();
        long t0 = 50_000L * MS;
        klickImBazaar(t0);
        kern.uhr(t0 + 1_000 * MS);
        kern.bei(new Ereignis.Platz(36_000L, 0, 11, plasma(10)));

        Zugang z = einziger();
        // 478 ms + 1000 ms after the click = 1.48 s > 1 s
        assertEquals(Ursache.UNBEKANNT, z.ursache());
        assertTrue(FundRegel.istFund(z), "without evidence it remains a find, as before");
    }

    @Test
    void withoutAClockOnlyThePacketWindowCounts() {
        ausgang();
        // no clock (now = 0): as before the change
        kern.bei(new Ereignis.MenueAuf(33_504L, 3, "Bazaar"));
        kern.bei(new Ereignis.Inhalt(33_698L, 3, leer(90)));
        kern.bei(new Ereignis.Klick(34_078L, 3, 16, "PICKUP", Map.of(16, Kurz.LEER), Kurz.LEER));
        kern.bei(new Ereignis.MenueZu(34_269L, 3));
        kern.bei(new Ereignis.Platz(34_422L, 0, 11, plasma(10)));
        assertEquals(Ursache.UNBEKANNT, einziger().ursache());
    }

    @Test
    void insideThePacketWindowTheClickStillCountsWithoutAnyTime() {
        ausgang();
        kern.bei(new Ereignis.MenueAuf(33_504L, 3, "Bazaar"));
        kern.bei(new Ereignis.Inhalt(33_698L, 3, leer(90)));
        kern.bei(new Ereignis.Klick(34_078L, 3, 16, "PICKUP", Map.of(16, Kurz.LEER), Kurz.LEER));
        // The menu stays open: the click still stands, the arrival carries the window's number
        kern.bei(new Ereignis.Platz(34_120L, 0, 11, plasma(10)));
        Zugang z = einziger();
        assertEquals(Ursache.KLICK_ANTWORT, z.ursache());
        assertTrue(z.beleg().contains("42 packets before") && !z.beleg().contains("ms"), z.beleg());
    }

    @Test
    void aMobDropWithoutAnyClickIsStillAMobDrop() {
        ausgang();
        kern.uhr(50_000L * MS);
        kern.bei(new Ereignis.MobTod(40_000L, 77));
        kern.bei(new Ereignis.Platz(40_005L, 0, 11, plasma(1)));
        Zugang z = einziger();
        assertEquals(Ursache.MOB_DROP, z.ursache());
        assertTrue(FundRegel.istFund(z));
    }
}
