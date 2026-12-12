package com.shokiteufel.shokimod.dungeonkarte;

import static com.shokiteufel.shokimod.dungeonkarte.Raster.KANTE;

/**
 * The world scan: from the chunks that the server has already sent, the grid of the whole dungeon is built - including the rooms that
 * nobody has entered yet. This is the core of the Funny Map.
 *
 * For every grid slot (at the world position {@link Raster#weltX}/{@link Raster#weltZ}) the following applies, if its chunk is loaded:
 * <ul>
 *   <li>even row and even column: a room - its {@link KernHash} names the room in the {@link RaumTabelle}; if the table does not know it,
 *       the slot stays open and is tried again on the next pass,</li>
 *   <li>odd row and column: the center of a 2 x 2 room (only if there is a room at the upper left),</li>
 *   <li>otherwise: if the roof is at height 73, 74, 81 or 82, it is a door (its kind is told by the block at height 69), otherwise the connection
 *       of two tiles of the same large room.</li>
 * </ul>
 * The calculation is that of NoammAddons (CC0). Recalculated on Schiggy's dungeon run (09.11., Floor V): 27 of 36 room slots recognised.
 */
public final class WeltScanner {

    /** What the scan needs to know about the world - separated from Minecraft, so that it can be tested with a built world */
    public interface Welt {
        boolean chunkGeladen(int x, int z);

        /** Height of the topmost block that is neither air nor a gold block; 0 if the column is empty */
        int hoechsterBlock(int x, int z);

        /** The {@link KernHash} of the column at this position */
        int kernHash(int x, int z);

        /** The registry name of the block at this position ("minecraft:air", "minecraft:coal_block" ...) */
        String blockName(int x, int y, int z);
    }

    private static final int TUER_HOEHE = 69;

    private final RaumTabelle tabelle;
    private final Raster raster;
    private boolean alleChunks;
    /**
     * A slot whose chunk is loaded and that still yielded nothing (empty column, room that the table does not know, door without neighbours)
     * is not queried again on every pass: every query is a height query of up to 257 blocks, and the answer does not change.
     * Here, per slot, is the pass from which on it is queried again. If a pass brings something new, this no longer applies (see
     * {@link #durchgang}): a new room can provide a door with its neighbour.
     */
    private final int[] ruhtBis = new int[Raster.PLAETZE];
    private int durchgaenge;
    /**
     * If all chunks of the grid are loaded and the scan has found nothing new twice in a row, it is finished: NoammAddons does it
     * the same way ({@code hasScanned}). After that, {@link #durchgang} no longer queries the world. A new world needs a new scanner.
     */
    private boolean fertig;
    private int ruhigeDurchgaenge;
    /** How many passes (a quarter of a second each) an unsuccessful slot rests: about three seconds */
    static final int RUHE = 12;
    private final java.util.Map<Integer, Integer> unbekannteKerne = new java.util.TreeMap<>();

    /** Room slots whose chunk is loaded but whose hash the table does not know: slot (row times 11 plus column) -> hash */
    public java.util.Map<Integer, Integer> unbekannteKerne() {
        return java.util.Collections.unmodifiableMap(unbekannteKerne);
    }

    private int fragen;

    public WeltScanner(RaumTabelle tabelle, Raster raster) {
        this.tabelle = tabelle;
        this.raster = raster;
    }

    /** Were all chunks of the grid loaded on the last pass? Then there is nothing left to add, except unknown rooms */
    public boolean alleChunksGeladen() {
        return alleChunks;
    }

    /** Is the scan complete (all chunks loaded, nothing new twice)? Then {@link #durchgang} costs nothing anymore */
    public boolean fertig() {
        return fertig;
    }

