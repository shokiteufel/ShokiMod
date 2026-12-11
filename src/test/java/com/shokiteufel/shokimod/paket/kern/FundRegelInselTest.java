package com.shokiteufel.shokimod.paket.kern;

import com.shokiteufel.shokimod.paket.kern.Kern.Ursache;
import com.shokiteufel.shokimod.paket.kern.Kern.Zugang;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Meldung des Users (10.12.): "Beacon 5 kann man nicht von Mobs droppen, als ich ihn auf der Insel abgebaut habe, ging er in den Tracker."
 * Ein abgebauter Beacon V (74 Mio. Coins) kam als Aufsammeln ins Inventar und stand als RARE DROP im Tracker und in der Gilde.
 * Auf der eigenen Insel zählt darum nur ein Mob-Drop.
 */
class FundRegelInselTest {

    private static Zugang beacon(Ursache u) {
        return new Zugang(1L, u, "BEACON_5", 1, null, "Beacon V", 0, 12, "b");
    }

    @Test
    void aBrokenBeaconOnTheOwnIslandIsNoFind() {
        for (Ursache u : new Ursache[] {Ursache.AUFGESAMMELT, Ursache.UNBEKANNT}) {
            assertTrue(FundRegel.istFund(beacon(u)), "ohne Gebiet war es ein Fund: " + u);
            assertFalse(FundRegel.istFund(beacon(u), "Private Island"), u.name());
            assertTrue(FundRegel.eigeneWare(beacon(u), "Private Island"), u.name());
        }
    }

    @Test
    void aMobStillGivesFindsOnTheOwnIsland() {
        // etwas Geangeltes, das ein Mob fallen lässt, bleibt Beute
        assertTrue(FundRegel.istFund(beacon(Ursache.MOB_DROP), "Private Island"));
        assertTrue(FundRegel.istFund(beacon(Ursache.MEHRERE_TODE), "Private Island"));
        assertFalse(FundRegel.eigeneWare(beacon(Ursache.MOB_DROP), "Private Island"));
    }

    @Test
    void everywhereElseAPickUpStaysAFind() {
        for (String gebiet : new String[] {"Hub", "Garden", "Crimson Isle", "The Rift", "Dungeons", "Unknown", "", "Private Island Guest", null}) {
            assertTrue(FundRegel.istFund(beacon(Ursache.AUFGESAMMELT), gebiet), "gebiet=" + gebiet);
            assertTrue(FundRegel.istFund(beacon(Ursache.UNBEKANNT), gebiet), "gebiet=" + gebiet);
            assertFalse(FundRegel.eigeneWare(beacon(Ursache.AUFGESAMMELT), gebiet), "gebiet=" + gebiet);
        }
    }

    @Test
    void theAreaNameIsTrimmedLikeTheOtherAreaRules() {
        assertFalse(FundRegel.istFund(beacon(Ursache.AUFGESAMMELT), "  Private Island "));
    }

    @Test
    void ownStepsStayNoFindsOnTheIslandAsWell() {
        // die Regel macht nichts zum Fund, was vorher keiner war
        for (Ursache u : new Ursache[] {Ursache.KAUF, Ursache.KLICK_ANTWORT, Ursache.UMZUG, Ursache.RUECKKEHR, Ursache.WURF}) {
            assertFalse(FundRegel.istFund(beacon(u), "Private Island"), u.name());
            assertFalse(FundRegel.eigeneWare(beacon(u), "Private Island"), u.name());
        }
    }
}
