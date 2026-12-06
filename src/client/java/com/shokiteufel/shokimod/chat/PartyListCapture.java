package com.shokiteufel.shokimod.chat;

/**
 * Das Fenster, in dem die Antwort auf den eigenen, stillen {@code /party list} ausgeblendet wird (siehe {@code PartySync}). Rein: keine Minecraft-Typen.
 *
 * <p>Herkunft der Idee: Skysoft ({@code PartyDisplay}): Die Mod fragt die Liste selbst ab, um die Namen zu kennen, und blendet die Antwort aus - sie ist nicht fuer den Spieler.
 * Hypixels Antwort steht zwischen zwei Trennlinien: "Party Members (3)", dazu "Party Leader: ...", "Party Moderators: ...", "Party Members: ..." mit Leerzeilen dazwischen - oder
 * "You are not currently in a party.". Ausgeblendet wird nur das, was dazu gehoert: Die beiden Trennlinien, die Zeilen der Liste, die Leerzeilen dazwischen und die Meldung "keine Party".
 * Anderer Chat, der dazwischen kommt, bleibt stehen. Das Fenster ist kurz ({@code windowMillis}); kommt keine Antwort, endet es von selbst, und es wird nie mehr ausgeblendet, als
 * zwei Trennlinien umschliessen.
 *
 * <p>Die Zeilen liest {@link PartyRoster} VOR dem Ausblenden (der Chat-Weg ruft die Leser zuerst); ausgeblendet wird nur, was die Mod schon gesehen hat.
 */
public final class PartyListCapture {

    private boolean active = false;
    private long expiresAtMillis = 0;
    private int separators = 0;

    /** Die Abfrage ist raus: ab jetzt wird die Antwort ausgeblendet, {@code windowMillis} lang */
    public synchronized void start(long now, long windowMillis) {
        active = true;
        expiresAtMillis = now + windowMillis;
        separators = 0;
    }

    /** Nichts mehr ausblenden */
    public synchronized void stop() {
        active = false;
        separators = 0;
    }

    /** Wartet das Fenster auf eine Antwort? Die billige Frage vor jeder Chatzeile */
    public synchronized boolean isActive() {
        return active;
    }

    /** Eine Trennlinie von Hypixel: nur Striche (oder die Balken "▬"), mindestens zehn */
    static boolean isSeparator(String line) {
        if (line.length() < 10) return false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (c != '-' && c != '▬') return false;
        }
        return true;
    }

    /**
     * Soll diese Chatzeile (Klartext) ausgeblendet werden? Nur solange das Fenster offen ist: die erste Trennlinie, dann alles, was zur Liste gehoert, bis die zweite Trennlinie kommt
     * (danach ist das Fenster zu).
     */
    public synchronized boolean hides(String plain, long now) {
        if (!active) return false;
        if (now > expiresAtMillis) {
            stop();
            return false;
        }
        String line = plain == null ? "" : plain.trim();
        if (isSeparator(line)) {
            separators++;
            if (separators >= 2) stop();
            return true;
        }
        // Vor der ersten Trennlinie ist es anderer Chat; dazwischen nur, was zur Antwort gehoert
        if (separators == 0) return false;
        return line.isEmpty() || PartyRoster.isPartyListLine(line) || PartyRoster.isNotInPartyLine(line);
    }
}
