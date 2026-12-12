package com.shokiteufel.shokimod.scanner;

import net.minecraft.client.Minecraft;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The time sources for the Contest.
 *
 * There are two. Hypixel writes the remaining time into the sidebar - that is the
 * exact one. If it is missing, what remains is the calculation from the day cycle: 19:30 running time plus
 * 30 seconds of break are 20 minutes, that is exactly one SkyBlock day. Measured, however, it is
 * off, because the Contest apparently does not start precisely at the change of day.
 * It is therefore only good as a stopgap before one has heard something for the first time.
 */
public final class ContestTimer {

    /** A day in ticks. At 20 ticks per second that is 20 minutes */
    private static final long DAY_TICKS = 24_000L;
    /** 19 minutes 30 seconds */
    private static final long RUN_TICKS = 23_400L;
    private static final long TICKS_PER_SECOND = 20L;

    /** Hypixel writes the time as "0m35s", occasionally with hours */
    private static final Pattern STATED = Pattern.compile("(\\d+)([hms])");

    private ContestTimer() {
    }

    /** Ticks since the start of the day, or -1 if there is no world */
    private static long timeOfDay() {
        Minecraft client = Minecraft.getInstance();
        if (client.level == null) return -1;
        // 26.1 moved the time of day into the WorldClock system; getDayTime no longer
        // exists. getDefaultClockTime returns the clock of the current dimension
        return Math.floorMod(client.level.getDefaultClockTime(), DAY_TICKS);
    }

    public static boolean known() {
        return timeOfDay() >= 0;
    }

    /** Consecutive day number. If it changes, a new Contest begins */
    public static long day() {
        Minecraft client = Minecraft.getInstance();
        if (client.level == null) return -1;
        return Math.floorDiv(client.level.getDefaultClockTime(), DAY_TICKS);
    }

    /** Remaining seconds from the day cycle alone - inaccurate, only as a stopgap */
    public static long cycleSecondsRemaining() {
        long time = timeOfDay();
        if (time < 0) return -1;

        long ticks = time < RUN_TICKS ? RUN_TICKS - time : DAY_TICKS - time;
        return ticks / TICKS_PER_SECOND;
    }

    /** Hypixel's value from the sidebar in seconds, or -1 if there is nothing there */
    public static long statedSeconds() {
        String stated = TabContest.time();
        if (stated.isEmpty()) return -1;

        long seconds = 0;
        boolean any = false;
        Matcher matcher = STATED.matcher(stated);
        while (matcher.find()) {
            long value = Long.parseLong(matcher.group(1));
            seconds += switch (matcher.group(2)) {
                case "h" -> value * 3600;
                case "m" -> value * 60;
                default -> value;
            };
            any = true;
        }
        return any ? seconds : -1;
    }
}
