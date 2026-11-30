package com.shokiteufel.shokimod.util;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Die Orte der Crystal Hollows, die die Karte (Mining > Map) kennt - ohne Minecraft-Klassen, damit sich alles ohne Spiel pruefen laesst.
 *
 * <p>Wunsch des Users (30.11.): eine eigene Karte der Crystal Hollows unter Mining > Map, mit den Orten, die man selbst findet, und denen aus dem Chat, "mit den gleichen Farben wie
 * aus Skyblocker, damit man sich nicht umgewoehnen muss". Die Idee, die 13 Ortstypen und ihre Farben stammen aus Skyblockers Crystal-Hollows-Karte (LGPL-3.0,
 * {@code MiningLocationLabel.CrystalHollowsLocationsCategory}, {@code CrystalsLocationsManager}, {@code CrystalsHudWidget}; am 30.11.2026 gelesen); die Umsetzung ist eigenes Java.
 * Anders als dort teilt die Mod nichts ueber einen Server: Orte kommen nur aus eigenen Funden, aus dem Chat und aus dem, was man selbst eingibt.
 *
 * <p>Die Welt der Crystal Hollows reicht von 202 bis 823 in X und Z und von 31 bis 188 in Y; darin liegen alle Orte.
 */
public final class CrystalPlaces {

    /** Die Grenzen der Crystal Hollows (eingeschlossen) */
    public static final int MIN_XZ = 202;
    public static final int MAX_XZ = 823;
    public static final int MIN_Y = 31;
    public static final int MAX_Y = 188;
    /** So breit ist die Welt der Crystal Hollows in Bloecken (fuer die Karte) */
    public static final int SPAN = MAX_XZ - MIN_XZ;

    private CrystalPlaces() {
    }

    /**
     * Ein Ort. Name und Farbe sind die von Skyblocker.
     *
     * @param label       der Name, wie er im Chat und im Menue steht
     * @param rgb         die Farbe (RGB, ohne Deckkraft)
     * @param linked      der Anfang der Chatzeile, die sagt, dass man dort ist (ein NPC spricht, ein Kristall wird gemeldet); null, wenn es keine gibt
     * @param small       ein kleiner Ort - sein Marker auf der Karte ist halb so gross
     * @param aliases     Woerter, an denen eine Chatnachricht den Ort erkennt (klein geschrieben, ohne Apostroph); der Name selbst zaehlt immer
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

        /** Die Woerter, an denen eine Chatnachricht diesen Ort erkennt, laengste zuerst gleichwertig - der Aufrufer nimmt die laengste Fundstelle */
        public List<String> aliases() {
            return aliases;
        }

