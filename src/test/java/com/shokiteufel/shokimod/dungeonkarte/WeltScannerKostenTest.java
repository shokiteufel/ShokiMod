package com.shokiteufel.shokimod.dungeonkarte;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * What the Funny Map's world scan costs the world, counted on the Floor V world from Schiggy's run. The scan runs four times per second; one
 * height query ({@code hoechsterBlock}) is up to 257 block queries in the game. Originally every pass still asked for 94 empty slots again
 * even after completion (measured); then they rested (7 per pass); now the scan ends as in NoammAddons, as soon as all chunks were there
 * and nothing new came.
 */
class WeltScannerKostenTest {

    /** {column, row} of the recognized rooms in room units, as in WeltScannerTest (Floor V) */
    private static final int[][] FLOOR_V = {
            {0, 0}, {1, 0}, {2, 0}, {3, 0}, {4, 0}, {0, 1}, {4, 1}, {5, 1}, {0, 2}, {3, 2}, {4, 2},
            {0, 3}, {1, 3}, {2, 3}, {3, 3}, {4, 3}, {0, 4}, {1, 4}, {2, 4}, {3, 4}, {4, 4}, {0, 5}, {1, 5}, {2, 5}, {3, 5}, {4, 5}, {5, 5}};

    /** A world that only counts what is asked; the rooms are real (hash from the table), the rest is empty */
    private static final class Zaehlwelt implements WeltScanner.Welt {
        final RaumTabelle tabelle = RaumTabelle.standard();
        final Map<Integer, Integer> kernAnPlatz = new HashMap<>();
        final Set<Integer> fehlendeChunks = new HashSet<>();
        int hoehenFragen;

        Zaehlwelt() {
            for (int[] r : FLOOR_V) kernAnPlatz.put(r[1] * 2 * 11 + r[0] * 2, tabelle.kernVon("Default"));
        }

        private static int platz(int wx, int wz) {
            return ((wz - Raster.START) / 16) * 11 + (wx - Raster.START) / 16;
        }

        @Override
        public boolean chunkGeladen(int x, int z) {
            return !fehlendeChunks.contains(platz(x, z));
        }

        @Override
        public int hoechsterBlock(int x, int z) {
            hoehenFragen++;
            return kernAnPlatz.containsKey(platz(x, z)) ? 90 : 0;
        }

        @Override
        public int kernHash(int x, int z) {
            return kernAnPlatz.getOrDefault(platz(x, z), 0);
        }

        @Override
        public String blockName(int x, int y, int z) {
            return "minecraft:air";
        }
    }

    @Test
    void theScanIsFinishedAfterTwoQuietPassesWithAllChunksLoaded() {
        WeltScanner scanner = new WeltScanner(RaumTabelle.standard(), new Raster());
        Zaehlwelt welt = new Zaehlwelt();

        scanner.durchgang(welt);
        assertFalse(scanner.fertig(), "the first pass finds everything but is not quiet yet");
        scanner.durchgang(welt);
        assertFalse(scanner.fertig(), "one quiet pass is not enough");
        scanner.durchgang(welt);
        assertTrue(scanner.fertig(), "two quiet passes with all chunks: done");
    }

    @Test
    void aFinishedScanDoesNotAskTheWorldAnymore() {
        WeltScanner scanner = new WeltScanner(RaumTabelle.standard(), new Raster());
        Zaehlwelt welt = new Zaehlwelt();
        for (int i = 0; i < 4; i++) scanner.durchgang(welt);
        welt.hoehenFragen = 0;

        for (int i = 0; i < 40; i++) scanner.durchgang(welt);   // ten seconds at four passes per second

        System.out.println("Cost of Funny Map scan (Floor V), ten seconds after completion: " + welt.hoehenFragen
                + " height queries (originally 94 per pass = 3760, then 7 per pass = 282)");
        assertTrue(welt.hoehenFragen == 0, "measured: " + welt.hoehenFragen);
    }

    @Test
    void whileAChunkIsMissingTheScanIsNotFinishedButTheEmptyPlacesRest() {
        WeltScanner scanner = new WeltScanner(RaumTabelle.standard(), new Raster());
        Zaehlwelt welt = new Zaehlwelt();
        welt.fehlendeChunks.add(0 * 11 + 10);   // Room unit (5, 0): the chunk does not arrive
        for (int i = 0; i < 4; i++) scanner.durchgang(welt);
        welt.hoehenFragen = 0;

        for (int i = 0; i < 40; i++) scanner.durchgang(welt);

        assertFalse(scanner.fertig(), "one chunk is missing: the scan stays open");
        double jeDurchgang = welt.hoehenFragen / 40.0;
        System.out.println("Cost of Funny Map scan (Floor V) with a missing chunk: on average " + jeDurchgang + " Hoehenabfragen je Durchgang (vorher 94)");
        assertTrue(jeDurchgang <= 10, "measured per pass: " + jeDurchgang);
    }

    @Test
    void aRoomThatAppearsLaterIsFoundWhileTheScanIsNotFinished() {
        Raster raster = new Raster();
        WeltScanner scanner = new WeltScanner(RaumTabelle.standard(), raster);
        Zaehlwelt welt = new Zaehlwelt();
        welt.fehlendeChunks.add(10 * 11 + 10);   // a different chunk is missing, so the scan is not done
        for (int i = 0; i < 4; i++) scanner.durchgang(welt);

        int platz = 0 * 11 + 10;   // Room unit (5, 0): empty in Floor V
        assertTrue(raster.get(platz) == null);
        welt.kernAnPlatz.put(platz, welt.tabelle.kernVon("Default"));
        for (int i = 0; i < WeltScanner.RUHE + 2 && raster.get(platz) == null; i++) scanner.durchgang(welt);

        assertNotNull(raster.get(platz), "after the rest period the slot is queried again");
    }
}
