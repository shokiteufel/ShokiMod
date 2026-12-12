package com.shokiteufel.shokimod.garden;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The lines of the Farming HUD (Garden > Farming HUD): yaw, pitch, BPS, the counted blocks and the speed - each individually as chosen.
 *
 * <p>Pure: what is to be shown ({@link Show}) and the values ({@link Values}) come in as parameters; here there is only what a line looks like and in which order they stand.
 * The order is that of SkyHanni and Skyblocker: first the angles, then what one achieves.
 */
public final class FarmingHudLines {

    /** A line: the label and the value */
    public record Line(String label, String value) {
    }

    /** Which lines are on, and with how many decimal places the angles are shown */
    public record Show(boolean yaw, boolean pitch, boolean bps, boolean blocks, boolean speed, int decimals) {
    }

    /** The values, now: angles in degrees (the yaw already in the range -180 to 180), BPS, the blocks since entering the garden and the speed in blocks per second */
    public record Values(float yaw, float pitch, double bps, long blocks, double speed) {
    }

    private FarmingHudLines() {
    }

    /** Pure: the lines in the order Yaw, Pitch, BPS, Blocks, Speed - only those that are on */
    public static List<Line> lines(Show show, Values v) {
        List<Line> out = new ArrayList<>(5);
        if (show.yaw()) out.add(new Line("Yaw", FarmingAngles.format(v.yaw(), show.decimals())));
        if (show.pitch()) out.add(new Line("Pitch", FarmingAngles.format(v.pitch(), show.decimals())));
        if (show.bps()) out.add(new Line("BPS", oneDecimal(v.bps())));
        if (show.blocks()) out.add(new Line("Blocks", String.format(Locale.US, "%,d", Math.max(0L, v.blocks()))));
        if (show.speed()) out.add(new Line("Speed", oneDecimal(v.speed())));
        return out;
    }

    /** Pure: a number with one decimal place, never negative and never "-0.0" */
    static String oneDecimal(double value) {
        double safe = Double.isNaN(value) || value < 0 ? 0.0 : value;
        return String.format(Locale.US, "%.1f", safe);
    }
}
