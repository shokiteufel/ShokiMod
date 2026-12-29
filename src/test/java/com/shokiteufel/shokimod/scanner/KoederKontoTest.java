package com.shokiteufel.shokimod.scanner;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class KoederKontoTest {
    private static final long SECOND = 1_000_000_000L;

    @Test
    void onlyTheBaitOnTheHookCanComeBack() {
        KoederKonto konto = new KoederKonto();
        konto.used("BLESSED_BAIT", 0);
        assertTrue(konto.inUse("BLESSED_BAIT", 60 * SECOND));
        assertFalse(konto.inUse("GOLDEN_BAIT", 60 * SECOND), "the Seal's Golden Bait is a find");
        assertFalse(konto.inUse("BLESSED_BAIT", 11 * 60 * SECOND));
    }

    @Test
    void soldBaitWasNotUsed() {
        KoederKonto konto = new KoederKonto();
        konto.sold("GOLDEN_BAIT", 896, 0);
        assertEquals(0, konto.withoutSold("GOLDEN_BAIT", 880, SECOND));
        assertEquals(4, konto.withoutSold("GOLDEN_BAIT", 20, 2 * SECOND), "only what is left of the sale counts");
        konto.sold("GOLDEN_BAIT", 100, 3 * SECOND);
        assertEquals(50, konto.withoutSold("GOLDEN_BAIT", 50, 200 * SECOND), "an old sale no longer counts");
    }
}
