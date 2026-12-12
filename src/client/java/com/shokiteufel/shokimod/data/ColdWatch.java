package com.shokiteufel.shokimod.data;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The cold from the sidebar - and the question of whether to warn now.
 *
 * In the cold areas (Glacite Tunnels, Mineshaft) Hypixel writes a line into the sidebar:
 * "Cold: -45" with a snowflake after it, the value with a minus sign. At 100 you freeze to death. The line is
 * only there where cold applies, and disappears as soon as it has worn off (campfire, death, change of area).
 *
 * Only the calculation is here, without the game behind it - so it can be tested without the game. The warning comes once,
 * when the value reaches the threshold; only when it has dropped below it again or the line is briefly missing
 * can it come once more. If the value is already too high on the first reading (switch just turned on, world
 * entered), the warning comes immediately: unlike with the boss spawn, this is not a starting situation but danger.
 */
public final class ColdWatch {

    /**
     * "Cold: -45" with or without a snowflake after it. The character is not required: SkyHanni notes that
     * Hypixel still uses the old one in this place - and whatever Hypixel changes here one day should not
     * silence the warning. The minus sign may also be the real one (U+2212).
     */
    private static final Pattern LINE = Pattern.compile("^Cold:\\s*[-\\u2212]?(?<cold>\\d+)");

    /** This many readings without the line until it counts as worn off - one second at four readings per second */
    static final int ABSENT_READS = 4;

    private boolean armed = true;
    private int absent = 0;

    /**
     * The cold from the lines of the sidebar (without colour codes), or -1 if there is no line.
     * The value is the magnitude, without a sign.
     */
    public static int read(List<String> plainLines) {
        if (plainLines == null) return -1;
        for (String line : plainLines) {
            if (line == null) continue;
            Matcher m = LINE.matcher(line.trim());
            if (!m.find()) continue;
            try {
                return Integer.parseInt(m.group("cold"));
            } catch (NumberFormatException e) {
                return -1;
            }
        }
        return -1;
    }

    /**
     * Feed in one reading.
     *
     * @param cold      the value read, or -1 if the line is missing
     * @param threshold the warning comes from this value on (the value itself already counts)
     * @return true exactly when a warning should be given now
     */
    public boolean feed(int cold, int threshold) {
        if (cold < 0) {
            // The sidebar rebuilds itself line by line - a short gap is not yet an end
            if (++absent >= ABSENT_READS) armed = true;
            return false;
        }
        absent = 0;
        if (cold < threshold) {
            armed = true;
            return false;
        }
        if (!armed) return false;
        armed = false;
        return true;
    }

    /** A new world or a switched-off toggle forgets that a warning has already been given */
    public void reset() {
        armed = true;
        absent = 0;
    }
}
