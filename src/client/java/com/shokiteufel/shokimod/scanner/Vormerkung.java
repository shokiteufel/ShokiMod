package com.shokiteufel.shokimod.scanner;

import java.util.Collection;
import java.util.List;

/**
 * An amount that one path has already booked and that another path must not count again. No Minecraft types.
 *
 * <p>The loot of a corpse arrives in three ways: as a chat line ("UMBER CORPSE LOOT!" ... one line per item), as an addition to the inventory
 * (the core sees the slot update) and - what falls into a sack - as an entry of the sack message. The chat line books immediately and creates a
 * reservation; whoever sees the item afterwards on another path deducts from the reservation instead of counting once more. Up to 2.3.7
 * only the sack message deducted: loot that fell directly into the inventory stood twice in the box and in the balance of the shaft (user 16.11.).
 *
 * <p>Both orders work: chat first ({@link #vomInventarAbziehen}) and inventory first ({@link #gedeckt}).
 */
final class Vormerkung {
    final String id;
    int menge;
    final long nanos;
    /**
     * The chat line of the corpse that the reservation comes from. A line with several possible IDs creates one entry per ID,
     * but it is one amount: whoever consumes one of them consumes all. {@code null}: not a corpse line (craft, late entry).
     */
    final Object linie;

    Vormerkung(String id, int menge, long nanos, Object linie) {
        this.id = id;
        this.menge = menge;
        this.nanos = nanos;
        this.linie = linie;
    }

    /** Deducts {@code n} from this reservation, and from all entries of the same chat line */
    private void abbuchen(List<Vormerkung> alle, int n) {
        for (Vormerkung v : alle) {
            if (v == this || (linie != null && v.linie == linie)) {
                v.menge = Math.max(0, v.menge - n);
            }
        }
    }

    /**
     * The sack message names an item: deduct from the reservation what another path has already booked.
     *
     * @param leben this long a reservation stays; older ones drop out
     * @return what of {@code menge} still counts
     */
    static int fuerSack(List<Vormerkung> vorgebucht, Collection<String> ids, int menge, long nanos, long leben) {
        int rest = menge;
        vorgebucht.removeIf(g -> nanos - g.nanos > leben);
        for (Vormerkung g : List.copyOf(vorgebucht)) {
            if (rest > 0 && g.menge > 0 && ids.contains(g.id)) {
                int genommen = Math.min(g.menge, rest);
                g.abbuchen(vorgebucht, genommen);
                rest -= genommen;
            }
        }
        vorgebucht.removeIf(g -> g.menge <= 0);
        return rest;
    }

    /**
     * Chat first: the core counts an addition to the inventory. If a corpse line has just booked this item, it is the same loot.
     *
     * <p>Only reservations of a corpse line ({@code linie != null}) and only with exactly this ID: craft lines and late entries have
     * their own path. The window is short - chat line and slot update are ticks apart, and an unrelated item of the same kind
     * should not meet a reservation for long.
     *
     * @return what of {@code menge} still counts as a find
     */
    static int vomInventarAbziehen(List<Vormerkung> vorgebucht, String id, int menge, long nanos, long fenster) {
        int rest = menge;
        if (id == null) {
            return rest;
        }
        for (Vormerkung g : List.copyOf(vorgebucht)) {
            if (rest > 0 && g.linie != null && g.menge > 0 && g.id.equals(id) && nanos - g.nanos <= fenster) {
                int genommen = Math.min(g.menge, rest);
                g.abbuchen(vorgebucht, genommen);
                rest -= genommen;
            }
        }
        vorgebucht.removeIf(g -> g.menge <= 0);
        return rest;
    }

    /**
     * Inventory first: a corpse line arrives, and the core has already counted the item as a find. The amount is covered and is taken out of the
     * list, so that it does not cover a second line.
     *
     * @param inventarFunde what the core has counted as a find and no corpse line has covered yet
     * @param ids           the possible IDs of the item of the line
     * @return how much of the line the inventory has already counted
     */
    static int gedeckt(List<Vormerkung> inventarFunde, Collection<String> ids, int menge, long nanos, long fenster) {
        int rest = menge;
        inventarFunde.removeIf(f -> nanos - f.nanos > fenster);
        for (Vormerkung f : inventarFunde) {
            if (rest > 0 && f.menge > 0 && ids.contains(f.id)) {
                int genommen = Math.min(f.menge, rest);
                f.menge -= genommen;
                rest -= genommen;
            }
        }
        inventarFunde.removeIf(f -> f.menge <= 0);
        return menge - rest;
    }
}
