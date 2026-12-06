package com.shokiteufel.shokimod.garden;

import java.util.Set;

/**
 * Welche Bloecke im Garden Ernte sind und welches Werkzeug ein Farming-Werkzeug ist - fuer das Farming HUD (Garden > Farming HUD).
 *
 * <p><b>Bloecke:</b> die Liste ist die von SkyHanni ({@code CropType.getCropType}): Weizen, Karotten, Kartoffeln, der geschnitzte Kuerbis, Zuckerrohr, Melone, Kaktus, Kakao, beide Pilze,
 * Netherwarze, Wildrose, Sonnenblume (Mond- und Sonnenblume sind derselbe Block). Der Name ist der Registername ohne "minecraft:".
 *
 * <p><b>Junge Pflanzen:</b> Wie bei SkyHanni zaehlt eine Pflanze im Alter 0 nicht (sie gibt nichts, ein Schlag darauf ist kein Ernten) - ausser Zuckerrohr und Kaktus: Sie wachsen in die Hoehe,
 * auch ihr unterstes Stueck wird geerntet. Bloecke ohne Alter (Melone, Kuerbis, Pilze, Wildrose, Sonnenblume) zaehlen immer.
 *
 * <p><b>Werkzeuge:</b> Die Kennungen sind die in Skyblockers {@code FarmingHudWidget.FARMING_TOOLS} (Hacken mit THEORETICAL_HOE_..., Fungi Cutter, Cactus Knife, Melon Dicer, Pumpkin Dicer,
 * Coco Chopper, die Gartenhacke und die Gartenaxt, die Bingo-Hacke). Verglichen wird der Anfang, damit die Stufen (_1, _2, _3, _2 ...) alle zaehlen.
 */
public final class FarmingBlocks {

    private static final Set<String> CROPS = Set.of("wheat", "carrots", "potatoes", "carved_pumpkin", "pumpkin", "sugar_cane", "melon", "cactus", "cocoa",
            "red_mushroom", "brown_mushroom", "nether_wart", "rose_bush", "sunflower");

    /** Diese wachsen in die Hoehe: auch im Alter 0 ist es Ernte */
    private static final Set<String> TALL = Set.of("sugar_cane", "cactus");

    private static final String[] TOOL_PREFIXES = {"THEORETICAL_HOE", "FUNGI_CUTTER", "CACTUS_KNIFE", "MELON_DICER", "PUMPKIN_DICER", "COCO_CHOPPER",
            "BASIC_GARDENING_HOE", "ADVANCED_GARDENING_HOE", "BASIC_GARDENING_AXE", "ADVANCED_GARDENING_AXE", "BINGHOE"};

    private FarmingBlocks() {
    }

    /** Rein: Ist das ein Erntestueck? (Registername ohne "minecraft:") */
    public static boolean isCrop(String blockPath) {
        return blockPath != null && CROPS.contains(blockPath);
    }

    /**
     * Rein: Zaehlt ein Schlag auf diesen Block als geerntet? {@code age} ist das Alter des Blocks, oder -1, wenn er keines hat. Kein Erntestueck zaehlt nie; eine junge Pflanze (Alter 0) nur
     * bei Zuckerrohr und Kaktus.
     */
    public static boolean counts(String blockPath, int age) {
        if (!isCrop(blockPath)) return false;
        if (age == 0 && !TALL.contains(blockPath)) return false;
        return true;
    }

    /** Rein: Ist die SkyBlock-Kennung die eines Farming-Werkzeugs? Null und leer sind keines. */
    public static boolean isFarmingTool(String skyblockId) {
        if (skyblockId == null || skyblockId.isEmpty()) return false;
        for (String prefix : TOOL_PREFIXES) {
            if (skyblockId.startsWith(prefix)) return true;
        }
        return false;
    }
}
