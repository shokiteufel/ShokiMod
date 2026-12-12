package com.shokiteufel.shokimod.sprung;

import java.util.Locale;

/**
 * The dungeon classes in NoammAddons' order ({@code DungeonClass}): Archer, Berserk, Healer, Mage, Tank - followed by "empty" for
 * one whose class the tab list does not (yet) name. The colours are its defaults (the same as in {@code DungeonKlassen} for the map).
 */
public enum SprungKlasse {
    ARCHER("Archer", 0xAA0000),
    BERSERK("Berserk", 0xFFAA00),
    HEALER("Healer", 0xAA00AA),
    MAGE("Mage", 0x00AAAA),
    TANK("Tank", 0x00AA00),
    LEER("Empty", 0xAAAAAA);

    /** The name as the game writes it */
    public final String anzeige;
    /** The colour (RGB) */
    public final int farbe;

    SprungKlasse(String anzeige, int farbe) {
        this.anzeige = anzeige;
        this.farbe = farbe;
    }

    /** The name in lower case ("archer") - that is how the class appears in the custom order */
    public String klein() {
        return anzeige.toLowerCase(Locale.ROOT);
    }

    /** The class for a name ("Mage", regardless of upper or lower case); unknown is {@link #LEER} */
    public static SprungKlasse aus(String name) {
        if (name != null) {
            for (SprungKlasse k : values()) {
                if (k.anzeige.equalsIgnoreCase(name)) return k;
            }
        }
        return LEER;
    }
}
