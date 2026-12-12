package com.shokiteufel.shokimod.render.hud;

import com.shokiteufel.shokimod.data.ModConfig;

import java.util.Locale;

/**
 * Item counts in a form that fits into a panel.
 *
 * A panel is narrow, and a number like 1,284,393 pushes the column next to it out of the
 * picture. That is why it is shortened from ten thousand on - not below that, because "9,999" still fits
 * and is more precise than "10.0k".
 *
 * Nothing that says something is cut off: "10k" instead of "10.0k", "1.25M" instead of
 * "1.3M". Whatever is only a zero after the decimal point is dropped.
 */
public final class HudNumbers {

    private HudNumbers() {
    }

    private static final double[] TEILER = {1_000.0, 1_000_000.0, 1_000_000_000.0};
    private static final String[] ZEICHEN = {"k", "M", "B"};
    /** How many decimal places per unit - for millions one more is worthwhile */
    private static final int[] STELLEN = {1, 2, 1};

    /** "9.999", "12.3k", "1.25M", "2.5B" */
    public static String amount(long value) {
        long abs = Math.abs(value);
        if (abs < 10_000L) return String.format(Locale.ROOT, "%,d", value);

        int einheit = abs >= 1_000_000_000L ? 2 : abs >= 1_000_000L ? 1 : 0;
        String text = trim(value / TEILER[einheit], STELLEN[einheit]);
        // Otherwise 999,999 gets rounded into a "1000k" - that belongs one unit higher
        if (einheit + 1 < TEILER.length && vierstellig(text)) {
            einheit++;
            text = trim(value / TEILER[einheit], STELLEN[einheit]);
        }
        return text + ZEICHEN[einheit];
    }

    // ------------------------------------------------------------------ Bold print (HUD > Bold numbers)

    /**
     * Is the "Bold numbers" switch on? Without a configuration (very early startup, test) the default applies: on.
     *
     * Bold exists only for display (panel, tooltip): the value itself - ItemValue.format, ShortenCoins, everything that also goes into chat or
     * commands as plain text - never gets a "§l".
     */
    public static boolean bold() {
        ModConfig c = ModConfig.INSTANCE;
        return c == null || c.hud == null || c.hud.boldNumbers;
    }

    /** The control character for bold print */
    private static final String BOLD = "§l";

    /** A colour code or "reset" (§0-9, a-f, r): it cancels the bold print, after it the bold print has to be set again */
    private static boolean colourCode(char code) {
        return (code >= '0' && code <= '9') || (code >= 'a' && code <= 'f') || (code >= 'A' && code <= 'F') || code == 'r' || code == 'R';
    }

    private static boolean boldCodeAt(String text, int at) {
        return at + 1 < text.length() && text.charAt(at) == '§' && (text.charAt(at + 1) == 'l' || text.charAt(at + 1) == 'L');
    }

    /**
     * The whole text in bold: "§l" in front and once more after every colour code, because a colour code takes the bold print away again ("§6§l5k" is bold,
     * "§l§65k" is not). What is already bold does not get a second "§l"; empty stays empty. Always applies, without asking the switch - whoever wants
     * to respect it asks {@link #bold()} themselves.
     */
    public static String bolden(String text) {
        if (text == null || text.isEmpty()) return text;
        StringBuilder out = new StringBuilder(text.length() + 8);
        if (!boldCodeAt(text, 0) && !(text.length() > 1 && text.charAt(0) == '§' && colourCode(text.charAt(1)))) out.append(BOLD);
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            out.append(c);
            if (c == '§' && i + 1 < text.length() && colourCode(text.charAt(i + 1))) {
                out.append(text.charAt(i + 1));
                i++;
                if (!boldCodeAt(text, i + 1)) out.append(BOLD);
            }
        }
        return out.toString();
    }

    /**
     * An amount that stands right after a colour code of gold, red or grey and before another colour code, the end of the line or
     * " coins": "§6150k", "§c-5.2M", "§61,234". Names and labels do not start with a digit and therefore stay plain.
     */
    private static final java.util.regex.Pattern COINS = java.util.regex.Pattern.compile(
            "(§[67cC])(-?\\d[\\d,]*(?:\\.\\d+)?[kKmMbBtTpPeE]?)(?=§|$| coins)");

    /**
     * The amounts in a finished line in bold, the rest stays: "§7(§6150k§7)" becomes "§7(§6§l150k§7)". For lines that another part has already
     * built with colour codes (Estimated Item Value, Bazaar) and that stay unchanged there - because tests check their text too. Applies
     * always, without asking the switch.
     */
    public static String boldCoins(String line) {
        if (line == null || line.indexOf('§') < 0) return line;
        return COINS.matcher(line).replaceAll("$1§l$2");
    }

    /** {@link #boldCoins}, but only if "Bold numbers" is on */
    public static String styleCoins(String line) {
        return bold() ? boldCoins(line) : line;
    }

    /** Is there a thousand or more before the decimal point? */
    private static boolean vierstellig(String text) {
        String zahl = text.startsWith("-") ? text.substring(1) : text;
        int punkt = zahl.indexOf('.');
        return (punkt < 0 ? zahl.length() : punkt) >= 4;
    }

    /** The number with at most this many places, without zeros at the end */
    private static String trim(double value, int stellen) {
        String text = String.format(Locale.ROOT, "%." + stellen + "f", value);
        if (text.indexOf('.') < 0) return text;

        int ende = text.length();
        while (ende > 0 && text.charAt(ende - 1) == '0') ende--;
        if (ende > 0 && text.charAt(ende - 1) == '.') ende--;
        return text.substring(0, ende);
    }
}
