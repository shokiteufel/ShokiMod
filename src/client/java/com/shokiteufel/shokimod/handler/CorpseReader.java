package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.data.RareLootParser;
import com.shokiteufel.shokimod.data.RareLootParser.Drop;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Liest den Chat-Block einer geoeffneten Leiche: Ueberschrift "UMBER CORPSE LOOT!", darunter "REWARDS" und je Ware eine Zeile, zum Schluss die Strichzeile -
 * ohne Minecraft-Klassen, damit es sich mit Beispielzeilen pruefen laesst.
 *
 * Das Format steht seit 2.1.13 aus Schiggys latest.log fest ({@link com.shokiteufel.shokimod.scanner.ItemChanges}, {@link CorpseKeyCost}: Strichzeile, Ueberschrift,
 * Leerzeile, "REWARDS", je Ware eine Zeile - Gemstones mit Symbol davor, die Menge als "x20" -, Strichzeile) und stimmt mit dem ueberein, was Skyblockers
 * Corpse-Tracker liest. Die einzelnen Zeilen liest {@link RareLootParser#parseBundleLine}, dieselbe Regel wie beim Profit Tracker: So gelten dieselben Namen und
 * Kennungen, und "+1 bonus drop!" und die HotM-XP-Zeilen sind keine Ware.
 *
 * Ein Block ohne Strichzeile am Ende (der Chat wurde unterbrochen) verfaellt nach {@link #TIMEOUT_MS}, damit eine spaeter gelesene Strichzeile nicht fremde Zeilen
 * dazurechnet.
 */
final class CorpseReader {

    /** "UMBER CORPSE LOOT!" - mit oder ohne Ausrufezeichen, die Sorte vorn */
    private static final Pattern START = Pattern.compile("^(?<type>LAPIS|TUNGSTEN|UMBER|VANGUARD) CORPSE LOOT!?");
    /** Die Rettung des Schluessels durch den Resourceful-Perk (so schreibt es auch {@link CorpseKeyCost}) */
    private static final Pattern SAVED = Pattern.compile("^LUCKY! Your Resourceful perk saved your key from being consumed!");
    /** Zeilen aus einem Chat dazwischen sind keine Beute */
    private static final String[] FOREIGN_PREFIXES = {"Party >", "Guild >", "Co-op >", "From ", "To "};

    /** So lange darf ein Block dauern, bis seine Strichzeile da ist - die Zeilen kommen im Abstand von Ticks */
    static final long TIMEOUT_MS = 8_000L;
    static final int MAX_LINES = 60;

    /** Die fertige Beute einer Leiche. {@code saved}: Der Perk hat den Schluessel gerettet, bevor die Strichzeile kam */
    record Loot(String type, List<Drop> drops, boolean saved) {
    }

    private boolean in = false;
    private String type = "";
    private final List<Drop> drops = new ArrayList<>();
    private long startAt = 0L;
    private int lines = 0;
    private boolean saved = false;

    /** Steht gerade ein Block offen? */
    boolean active() {
        return in;
    }

    /** Ist das die Zeile "LUCKY! Your Resourceful perk saved your key ..."? */
    static boolean isSaved(String plain) {
        return plain != null && SAVED.matcher(plain.trim()).find();
    }

    /**
     * Eine Chatzeile (ohne Farbcodes).
     *
     * @return die fertige Beute, wenn die Strichzeile am Ende kommt; sonst null
     */
    Loot feed(String plain, long now) {
        if (plain == null) return null;
        String line = plain.trim();

        Matcher start = START.matcher(line);
        if (start.find()) {
            // Eine neue Ueberschrift verwirft einen angefangenen Block
            in = true;
            type = start.group("type");
            drops.clear();
            startAt = now;
            lines = 0;
            saved = false;
            return null;
        }
        if (!in) return null;
        if (now - startAt > TIMEOUT_MS || ++lines > MAX_LINES) {
            in = false;
            return null;
        }
        if (SAVED.matcher(line).find()) {
            saved = true;
            return null;
        }
        if (line.isEmpty()) return null;
        for (String prefix : FOREIGN_PREFIXES) {
            if (line.startsWith(prefix)) return null;
        }
        if (RareLootParser.isBundleEnd(line)) {
            in = false;
            return new Loot(type, List.copyOf(drops), saved);
        }
        Drop drop = RareLootParser.parseBundleLine(line);
        if (drop != null && drop.amount() > 0) drops.add(drop);
        return null;
    }

    /** Alles vergessen - nach dem Ausschalten und im Test */
    void reset() {
        in = false;
        drops.clear();
        lines = 0;
        saved = false;
    }
}
