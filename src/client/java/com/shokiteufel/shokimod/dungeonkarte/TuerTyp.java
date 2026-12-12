package com.shokiteufel.shokimod.dungeonkarte;

/** The kind of a door between two rooms. It is recognised by the block at height 69 (or by the color of the Hypixel map) */
public enum TuerTyp {
    BLUT, WITHER, NORMAL, EINGANG;

    /** The type for the block in the door; air and everything unknown is a normal door */
    public static TuerTyp vonBlock(String registername) {
        if (registername == null) return NORMAL;
        return switch (registername) {
            case "minecraft:red_terracotta" -> BLUT;
            case "minecraft:coal_block" -> WITHER;
            case "minecraft:infested_chiseled_stone_bricks" -> EINGANG;
            default -> NORMAL;
        };
    }

    /** The type for a color of the Hypixel map; null if the color does not mean a door */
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
