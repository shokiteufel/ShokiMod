package com.shokiteufel.shokimod.scanner;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads the summary message of the sacks ({@code [Sacks] +558 items. (Last 5s.)}) and the breakdown on its hover.
 *
 * <p>What Hypixel puts directly into a sack never arrives as a slot update in the inventory: amount and kind are only in this message
 * (measured on the recording, see memory {@code project-hypixel-lokal-attrappe}). The breakdown has a block
 * {@code Added items:} with lines {@code +327 Seeds (Agronomy Sack ...)} and a block {@code Removed items:}. No Minecraft types.
 */
public final class SackZeilen {
    private SackZeilen() {
    }

    /** One line of the breakdown: name of the item (as written in the game) and amount. */
    public record Zeile(String name, int menge) {
    }

    /**
     * @param hinzu            the lines under {@code Added items}
     * @param entfernt         the lines under {@code Removed items} (what disappeared from a sack: fetched, crafted, sold, used up)
     * @param fensterSekunden  the period the message summarizes ({@code Last 5s}), otherwise {@link #STANDARD_FENSTER}
     */
    public record Meldung(List<Zeile> hinzu, List<Zeile> entfernt, int fensterSekunden, int versteckt) {
        /** A message without a truncated remainder */
        public Meldung(List<Zeile> hinzu, List<Zeile> entfernt, int fensterSekunden) {
            this(hinzu, entfernt, fensterSekunden, 0);
        }
    }

    /** If the message names no window: the largest one Hypixel summarizes. */
    public static final int STANDARD_FENSTER = 30;

    private static final Pattern ZEILE = Pattern.compile("^([+-])\\s*([\\d,.]+)\\s+(.+?)\\s*\\(");
    private static final Pattern FENSTER = Pattern.compile("\\(Last (\\d+)s", Pattern.CASE_INSENSITIVE);
    /** "+36 other items.": Hypixel shows at most about fifteen entries and names the rest only as an amount */
    private static final Pattern ANDERE = Pattern.compile("^\\+\\s*([\\d,.]+)\\s+other items?\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern VORNE = Pattern.compile("^[^\\p{L}\\p{N}]+");
    private static final Pattern HINTEN = Pattern.compile("[^\\p{L}\\p{N}]+$");

    public static boolean istSackMeldung(String klartext) {
        return klartext != null && klartext.contains("[Sacks]");
    }

    /**
     * @param klartext the message without color codes
     * @param bloecke  the texts of the hover breakdowns (one per block; color codes already removed)
     */
    public static Meldung lesen(String klartext, List<String> bloecke) {
        int fenster = STANDARD_FENSTER;
        Matcher f = FENSTER.matcher(klartext == null ? "" : klartext);
        if (f.find()) {
            fenster = Integer.parseInt(f.group(1));
        }
        List<Zeile> hinzu = new ArrayList<>();
        List<Zeile> entfernt = new ArrayList<>();
        int versteckt = 0;
        for (String block : bloecke) {
            // Each block on its own: the heading applies only within its block
            List<Zeile> ziel = null;
            boolean unterEntfernt = false;
            for (String zeile : block.split("\n")) {
                String sauber = zeile.trim();
                String klein = sauber.toLowerCase(Locale.ROOT);
                if (klein.startsWith("added items")) {
                    ziel = hinzu;
                    unterEntfernt = false;
                    continue;
                }
                if (klein.startsWith("removed items")) {
                    ziel = entfernt;
                    unterEntfernt = true;
                    continue;
                }
                if (ziel == null) {
                    continue;
                }
                Matcher rest = ANDERE.matcher(sauber);
                if (rest.find()) {
                    // The truncated remainder of the entries, not of the removed ones
                    if (!unterEntfernt) {
                        versteckt += zahl(rest.group(1));
                    }
                    continue;
                }
                Matcher m = ZEILE.matcher(sauber);
                if (!m.find()) {
                    continue;
                }
                // Under "Added items" only "+" applies, under "Removed items" the heading states the direction, the sign does not matter
                if (!unterEntfernt && "-".equals(m.group(1))) {
                    continue;
                }
                int menge = zahl(m.group(2));
                String name = HINTEN.matcher(VORNE.matcher(m.group(3)).replaceAll("")).replaceAll("").trim();
                if (menge > 0 && !name.isEmpty()) {
                    ziel.add(new Zeile(name, menge));
                }
            }
        }
        return new Meldung(hinzu, entfernt, fenster, versteckt);
    }

    /** Read "1,234" and "1.234", nonsense yields 0. */
    static int zahl(String text) {
        try {
            return Integer.parseInt(text.replace(",", "").replace(".", ""));
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}
