package com.shokiteufel.shokimod.dungeonkarte;

import com.shokiteufel.shokimod.dungeonkarte.KartenAbgleich.Richtung;
import com.shokiteufel.shokimod.dungeonkarte.KartenAbgleich.Stand;
import com.shokiteufel.shokimod.data.ModConfig.FunnyMapCategory;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The sync between NoammAddons and the Funny Map in both directions (user, 09.11.: "if something is changed in Noamm, or in Shoki
 * in the map options, it should be changed in both - the initial setting should be taken over from Noamm").
 */
class KartenAbgleichTest {

    private static Stand stand(KartenEinstellungen e) {
        return new Stand(e, 40f, 12f, 1.2f);
    }

    private static final KartenEinstellungen BASIS = KartenEinstellungen.standard();

    @Test
    void theFirstTimeNoammCounts() {
        assertEquals(Richtung.NOAMM_NACH_UNS, KartenAbgleich.entscheide(null, null, stand(BASIS), stand(BASIS.mit(KartenOption.DOOR_WIDTH, 9))),
                "even if the own values differ: at the start Noamm applies");
    }

    @Test
    void withoutNoammNothingHappens() {
        assertEquals(Richtung.NICHTS, KartenAbgleich.entscheide(stand(BASIS), stand(BASIS), null, stand(BASIS)));
    }

    @Test
    void nothingChangedNothingHappens() {
        assertEquals(Richtung.NICHTS, KartenAbgleich.entscheide(stand(BASIS), stand(BASIS), stand(BASIS), stand(BASIS)));
    }

    @Test
    void aChangeAtNoammIsTakenOver() {
        Stand geaendert = stand(BASIS.mit(KartenOption.CHECKMARK_STYLE, 2));
        assertEquals(Richtung.NOAMM_NACH_UNS, KartenAbgleich.entscheide(stand(BASIS), stand(BASIS), geaendert, stand(BASIS)));
    }

    @Test
    void aChangeHereIsHandedToNoamm() {
        Stand geaendert = stand(BASIS.mit(KartenOption.ROOM_NORMAL, 0xFF123456));
        assertEquals(Richtung.UNS_NACH_NOAMM, KartenAbgleich.entscheide(stand(BASIS), stand(BASIS), stand(BASIS), geaendert));
    }

    @Test
    void aMovedMapCountsAsAChangeToo() {
        Stand verschoben = new Stand(BASIS, 55f, 12f, 1.2f);
        assertEquals(Richtung.NOAMM_NACH_UNS, KartenAbgleich.entscheide(stand(BASIS), stand(BASIS), verschoben, stand(BASIS)));
        assertEquals(Richtung.UNS_NACH_NOAMM, KartenAbgleich.entscheide(stand(BASIS), stand(BASIS), stand(BASIS), verschoben));
    }

    @Test
    void ifBothChangedAtTheSameTimeNoammWins() {
        assertEquals(Richtung.NOAMM_NACH_UNS, KartenAbgleich.entscheide(stand(BASIS), stand(BASIS),
                stand(BASIS.mit(KartenOption.DOOR_WIDTH, 8)), stand(BASIS.mit(KartenOption.DOOR_WIDTH, 10))));
    }

    @Test
    void roundingDifferencesBetweenTheTwoSidesAreNoChange() {
        // The Funny Map has some things as whole numbers: Noamm 52.4 -> ours 52. Each side is compared with its own state from back then
        Stand noamm = stand(BASIS.mit(KartenOption.UNDISCOVERED_TINT, 52.4f));
        Stand eigener = stand(BASIS.mit(KartenOption.UNDISCOVERED_TINT, 52f));
        assertEquals(Richtung.NICHTS, KartenAbgleich.entscheide(noamm, eigener, noamm, eigener), "no loop caused by rounding");
    }

    @Test
    void floatResidueIsNotAChange() {
        Stand a = new Stand(BASIS, 40f, 12f, 1.2f);
        Stand b = new Stand(BASIS.mit(KartenOption.TEXT_SCALE, 1.0000001f), 40.001f, 12f, 1.2f);
        assertEquals(Richtung.NICHTS, KartenAbgleich.entscheide(a, a, b, a), "floating-point remainders in Noamm are not a change");
        assertEquals(Richtung.NICHTS, KartenAbgleich.entscheide(a, a, a, b), "and not on our side either");
    }

    @Test
    void theOwnFieldsRoundTripThroughTheSettings() {
        FunnyMapCategory f = new FunnyMapCategory();
        KartenEinstellungen e = BASIS.mit(KartenOption.CHECKMARK_STYLE, 3)
                .mit(KartenOption.PLAYER_NAMES, 2)
                .mit(KartenOption.DOOR_WIDTH, 8)
                .mit(KartenOption.TEXT_SCALE, 1.3f)
                .mit(KartenOption.HIDE_IN_BOSS, true)
                .mit(KartenOption.ROOM_PUZZLE, 0xFF010203)
                .mit(KartenOption.BACKGROUND, 0x66ABCDEF)
                .mit(KartenOption.UNDISCOVERED_TINT, 70f);
        assertTrue(e.inFelder(f), "the fields have changed");
        assertEquals(com.shokiteufel.shokimod.data.ModConfig.FunnyStyle.NAMES_AND_SECRETS, f.style);
        assertEquals(com.shokiteufel.shokimod.data.ModConfig.FunnyPlayerNames.ALWAYS, f.playerNames);
        assertEquals(8, f.doorWidth);
        assertEquals(70, f.darken);
        assertTrue(KartenEinstellungen.ausFeldern(f).gleich(e), "the same comes out of the fields again");
        assertFalse(e.inFelder(f), "writing again changes nothing");
    }

    @Test
    void theValueForNoammKeepsTheKindOfTheValueThere() {
        assertEquals(1.5f, NoammBruecke.inDerArtVon(1.0f, 1.5f, KartenOption.TEXT_SCALE));
        assertEquals(9, NoammBruecke.inDerArtVon(6, 8.6f, KartenOption.DOOR_WIDTH), "a whole number stays a whole number");
        assertEquals(true, NoammBruecke.inDerArtVon(false, true, KartenOption.HIDE_IN_BOSS));
        assertEquals(new java.awt.Color(0x80102030, true), NoammBruecke.inDerArtVon(new java.awt.Color(0), 0x80102030, KartenOption.BACKGROUND));
        assertNull(NoammBruecke.inDerArtVon("text", 1, KartenOption.DOOR_WIDTH), "an unknown kind is not touched");
        assertTrue(NoammBruecke.gleichWert(1.0f, 1.0004f));
        assertFalse(NoammBruecke.gleichWert(1.0f, 1.1f));
    }

    @Test
    void withoutNoammTheBridgeIsNotThere() {
        // In the test environment there is no NoammAddons: no crash, just "not there"
        assertFalse(NoammBruecke.verfuegbar());
        assertNull(NoammBruecke.lesen());
        assertFalse(NoammBruecke.schreiben(stand(BASIS)));
    }
}
