package com.shokiteufel.shokimod.scanner;

import java.util.ArrayList;
import java.util.List;

import com.shokiteufel.shokimod.scanner.BazaarZeile.Geholt;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class BazaarZeileTest {

    @Test
    void theRealClaimLineIsRead() {
        // Mitschnitt Cobnick 09.12.: der Kaufauftrag ging in den Sack, die Sack-Meldung nannte 29.760 Ink Sac
        assertEquals(new Geholt("Ink Sac", 29760),
                BazaarZeile.lesen("[Bazaar] Claimed 29,760x Ink Sac worth 72,912,000 coins bought for 2,450 each!"));
    }

    @Test
    void aShortenedPriceIsReadToo() {
        assertEquals(new Geholt("Nessie Shard", 24),
                BazaarZeile.lesen("[Bazaar] Claimed 24x Nessie Shard worth 4.8M coins bought for 202k each!"));
    }

    @Test
    void anItemNameWithSeveralWordsIsKeptWhole() {
        assertEquals(new Geholt("Enchanted Raw Salmon", 640),
                BazaarZeile.lesen("[Bazaar] Claimed 640x Enchanted Raw Salmon worth 1,234,567.5 coins bought for 1,929.0 each!"));
    }

    @Test
    void theCoinsOfASaleAreNoClaimOfGoods() {
        assertNull(BazaarZeile.lesen("[Bazaar] Claimed 1,234,567 coins from selling 100x Ink Sac at 12,345 each!"));
    }

    @Test
    void otherBazaarLinesAreNoClaimLines() {
        assertNull(BazaarZeile.lesen("[Bazaar] Claiming order..."));
        assertNull(BazaarZeile.lesen("[Bazaar] Buy Order Setup! 29,760x Ink Sac for 72,912,000 coins."));
        assertNull(BazaarZeile.lesen("[Bazaar] Bought 64x Ink Sac for 156,800 coins!"));
        assertNull(BazaarZeile.lesen("[Sacks] +29,760 items. (Last 5s.)"));
        assertNull(BazaarZeile.lesen(""));
        assertNull(BazaarZeile.lesen(null));
    }

    @Test
    void theSackMessageAfterTheClaimIsNotAFind() {
        // Dieselbe Gegenrechnung wie bei einer Craft-Zeile: Claim vormerken, die Sack-Meldung zieht ab
        List<Vormerkung> vorgebucht = new ArrayList<>();
        vorgebucht.add(new Vormerkung("INK_SACK", 29760, 0L, null));
        int rest = Vormerkung.fuerSack(vorgebucht, List.of("INK_SACK"), 29760, 5_000_000_000L, 60_000_000_000L);
        assertEquals(0, rest);
    }

    @Test
    void aRealFindInTheSameMessageStaysACount() {
        List<Vormerkung> vorgebucht = new ArrayList<>();
        vorgebucht.add(new Vormerkung("INK_SACK", 100, 0L, null));
        int rest = Vormerkung.fuerSack(vorgebucht, List.of("INK_SACK"), 130, 5_000_000_000L, 60_000_000_000L);
        assertEquals(30, rest, "was über die abgeholte Menge hinausgeht, bleibt ein Fund");
    }
}
