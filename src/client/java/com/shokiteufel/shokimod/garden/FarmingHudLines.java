package com.shokiteufel.shokimod.garden;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Die Zeilen des Farming HUD (Garden > Farming HUD): Yaw, Pitch, BPS, die gezaehlten Bloecke und das Tempo - je nach Wahl einzeln.
 *
 * <p>Rein: Was gezeigt werden soll ({@link Show}) und die Werte ({@link Values}) kommen als Parameter; hier steht nur, wie eine Zeile aussieht und in welcher Reihenfolge sie stehen.
 * Die Reihenfolge ist die von SkyHanni und Skyblocker: erst die Winkel, dann das, was man schafft.
 */
public final class FarmingHudLines {

    /** Eine Zeile: die Beschriftung und der Wert */
    public record Line(String label, String value) {
    }

    /** Welche Zeilen an sind, und mit wie vielen Nachkommastellen die Winkel stehen */
    public record Show(boolean yaw, boolean pitch, boolean bps, boolean blocks, boolean speed, int decimals) {
    }

    /** Die Werte, jetzt: Winkel in Grad (der Yaw schon im Bereich -180 bis 180), BPS, die Bloecke seit dem Betreten des Gartens und das Tempo in Bloecken je Sekunde */
    public record Values(float yaw, float pitch, double bps, long blocks, double speed) {
    }

    private FarmingHudLines() {
    }

    /** Rein: Die Zeilen in der Reihenfolge Yaw, Pitch, BPS, Blocks, Speed - nur die, die an sind */
    public static List<Line> lines(Show show, Values v) {
        List<Line> out = new ArrayList<>(5);
        if (show.yaw()) out.add(new Line("Yaw", FarmingAngles.format(v.yaw(), show.decimals())));
        if (show.pitch()) out.add(new Line("Pitch", FarmingAngles.format(v.pitch(), show.decimals())));
        if (show.bps()) out.add(new Line("BPS", oneDecimal(v.bps())));
        if (show.blocks()) out.add(new Line("Blocks", String.format(Locale.US, "%,d", Math.max(0L, v.blocks()))));
        if (show.speed()) out.add(new Line("Speed", oneDecimal(v.speed())));
        return out;
    }

    /** Rein: Eine Zahl mit einer Nachkommastelle, nie negativ und nie "-0.0" */
    static String oneDecimal(double value) {
        double safe = Double.isNaN(value) || value < 0 ? 0.0 : value;
        return String.format(Locale.US, "%.1f", safe);
    }
}
