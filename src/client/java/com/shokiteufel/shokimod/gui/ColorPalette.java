package com.shokiteufel.shokimod.gui;

import java.util.List;
import java.util.Locale;

// Color swatches. Just a set provided so colors can be picked without typing hex
public final class ColorPalette {

    private static final List<Integer> ENTRIES = List.of(
            0x00FFFF, 0xFF5555, 0xFFA000, 0xFFFF55, 0x55FF55, 0x00AA00, 0x55FFFF, 0x5555FF,
            0xAA00AA, 0xFF55FF, 0xFFAACC, 0x8B5A2B, 0xFFFFFF, 0xAAAAAA, 0x101010);

    private ColorPalette() {
    }

    public static List<Integer> colors() {
        return ENTRIES;
    }

    public static String toHex(int rgb) {
        return String.format(Locale.ROOT, "%06X", rgb & 0xFFFFFF);
    }

    // Accepts RRGGBB / #RRGGBB / the short form RGB. null if it cannot be read as a color
    public static Integer parse(String value) {
        String text = value.trim();

        if (text.startsWith("#")) text = text.substring(1);

        if (text.length() == 3) {
            StringBuilder expanded = new StringBuilder(6);
            for (int i = 0; i < 3; i++) {
                expanded.append(text.charAt(i)).append(text.charAt(i));
            }
            text = expanded.toString();
        }

        if (text.length() != 6) return null;

        try {
            return Integer.parseInt(text, 16);
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
