package com.shokiteufel.shokimod.scanner;

import java.util.regex.Pattern;

/**
 * Operations for tab lines that several readers need.
 *
 * String.trim() leaves non-breaking spaces and zero-width characters in place - and Hypixel
 * likes to write with them. Whoever searches for a line with "Pest Traps:" or "Visitors:" should not
 * fail because of that.
 */
public final class TabText {

    /** Non-breaking and narrow spaces that String.trim() leaves in place */
    private static final Pattern ODD_SPACE = Pattern.compile("[\\u00A0\\u2007\\u202F\\u2009\\u200A]");
    /** Invisible zero-width characters */
    private static final Pattern INVISIBLE = Pattern.compile("[\\u200B-\\u200D\\u2060\\uFEFF]");

    private TabText() {
    }

    /** The line without invisible characters and with ordinary spaces */
    public static String tidy(String line) {
        if (line == null) return "";
        String text = INVISIBLE.matcher(line).replaceAll("");
        return ODD_SPACE.matcher(text).replaceAll(" ").trim();
    }

    /**
     * Does this entry of the tab list show only its raw profile name ("mmo7fa864z")?
     *
     * Hypixel pads the list with entries that have no display name; the mod shows the profile name for them, and it looked like a name in the list
     * (2.6.14: they ended up in the shopping list as "visitors"). A real entry has a display name, or the text differs from the profile name.
     *
     * @param hasDisplayName whether the entry has a display name
     * @param shown          the text the mod made of it (including what the team puts before and after it)
     * @param profileName    the profile name of the entry
     */
    public static boolean isBareProfileName(boolean hasDisplayName, String shown, String profileName) {
        if (hasDisplayName || shown == null || profileName == null || profileName.isEmpty()) return false;
        return tidy(shown).equals(profileName);
    }

    /**
     * The line with character codes for the log: ordinary characters stay, all others
     * come as Unicode escapes (backslash, the letter u, XXXX). That way you see what Hypixel really sent.
     */
    public static String codes(String raw) {
        StringBuilder codes = new StringBuilder();
        raw.codePoints().limit(40).forEach(c -> codes.append(c < 128 ? String.valueOf((char) c)
                : "\\u" + String.format("%04X", c)));
        return codes.toString();
    }
}
