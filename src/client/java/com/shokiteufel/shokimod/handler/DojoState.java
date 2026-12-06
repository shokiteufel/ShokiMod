package com.shokiteufel.shokimod.handler;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Dojo auf der Crimson Isle (Master Tao): steht man in der Arena, und welcher Test laeuft? Alle Helfer des Reiters "Dojo" fragen hier.
 *
 * Das Wissen kommt nur aus dem Chat (Idee und Zeilen von Skyblocker, DojoManager): Master Taos Startzeile oeffnet die Arena, die Zeile "Test of ... OBJECTIVES"
 * nennt den Test, "CHALLENGE COMPLETED" oder "CHALLENGE FAILED" beendet ihn. Ein Weltwechsel setzt alles zurueck. Weder Tab-Liste noch Ortserkennung werden
 * gebraucht - die Dojo-Helfer machen die Mod nicht teurer.
 *
 * Die Auswertung der Zeilen ist rein (ohne Spiel pruefbar); nur das Protokoll schreibt.
 */
public final class DojoState {

    /** Die sieben Tests von Master Tao; NONE = keiner (oder einer, den die Mod nicht kennt) */
    public enum Challenge {
        NONE, FORCE, STAMINA, MASTERY, DISCIPLINE, SWIFTNESS, CONTROL, TENACITY;

        /** Der Test zu dem Wort in "Test of Force OBJECTIVES"; NONE, wenn es keiner der sieben ist */
        static Challenge named(String word) {
            if (word == null) return NONE;
            String key = word.trim().toUpperCase(Locale.ROOT);
            for (Challenge c : values()) {
                if (c != NONE && c.name().equals(key)) return c;
            }
            return NONE;
        }
    }

    /** Die Zeile, mit der Master Tao den Spieler in die Arena bringt (ohne Farbcodes) */
    static final String START_LINE = "[NPC] Master Tao: Ahhh, here we go! Let's get you into the Arena.";
    private static final Pattern TEST_OF = Pattern.compile("^\\s*Test of (\\w+) OBJECTIVES\\s*$");
    private static final Pattern FINISHED = Pattern.compile("^\\s*CHALLENGE (?:COMPLETED|FAILED)\\s*$");

    private static boolean inArena = false;
    private static Challenge challenge = Challenge.NONE;
    /** Zaehlt hoch, wenn sich Arena oder Test aendern: Wer sich Nummern von Wesen merkt (Force), leert seine Liste, sobald die Zahl eine andere ist */
    private static int generation = 0;

    private DojoState() {
    }

    /** Die Zahl, die bei jedem Beginn und Ende von Arena und Test eine andere wird */
    public static int generation() {
        return generation;
    }

    /** Steht man in der Arena (Startzeile gesehen, Ende noch nicht)? */
    public static boolean inArena() {
        return inArena;
    }

    /** Der laufende Test; NONE, solange keiner genannt wurde oder man nicht in der Arena steht */
    public static Challenge challenge() {
        return challenge;
    }

    /** Alles vergessen: beim Weltwechsel und wenn kein Dojo-Helfer mehr an ist */
    public static void reset() {
        // Ohne Aenderung bleibt die Zahl (reset laeuft bei jeder Chatzeile, solange kein Helfer an ist)
        if (inArena || challenge != Challenge.NONE) generation++;
        inArena = false;
        challenge = Challenge.NONE;
    }

    // ------------------------------------------------------------------ Zeilen lesen (rein)

    /** Ist das Master Taos Zeile, die die Arena oeffnet? */
    static boolean isStart(String line) {
        return line != null && START_LINE.equals(line.trim());
    }

    /** Der Test, den eine Zeile "Test of ... OBJECTIVES" nennt; null, wenn die Zeile keine solche ist, NONE bei einem unbekannten Wort */
    static Challenge challengeIn(String line) {
        if (line == null) return null;
        Matcher m = TEST_OF.matcher(line);
        return m.matches() ? Challenge.named(m.group(1)) : null;
    }

    /** Beendet diese Zeile den Test ("CHALLENGE COMPLETED" oder "CHALLENGE FAILED")? */
    static boolean isFinished(String line) {
        return line != null && FINISHED.matcher(line).matches();
    }

    /**
     * Eine Chatzeile (ohne Farbcodes) lesen. Wie bei Skyblocker: den Test nennt nur eine Zeile nach der Startzeile, und er gilt, bis er endet - eine zweite
     * "Test of"-Zeile mitten im Test aendert nichts.
     */
    public static void onChatMessage(String line) {
        if (line == null) return;
        if (isStart(line)) {
            inArena = true;
            challenge = Challenge.NONE;
            generation++;
            com.shokiteufel.shokimod.ShokiMod.LOGGER.info("[Dojo] arena entered");
            return;
        }
        if (!inArena) return;
        if (isFinished(line)) {
            com.shokiteufel.shokimod.ShokiMod.LOGGER.info("[Dojo] challenge over ({})", challenge);
            reset();
            return;
        }
        if (challenge != Challenge.NONE) return;
        Challenge found = challengeIn(line);
        if (found != null && found != Challenge.NONE) {
            challenge = found;
            generation++;
            com.shokiteufel.shokimod.ShokiMod.LOGGER.info("[Dojo] Test of {} started", found);
        }
    }
}
