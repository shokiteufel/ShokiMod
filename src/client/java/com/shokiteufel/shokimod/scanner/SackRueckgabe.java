package com.shokiteufel.shokimod.scanner;

import com.shokiteufel.shokimod.paket.kern.Kern;
import java.util.ArrayList;

/**
 * What you take out of the sack and put back in is never a find.
 *
 * <p>The sack message summarizes a span ("Last 5s") and only arrives at its end. If the span begins with putting back, the
 * outflow from the inventory is, at the time of the message, already as old as its window or slightly older, and the matching against the outflows does not take hold
 * (Schiggy 09.11., 19:37: fetched 13 Lotus Gold, waited for the message of the withdrawal, put them back: booked as a find). Two things catch this:
 *
 * <ul>
 *   <li>A margin of {@link #ABGANG_SPIELRAUM_NANOS} on the message's window (the window is accurate to seconds, its point in time varies).</li>
 *   <li>The account of withdrawals: what the sack has recently reported as taken out ("Removed items") may, on a later "+" message,
 *       be offset against an outflow of the same item from the inventory up to {@link #RUECKGABE_FENSTER_NANOS} before it. It takes both,
 *       the withdrawal <b>and</b> the outflow: whoever only gets loot into the sack without anything leaving the inventory loses nothing.</li>
 * </ul>
 */
final class SackRueckgabe {

    /** Addition to the window of the sack message when matching against the outflows from the inventory */
    static final long ABGANG_SPIELRAUM_NANOS = 3_000_000_000L;
    /** This long a reported withdrawal counts as the basis for a return */
    static final long ENTNOMMEN_LEBEN_NANOS = 600_000_000_000L;
    /** This far the outflow of the return may lie before the message if the goods were previously taken out of the sack */
    static final long RUECKGABE_FENSTER_NANOS = 30_000_000_000L;

    private static final int MAX_POSTEN = 128;

    private static final class Posten {
        final String id;
        int menge;
        final long nanos;

        Posten(String id, int menge, long nanos) {
            this.id = id;
            this.menge = menge;
            this.nanos = nanos;
        }
    }

    private final ArrayList<Posten> entnommen = new ArrayList<>();

    /** The sack has reported that {@code menge} of this item was taken out (line under "Removed items"). */
    void entnommen(String id, int menge, long nanos) {
        if (id == null || menge <= 0) {
            return;
        }
        entnommen.removeIf(p -> nanos - p.nanos > ENTNOMMEN_LEBEN_NANOS || p.menge <= 0);
        if (entnommen.size() >= MAX_POSTEN) {
            entnommen.remove(0);
        }
        entnommen.add(new Posten(id, menge, nanos));
    }

    /** How much of this item the sack has recently reported as taken out and has not yet been offset */
    int entnommenOffen(String id, long nanos) {
        int summe = 0;
        for (Posten p : entnommen) {
            if (p.id.equals(id) && nanos - p.nanos <= ENTNOMMEN_LEBEN_NANOS) {
                summe += p.menge;
            }
        }
        return summe;
    }

    /**
     * Offsets a "+" message ({@code rest} units) against goods that were previously taken out of the sack and have now disappeared from the
     * inventory again. Only as much as the withdrawals provide, and only against outflows of the last {@link #RUECKGABE_FENSTER_NANOS}.
     *
     * @return what is left over, that is, what counts as a find
     */
    int verrechnen(Kern kern, String id, int rest, long nanos) {
        if (kern == null || rest <= 0) {
            return rest;
        }
        int erlaubt = entnommenOffen(id, nanos);
        if (erlaubt <= 0) {
            return rest;
        }
        int versuch = Math.min(rest, erlaubt);
        int uebrig = kern.abgangAbziehen(id, versuch, RUECKGABE_FENSTER_NANOS);
        int verrechnet = versuch - uebrig;
        if (verrechnet > 0) {
            abbuchen(id, verrechnet);
        }
        return rest - verrechnet;
    }

    private void abbuchen(String id, int menge) {
        int offen = menge;
        for (int i = 0; i < entnommen.size() && offen > 0; i++) {
            Posten p = entnommen.get(i);
            if (!p.id.equals(id)) {
                continue;
            }
            int genommen = Math.min(p.menge, offen);
            p.menge -= genommen;
            offen -= genommen;
        }
        entnommen.removeIf(p -> p.menge <= 0);
    }

    void leeren() {
        entnommen.clear();
    }
}
