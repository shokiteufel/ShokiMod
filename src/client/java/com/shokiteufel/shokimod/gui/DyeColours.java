package com.shokiteufel.shokimod.gui;

import java.util.Map;

/** The colour each dye gives to armor, as its item says it, for writing its name in it */
final class DyeColours {

    /** A name darker than this is hard to read on the dark table */
    private static final double DARKEST = 110;

    private static final Map<String, Integer> COLOURS = Map.ofEntries(
            Map.entry("Celeste", 0xB2FFFF),
            Map.entry("Periwinkle", 0xCCCCFF),
            Map.entry("Holly", 0x3C6746),
            Map.entry("Brick Red", 0xCB4154),
            Map.entry("Secret", 0x7D7D7D),
            Map.entry("Sangria", 0xD40808),
            Map.entry("Celadon", 0xACE1AF),
            Map.entry("Pearlescent", 0x115555),
            Map.entry("Midnight", 0x50216C),
            Map.entry("Necron", 0xE7413C),
            Map.entry("Matcha", 0x74A12E),
            Map.entry("Archfiend", 0xB80036),
            Map.entry("Bone", 0xE3DAC9),
            Map.entry("Pelt", 0x50414C),
            Map.entry("Nadeshiko", 0xF6ADC6),
            Map.entry("Frostbitten", 0x09D8EB),
            Map.entry("Iceberg", 0x71A6D2),
            Map.entry("Brass", 0xB87333),
            Map.entry("Dark Purple", 0x301934),
            Map.entry("Treasure", 0xFCD12A),
            Map.entry("Flame", 0xE25822),
            Map.entry("Fossil", 0x866F12),
            Map.entry("Nyanza", 0xE9FFDB),
            Map.entry("Wild Strawberry", 0xFF43A4),
            Map.entry("Livid", 0xCEB7AA),
            Map.entry("Emerald", 0x50C878),
            Map.entry("Mythological", 0x6F6F0C),
            Map.entry("Mocha", 0x967969),
            Map.entry("Byzantium", 0x702963),
            Map.entry("Jade", 0x00A86B),
            Map.entry("Aquamarine", 0x7FFFD4),
            Map.entry("Tentacle", 0x324D6C),
            Map.entry("Cyclamen", 0xF56FA1),
            Map.entry("Dung", 0x4F2A2A),
            Map.entry("Mango", 0xFDBE02),
            Map.entry("Carmine", 0x960018));

    private DyeColours() {
    }

    /** The text colour (ARGB) of a dye: its own colour, a dark one mixed with white until it can be read; white for an unknown name */
    static int of(String dye) {
        return readable(COLOURS.getOrDefault(dye, 0xFFFFFF));
    }

    static int readable(int rgb) {
        int red = rgb >> 16 & 0xFF;
        int green = rgb >> 8 & 0xFF;
        int blue = rgb & 0xFF;
        double light = 0.299 * red + 0.587 * green + 0.114 * blue;
        if (light < DARKEST) {
            double white = (DARKEST - light) / (255 - light);
            red += (int) Math.round((255 - red) * white);
            green += (int) Math.round((255 - green) * white);
            blue += (int) Math.round((255 - blue) * white);
        }
        return 0xFF000000 | red << 16 | green << 8 | blue;
    }
}
