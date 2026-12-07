package com.shokiteufel.shokimod.dungeonkarte;

/** Die Art einer Tür zwischen zwei Räumen. Erkannt wird sie am Block auf Höhe 69 (oder an der Farbe der Hypixel-Karte) */
public enum TuerTyp {
    BLUT, WITHER, NORMAL, EINGANG;

    /** Der Typ zu dem Block in der Tür; Luft und alles Unbekannte ist eine normale Tür */
    public static TuerTyp vonBlock(String registername) {
        if (registername == null) return NORMAL;
        return switch (registername) {
            case "minecraft:red_terracotta" -> BLUT;
            case "minecraft:coal_block" -> WITHER;
            case "minecraft:infested_chiseled_stone_bricks" -> EINGANG;
            default -> NORMAL;
        };
    }

    /** Der Typ zu einer Farbe der Hypixel-Karte; null, wenn die Farbe keine Tür meint */
    public static TuerTyp vonKartenfarbe(int farbe) {
        return switch (farbe) {
            case 18 -> BLUT;
            case 30 -> EINGANG;
            case 119 -> WITHER;
            case 74, 82, 66, 62, 85, 63 -> NORMAL;
            default -> null;
        };
    }
}
