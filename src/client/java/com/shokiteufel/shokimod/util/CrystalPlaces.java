package com.shokiteufel.shokimod.util;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The places of the Crystal Hollows that the map (Mining > Map) knows - without Minecraft classes, so that everything can be tested without the game.
 *
 * <p>User request (30.11.): an own map of the Crystal Hollows under Mining > Map, with the places you find yourself and those from the chat, "with the same colors as
 * from Skyblocker, so that you don't have to get used to something new". The idea, the 13 place types and their colors come from Skyblocker's Crystal Hollows map (LGPL-3.0,
 * {@code MiningLocationLabel.CrystalHollowsLocationsCategory}, {@code CrystalsLocationsManager}, {@code CrystalsHudWidget}; read on 30.11.2026); the implementation is our own Java.
 * Unlike there, the mod shares nothing via a server: places only come from your own finds, from the chat and from what you enter yourself.
 *
 * <p>The world of the Crystal Hollows ranges from 202 to 823 in X and Z and from 31 to 188 in Y; all places are within it.
 */
public final class CrystalPlaces {

    /** The bounds of the Crystal Hollows (inclusive) */
    public static final int MIN_XZ = 202;
    public static final int MAX_XZ = 823;
    public static final int MIN_Y = 31;
    public static final int MAX_Y = 188;
    /** This is how wide the world of the Crystal Hollows is in blocks (for the map) */
    public static final int SPAN = MAX_XZ - MIN_XZ;

    private CrystalPlaces() {
    }

    /**
     * A place. Name and color are those of Skyblocker.
     *
     * @param label       the name as it appears in chat and in the menu
     * @param rgb         the color (RGB, without opacity)
     * @param linked      the beginning of the chat line that says you are there (an NPC speaks, a crystal is reported); null if there is none
     * @param small       a small place - its marker on the map is half as big
     * @param aliases     words by which a chat message recognizes the place (lowercase, without apostrophe); the name itself always counts
     */
    public enum Place {
        UNKNOWN("Unknown", 0xFFFFFF, null, true),
        JUNGLE_TEMPLE("Jungle Temple", 0xA020F0, "[NPC] Kalhuiki Door Guardian:", false, "jungle temple", "temple"),
        MINES_OF_DIVAN("Mines of Divan", 0x00FF00, "Jade Crystal", false, "mines of divan", "divan"),
        GOBLIN_QUEENS_DEN("Goblin Queen's Den", 0xFF681F, "Amber Crystal", false, "goblin queens den", "goblin queen", "queens den", "gqd"),
        LOST_PRECURSOR_CITY("Lost Precursor City", 0x00FFFF, "Sapphire Crystal", false, "lost precursor city", "precursor", "lpc"),
        KHAZAD_DUM("Khazad-dûm", 0xFFFF00, "Topaz Crystal", false, "khazad dum", "khazad-dum", "khazad"),
        FAIRY_GROTTO("Fairy Grotto", 0xFFAFAF, null, true, "fairy grotto", "fairy", "grotto"),
        DRAGONS_LAIR("Dragon's Lair", 0xFFAA00, "[NPC] Golden Dragon:", false, "dragons lair", "dragon", "lair"),
        CORLEONE("Corleone", 0xFFFFFF, null, true, "corleone"),
        KING_YOLKAR("King Yolkar", 0xFF0000, "[NPC] King Yolkar:", true, "king yolkar", "yolkar"),
        ODAWA("Odawa", 0xFF00FF, "[NPC] Odawa:", true, "odawa"),
        KEY_GUARDIAN("Key Guardian", 0xC0C0C0, null, true, "key guardian", "guardian"),
        XALX("Xalx", 0x00FF00, "[NPC] Xalx:", true, "xalx");

        public final String label;
        public final int rgb;
        public final String linked;
        public final boolean small;
        private final List<String> aliases;
        private final String normalized;

