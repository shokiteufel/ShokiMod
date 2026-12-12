package com.shokiteufel.shokimod.paket.kern;

import com.shokiteufel.shokimod.paket.kern.Kern.Ursache;
import com.shokiteufel.shokimod.paket.kern.Kern.Zugang;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The additions that the core reported in two real sessions (recording from 08.11., before the armor rule), run through today's
 * {@link FundRegel}. Back then 661 of them went to the Profit Tracker as finds, almost all armor pieces that the server resends almost every second,
 * alternating between full (with uuid) and shortened (without uuid). What remains are the real pieces of loot and a few open cases.
 */
class FundRegelMitschnittTest {

    private static List<Zugang> laden() throws IOException {
        List<Zugang> aus = new ArrayList<>();
        try (InputStream in = FundRegelMitschnittTest.class.getResourceAsStream("/kern/schiggy-20261108-zugaenge.tsv");
             BufferedReader leser = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            long nr = 0;
            for (String zeile; (zeile = leser.readLine()) != null; ) {
                if (zeile.startsWith("#") || zeile.isBlank()) {
                    continue;
                }
                String[] f = zeile.split("\t", -1);
                aus.add(new Zugang(++nr, Ursache.valueOf(f[0]), f[3], Integer.parseInt(f[4]), f[5].equals("1") ? "uuid" : null, null,
                        Integer.parseInt(f[1]), Integer.parseInt(f[2]), "Mitschnitt"));
            }
        }
        return aus;
    }

    /** The rule before the armor exception: the same decision by cause, without looking at the slot. */
    private static boolean frueher(Zugang z) {
        return switch (z.ursache()) {
            case MOB_DROP, MEHRERE_TODE, AUFGESAMMELT -> true;
            case UNBEKANNT -> z.container() == 0;
            default -> false;
        };
    }

    @Test
    void theRecordingHasAllArrivalsOfBothSessions() throws IOException {
        assertEquals(1481, laden().size());
    }

    @Test
    void beforeTheArmourRuleMostFindsWereArmourPiecesResentByTheServer() throws IOException {
        List<Zugang> alle = laden();
        long frueherFunde = alle.stream().filter(FundRegelMitschnittTest::frueher).count();
        long davonRuestung = alle.stream().filter(FundRegelMitschnittTest::frueher)
                .filter(z -> z.container() == 0 && Kern.AUSRUESTUNGS_PLAETZE.contains(z.platz())).count();
        assertEquals(661, frueherFunde);
        assertEquals(643, davonRuestung, "this many 'finds' were worn armor");
    }

    @Test
    void armourOnTheBodyIsNeverAFindToday() throws IOException {
        for (Zugang z : laden()) {
            if (z.container() == 0 && Kern.AUSRUESTUNGS_PLAETZE.contains(z.platz())) {
                assertFalse(FundRegel.istFund(z), z.id() + " Platz " + z.platz() + " " + z.ursache());
            }
        }
    }

    @Test
    void onlyTheRealFindsAndAFewOpenCasesRemainToday() throws IOException {
        List<Zugang> funde = new ArrayList<>();
        for (Zugang z : laden()) {
            if (FundRegel.istFund(z)) {
                funde.add(z);
            }
        }
        assertEquals(18, funde.size());
        long unbekannt = funde.stream().filter(z -> z.ursache() == Ursache.UNBEKANNT).count();
        // 5 of them are Nether Brick that came straight into the inventory when mined (block breaking packets before, no pickup): real loot.
        // Still open are Clipped Wings, two pieces of End armor and a Vampirism book without a recognizable cause.
        assertEquals(9, unbekannt, "source unknown");
        // Everything else has evidence: mob death or pickup
        assertEquals(9, funde.stream().filter(z -> z.ursache() != Ursache.UNBEKANNT).count());
        for (String ruestung : List.of("MAGMA_LORD_CHESTPLATE", "MAGMA_LORD_LEGGINGS", "MAGMA_LORD_BOOTS", "INFERNAL_CRIMSON_BOOTS", "SORROW_CHESTPLATE")) {
            assertTrue(funde.stream().noneMatch(z -> z.id().equals(ruestung)), ruestung + " is not a find");
        }
    }
}
