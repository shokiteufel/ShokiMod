package com.shokiteufel.shokimod.scanner;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The loot of a corpse must not count twice: from the chat line ("UMBER CORPSE LOOT!") and from the inventory or the sack message
 * (user 16.11.: "the loot that goes straight into the inventory is counted 2x from the Corpse loot").
 */
class VormerkungTest {

    private static final long S = 1_000_000_000L;
    private static final long FENSTER = 10 * S;
    private static final long LEBEN = 60 * S;

    private final List<Vormerkung> vorgebucht = new ArrayList<>();
    private final List<Vormerkung> inventarFunde = new ArrayList<>();

    /** What ItemChanges.bucheLeiche does: first look in the inventory, reserve the rest. Returns how much is booked. */
    private int leichenZeile(List<String> ids, int menge, long nanos) {
        int gedeckt = Vormerkung.gedeckt(inventarFunde, ids, menge, nanos, FENSTER);
        int zuBuchen = menge - gedeckt;
        if (zuBuchen > 0) {
            Object linie = new Object();
            for (String id : ids) vorgebucht.add(new Vormerkung(id, zuBuchen, nanos, linie));
        }
        return zuBuchen;
    }

    /** What ItemChanges.zugang does: deduct against the reservation, remember the rest as a find. Returns how much counts. */
    private int inventarZugang(String id, int menge, long nanos) {
        int zaehlt = Vormerkung.vomInventarAbziehen(vorgebucht, id, menge, nanos, FENSTER);
        if (zaehlt > 0) inventarFunde.add(new Vormerkung(id, zaehlt, nanos, null));
        return zaehlt;
    }

    @Test
    void lootThatLandsInTheInventoryAfterTheChatLineCountsOnce() {
        assertEquals(20, leichenZeile(List.of("FINE_JADE_GEM"), 20, 100 * S));
        assertEquals(0, inventarZugang("FINE_JADE_GEM", 20, 101 * S), "the chat line has already booked the 20");
    }

    @Test
    void lootThatLandsInTheInventoryBeforeTheChatLineCountsOnce() {
        assertEquals(20, inventarZugang("FINE_JADE_GEM", 20, 100 * S), "the core counts first");
        assertEquals(0, leichenZeile(List.of("FINE_JADE_GEM"), 20, 101 * S), "the chat line finds the find and books nothing");
    }

    @Test
    void onlyTheInventoryPartIsCoveredWhenTheRestGoesIntoTheSack() {
        // 20 according to chat: 8 fall into the inventory first, 12 into the sack
        assertEquals(8, inventarZugang("FINE_JADE_GEM", 8, 100 * S), "the core counts the 8 first");
        assertEquals(12, leichenZeile(List.of("FINE_JADE_GEM"), 20, 101 * S), "the chat line books only the 12 that the inventory does not know");
        assertEquals(0, Vormerkung.fuerSack(vorgebucht, List.of("FINE_JADE_GEM"), 12, 110 * S, LEBEN),
                "the 12 in the sack are the reservation of the chat line");
    }

    @Test
    void theSackMessageAndTheInventoryShareOnePool() {
        leichenZeile(List.of("FINE_JADE_GEM"), 20, 100 * S);
        // 20 according to chat: 8 into the inventory, the sack message names 12 - 20 together, nothing is left over
        assertEquals(0, inventarZugang("FINE_JADE_GEM", 8, 101 * S));
        assertEquals(0, Vormerkung.fuerSack(vorgebucht, List.of("FINE_JADE_GEM"), 12, 110 * S, LEBEN));
        assertTrue(vorgebucht.isEmpty(), "the reservation is used up");
        // a later real find of the same item counts in full again
        assertEquals(5, inventarZugang("FINE_JADE_GEM", 5, 120 * S));
    }

    @Test
    void aSackFindThatTheCorpseDidNotBringStillCounts() {
        leichenZeile(List.of("FINE_JADE_GEM"), 20, 100 * S);
        assertEquals(15, Vormerkung.fuerSack(vorgebucht, List.of("FINE_JADE_GEM"), 35, 110 * S, LEBEN),
                "20 of the 35 in the sack are the loot of the corpse, 15 are a real find");
    }

    @Test
    void severalIdsOfOneLineAreOneAmount() {
        // a line with two possible IDs: the inventory names one, the sack message later both - nothing is left over
        leichenZeile(List.of("FINE_JADE_GEM", "JADE_GEM_FINE"), 6, 100 * S);
        assertEquals(0, inventarZugang("FINE_JADE_GEM", 6, 101 * S));
        assertEquals(4, Vormerkung.fuerSack(vorgebucht, List.of("FINE_JADE_GEM", "JADE_GEM_FINE"), 4, 105 * S, LEBEN),
                "the sister ID must not deduct the 6 again: the sack find of 4 is a real find");
        assertTrue(vorgebucht.isEmpty());
    }

    @Test
    void aFindOutsideTheWindowIsNotTheCorpseLoot() {
        leichenZeile(List.of("FINE_JADE_GEM"), 20, 100 * S);
        assertEquals(20, inventarZugang("FINE_JADE_GEM", 20, 100 * S + FENSTER + S), "only after the window: a different find");
        assertEquals(20, leichenZeile(List.of("FINE_TOPAZ_GEM"), 20, 200 * S));
        // and the other way round: an old find does not cover the later line
        List<Vormerkung> alt = new ArrayList<>();
        alt.add(new Vormerkung("FINE_RUBY_GEM", 9, 0, null));
        assertEquals(0, Vormerkung.gedeckt(alt, List.of("FINE_RUBY_GEM"), 9, FENSTER + S, FENSTER));
    }

    @Test
    void craftAndRescueLinesAreNotTouchedByTheInventory() {
        // Reservations without a corpse line (craft, backfill) have their own path: a gain deducts nothing there
        vorgebucht.add(new Vormerkung("ENCHANTED_COAL", 5, 100 * S, null));
        assertEquals(5, inventarZugang("ENCHANTED_COAL", 5, 101 * S));
        assertFalse(vorgebucht.isEmpty());
        assertEquals(0, Vormerkung.fuerSack(vorgebucht, List.of("ENCHANTED_COAL"), 5, 102 * S, LEBEN), "the sack message deducts as before");
    }

    @Test
    void oneFindCoversOneLineOnly() {
        assertEquals(10, inventarZugang("FINE_JADE_GEM", 10, 100 * S));
        assertEquals(0, leichenZeile(List.of("FINE_JADE_GEM"), 10, 101 * S));
        assertEquals(10, leichenZeile(List.of("FINE_JADE_GEM"), 10, 102 * S), "the find is used up, the second line is a second corpse");
    }

    @Test
    void oldEntriesExpire() {
        vorgebucht.add(new Vormerkung("X", 3, 0, new Object()));
        assertEquals(3, Vormerkung.fuerSack(vorgebucht, List.of("X"), 3, LEBEN + S, LEBEN), "after the lifetime the reservation is gone");
    }
}
