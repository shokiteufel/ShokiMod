package com.shokiteufel.shokimod.dungeonkarte;

/**
 * Reads the map that Hypixel puts into the player's hotbar slot 9 (128 x 128 color numbers): how far along each room is.
 * Hypixel only shows there what a player of the party has already seen - the Funny Map knows the rooms themselves from the world scan,
 * from the map comes the state (discovered, locked, cleared, done, failed).
 *
 * Structure of the map: 6 x 6 rooms of 16 or 18 pixels each, with doors of 4 pixels between them. Where it starts depends on the floor; the
 * entrance row (color 30, at least 16 pixels in a row) determines the size and the start. The calculation follows NoammAddons (CC0).
 */
public final class KartenLeser {

    public static final int BREITE = 128;
    private static final int EINGANG = 30;

    private KartenLeser() {
    }

    /** Start of the grid in the map (pixels) and edge length of a room (16 or 18) */
    public record Kalibrierung(int startX, int startY, int raumGroesse) {
        int halbRaum() {
            return raumGroesse / 2;
        }

        /** Distance from center to center of two neighbouring grid slots */
        int halbKachel() {
            return halbRaum() + 2;
        }
    }

    /** What is at a grid slot of the map. {@code art} is null where the map shows nothing */
    public record Zelle(Kachel.Art art, RaumTyp typ, TuerTyp tuer, Zustand zustand) {
        static final Zelle LEER = new Zelle(null, null, null, Zustand.UNENTDECKT);
    }

    /**
     * The position of the grid in the map.
     *
     * @param stockwerk 0 (entrance) to 7, or null if unknown
     * @return null as long as the entrance row cannot be seen yet
     */
    public static Kalibrierung kalibriere(byte[] farben, Integer stockwerk) {
        if (farben == null || farben.length < BREITE * BREITE) return null;
        int laenge = 0;
        int start = 0;
        int gefunden = -1;
        int gefundenStart = 0;
        for (int i = 0; i < BREITE * BREITE; i++) {
            if (farben[i] == EINGANG) {
                if (laenge == 0) start = i;
                laenge++;
            } else {
                if (laenge >= 16) {
                    gefunden = laenge;
                    gefundenStart = start;
                    break;
                }
                laenge = 0;
            }
        }
        if (gefunden < 0) {
            gefunden = laenge;
            gefundenStart = start;
        }
        if (gefunden != 16 && gefunden != 18) return null;

        int groesse = gefunden;
        int sx;
        int sy;
        if (stockwerk != null && stockwerk == 0) {
            sx = 22;
            sy = 22;
        } else if (stockwerk != null && stockwerk == 1) {
            sx = 22;
            sy = 11;
        } else if (stockwerk != null && (stockwerk == 2 || stockwerk == 3)) {
            sx = 11;
            sy = 11;
        } else {
            sx = (gefundenStart & 127) % (groesse + 4);
            sy = (gefundenStart >> 7) % (groesse + 4);
        }
        return new Kalibrierung(sx, sy, groesse);
    }

    /** All 121 grid slots (row times 11 plus column) from the map */
    public static Zelle[] lesen(byte[] farben, Kalibrierung k) {
        Zelle[] aus = new Zelle[121];
        java.util.Arrays.fill(aus, Zelle.LEER);
        int startX = k.startX() + k.halbRaum();
        int startY = k.startY() + k.halbRaum();
        for (int x = 0; x <= 10; x++) {
            for (int y = 0; y <= 10; y++) {
                int mapX = startX + x * k.halbKachel();
                int mapY = startY + y * k.halbKachel();
                if (mapX >= BREITE || mapY >= BREITE) continue;
                int mitte = farben[mapY * BREITE + mapX];
                if (mitte == 0) continue;
                int seite;
                if (x % 2 == 0 && y % 2 == 0) {
                    seite = at(farben, (mapY - k.halbRaum()) * BREITE + (mapX - k.halbRaum()));
                } else if (y % 2 == 1) {
                    seite = at(farben, mapY * BREITE + mapX - 4);
                } else {
                    seite = at(farben, (mapY - 4) * BREITE + mapX);
                }
                aus[y * 11 + x] = zelle(x, y, mitte, seite);
            }
        }
        return aus;
    }

    private static int at(byte[] farben, int index) {
        return index >= 0 && index < farben.length ? farben[index] : 0;
    }

    private static Zelle zelle(int x, int y, int mitte, int seite) {
        if (x % 2 == 0 && y % 2 == 0) {
            RaumTyp typ = RaumTyp.vonKartenfarbe(seite);
            if (typ == null) return Zelle.LEER;
            Zustand z = switch (mitte) {
                case 18 -> typ == RaumTyp.BLUT ? Zustand.ENTDECKT : typ == RaumTyp.PUZZLE ? Zustand.FEHLGESCHLAGEN : Zustand.UNENTDECKT;
                case 30 -> typ == RaumTyp.EINGANG ? Zustand.ENTDECKT : Zustand.GRUEN;
                case 34 -> Zustand.GERAEUMT;
                case 85, 119 -> Zustand.GESCHLOSSEN;
                default -> Zustand.ENTDECKT;
            };
            return new Zelle(Kachel.Art.RAUM, typ, null, z);
        }
        if (seite == 0) {
            TuerTyp tuer = TuerTyp.vonKartenfarbe(mitte);
            if (tuer == null) return Zelle.LEER;
            return new Zelle(Kachel.Art.TUER, null, tuer, mitte == 85 ? Zustand.GESCHLOSSEN : Zustand.ENTDECKT);
        }
        RaumTyp typ = RaumTyp.vonKartenfarbe(seite);
        if (typ == null) return Zelle.LEER;
        return new Zelle(Kachel.Art.TRENNER, typ, null, Zustand.ENTDECKT);
    }
}
