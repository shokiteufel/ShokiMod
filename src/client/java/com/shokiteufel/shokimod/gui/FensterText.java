package com.shokiteufel.shokimod.gui;

import com.shokiteufel.shokimod.util.TextCache;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

/**
 * Cached texts for the mod's windows. A window draws in every frame; what does not change between two frames (headings,
 * hints, "2 / 5") is not rebuilt in every frame but built here once and afterwards only returned.
 *
 * <ul>
 *   <li><b>Fixed texts</b> ({@code gold("Day profit")}): one Component per string and formatting, shared - never modify.</li>
 *   <li><b>Page number</b> ({@link #seite}): "2 / 5" in gray, built only when one of the two numbers changes.</li>
 *   <li><b>Composed texts</b> (numbers, names in the text): in a {@link Gemerkt}, built only when its key changes.</li>
 * </ul>
 */
public final class FensterText {

    private FensterText() {
    }

    // ------------------------------------------------------------------ fixed texts

    /** A text without formatting (white, as the window draws it otherwise) */
    public static Component text(String text) {
        return TextCache.literal(text);
    }

    public static Component grau(String text) {
        return TextCache.literal(text, ChatFormatting.GRAY);
    }

    public static Component dunkelgrau(String text) {
        return TextCache.literal(text, ChatFormatting.DARK_GRAY);
    }

    public static Component gold(String text) {
        return TextCache.literal(text, ChatFormatting.GOLD);
    }

    public static Component gelb(String text) {
        return TextCache.literal(text, ChatFormatting.YELLOW);
    }

    public static Component rot(String text) {
        return TextCache.literal(text, ChatFormatting.RED);
    }

    public static Component gruen(String text) {
        return TextCache.literal(text, ChatFormatting.GREEN);
    }

    /** A text in a freely chosen formatting */
    public static Component format(String text, ChatFormatting format) {
        return TextCache.literal(text, format);
    }

    // ------------------------------------------------------------------ page number

    private static int seiteSeite = -1;
    private static int seiteSeiten = -1;
    private static Component seiteText;

    /** "2 / 5" in gray (seite from 0): built when the page or the number of pages changes, otherwise the same Component as in the previous frame */
    public static Component seite(int seite, int seiten) {
        if (seiteText == null || seite != seiteSeite || seiten != seiteSeiten) {
            seiteText = Component.literal((seite + 1) + " / " + seiten).withStyle(ChatFormatting.GRAY);
            seiteSeite = seite;
            seiteSeiten = seiten;
        }
        return seiteText;
    }

    // ------------------------------------------------------------------ composed texts

    /**
     * A text made of numbers and names that is only rebuilt when its sources change. The key combines the numbers
     * (for example {@code gewaehlt * 1000L + gesamt}), in addition there can be an object that is compared by its identity (a
     * string from a field that is only changed by replacing it with a new one).
     *
     * <pre>{@code
     * if (!info.gilt(gewaehlt * 1000L + gesamt, filter)) {
     *     info.setze(gewaehlt * 1000L + gesamt, filter, Component.literal(gewaehlt + " of " + gesamt).withStyle(ChatFormatting.DARK_GRAY));
     * }
     * graphics.centeredText(font, info.component(), ...);
     * }</pre>
     */
    public static final class Gemerkt {
        private boolean belegt;
        private long schluessel;
        private Object bezug;
        private Component component;
        private String text;

        public boolean gilt(long schluessel, Object bezug) {
            return belegt && this.schluessel == schluessel && this.bezug == bezug;
        }

        public boolean gilt(long schluessel) {
            return gilt(schluessel, null);
        }

        public void setze(long schluessel, Object bezug, Component component) {
            this.schluessel = schluessel;
            this.bezug = bezug;
            this.component = component;
            this.text = null;
            this.belegt = true;
        }

        public void setze(long schluessel, Component component) {
            setze(schluessel, null, component);
        }

        /** The same for a plain string (text that is drawn with {@code graphics.text}) */
        public void setze(long schluessel, Object bezug, String text) {
            this.schluessel = schluessel;
            this.bezug = bezug;
            this.component = null;
            this.text = text;
            this.belegt = true;
        }

        public void setze(long schluessel, String text) {
            setze(schluessel, null, text);
        }

        public Component component() {
            return component;
        }

        public String text() {
            return text;
        }
    }
}
