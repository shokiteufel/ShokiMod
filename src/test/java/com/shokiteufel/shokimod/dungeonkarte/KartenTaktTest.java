package com.shokiteufel.shokimod.dungeonkarte;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Hypixel's map is only read when a map packet arrived (as in NoammAddons), as a safeguard every two and a half seconds */
class KartenTaktTest {

    @Test
    void theFirstPassReadsAndTheFollowingOnesDoNotWithoutAPacket() {
        KartenTakt takt = new KartenTakt();

        assertTrue(takt.lesen(false), "the first time it is read");
        for (int i = 0; i < KartenTakt.SICHERHEIT - 1; i++) {
            assertFalse(takt.lesen(false), "without a packet nothing is read (pass " + (i + 1) + ")");
        }
        assertTrue(takt.lesen(false), "as a safeguard it is read after ten passes anyway");
        assertFalse(takt.lesen(false));
    }

    @Test
    void aMapPacketMakesTheNextPassRead() {
        KartenTakt takt = new KartenTakt();
        takt.lesen(false);
        assertFalse(takt.lesen(false));

        takt.paket();

        assertTrue(takt.lesen(false));
        assertFalse(takt.lesen(false), "a packet counts once");
    }

    @Test
    void withoutThePacketLayerEveryPassReads() {
        KartenTakt takt = new KartenTakt();
        for (int i = 0; i < 5; i++) assertTrue(takt.lesen(true));
    }

    @Test
    void thePollingIsMuchRarerThanBefore() {
        KartenTakt takt = new KartenTakt();
        int gelesen = 0;
        for (int i = 0; i < 400; i++) {   // a hundred seconds at four passes per second, only one packet every 20 passes
            if (i % 20 == 0) takt.paket();
            if (takt.lesen(false)) gelesen++;
        }
        // per 20 passes: once because of the packet, once as a safeguard
        assertEquals(true, gelesen <= 41, "read: " + gelesen + " of 400 passes (previously all 400)");
    }
}
