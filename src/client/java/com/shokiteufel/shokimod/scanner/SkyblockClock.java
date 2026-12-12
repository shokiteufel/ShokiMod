package com.shokiteufel.shokimod.scanner;

import com.shokiteufel.shokimod.util.ScoreboardUtils;
import net.minecraft.client.Minecraft;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Date and time of SkyBlock, from the sidebar.
 *
 * This is Hypixel's own time, not that of the Minecraft world - the two do not run
 * in sync, measured they were minutes apart. The sidebar carries
 * both everywhere, even in the Hub, and is therefore the source one can rely
 * on.
 *
 * A SkyBlock day lasts 20 real minutes. So from the time of day one can
 * work out how long it still goes.
 */
public final class SkyblockClock {

    private static final Pattern DATE = Pattern.compile("(?<season>Early |Late )?(?<month>[A-Za-z]+) (?<day>\\d{1,2})(st|nd|rd|th)");
    private static final Pattern TIME = Pattern.compile("(?<hour>\\d{1,2}):(?<minute>\\d{2})\\s*(?<half>am|pm)", Pattern.CASE_INSENSITIVE);

    private static final int MINUTES_PER_DAY = 24 * 60;
    /** 20 real minutes per SkyBlock day */
    private static final double REAL_SECONDS_PER_DAY = 20 * 60;

    private static String date = "";
    private static int minuteOfDay = -1;

    private SkyblockClock() {
    }

    /** The date as text, for example "Winter 7th". If it changes, a day has passed */
    public static String date() {
        return date;
    }

    /** Minutes since midnight, or -1 if the sidebar currently yields nothing */
    public static int minuteOfDay() {
        return minuteOfDay;
    }

    public static boolean known() {
        return minuteOfDay >= 0;
    }

    /** Real seconds until the day changes */
    public static long secondsToDayEnd() {
        if (minuteOfDay < 0) return -1;
        double left = (MINUTES_PER_DAY - minuteOfDay) * (REAL_SECONDS_PER_DAY / MINUTES_PER_DAY);
        return Math.round(left);
    }

    public static void tick() {
        List<String> lines = ScoreboardUtils.getSidebarLines(Minecraft.getInstance());

        String foundDate = "";
        int foundMinute = -1;
        for (String raw : lines) {
            String line = ScoreboardUtils.stripColor(raw).trim();
            if (line.isEmpty()) continue;

            if (foundDate.isEmpty()) {
                Matcher matcher = DATE.matcher(line);
                if (matcher.find()) foundDate = matcher.group().trim();
            }
            if (foundMinute < 0) {
                Matcher matcher = TIME.matcher(line);
                if (matcher.find()) foundMinute = toMinuteOfDay(matcher);
            }
        }

        if (!foundDate.isEmpty()) date = foundDate;
        minuteOfDay = foundMinute;
    }

    /** 12-hour notation in minutes since midnight */
    private static int toMinuteOfDay(Matcher matcher) {
        int hour = Integer.parseInt(matcher.group("hour")) % 12;
        int minute = Integer.parseInt(matcher.group("minute"));
        if (matcher.group("half").equalsIgnoreCase("pm")) hour += 12;
        return hour * 60 + minute;
    }
}