        Place(String label, int rgb, String linked, boolean small, String... aliases) {
            this.label = label;
            this.rgb = rgb;
            this.linked = linked;
            this.small = small;
            this.aliases = List.of(aliases);
            this.normalized = normalize(label);
        }

        /** The words by which a chat message recognizes this place, longest first equally ranked - the caller takes the longest match */
        public List<String> aliases() {
            return aliases;
        }

        /** Is this a real place, not the placeholder "Unknown"? */
        public boolean real() {
            return this != UNKNOWN;
        }
    }

    // ------------------------------------------------------------------ Names

    private static final Pattern MARKS = Pattern.compile("\\p{M}+");
    private static final Pattern NOT_NAME = Pattern.compile("[^a-z0-9 -]");
    private static final Pattern SPACES = Pattern.compile("\\s+");

    /**
     * A name for comparison: without accents ("Khazad-dûm" becomes "khazad-dum"), without apostrophe (it exists in two forms), without anything that is not a letter, digit, hyphen
     * or space (the sidebar puts a location symbol and sometimes an icon before it), lowercase, with single spaces.
     */
    public static String normalize(String text) {
        if (text == null) return "";
        String s = Normalizer.normalize(text, Normalizer.Form.NFD);
        s = MARKS.matcher(s).replaceAll("");
        s = s.toLowerCase(Locale.ROOT);
        s = s.replace("'", "").replace("’", "");
        s = NOT_NAME.matcher(s).replaceAll(" ");
        return SPACES.matcher(s).replaceAll(" ").trim();
    }

    /** The place with this name (equal after {@link #normalize}); null if there is none */
    public static Place byLabel(String label) {
        String n = normalize(label);
        if (n.isEmpty()) return null;
        for (Place place : Place.values()) {
            if (place.normalized.equals(n)) return place;
        }
        return null;
    }

    /** The names of all places in the order of the list - for suggestions while typing a command */
    public static List<String> labels(boolean withUnknown) {
        List<String> out = new ArrayList<>();
        for (Place place : Place.values()) {
            if (withUnknown || place.real()) out.add(place.label);
        }
        return out;
    }

    /**
     * The place whose name a sidebar line is ("Jungle Temple" after the location symbol). The placeholder "Unknown" never comes out: a zone that is called that
     * is not a find.
     */
    public static Place placeOfZone(String zoneLine) {
        Place place = byLabel(zoneLine);
        return place != null && place.real() ? place : null;
    }

    // ------------------------------------------------------------------ Chat lines that prove a place

    /**
     * Does this chat line say that you are at this place? An NPC speaks ("[NPC] Xalx: ...") or a crystal is reported ("Jade Crystal ..."; the line begins with many
     * spaces, which do not count here). Places without such a line never say yes.
     */
    public static boolean linkedLine(Place place, String plainLine) {
        if (place == null || place.linked == null || plainLine == null) return false;
        return plainLine.stripLeading().startsWith(place.linked);
    }

    // ------------------------------------------------------------------ World and map

    /** Is the point in the Crystal Hollows? */
    public static boolean inHollows(int x, int y, int z) {
        return x >= MIN_XZ && x <= MAX_XZ && z >= MIN_XZ && z <= MAX_XZ && y >= MIN_Y && y <= MAX_Y;
    }

    /** A world value (X or Z) as a pixel on a map with edge length {@code size}: 0 to {@code size}, outside the world pushed to the edge */
    public static int mapPos(double world, int size) {
        int pos = (int) ((world - MIN_XZ) / SPAN * size);
        return Math.clamp(pos, 0, size);
    }

    // ------------------------------------------------------------------ Reading coordinates and names from the chat

    /** A spot in the world */
    public record Coords(int x, int y, int z) {
    }

    /**
     * What a chat message says about a place: the coordinates and - if the message names it - the place.
     *
     * @param place null if the message only states numbers; then the player has to say what it is
     */
    public record ChatRead(Coords coords, Place place) {
    }

