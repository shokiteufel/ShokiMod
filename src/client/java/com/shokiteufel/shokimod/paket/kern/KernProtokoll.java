package com.shokiteufel.shokimod.paket.kern;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Map;
import java.util.TreeMap;

/**
 * The core's log: every decision with its evidence (one JSON per line) and every find that the profit tracker received.
 *
 * <p>Lines: {@code {"q":"kern","art":"zugang",...}} and {@code "abgang"} for what the core reads from the packets,
 * {@code {"q":"fund",...}} for every find that went to the profit tracker (inventory, sack, corpse, shard), and on disconnect a
 * totals line. This makes it possible to check after a session why something was counted or was missing. No Minecraft types. Use only on the
 * main thread; an error while writing switches off the file, never the game.
 */
public final class KernProtokoll {
    private static BufferedWriter out;
    private static Path pfad;
    private static boolean aus = true;
    private static long letzteNr;
    private static final Map<String, Integer> URSACHEN = new TreeMap<>();
    private static final Map<String, Integer> FUNDE = new TreeMap<>();

    private KernProtokoll() {
    }

    /** Opens the file (appending). Without this call everything stays off. */
    public static void init(Path datei) {
        schliessen();
        try {
            Files.createDirectories(datei.getParent());
            out = Files.newBufferedWriter(datei, StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
            pfad = datei;
            aus = false;
        } catch (IOException | RuntimeException e) {
            aus = true;
        }
    }

    public static boolean an() {
        return !aus;
    }

    public static Path datei() {
        return pfad;
    }

    /**
     * A change of the worn armor (slots 5 to 8 of the player inventory) that the core does not need to explain: someone who constantly
     * switches between two sets while fishing produced 63,000 of 65,000 lines of a recording (Schiggy, 09.11., Magma Lord vs. Sorrow, 17,000 changes).
     * Such changes are only counted, not written individually; the number is in the totals ("rüstungswechsel").
     */
    private static boolean ruestungsRauschen(int container, int platz, Kern.Ursache u) {
        return container == 0 && Kern.AUSRUESTUNGS_PLAETZE.contains(platz)
                && (u == Kern.Ursache.UNBEKANNT || u == Kern.Ursache.RUECKKEHR || u == Kern.Ursache.RESYNC);
    }

    private static long ruestungsWechsel;

    /** A gain of the core. */
    public static void neu(Kern.Zugang z) {
        if (aus) {
            return;
        }
        letzteNr = z.nr();
        URSACHEN.merge(z.ursache().name() + " " + z.id(), z.menge(), Integer::sum);
        if (ruestungsRauschen(z.container(), z.platz(), z.ursache())) {
            ruestungsWechsel++;
            return;
        }
        schreibe("{\"q\":\"kern\",\"art\":\"zugang\",\"nr\":" + z.nr() + ",\"ursache\":\"" + z.ursache() + "\",\"id\":" + text(z.id())
                + ",\"menge\":" + z.menge() + ",\"uuid\":" + text(z.uuid()) + ",\"container\":" + z.container() + ",\"platz\":" + z.platz()
                + ",\"beleg\":" + text(z.beleg()) + "}");
    }

    /** A loss of the core. */
    public static void neu(Kern.Abgang a) {
        if (aus) {
            return;
        }
        letzteNr = a.nr();
        if (ruestungsRauschen(a.container(), a.platz(), a.ursache())) {
            ruestungsWechsel++;
            return;
        }
        schreibe("{\"q\":\"kern\",\"art\":\"abgang\",\"nr\":" + a.nr() + ",\"ursache\":\"" + a.ursache() + "\",\"id\":" + text(a.id())
                + ",\"menge\":" + a.menge() + ",\"uuid\":" + text(a.uuid()) + ",\"container\":" + a.container() + ",\"platz\":" + a.platz()
                + ",\"beleg\":" + text(a.beleg()) + "}");
    }

    /** A find that went to the profit tracker. */
    public static void fund(Map<String, Integer> funde, String quelle) {
        if (aus || funde == null) {
            return;
        }
        for (Map.Entry<String, Integer> e : funde.entrySet()) {
            FUNDE.merge(e.getKey(), e.getValue(), Integer::sum);
            schreibe("{\"q\":\"fund\",\"art\":\"fund\",\"nr\":" + letzteNr + ",\"quelle\":" + text(quelle) + ",\"id\":" + text(e.getKey())
                    + ",\"menge\":" + e.getValue() + "}");
        }
    }

    /**
     * A piece of chat evidence: drop line (paired or added later), stash line, consumed bait. The packet number makes the gap
     * between chat line and slot update measurable.
     */
    public static void beleg(String art, long nr, String text) {
        if (aus) {
            return;
        }
        schreibe("{\"q\":\"chat\",\"art\":" + text(art) + ",\"nr\":" + nr + ",\"text\":" + text(text) + "}");
    }

    /** On disconnect: totals per cause and goods as well as per find. */
    public static void summe() {
        if (aus) {
            return;
        }
        schreibe("{\"q\":\"summe\",\"art\":\"summe\",\"nr\":" + letzteNr + ",\"ruestungswechsel\":" + ruestungsWechsel + ",\"zugaenge\":"
                + karte(URSACHEN) + ",\"funde\":" + karte(FUNDE) + "}");
        URSACHEN.clear();
        FUNDE.clear();
        ruestungsWechsel = 0;
    }

    public static void schliessen() {
        if (out != null) {
            try {
                out.close();
            } catch (IOException ignored) {
                // nothing to salvage
            }
        }
        out = null;
        aus = true;
        URSACHEN.clear();
        FUNDE.clear();
    }

    private static String karte(Map<String, Integer> m) {
        StringBuilder sb = new StringBuilder("{");
        boolean erster = true;
        for (Map.Entry<String, Integer> e : m.entrySet()) {
            sb.append(erster ? "" : ",").append(text(e.getKey())).append(':').append(e.getValue());
            erster = false;
        }
        return sb.append('}').toString();
    }

    private static void schreibe(String zeile) {
        try {
            out.write(zeile);
            out.newLine();
            out.flush();
        } catch (IOException | RuntimeException e) {
            schliessen();
        }
    }

    static String text(String s) {
        if (s == null) {
            return "null";
        }
        StringBuilder sb = new StringBuilder("\"");
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                default -> {
                    if (c < 0x20) {
                        sb.append(String.format("\\u%04x", (int) c));
                    } else {
                        sb.append(c);
                    }
                }
            }
        }
        return sb.append('"').toString();
    }
}
