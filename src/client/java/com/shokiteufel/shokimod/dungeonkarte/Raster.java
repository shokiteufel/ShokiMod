package com.shokiteufel.shokimod.dungeonkarte;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

/**
 * The grid of the dungeon: 11 x 11 slots (row times 11 plus column), even rows and columns are rooms, the odd ones doors,
 * connections and centers. It is filled by the {@link WeltScanner} (rooms and doors from the world) and by the {@link KartenLeser}
 * (state from the Hypixel map).
 */
public final class Raster {

    public static final int KANTE = 11;
    public static final int PLAETZE = KANTE * KANTE;
    /** World coordinate of the center of the first room (x and z) */
    public static final int START = -185;
    /** Distance between two room centers in blocks */
    public static final int RAUM = 32;

    private final Kachel[] kacheln = new Kachel[PLAETZE];
    /** Counts every change of the grid; the room list is only valid for the state for which it was calculated */
    private int stand;
    private List<Raum> raeumeMerk;
    private int raeumeStand = -1;

    public Kachel get(int index) {
        return kacheln[index];
    }

    /** The state of the grid: changes on every change (new tile, different state, open door), otherwise never - whoever remembers something calculated from it only recalculates then */
    public int stand() {
        return stand;
    }

    /** A tile was changed in place (for example a door opened): the state counts on */
    public void geaendert() {
        stand++;
    }

    public void set(int index, Kachel kachel) {
        kacheln[index] = kachel;
        stand++;
    }

    public void leeren() {
        java.util.Arrays.fill(kacheln, null);
        stand++;
    }

    public static int weltX(int spalte) {
        return START + spalte * (RAUM / 2);
    }

    public static int weltZ(int zeile) {
        return START + zeile * (RAUM / 2);
    }

    /** Is there anything at all to show? */
    public boolean leer() {
        for (Kachel k : kacheln) if (k != null) return false;
        return true;
    }

    /** A group of connected tiles of the same room */
    public record Raum(RaumDaten daten, List<Integer> plaetze, Zustand zustand) {
        /** The center of the group in grid coordinates (column, row) - that is where the name or the checkmark goes */
        public float mitteSpalte() {
            float s = 0;
            for (int p : plaetze) s += p % KANTE;
            return s / plaetze.size();
        }

        public float mitteZeile() {
            float s = 0;
            for (int p : plaetze) s += p / KANTE;
            return s / plaetze.size();
        }
    }

    /**
     * The rooms that the grid contains: tiles with the same name that touch each other are one room (two separate rooms
     * with the same name remain two). Unknown rooms (only the map knows them) stand individually.
     */
    public List<Raum> raeume() {
        // The map is drawn in every frame, the grid only changes a few times per second: recalculate the rooms only when it changed
        if (raeumeMerk == null || raeumeStand != stand) {
            raeumeMerk = java.util.Collections.unmodifiableList(raeumeRechnen());
            raeumeStand = stand;
        }
        return raeumeMerk;
    }

    private List<Raum> raeumeRechnen() {
        boolean[] besucht = new boolean[PLAETZE];
        List<Raum> aus = new ArrayList<>();
        for (int i = 0; i < PLAETZE; i++) {
            Kachel k = kacheln[i];
            if (k == null || !k.istRaumTeil() || besucht[i]) continue;
            List<Integer> gruppe = new ArrayList<>();
            ArrayDeque<Integer> offen = new ArrayDeque<>();
            offen.add(i);
            besucht[i] = true;
            while (!offen.isEmpty()) {
                int p = offen.poll();
                gruppe.add(p);
                int zeile = p / KANTE;
                int spalte = p % KANTE;
                int[][] nachbarn = {{zeile - 1, spalte}, {zeile + 1, spalte}, {zeile, spalte - 1}, {zeile, spalte + 1}};
                for (int[] n : nachbarn) {
                    if (n[0] < 0 || n[0] >= KANTE || n[1] < 0 || n[1] >= KANTE) continue;
                    int q = n[0] * KANTE + n[1];
                    Kachel nk = kacheln[q];
                    if (besucht[q] || nk == null || !nk.istRaumTeil()) continue;
                    if (!gleicherRaum(k, nk)) continue;
                    besucht[q] = true;
                    offen.add(q);
                }
            }
            java.util.Collections.sort(gruppe);
            Kachel haupt = null;
            for (int p : gruppe) {
                if (kacheln[p].art == Kachel.Art.RAUM) {
                    haupt = kacheln[p];
                    break;
                }
            }
            if (haupt == null) haupt = kacheln[gruppe.get(0)];
            aus.add(new Raum(haupt.daten, gruppe, haupt.zustand));
        }
        return aus;
    }

    private static boolean gleicherRaum(Kachel a, Kachel b) {
        if (a.daten == null || b.daten == null) return false;
        if (a.daten.istUnbekannt() || b.daten.istUnbekannt()) return false;
        return a.daten.name().equals(b.daten.name());
    }

    /** All secrets of the recognised rooms together */
    public int geheimnisse() {
        int summe = 0;
        for (Raum r : raeume()) summe += r.daten().geheimnisse();
        return summe;
    }

    /** How many rooms are recognised and how many are only shown as "Unknown" on the map: {recognised, unknown} */
    public int[] zaehleRaeume() {
        int erkannt = 0;
        int unbekannt = 0;
        for (Raum r : raeume()) {
            if (r.daten().istUnbekannt()) unbekannt++;
            else erkannt++;
        }
        return new int[] {erkannt, unbekannt};
    }

    /**
     * The state of the Hypixel map goes into the grid. Slots that the scan does not know yet are created from the map; for known ones
     * the state further to the front applies (see {@link Zustand}) - for puzzles always that of the map, because there "failed"
     * is a step backwards that should apply.
     */
    public void vonKarte(KartenLeser.Zelle[] karte) {
        // The state only counts when something changes: the map is read often (every map packet), mostly with nothing new
        boolean geaendert = false;
        for (int i = 0; i < PLAETZE; i++) {
            KartenLeser.Zelle m = karte[i];
            if (m.art() == null) continue;
            int zeile = i / KANTE;
            int spalte = i % KANTE;
            Kachel k = kacheln[i];
            if (k == null) {
                Kachel neu = switch (m.art()) {
                    case RAUM -> Kachel.raum(weltX(spalte), weltZ(zeile), RaumDaten.unbekannt(m.typ()));
                    case TRENNER -> Kachel.trenner(weltX(spalte), weltZ(zeile), RaumDaten.unbekannt(m.typ()));
                    case TUER -> Kachel.tuer(weltX(spalte), weltZ(zeile), m.tuer());
                };
                neu.zustand = m.zustand();
                kacheln[i] = neu;
                geaendert = true;
                continue;
            }
            boolean puzzle = k.art == Kachel.Art.RAUM && k.daten != null && k.daten.typ() == RaumTyp.PUZZLE && m.art() == Kachel.Art.RAUM;
            if ((m.zustand().ordinal() < k.zustand.ordinal() || puzzle) && k.zustand != m.zustand()) {
                k.zustand = m.zustand();
                geaendert = true;
            }
            if (k.art == Kachel.Art.TUER && m.art() == Kachel.Art.TUER && m.tuer() == TuerTyp.WITHER && k.tuer != TuerTyp.WITHER) {
                k.tuer = TuerTyp.WITHER;
                geaendert = true;
            }
        }
        if (geaendert) stand++;
    }
}