    /** The beginning of every line that the mod itself writes into the chat: nothing is ever read from it (the menus state numbers) */
    public static final String OWN_PREFIX = "[ShokiMod]";

    /**
     * Three numbers that state a spot in the Crystal Hollows: "500, 70, 400", "500 70 400", "x: 500, y: 70, z: 400", "x500 y70 z400". X and Z have three digits (the world ranges from 202 to
     * 823), Y two or three. A longer number before or after does not count (nothing comes of "1500, 70, 400"); as in Skyblocker, only without its restriction to one form.
     */
    private static final Pattern COORDS = Pattern.compile(
            "(?<![\\d-])(?:x\\s*[:=]?\\s*)?(\\d{3})\\s*[,\\s]\\s*(?:y\\s*[:=]?\\s*)?(\\d{2,3})\\s*[,\\s]\\s*(?:z\\s*[:=]?\\s*)?(\\d{3})(?!\\d)",
            Pattern.CASE_INSENSITIVE);

    /**
     * The text of a player message: everything after the first colon ("Party > [MVP+] Name: Jungle Temple: 500, 70, 400" gives " Jungle Temple: 500, 70, 400"), so that neither the name of the
     * sender nor their rank is read. Lines without a colon and those of the mod itself ({@link #OWN_PREFIX}) give null.
     */
    public static String userMessage(String plainLine) {
        if (plainLine == null || plainLine.startsWith(OWN_PREFIX)) return null;
        int colon = plainLine.indexOf(':');
        return colon < 0 ? null : plainLine.substring(colon + 1);
    }

    /** The first spot in the text that lies in the Crystal Hollows; null if none is there */
    public static Coords parseCoords(String text) {
        if (text == null) return null;
        Matcher m = COORDS.matcher(text);
        while (m.find()) {
            int x = Integer.parseInt(m.group(1));
            int y = Integer.parseInt(m.group(2));
            int z = Integer.parseInt(m.group(3));
            if (inHollows(x, y, z)) return new Coords(x, y, z);
        }
        return null;
    }

    /**
     * The place that a text names: its name or a word from {@link Place#aliases()}, as whole words, without apostrophe and accents and regardless of upper or lower case. If it names several,
     * the one with the longest match wins; on a tie the first in the list. Null if none is named - "Unknown" is never recognized.
     */
    public static Place matchPlace(String text) {
        String hay = " " + normalize(text) + " ";
        Place best = null;
        int bestLength = 0;
        for (Place place : Place.values()) {
            if (!place.real()) continue;
            int length = longestHit(hay, place);
            if (length > bestLength) {
                best = place;
                bestLength = length;
            }
        }
        return best;
    }

    private static int longestHit(String paddedText, Place place) {
        int longest = 0;
        String name = normalize(place.label);
        if (paddedText.contains(" " + name + " ")) longest = name.length();
        for (String alias : place.aliases()) {
            String n = normalize(alias);
            if (!n.isEmpty() && n.length() > longest && paddedText.contains(" " + n + " ")) longest = n.length();
        }
        return longest;
    }

    /**
     * What a chat line says about a place: the coordinates and, if it is named, the place. Null if the line is not a player message or states no spot in the Crystal
     * Hollows.
     */
    public static ChatRead readChat(String plainLine) {
        String message = userMessage(plainLine);
        if (message == null) return null;
        Coords coords = parseCoords(message);
        if (coords == null) return null;
        return new ChatRead(coords, matchPlace(message));
    }

    // ------------------------------------------------------------------ Sharing

    /**
     * The message that brings a place into the chat: "Jungle Temple: 500, 70, 400". Short, and such that a mod can read the name and the numbers back out - Skyblocker
     * recognizes numbers in the form "500, 70, 400" and the name by its words.
     */
    public static String shareText(Place place, int x, int y, int z) {
        return place.label + ": " + x + ", " + y + ", " + z;
    }
}
