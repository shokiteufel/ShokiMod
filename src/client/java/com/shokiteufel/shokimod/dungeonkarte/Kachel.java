package com.shokiteufel.shokimod.dungeonkarte;

/**
 * A slot in the 11 x 11 grid of the dungeon. Even columns and rows are rooms, the odd ones in between are doors,
 * connections of large rooms and the middle of a 2 x 2 room.
 *
 * {@code x} and {@code z} are world coordinates of the slot (room center or center of the door).
 */
public final class Kachel {

    public enum Art {
        /** The tile of a room */
        RAUM,
        /** A connection between tiles of the same large room (or the middle of a 2 x 2) - belongs to the room, but is not a room center */
        TRENNER,
        TUER
    }

    public final Art art;
    public final int x;
    public final int z;
    /** For RAUM and TRENNER: the room */
    public RaumDaten daten;
    /** For TUER: the type */
    public TuerTyp tuer;
    public Zustand zustand = Zustand.UNENTDECKT;
    /** For a Wither or Blood door: already opened? */
    public boolean offen;

    private Kachel(Art art, int x, int z) {
        this.art = art;
        this.x = x;
        this.z = z;
    }

    public static Kachel raum(int x, int z, RaumDaten daten) {
        Kachel k = new Kachel(Art.RAUM, x, z);
        k.daten = daten;
        return k;
    }

    public static Kachel trenner(int x, int z, RaumDaten daten) {
        Kachel k = new Kachel(Art.TRENNER, x, z);
        k.daten = daten;
        return k;
    }

    public static Kachel tuer(int x, int z, TuerTyp typ) {
        Kachel k = new Kachel(Art.TUER, x, z);
        k.tuer = typ;
        return k;
    }

    public boolean istRaumTeil() {
        return art != Art.TUER;
    }
}
