package com.shokiteufel.shokimod.scanner;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Read a chat line that names an item with an amount ("You received 22x Enchanted Wheat for killing a Field Mouse!", "HIVE! You found Honeycomb x29
 * and Enchanted Honeycomb!", " GOOD CATCH! You caught a Sponge x16!") as a claim: name and amount. One general form instead of one
 * rule per source - measured on three recordings (09.11., about nine hours) there are only these families; a new source that writes in the same
 * form is read along without further work.
 *
 * <p>A claim books nothing on its own. The sack message is the ledger (see {@link SackErgaenzung}); the lines only supplement what the server
 * cuts off into "+N other items". That is why this detection may be generous: it reads "You ..." and nothing from other players, and it
 * leaves out money (coins), Powder and Shards - those have their own paths.
 */
public final class ZeilenFunde {
    private ZeilenFunde() {
    }

    /** What a line claims: the name as the game writes it, and the amount (at least 1). */
    public record Anspruch(String name, int menge) {
    }

    /** "RAT! ", "HIVE! ", "GOOD CATCH! ": an exclamation in capital letters at the front that names the kind of find */
    private static final Pattern ETIKETT = Pattern.compile("^[A-Z][A-Z' ]{1,24}!\\s+");
    private static final Pattern ZUSATZ = Pattern.compile("^You dropped an additional (.+?)!?$");
    private static final Pattern LISTE = Pattern.compile("^You (?:found|caught|received|obtained) (.+?)(?: (?:for|from) killing .+?)?[!.]?$");
    private static final Pattern MENGE_VORNE = Pattern.compile("^(\\d[\\d,]*)x\\s+(.+)$");
    private static final Pattern MENGE_HINTEN = Pattern.compile("^(.+?)\\s+x(\\d[\\d,]*)$");
    private static final Pattern ZAHL_VORNE = Pattern.compile("^(\\d[\\d,]*)\\s+(.+)$");
    private static final Pattern ARTIKEL = Pattern.compile("^(?:an?|the)\\s+", Pattern.CASE_INSENSITIVE);
    /** Comma only with a space after it: "2,160 Coins" is a number, not an enumeration */
    private static final Pattern TRENNER = Pattern.compile("\\s*,\\s+(?:and\\s+)?|\\s+and\\s+");

    /**
     * @param zeile   the chat line without color codes
     * @param bekannt whether a name is a known item - only so as not to tear "Slow and Groovy Vinyl" apart at its "and"
     * @return the claims of the line, empty if it names no item
     */
    public static List<Anspruch> lesen(String zeile, Predicate<String> bekannt) {
        List<Anspruch> out = new ArrayList<>();
        if (zeile == null) {
            return out;
        }
        // Before the exclamation there is often a symbol from the private use area (recording: " GOOD CATCH!"): remove everything at the front that is not a letter,
        // digit or bracket ("[MVP+] ..." stays and is then not a "You" line)
        String t = zeile.trim().replaceFirst("^[^\\p{L}\\p{N}\\[]+", "");
        Matcher e = ETIKETT.matcher(t);
        if (e.find()) {
            // The capture in the Safari ("CAPTURE! You caught a Bloodbat and gained 2x Bloodbat Shard!") names animal and shard, not an item: the shard
            // counts via its own line, and "Bloodbat" would be a claim on an item that does not exist
            if (e.group().trim().equals("CAPTURE!")) {
                return out;
            }
            t = t.substring(e.end());
        }
        Matcher z = ZUSATZ.matcher(t);
        if (z.matches()) {
            hinzu(out, name(z.group(1)), 1);
            return out;
        }
        Matcher l = LISTE.matcher(t);
        if (!l.matches()) {
            return out;
        }
        String rest = l.group(1).trim();
        // First as a whole: a name with "and" in it is one item, not an enumeration
        Anspruch ganz = term(rest);
        if (ganz != null && bekannt.test(ganz.name())) {
            hinzu(out, ganz.name(), ganz.menge());
            return out;
        }
        for (String teil : TRENNER.split(rest)) {
            Anspruch a = term(teil.trim());
            if (a != null) {
                hinzu(out, a.name(), a.menge());
            }
        }
        return out;
    }

    /** One member of the enumeration: "22x Name", "Name x29", "2,160 Coins", "a Sponge", "Name" */
    private static Anspruch term(String t) {
        if (t.isEmpty()) {
            return null;
        }
        Matcher m = MENGE_VORNE.matcher(t);
        if (m.matches()) {
            return new Anspruch(name(m.group(2)), zahl(m.group(1)));
        }
        m = MENGE_HINTEN.matcher(t);
        if (m.matches()) {
            return new Anspruch(name(m.group(1)), zahl(m.group(2)));
        }
        m = ZAHL_VORNE.matcher(t);
        if (m.matches()) {
            return new Anspruch(name(m.group(2)), zahl(m.group(1)));
        }
        return new Anspruch(name(t), 1);
    }

    private static String name(String roh) {
        String n = roh.trim();
        n = ARTIKEL.matcher(n).replaceFirst("");
        // Characters at the end ("!", ".") and before a name (symbols like the Powder sign) do not belong to it
        n = n.replaceAll("[!.\\s]+$", "").replaceAll("^[^\\p{L}\\p{N}]+", "");
        return n.trim();
    }

    private static int zahl(String s) {
        try {
            return Math.max(1, Integer.parseInt(s.replace(",", "")));
        } catch (NumberFormatException e) {
            return 1;
        }
    }

    /** Money, Powder and Shards are not sack goods: they have their own paths (purse, tab list, shard box) */
    private static void hinzu(List<Anspruch> out, String name, int menge) {
        if (name.isEmpty()) {
            return;
        }
        String k = name.toLowerCase(Locale.ROOT);
        if (k.equals("coins") || k.equals("coin") || k.endsWith(" powder") || k.contains("shard") || k.endsWith(" xp")) {
            return;
        }
        out.add(new Anspruch(name, menge));
    }
}