    /**
     * One pass over the grid. Known slots are skipped; what is still missing is added as soon as its chunk is there.
     *
     * @return how many slots were newly filled
     */
    public int durchgang(Welt welt) {
        if (fertig) return 0;
        int neu = 0;
        boolean alle = true;
        durchgaenge++;
        for (int x = 0; x < KANTE; x++) {
            for (int z = 0; z < KANTE; z++) {
                int wx = Raster.weltX(x);
                int wz = Raster.weltZ(z);
                if (!welt.chunkGeladen(wx, wz)) {
                    alle = false;
                    continue;
                }
                int platz = z * KANTE + x;
                Kachel schon = raster.get(platz);
                if (schon != null && !(schon.art == Kachel.Art.RAUM && schon.daten != null && schon.daten.istUnbekannt())) continue;
                if (ruhtBis[platz] > durchgaenge) continue;
                int dach = welt.hoechsterBlock(wx, wz);
                fragen++;
                if (dach <= 0) {
                    ruhtBis[platz] = durchgaenge + RUHE;
                    continue;
                }
                Kachel k = kachel(welt, wx, wz, z, x, dach);
                if (k != null) {
                    raster.set(platz, k);
                    neu++;
                } else {
                    ruhtBis[platz] = durchgaenge + RUHE;
                }
            }
        }
        alleChunks = alle;
        // Something new can help the resting slots (a door gets its neighbouring room): then query all again
        if (neu > 0) java.util.Arrays.fill(ruhtBis, 0);
        if (alle && neu == 0) {
            if (++ruhigeDurchgaenge >= 2) fertig = true;
        } else {
            ruhigeDurchgaenge = 0;
        }
        return neu;
    }

    private Kachel kachel(Welt welt, int wx, int wz, int zeile, int spalte, int dach) {
        boolean zeileGerade = (zeile & 1) == 0;
        boolean spalteGerade = (spalte & 1) == 0;

        if (zeileGerade && spalteGerade) {
            int hash = welt.kernHash(wx, wz);
            RaumDaten daten = tabelle.nachKern(hash);
            int platz = zeile * KANTE + spalte;
            if (daten == null) {
                // For the log: this way one sees which rooms are missing from the table
                unbekannteKerne.put(platz, hash);
                return null;
            }
            unbekannteKerne.remove(platz);
            return Kachel.raum(wx, wz, daten);
        }
        if (!zeileGerade && !spalteGerade) {
            // The center of a 2 x 2 room: belongs to the room at the upper left
            Kachel links = raster.get((zeile - 1) * KANTE + (spalte - 1));
            return links != null && links.istRaumTeil() ? Kachel.trenner(wx, wz, links.daten) : null;
        }
        if (dach == 73 || dach == 74 || dach == 81 || dach == 82) {
            return Kachel.tuer(wx, wz, TuerTyp.vonBlock(welt.blockName(wx, TUER_HOEHE, wz)));
        }
        // Connection of two tiles of a large room
        Kachel nachbar = raster.get(zeileGerade ? zeile * KANTE + spalte - 1 : (zeile - 1) * KANTE + spalte);
        if (nachbar == null || !nachbar.istRaumTeil()) return null;
        if (nachbar.daten != null && nachbar.daten.typ() == RaumTyp.EINGANG) return Kachel.tuer(wx, wz, TuerTyp.EINGANG);
        return Kachel.trenner(wx, wz, nachbar.daten);
    }

    /**
     * Remembers which wither and blood doors are already open: where there is air or a barrier at height 69, the door has been
     * opened. Only for slots whose chunk is loaded.
     */
    /** How often the scan has queried the world for the height of a slot so far (for the Dungeon log: it should rest after completion) */
    public int weltFragen() {
        return fragen;
    }

    public void tuerenPruefen(Welt welt) {
        for (int i = 0; i < Raster.PLAETZE; i++) {
            Kachel k = raster.get(i);
            if (k == null || k.art != Kachel.Art.TUER || k.offen) continue;
            if (k.tuer != TuerTyp.WITHER && k.tuer != TuerTyp.BLUT && k.tuer != TuerTyp.EINGANG) continue;
            if (!welt.chunkGeladen(k.x, k.z)) continue;
            String block = welt.blockName(k.x, TUER_HOEHE, k.z);
            if ("minecraft:air".equals(block) || "minecraft:cave_air".equals(block) || "minecraft:barrier".equals(block)) {
                k.offen = true;
                raster.geaendert();
            }
        }
    }
}
