package com.shokiteufel.shokimod.garden;

/**
 * Wie viele Blöcke je Sekunde gerade fallen (BPS, "blocks per second") - die Zahl des Farming HUD (Garden > Farming HUD).
 *
 * <p>Vorbild sind SkyHanni ({@code GardenCropSpeed}: die Schläge je Sekunde, gemittelt, höchstens 20) und Skyblocker ({@code FarmingHud}: die Zeitpunkte der letzten fünf Sekunden). Hier
 * wird wie bei Skyblocker ein gleitendes Fenster geführt, aber ohne dessen Schwäche: Skyblocker teilt durch den Abstand zwischen dem ersten und dem letzten Schlag, die Zahl bliebe nach dem
 * Aufhören bis zum Ende des Fensters stehen und spränge dann auf 0. Hier läuft die Zahl nach dem Aufhören gleichmäßig zurück.
 *
 * <p><b>Rechnung:</b> die Schläge im Fenster, geteilt durch die Zeit seit dem ersten Schlag der laufenden Runde - mindestens eine Sekunde (sonst zeigte der erste Schlag 1000 BPS), höchstens das
 * ganze Fenster. Eine Runde beginnt mit dem Schlag, vor dem das Fenster leer war. Das Spiel schlägt je Tick höchstens einen Block, darum gilt oben die Grenze 20 (wie bei SkyHanni).
 *
 * <p>Rein: Die Zeit kommt als Parameter (Millisekunden), nichts liest die Uhr.
 */
public final class BlockRate {

    /** Mehr als ein Block je Tick gibt es nicht: ein Doppelklick-Ausreißer soll die Anzeige nicht über 20 treiben */
    public static final double MAX = 20.0;
    /** Kürzer als diese Zeit wird nie geteilt: der erste Schlag zählt nicht als 1000 BPS */
    static final long MIN_SPAN_MILLIS = 1000L;
    public static final long DEFAULT_WINDOW_MILLIS = 5000L;

    private long[] times = new long[64];
    private int head = 0;
    private int size = 0;
    private long runStart = 0L;
    private long window = DEFAULT_WINDOW_MILLIS;

    /** Das Fenster in Millisekunden (mindestens eine Sekunde); gilt gleich für alle folgenden Aufrufe */
    public void window(long millis) {
        window = Math.max(MIN_SPAN_MILLIS, millis);
    }

    public long window() {
        return window;
    }

    /** Ein Block ist gefallen. Lag der letzte Schlag ein ganzes Fenster zurück (oder gab es keinen), beginnt eine neue Runde. */
    public void record(long now) {
        prune(now);
        if (size == 0) runStart = now;
        if (size == times.length) grow();
        times[(head + size) % times.length] = now;
        size++;
    }

    /** Die Schläge je Sekunde jetzt; 0, solange nichts im Fenster liegt */
    public double perSecond(long now) {
        prune(now);
        if (size == 0) return 0.0;
        long span = Math.min(window, Math.max(MIN_SPAN_MILLIS, now - runStart));
        return Math.min(MAX, size * 1000.0 / span);
    }

    /** Wie viele Schläge im Fenster liegen */
    public int count(long now) {
        prune(now);
        return size;
    }

    /** Alles vergessen (Garten verlassen, Werkzeug gewechselt) */
    public void clear() {
        head = 0;
        size = 0;
        runStart = 0L;
    }

    private void prune(long now) {
        while (size > 0 && times[head] <= now - window) {
            head = (head + 1) % times.length;
            size--;
        }
    }

    private void grow() {
        long[] bigger = new long[times.length * 2];
        for (int i = 0; i < size; i++) bigger[i] = times[(head + i) % times.length];
        times = bigger;
        head = 0;
    }
}
