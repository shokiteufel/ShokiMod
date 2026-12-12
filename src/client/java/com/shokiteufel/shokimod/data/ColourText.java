package com.shokiteufel.shokimod.data;

import io.github.notenoughupdates.moulconfig.ChromaColour;

/**
 * Colours as text - in the settings and in the banner designs.
 *
 * The colour picker of the settings (MoulConfig) writes "speed:opacity:R:G:B", for instance "0:255:255:85:85". Older
 * files and the banner designs only know six hex digits ("FF5555"). Both are read. Where the picker shows the colour,
 * its format is written - otherwise it could not display the value.
 *
 * An opacity that the picker writes along is ignored: an outline around a mob or a line does not have one.
 */
public final class ColourText {

    private ColourText() {
    }

    /** The colour (RGB, without opacity) from hex digits or the picker's text; empty or unreadable means: the fallback */
    @SuppressWarnings("deprecation")
    public static int rgb(String text, int fallback) {
        if (text == null) return fallback;
        String t = text.trim();
        if (t.isEmpty()) return fallback;
        try {
            if (t.indexOf(':') >= 0) return pickerRgb(t, fallback);
            if (t.startsWith("#")) t = t.substring(1);
            if (t.length() != 6) return fallback;
            return Integer.parseInt(t, 16) & 0xFFFFFF;
        } catch (RuntimeException e) {
            return fallback;
        }
    }

    /**
     * The picker's text: five numbers with colons, "speed:opacity:R:G:B". The library reads nonsense
     * into a colour without an error, so what is there gets checked here first.
     */
    @SuppressWarnings("deprecation")
    private static int pickerRgb(String text, int fallback) {
        String[] parts = text.split(":");
        if (parts.length != 5) return fallback;
        int[] n = new int[5];
        for (int i = 0; i < 5; i++) {
            n[i] = Integer.parseInt(parts[i].trim());
            if (n[i] < 0) return fallback;
        }
        if (n[1] > 255 || n[2] > 255 || n[3] > 255 || n[4] > 255) return fallback;
        // Without speed the colour is fixed; with speed it cycles through the rainbow and is read as it is right now
        if (n[0] == 0) return (n[2] << 16) | (n[3] << 8) | n[4];
        return ChromaColour.specialToChromaRGB(text) & 0xFFFFFF;
    }

    /**
     * The colour with opacity (ARGB) from the picker's text; the opacity is the second number there ("speed:opacity:R:G:B"). Six
     * hex digits become full opacity; whatever cannot be read gives the fallback.
     */
    @SuppressWarnings("deprecation")
    public static int argb(String text, int fallbackArgb) {
        if (text == null || text.trim().isEmpty()) return fallbackArgb;
        String t = text.trim();
        try {
            if (t.indexOf(':') >= 0) {
                String[] parts = t.split(":");
                if (parts.length != 5) return fallbackArgb;
                int alpha = Integer.parseInt(parts[1].trim());
                if (alpha < 0 || alpha > 255) return fallbackArgb;
                int rgb = pickerRgb(t, -1);
                return rgb < 0 ? fallbackArgb : (alpha << 24) | (rgb & 0xFFFFFF);
            }
            int rgb = rgb(t, -1);
            return rgb < 0 ? fallbackArgb : 0xFF000000 | rgb;
        } catch (RuntimeException e) {
            return fallbackArgb;
        }
    }

    /** The text for the picker with opacity, without speed */
    @SuppressWarnings("deprecation")
    public static String ofArgb(int argb) {
        return ChromaColour.special(0, (argb >>> 24) & 0xFF, (argb >> 16) & 0xFF, (argb >> 8) & 0xFF, argb & 0xFF);
    }

    /** Six hex digits, as a banner design stores them */
    public static String toHex(int rgb) {
        return String.format("%06X", rgb & 0xFFFFFF);
    }

    /** The text for the picker, without speed and fully opaque */
    @SuppressWarnings("deprecation")
    public static String ofRgb(int rgb) {
        return ChromaColour.special(0, 255, (rgb >> 16) & 0xFF, (rgb >> 8) & 0xFF, rgb & 0xFF);
    }

    /**
     * What belongs in a field with a colour picker on loading: the picker's text stays, an old hex value is
     * rewritten, and whatever cannot be read is replaced by the fallback.
     */
    public static String forPicker(String text, int fallbackRgb) {
        if (text != null && text.indexOf(':') >= 0) return text;
        return ofRgb(rgb(text, fallbackRgb));
    }
}
