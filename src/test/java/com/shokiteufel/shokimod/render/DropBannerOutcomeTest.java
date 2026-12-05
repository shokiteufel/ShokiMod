package com.shokiteufel.shokimod.render;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Das Ergebnis von "Double or Nothing" findet GENAU seinen Banner (Meldung des Users zu 2.11.4: bei einer Warteschlange stand "DOUBLED!!!" ueber einem Banner, der nicht zerbroeckelte, und manchmal
 * kam der Titel vor dem Banner - die Suche ging nach der Kennung des Gegenstands und traf den falschen oder einen, der noch nicht lief).
 */
class DropBannerOutcomeTest {

    @BeforeEach
    @AfterEach
    void clean() {
        DropBanner.clearForTest();
    }

    private static Object queue(String headline) {
        // Ohne Kennung: Das Bild des Gegenstands braucht kein Spiel
        DropBanner.show(null, "", headline, "5.8m", "Tier 1", 0x55FF55, null, 5_800_000d, 0L, null);
        return DropBanner.lastShown();
    }

    @Test
    void theHandleIsTheBannerThatWasQueuedLast() {
        assertNull(DropBanner.lastShown(), "nichts eingereiht: kein Griff");
        Object first = queue("Shredded Sinew");
        Object second = queue("Shredded Sinew");
        assertNotNull(first);
        assertNotNull(second);
        assertNotSame(first, second, "zwei Funde desselben Gegenstands haben zwei Griffe - die Kennung haette sie verwechselt");
    }

    @Test
    void anOutcomeIsTakenOnceByItsOwnBanner() {
        Object first = queue("Shredded Sinew");
        Object second = queue("Shredded Sinew");
        assertTrue(DropBanner.armOutcome(first, 1_100L, 900L, "DOUBLED!!!", "2x Shredded Sinew", 0x55FF55, 600L, 2_300L));
        assertFalse(DropBanner.armOutcome(first, 1_100L, 900L, "DELETED!!", "x", 0xFF5555, 600L, 2_300L), "ein Banner traegt nur ein Ergebnis");
        assertTrue(DropBanner.armOutcome(second, 1_100L, 900L, "DELETED!!", "Shredded Sinew", 0xFF5555, 600L, 2_300L), "der zweite Fund hat sein eigenes");
    }

    @Test
    void aBannerThatIsGoneOrUnknownTakesNothing() {
        assertFalse(DropBanner.armOutcome(null, 1_100L, 900L, "DOUBLED!!!", "x", 0x55FF55, 600L, 2_300L));
        assertFalse(DropBanner.armOutcome(new Object(), 1_100L, 900L, "DOUBLED!!!", "x", 0x55FF55, 600L, 2_300L), "kein Banner dieser Warteschlange");
        Object handle = queue("Shredded Sinew");
        DropBanner.clearForTest();
        assertFalse(DropBanner.armOutcome(handle, 1_100L, 900L, "DOUBLED!!!", "x", 0x55FF55, 600L, 2_300L), "verschwunden: der Aufrufer zeigt den Titel selbst");
    }
}
