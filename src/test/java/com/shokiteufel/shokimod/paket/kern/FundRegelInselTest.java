package com.shokiteufel.shokimod.paket.kern;

import com.shokiteufel.shokimod.paket.kern.Kern.Ursache;
import com.shokiteufel.shokimod.paket.kern.Kern.Zugang;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Report from the user (11.12.): "You can't get Beacon 5 as a drop from mobs, when I mined it on the island it went into the tracker."
 * A mined Beacon V (74M coins) came into the inventory as a pickup and was listed as a RARE DROP in the tracker and in the guild.
 * That is why on your own island only a mob drop counts.
 */
class FundRegelInselTest {

    private static Zugang beacon(Ursache u) {
        return new Zugang(1L, u, "BEACON_5", 1, null, "Beacon V", 0, 12, "b");
    }

    @Test
    void aBrokenBeaconOnTheOwnIslandIsNoFind() {
        for (Ursache u : new Ursache[] {Ursache.AUFGESAMMELT, Ursache.UNBEKANNT}) {
            assertTrue(FundRegel.istFund(beacon(u)), "without an area it was a find: " + u);
            assertFalse(FundRegel.istFund(beacon(u), "Private Island"), u.name());
            assertTrue(FundRegel.eigeneWare(beacon(u), "Private Island"), u.name());
        }
    }

    @Test
    void aMobStillGivesFindsOnTheOwnIsland() {
        // something fished up that a mob drops remains loot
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
        // the rule does not turn anything into a find that was not one before
        for (Ursache u : new Ursache[] {Ursache.KAUF, Ursache.KLICK_ANTWORT, Ursache.UMZUG, Ursache.RUECKKEHR, Ursache.WURF}) {
            assertFalse(FundRegel.istFund(beacon(u), "Private Island"), u.name());
            assertFalse(FundRegel.eigeneWare(beacon(u), "Private Island"), u.name());
        }
    }
}