        /** Ist das ein echter Ort, nicht der Platzhalter "Unknown"? */
        public boolean real() {
            return this != UNKNOWN;
        }
    }

    // ------------------------------------------------------------------ Namen

    private static final Pattern MARKS = Pattern.compile("\\p{M}+");
    private static final Pattern NOT_NAME = Pattern.compile("[^a-z0-9 -]");
    private static final Pattern SPACES = Pattern.compile("\\s+");

    /**
     * Ein Name zum Vergleichen: ohne Akzente ("Khazad-dûm" wird "khazad-dum"), ohne Apostroph (es gibt ihn in zwei Formen), ohne alles, was kein Buchstabe, keine Ziffer, kein Bindestrich
     * und kein Leerzeichen ist (die Seitenleiste setzt ein Ortszeichen und manchmal ein Bild davor), klein geschrieben, mit einfachen Leerzeichen.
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

    /** Der Ort mit diesem Namen (gleich nach {@link #normalize}); null, wenn es keinen gibt */
    public static Place byLabel(String label) {
        String n = normalize(label);
        if (n.isEmpty()) return null;
        for (Place place : Place.values()) {
            if (place.normalized.equals(n)) return place;
        }
        return null;
    }

    /** Die Namen aller Orte in der Reihenfolge der Liste - fuer Vorschlaege beim Tippen eines Befehls */
    public static List<String> labels(boolean withUnknown) {
        List<String> out = new ArrayList<>();
        for (Place place : Place.values()) {
            if (withUnknown || place.real()) out.add(place.label);
        }
        return out;
    }

    /**
     * Der Ort, dessen Namen eine Zeile der Seitenleiste ist ("Jungle Temple" hinter dem Ortszeichen). Der Platzhalter "Unknown" kommt nie heraus: Eine Zone, die so heisst,
     * ist kein Fund.
     */
    public static Place placeOfZone(String zoneLine) {
        Place place = byLabel(zoneLine);
        return place != null && place.real() ? place : null;
    }

    // ------------------------------------------------------------------ Chatzeilen, die einen Ort belegen

    /**
     * Sagt diese Chatzeile, dass man bei diesem Ort ist? Ein NPC spricht ("[NPC] Xalx: ...") oder ein Kristall wird gemeldet ("Jade Crystal ..."; die Zeile beginnt mit vielen
     * Leerzeichen, die hier nicht zaehlen). Orte ohne so eine Zeile sagen nie ja.
     */
    public static boolean linkedLine(Place place, String plainLine) {
        if (place == null || place.linked == null || plainLine == null) return false;
        return plainLine.stripLeading().startsWith(place.linked);
    }

    // ------------------------------------------------------------------ Welt und Karte

    /** Liegt der Punkt in den Crystal Hollows? */
    public static boolean inHollows(int x, int y, int z) {
        return x >= MIN_XZ && x <= MAX_XZ && z >= MIN_XZ && z <= MAX_XZ && y >= MIN_Y && y <= MAX_Y;
    }

    /** Ein Weltwert (X oder Z) als Punkt auf einer Karte der Kantenlaenge {@code size}: 0 bis {@code size}, ausserhalb der Welt an den Rand gedrueckt */
    public static int mapPos(double world, int size) {
        int pos = (int) ((world - MIN_XZ) / SPAN * size);
        return Math.clamp(pos, 0, size);
    }

    // ------------------------------------------------------------------ Koordinaten und Namen aus dem Chat lesen

    /** Eine Stelle in der Welt */
    public record Coords(int x, int y, int z) {
    }

    /**
     * Was eine Chatnachricht ueber einen Ort sagt: die Koordinaten und - wenn die Nachricht ihn nennt - der Ort.
     *
     * @param place null, wenn die Nachricht nur Zahlen nennt; dann muss der Spieler sagen, was es ist
     */
    public record ChatRead(Coords coords, Place place) {
    }

    /** Der Anfang jeder Zeile, die die Mod selbst in den Chat schreibt: Daraus wird nie gelesen (die Menues nennen Zahlen) */
    public static final String OWN_PREFIX = "[ShokiMod]";

    /**
     * Drei Zahlen, die eine Stelle in den Crystal Hollows nennen: "500, 70, 400", "500 70 400", "x: 500, y: 70, z: 400", "x500 y70 z400". X und Z haben drei Stellen (die Welt reicht von 202 bis
     * 823), Y zwei oder drei. Eine laengere Zahl davor oder dahinter zaehlt nicht (aus "1500, 70, 400" wird nichts); wie in Skyblocker, nur ohne dessen Beschraenkung auf eine Form.
     */
    private static final Pattern COORDS = Pattern.compile(
            "(?<![\\d-])(?:x\\s*[:=]?\\s*)?(\\d{3})\\s*[,\\s]\\s*(?:y\\s*[:=]?\\s*)?(\\d{2,3})\\s*[,\\s]\\s*(?:z\\s*[:=]?\\s*)?(\\d{3})(?!\\d)",
            Pattern.CASE_INSENSITIVE);

    /**
     * Der Text einer Spielernachricht: alles hinter dem ersten Doppelpunkt ("Party > [MVP+] Name: Jungle Temple: 500, 70, 400" gibt " Jungle Temple: 500, 70, 400"), damit weder der Name des
     * Absenders noch sein Raenge gelesen wird. Zeilen ohne Doppelpunkt und die der Mod selbst ({@link #OWN_PREFIX}) geben null.
     */
    public static String userMessage(String plainLine) {
        if (plainLine == null || plainLine.startsWith(OWN_PREFIX)) return null;
        int colon = plainLine.indexOf(':');
        return colon < 0 ? null : plainLine.substring(colon + 1);
    }

    /** Die erste Stelle im Text, die in den Crystal Hollows liegt; null, wenn keine dasteht */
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
     * Der Ort, den ein Text nennt: sein Name oder ein Wort aus {@link Place#aliases()}, als ganze Woerter, ohne Apostroph und Akzente und gleich ob gross oder klein. Nennt er mehrere,
     * gewinnt der mit der laengsten Fundstelle; bei Gleichstand der erste der Liste. Null, wenn keiner genannt ist - "Unknown" wird nie erkannt.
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
     * Was eine Zeile des Chats ueber einen Ort sagt: die Koordinaten und, wenn sie genannt ist, der Ort. Null, wenn die Zeile keine Spielernachricht ist oder keine Stelle in den Crystal
     * Hollows nennt.
     */
    public static ChatRead readChat(String plainLine) {
        String message = userMessage(plainLine);
        if (message == null) return null;
        Coords coords = parseCoords(message);
        if (coords == null) return null;
        return new ChatRead(coords, matchPlace(message));
    }

    // ------------------------------------------------------------------ Teilen

    /**
     * Die Nachricht, die einen Ort in den Chat bringt: "Jungle Temple: 500, 70, 400". Kurz, und so, dass eine Mod den Namen und die Zahlen wieder herauslesen kann - Skyblocker
     * erkennt Zahlen in der Form "500, 70, 400" und den Namen an seinen Woertern.
     */
    public static String shareText(Place place, int x, int y, int z) {
        return place.label + ": " + x + ", " + y + ", " + z;
    }
}
