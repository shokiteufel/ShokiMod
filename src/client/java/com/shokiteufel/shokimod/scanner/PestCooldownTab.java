package com.shokiteufel.shokimod.scanner;

import com.shokiteufel.shokimod.handler.PestTimer;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Der Pest-Cooldown im Garden, abgelesen aus dem Widget "Pests" der Tab-Liste (seit 2.9.8).
 *
 * <p>Hypixel schreibt dort, sobald das Widget an ist (/widget), unter der Ueberschrift "Pests:" Zeilen wie
 *
 * <pre>
 * Pests: (3)
 *  Alive: 3
 *  Infested Plots: 4, 5
 *  Cooldown: 1m 58s
 * </pre>
 *
 * "Cooldown:" ist die Zeit, die noch bleibt, bis wieder Pests entstehen duerfen - oder "READY", oder "MAX PESTS", wenn schon acht leben ("Alive: 8"). Die Muster sind die von
 * SkyHanni ({@code PestSpawnTimer}, REGEX-TEST-Zeilen: " Cooldown: READY", " Cooldown: 1m 58s", " Cooldown: 1m", " Cooldown: 58s", " Cooldown: MAX PESTS", " Alive: 8").
 * Gesucht wird nach dem Wortlaut hinter der Ueberschrift, nicht nach der Stelle in der Liste - Hypixel schiebt seine Widgets gern um eine Spalte.
 *
 * <p>Gelesen wird nur, was rein ist: {@link #read} und {@link #parseCooldown} kennen das Spiel nicht. Das Ergebnis geht an {@link PestTimer}.
 */
public final class PestCooldownTab {

    /** So viele Pests leben hoechstens zugleich: dann entsteht keiner mehr */
    public static final int MAX_PESTS_ALIVE = 8;
    /** So viele Zeilen hinter der Ueberschrift gehoeren noch zum Widget */
    private static final int WIDGET_LINES = 6;

    private static final Pattern HEADER = Pattern.compile("^Pests:", Pattern.CASE_INSENSITIVE);
    private static final Pattern ALIVE = Pattern.compile("^Alive:\\s*(\\d+)", Pattern.CASE_INSENSITIVE);
    private static final Pattern COOLDOWN = Pattern.compile("^Cooldown:\\s*(.*)$", Pattern.CASE_INSENSITIVE);
    private static final Pattern TIME = Pattern.compile("^(?:(\\d{1,2})m)?\\s*(?:(\\d{1,2})s)?\\b");

    /** Was die Zeile sagt: noch so viele Sekunden, bereit, oder zu viele Pests am Leben */
    public enum Kind {
        SECONDS, READY, MAX_PESTS
    }

    /** Eine Ablesung; {@code seconds} gilt nur bei {@link Kind#SECONDS} */
    public record Reading(Kind kind, int seconds) {
    }

    private PestCooldownTab() {
    }

    /** Rein: Die Ablesung aus einer Zeile "Cooldown: ...", oder null, wenn die Zeile keine ist oder nichts Lesbares sagt */
    static Reading parseCooldown(String line) {
        if (line == null) return null;
        Matcher m = COOLDOWN.matcher(line.trim());
        if (!m.find()) return null;
        String rest = m.group(1).trim();
        if (rest.toUpperCase(java.util.Locale.ROOT).startsWith("READY")) return new Reading(Kind.READY, 0);
        if (rest.toUpperCase(java.util.Locale.ROOT).startsWith("MAX PESTS")) return new Reading(Kind.MAX_PESTS, 0);
        Matcher t = TIME.matcher(rest);
        if (!t.find() || (t.group(1) == null && t.group(2) == null)) return null;
        int minutes = t.group(1) == null ? 0 : Integer.parseInt(t.group(1));
        int seconds = t.group(2) == null ? 0 : Integer.parseInt(t.group(2));
        return new Reading(Kind.SECONDS, minutes * 60 + seconds);
    }

    /** Rein: Die Zahl hinter "Alive:", oder -1 */
    static int aliveOf(String line) {
        if (line == null) return -1;
        Matcher m = ALIVE.matcher(line.trim());
        if (!m.find()) return -1;
        try {
            return Integer.parseInt(m.group(1));
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    /**
     * Rein: Die Ablesung aus den Zeilen der Tab-Liste, oder null, wenn das Widget nicht darin steht oder keine lesbare Zeile hat. Leben schon acht Pests ("Alive: 8"), gilt das, auch
     * wenn eine Zeile "Cooldown:" dabei steht (Hypixel schickt das Widget manchmal nur zum Teil - SkyHanni prueft dasselbe zuerst).
     */
    static Reading read(List<String> lines) {
        for (int i = 0; i < lines.size(); i++) {
            String header = TabText.tidy(lines.get(i));
            if (!HEADER.matcher(header).find()) continue;
            int alive = -1;
            Reading cooldown = null;
            for (int j = i + 1; j < lines.size() && j <= i + WIDGET_LINES; j++) {
                String line = TabText.tidy(lines.get(j));
                if (line.isEmpty()) continue;
                int count = aliveOf(line);
                if (count >= 0) alive = count;
                Reading reading = parseCooldown(line);
                if (reading != null) cooldown = reading;
            }
            if (alive >= MAX_PESTS_ALIVE) return new Reading(Kind.MAX_PESTS, 0);
            return cooldown;
        }
        return null;
    }

    /** Vom Abtaster der Tab-Liste gerufen: liest das Widget und gibt die Ablesung an den Timer */
    public static void processTabList(List<String> lines) {
        Reading reading = read(lines);
        if (reading != null) PestTimer.onReading(reading, System.currentTimeMillis());
    }
}
