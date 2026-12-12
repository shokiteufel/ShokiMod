package com.shokiteufel.shokimod.dungeonkarte;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The teammates of a dungeon - including those who are not standing nearby. The game only knows players that are loaded within view range; whoever
 * is farther away was therefore missing on the Funny Map. But Hypixel puts all teammates as markers into the map in hotbar slot 9 (the
 * head arrows of the ordinary map). Their position comes from there, as in NoammAddons (CC0, {@code MapUpdater.updatePlayers}):
 * <ul>
 *   <li>The teammates are in the tab list ("[420] [MVP+] Name (Mage XXV)", "(DEAD)" instead of the class for a dead one), in the
 *       order in which they first appeared there.</li>
 *   <li>The map marker "player-N" belongs to the N-th <b>living</b> teammate excluding oneself (N is the last digit of its
 *       key); the marker of the frame type is oneself.</li>
 *   <li>Position and view direction: map point = (x + 128) / 2, rotation = rot * 22.5 degrees.</li>
 * </ul>
 * The map only arrives a few times per second; so that a head does not jerk, it moves from the old to the new position within 350 ms (as in Noamm).
 *
 * <p>This part only calculates; the reading of the map and the tab list is in {@link FunnyKarte}.
 */
public final class Mitspieler {

    private static final Pattern ZEILE = Pattern.compile("^\\[\\d+\\] (?:\\[[^\\]]+\\] )*([A-Za-z0-9_]{1,16}) .*\\((\\w+)(?: (\\w+))?\\)$");
    /** This is how long the way from the old to the new position takes */
    static final long GLEITEN_NANOS = 350_000_000L;

    private static final List<Eintrag> TEAM = new ArrayList<>();
    private static final List<Eintrag> TEAM_ANSICHT = Collections.unmodifiableList(TEAM);

    private Mitspieler() {
    }

    /** A marker of the map: {@code rahmen} is oneself; x, y are the raw values (-128 to 127), rot is the rotation (0 to 15) */
    public record Marke(boolean rahmen, int x, int y, int rot) {
    }

    /** A teammate: name, state and the position (world, blocks) and view direction (degrees) from the map */
    public static final class Eintrag {
        public final String name;
        public boolean tot;
        public boolean ich;
        /** Whether a position from the map is there yet */
        public boolean hatOrt;
        private float vonX;
        private float vonZ;
        private float vonGier;
        private float zielX;
        private float zielZ;
        private float zielGier;
        private long start;
        /** The position and direction now (set by {@link #fortschreiben}) */
        public float x;
        public float z;
        public float gier;
        /** For what the image of the head was read, and when - the image comes from the player list and rarely changes */
        public Object haut;
        public long hautGelesen;

        Eintrag(String name) {
            this.name = name;
        }

        /** A new position from the map: the head glides there from the position where it is currently visible */
        void ziel(float neuX, float neuZ, float neuGier, long jetzt) {
            if (!hatOrt) {
                vonX = neuX;
                vonZ = neuZ;
                vonGier = neuGier;
                x = neuX;
                z = neuZ;
                gier = neuGier;
                hatOrt = true;
            } else {
                if (neuX == zielX && neuZ == zielZ && neuGier == zielGier) return;
                fortschreiben(jetzt);
                vonX = x;
                vonZ = z;
                vonGier = gier;
            }
            zielX = neuX;
            zielZ = neuZ;
            zielGier = neuGier;
            start = jetzt;
        }

        /** Sets {@link #x}, {@link #z} and {@link #gier} for the point in time {@code jetzt} (nanoseconds) */
        public void fortschreiben(long jetzt) {
            if (!hatOrt) return;
            float p = Math.min(1f, Math.max(0f, (jetzt - start) / (float) GLEITEN_NANOS));
            x = vonX + (zielX - vonX) * p;
            z = vonZ + (zielZ - vonZ) * p;
            gier = vonGier + kuerzesterWinkel(zielGier - vonGier) * p;
        }
    }

    /** The angle difference in degrees along the shortest way: -180 to 180 */
    static float kuerzesterWinkel(float unterschied) {
        float u = unterschied % 360f;
        if (u >= 180f) u -= 360f;
        if (u < -180f) u += 360f;
        return u;
    }

    // ------------------------------------------------------------------ Tab list

    /**
     * The teammates from the lines of the tab list: new ones are appended at the end (order of first appearance), known ones are set to alive or
     * dead. {@code eigenerName} is oneself.
     */
    public static void tabLesen(List<String> zeilen, String eigenerName) {
        if (zeilen == null) return;
        for (String z : zeilen) {
            if (z == null) continue;
            Matcher m = ZEILE.matcher(z.strip());
            if (!m.matches()) continue;
            String name = m.group(1);
            boolean tot = "DEAD".equals(m.group(2));
            Eintrag e = finden(name);
            if (e == null) {
                e = new Eintrag(name);
                TEAM.add(e);
            }
            e.tot = tot;
            e.ich = name.equals(eigenerName);
        }
    }

    private static Eintrag finden(String name) {
        for (Eintrag e : TEAM) {
            if (e.name.equals(name)) return e;
        }
        return null;
    }

    // ------------------------------------------------------------------ Map

    /**
     * Assign the markers of the map to the teammates and set their positions.
     *
     * @param marken key ("player-0" ...) -> marker, in the order of the map
     * @param k      the calibration of the map; without it no position can be calculated
     * @param jetzt  nanoseconds (System.nanoTime)
     * @return how many teammates were given a position
     */
    public static int markenLesen(Map<String, Marke> marken, KartenLeser.Kalibrierung k, long jetzt) {
        if (marken == null || k == null) return 0;
        List<Eintrag> lebende = new ArrayList<>();
        for (Eintrag e : TEAM) {
            if (!e.tot && !e.ich) lebende.add(e);
        }
        int gesetzt = 0;
        for (Map.Entry<String, Marke> m : marken.entrySet()) {
            Marke marke = m.getValue();
            if (marke.rahmen()) continue;
            String schluessel = m.getKey();
            if (schluessel == null || schluessel.isEmpty()) continue;
            int index = Character.digit(schluessel.charAt(schluessel.length() - 1), 10);
            if (index < 0 || index >= lebende.size()) continue;
            Eintrag e = lebende.get(index);
            int kartenX = (marke.x() + 128) >> 1;
            int kartenZ = (marke.y() + 128) >> 1;
            e.ziel(weltX(kartenX, k), weltZ(kartenZ, k), marke.rot() * 22.5f, jetzt);
            gesetzt++;
        }
        return gesetzt;
    }

    /** The world coordinate (blocks, x) of a map point: the inverse of how the map depicts the world (room size plus 4 points per 32 blocks) */
    static float weltX(int kartenPunkt, KartenLeser.Kalibrierung k) {
        return (kartenPunkt - KartenGeometrie.noammEcke(k.startX())) / malFaktor(k) + Raster.START - 15;
    }

    static float weltZ(int kartenPunkt, KartenLeser.Kalibrierung k) {
        return (kartenPunkt - KartenGeometrie.noammEcke(k.startY())) / malFaktor(k) + Raster.START - 15;
    }

    /** Map points per block */
    static float malFaktor(KartenLeser.Kalibrierung k) {
        return (k.raumGroesse() + 4f) / Raster.RAUM;
    }

    // ------------------------------------------------------------------ Access for the display

    /** The teammates in the order of the tab list (do not modify) */
    public static List<Eintrag> eintraege() {
        return TEAM_ANSICHT;
    }

    /** Forget everything (new run, different world) */
    public static void zuruecksetzen() {
        TEAM.clear();
    }
}
