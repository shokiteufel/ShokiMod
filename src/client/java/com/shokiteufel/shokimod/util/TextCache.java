package com.shokiteufel.shokimod.util;

import java.util.HashMap;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.util.FormattedCharSequence;

/**
 * Cached answers for what the interface asks in every frame and rarely changes: how wide a text is, what it looks like without colour
 * codes, which parts a cell has, which {@link Component} belongs to a string. A HUD element may only recalculate
 * when something about it changes - for the same text the same answer comes back here without a new object.
 *
 * <p>Only for the render thread (no locks). The widths apply to the font with which they were measured; a change of font
 * (reloading the resources) clears everything, and otherwise they expire after {@link #GUELTIG_NANOS}, so that after a change of the typeface
 * nothing stays wrong permanently. Every table is bounded and is cleared on overflow (the next frames fill it again).
 */
public final class TextCache {

    static final int GRENZE = 512;
    static final long GUELTIG_NANOS = 30_000_000_000L;
    /** The clock is only asked on every 256th request, not on every one */
    private static final int UHR_MASKE = 255;

    private static final HashMap<String, Integer> BREITEN = new HashMap<>();
    private static final HashMap<String, String> OHNE_FARBEN = new HashMap<>();
    private static final HashMap<String, String[]> ZELLEN = new HashMap<>();
    private static final HashMap<ChatFormatting, HashMap<String, Component>> TEXTE = new HashMap<>();
    private static final HashMap<String, FormattedCharSequence> VISUAL = new HashMap<>();
    private static Language visualLanguage;
    private static long visualExpires;
    private static int visualRequests;
    private static Font schrift;
    private static long verfaelltNach;
    private static int anfragen;

    private TextCache() {
    }

    /** Width of the text in points, like {@link Font#width(String)}, but measured only once per text */
    public static int breite(Font font, String text) {
        if (text == null || text.isEmpty()) return 0;
        pruefen(font);
        Integer b = BREITEN.get(text);
        if (b == null) {
            if (BREITEN.size() >= GRENZE) BREITEN.clear();
            b = font.width(text);
            BREITEN.put(text, b);
        }
        return b;
    }

    /**
     * The text in the order in which it is drawn, like Minecraft builds it for every {@code text(font, String, ...)} call - but only once per
     * text. Building it runs the right-to-left check over the whole string; in a profile that was a third of the time of all HUD text
     * (spark, 13.12.). The result depends on the language, so a change of language clears the table; it also expires like the widths, so that
     * a mod that changes how strings are read does not stay unseen for long.
     */
    public static FormattedCharSequence visualOrder(String text) {
        Language language = Language.getInstance();
        if (language != visualLanguage) {
            VISUAL.clear();
            visualLanguage = language;
            visualExpires = System.nanoTime() + GUELTIG_NANOS;
        } else if ((++visualRequests & UHR_MASKE) == 0 && System.nanoTime() - visualExpires > 0L) {
            VISUAL.clear();
            visualExpires = System.nanoTime() + GUELTIG_NANOS;
        }
        FormattedCharSequence sequence = VISUAL.get(text);
        if (sequence == null) {
            if (VISUAL.size() >= GRENZE) VISUAL.clear();
            sequence = language.getVisualOrder(FormattedText.of(text));
            VISUAL.put(text, sequence);
        }
        return sequence;
    }

    /**
     * A plain Component for this string, built only once per string (same string, same object). It is
     * shared: anyone who modifies it (withStyle, append) has to call {@link Component#literal} themselves.
     */
    public static Component literal(String text) {
        return literal(text, null);
    }

    /** Like {@link #literal(String)}, in a formatting (gray, gold, ...) - one object per string and formatting */
    public static Component literal(String text, ChatFormatting format) {
        HashMap<String, Component> tabelle = TEXTE.computeIfAbsent(format, f -> new HashMap<>());
        Component c = tabelle.get(text);
        if (c == null) {
            if (tabelle.size() >= GRENZE) tabelle.clear();
            c = format == null ? Component.literal(text) : Component.literal(text).withStyle(format);
            tabelle.put(text, c);
        }
        return c;
    }

    /** Like {@link #stripColours}: the text without colour codes (digits, a-f, r), styles such as bold stay; computed once per text */
    public static String ohneFarben(String text) {
        if (text == null) return "";
        if (text.indexOf('§') < 0) return text;
        String s = OHNE_FARBEN.get(text);
        if (s == null) {
            if (OHNE_FARBEN.size() >= GRENZE) OHNE_FARBEN.clear();
            s = stripColours(text);
            OHNE_FARBEN.put(text, s);
        }
        return s;
    }

    /**
     * A table cell "number|share" split into its two parts, once per cell; without a separator the result is {@code null}. The result must not
     * be modified.
     */
    public static String[] zelle(String zelle, char trenner) {
        int i = zelle.indexOf(trenner);
        if (i < 0) return null;
        String[] teile = ZELLEN.get(zelle);
        if (teile == null) {
            if (ZELLEN.size() >= GRENZE) ZELLEN.clear();
            teile = new String[] {zelle.substring(0, i), zelle.substring(i + 1)};
            ZELLEN.put(zelle, teile);
        }
        return teile;
    }

    /** How many entries are cached - for checking that the tables stay bounded */
    static int groesse() {
        int n = BREITEN.size() + OHNE_FARBEN.size() + ZELLEN.size() + VISUAL.size();
        for (HashMap<String, Component> t : TEXTE.values()) n += t.size();
        return n;
    }

    /** Forget everything (font change, test) */
    public static void leeren() {
        BREITEN.clear();
        OHNE_FARBEN.clear();
        ZELLEN.clear();
        TEXTE.clear();
        VISUAL.clear();
        visualLanguage = null;
        schrift = null;
        verfaelltNach = 0L;
        anfragen = 0;
    }

    private static void pruefen(Font font) {
        if (font != schrift) {
            BREITEN.clear();
            schrift = font;
            verfaelltNach = System.nanoTime() + GUELTIG_NANOS;
            return;
        }
        if ((++anfragen & UHR_MASKE) == 0 && System.nanoTime() - verfaelltNach > 0L) {
            BREITEN.clear();
            verfaelltNach = System.nanoTime() + GUELTIG_NANOS;
        }
    }

    /**
     * Take out colour codes. The outline is drawn with the same string as the text; if a colour code stayed in it, the outline
     * would be light there instead of dark. Formatting codes (bold, italic) stay, because they change the width and the outline would otherwise shift.
     */
    public static String stripColours(String text) {
        if (text == null) return "";
        if (text.indexOf('§') < 0) return text;
        StringBuilder out = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '§' && i + 1 < text.length()) {
                char code = Character.toLowerCase(text.charAt(i + 1));
                if ((code >= '0' && code <= '9') || (code >= 'a' && code <= 'f') || code == 'r') {
                    i++;
                    continue;
                }
            }
            out.append(c);
        }
        return out.toString();
    }
}
