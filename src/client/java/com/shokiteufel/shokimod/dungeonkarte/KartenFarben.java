package com.shokiteufel.shokimod.dungeonkarte;

import static com.shokiteufel.shokimod.dungeonkarte.KartenOption.*;

/**
 * The colors of the map (ARGB). Which color a room or a door has is determined by the {@link KartenEinstellungen} - those of NoammAddons or
 * the own ones; without a value its defaults apply. Rooms not yet entered are blended towards the "Undiscovered Room" color so that you
 * can see what has already been seen.
 */
public final class KartenFarben {

    private static final int OPAK = 0xFF000000;
    private static final KartenEinstellungen STANDARD = KartenEinstellungen.standard();

    private KartenFarben() {
    }

    private static int rgb(int r, int g, int b) {
        return OPAK | (r << 16) | (g << 8) | b;
    }

    /** Noamm's defaults - for callers without settings */
    public static final int GESCHLOSSEN = rgb(65, 65, 65);
    public static final int WITHER_TUER = rgb(16, 16, 16);

    // ------------------------------------------------------------------ Rooms

    public static int raum(RaumTyp typ) {
        return raum(typ, STANDARD);
    }

    public static int raum(RaumTyp typ, KartenEinstellungen e) {
        return e.farbe(switch (typ) {
            case BLUT -> ROOM_BLOOD;
            case FAIRY -> ROOM_FAIRY;
            case SELTEN -> ROOM_RARE;
            case MINIBOSS -> ROOM_MINIBOSS;
            case PUZZLE -> ROOM_PUZZLE;
            case FALLE -> ROOM_TRAP;
            case NORMAL -> ROOM_NORMAL;
            case EINGANG -> ROOM_ENTRANCE;
        });
    }

    // ------------------------------------------------------------------ Doors

    /** The color of a door, without regard to the adjacent rooms: Blood red, Wither black, entrance green, otherwise like a normal room */
    public static int tuer(TuerTyp typ) {
        return tuer(typ, STANDARD);
    }

    public static int tuer(TuerTyp typ, KartenEinstellungen e) {
        return e.farbe(switch (typ) {
            case BLUT -> DOOR_BLOOD;
            case WITHER -> DOOR_WITHER;
            case EINGANG -> DOOR_ENTRANCE;
            case NORMAL -> DOOR_NORMAL;
        });
    }

    /** Blends two colors: {@code anteil} 0 gives {@code a}, 1 gives {@code b} (color channels only, opaque) */
    public static int mischen(int a, int b, float anteil) {
        float t = Math.max(0f, Math.min(1f, anteil));
        int r = Math.round(((a >> 16) & 0xFF) * (1 - t) + ((b >> 16) & 0xFF) * t);
        int g = Math.round(((a >> 8) & 0xFF) * (1 - t) + ((b >> 8) & 0xFF) * t);
        int bl = Math.round((a & 0xFF) * (1 - t) + (b & 0xFF) * t);
        return rgb(r, g, bl);
    }

    /**
     * The color of a door in the grid. A normal door carries the color of the special room next to it (puzzle, miniboss ...; if it is a
     * Fairy room and there is another one next to it, the other one), otherwise that of the normal door. An already opened Wither door has its own
     * color ("Opened Wither Door").
     *
     * @param index slot of the door in the grid (row times 11 plus column)
     */
    public static int tuer(Raster raster, int index, Kachel k, int dunkelProzent) {
        return tuer(raster, index, k, STANDARD, dunkelProzent);
    }

    public static int tuer(Raster raster, int index, Kachel k, KartenEinstellungen e) {
        return tuer(raster, index, k, e, Math.round(e.komma(UNDISCOVERED_TINT)));
    }

    private static int tuer(Raster raster, int index, Kachel k, KartenEinstellungen e, int dunkelProzent) {
        int farbe;
        TuerTyp typ = k.tuer == null ? TuerTyp.NORMAL : k.tuer;
        if (typ == TuerTyp.WITHER && k.offen) {
            farbe = e.farbe(DOOR_OPEN_WITHER);
        } else if (typ == TuerTyp.NORMAL) {
            int zeile = index / Raster.KANTE;
            boolean waagerecht = (zeile & 1) == 0;
            int davor = waagerecht ? index - 1 : index - Raster.KANTE;
            int dahinter = waagerecht ? index + 1 : index + Raster.KANTE;
            RaumTyp besonders = null;
            for (int n : new int[] {davor, dahinter}) {
                if (n < 0 || n >= Raster.PLAETZE) continue;
                Kachel nk = raster.get(n);
                if (nk == null || !nk.istRaumTeil() || nk.daten == null) continue;
                RaumTyp t = nk.daten.typ();
                if (t != RaumTyp.NORMAL && (besonders == null || besonders == RaumTyp.FAIRY)) besonders = t;
            }
            farbe = besonders == null ? e.farbe(DOOR_NORMAL) : raum(besonders, e);
        } else {
            farbe = tuer(typ, e);
        }
        if (k.zustand == Zustand.UNENTDECKT) farbe = mischen(farbe, e.farbe(UNDISCOVERED_COLOR), dunkelProzent / 100f);
        return farbe;
    }

    // ------------------------------------------------------------------ Slots

    /** The color of a slot: its type, for rooms not yet entered blended towards dark (share in percent) */
    public static int kachel(Kachel k, int dunkelProzent) {
        return kachel(k, STANDARD, dunkelProzent);
    }

    public static int kachel(Kachel k, KartenEinstellungen e) {
        return kachel(k, e, Math.round(e.komma(UNDISCOVERED_TINT)));
    }

    private static int kachel(Kachel k, KartenEinstellungen e, int dunkelProzent) {
        int farbe;
        if (k.art == Kachel.Art.TUER) {
            farbe = tuer(k.tuer == null ? TuerTyp.NORMAL : k.tuer, e);
        } else if (k.zustand == Zustand.GESCHLOSSEN && k.daten != null && k.daten.istUnbekannt()) {
            farbe = e.farbe(ROOM_UNOPENED);
        } else {
            farbe = raum(k.daten == null ? RaumTyp.NORMAL : k.daten.typ(), e);
        }
        if (k.zustand == Zustand.UNENTDECKT) farbe = mischen(farbe, e.farbe(UNDISCOVERED_COLOR), dunkelProzent / 100f);
        return farbe;
    }
}
