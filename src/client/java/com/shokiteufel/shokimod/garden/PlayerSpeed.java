package com.shokiteufel.shokimod.garden;

/**
 * Wie schnell sich der Spieler bewegt, in Bloecken je Sekunde - die Zeile "Speed" des Farming HUD (Garden > Farming HUD).
 *
 * <p>Vorbild ist SkyHannis {@code MovementSpeedDisplay} ("Movement Speed", Weg seit dem letzten Tick mal 20). Hier wird ueber die letzten zehn Ticks (eine halbe Sekunde) gerechnet statt ueber
 * einen einzelnen: Ein Tick allein springt mit jedem Ruckeln. Gezaehlt wird nur der Weg auf dem Boden (Ost-West und Nord-Sued), nicht der Fall: Wer faellt, rennt nicht schneller. Ein Sprung
 * von mehr als zehn Bloecken in einem Tick ist ein Teleport (Warp, Plot-Wechsel) und leert die Messung, damit er nicht als Tempo zaehlt.
 *
 * <p>Rein: Die Messpunkte kommen als Parameter (einer je Tick), nichts liest das Spiel.
 */
public final class PlayerSpeed {

    /** Zehn Ticks sind eine halbe Sekunde: zehn Abstaende, elf Messpunkte */
    static final int TICKS = 10;
    /** Mehr als so viele Bloecke in einem Tick ist kein Laufen mehr, sondern ein Sprung */
    static final double TELEPORT_BLOCKS = 10.0;

    private final double[] xs = new double[TICKS + 1];
    private final double[] zs = new double[TICKS + 1];
    private int head = 0;
    private int size = 0;

    /** Der Messpunkt dieses Ticks */
    public void sample(double x, double z) {
        if (size > 0) {
            int last = (head + size - 1) % xs.length;
            if (Math.hypot(x - xs[last], z - zs[last]) > TELEPORT_BLOCKS) clear();
        }
        if (size == xs.length) {
            head = (head + 1) % xs.length;
            size--;
        }
        int at = (head + size) % xs.length;
        xs[at] = x;
        zs[at] = z;
        size++;
    }

    /** Bloecke je Sekunde ueber die gemessene Zeit; 0 bei weniger als zwei Messpunkten */
    public double blocksPerSecond() {
        if (size < 2) return 0.0;
        int first = head;
        int last = (head + size - 1) % xs.length;
        double distance = Math.hypot(xs[last] - xs[first], zs[last] - zs[first]);
        return distance / (size - 1) * 20.0;
    }

    public void clear() {
        head = 0;
        size = 0;
    }
}
