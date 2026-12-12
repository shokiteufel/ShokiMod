package com.shokiteufel.shokimod.scanner;

import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.util.AlertVolume;
import com.shokiteufel.shokimod.util.CustomSoundPlayer;
import com.shokiteufel.shokimod.util.ScoreboardUtils;
import net.minecraft.client.Minecraft;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;

/**
 * The remembered state of the running Contest.
 *
 * The tab list shows the Contest only where it takes place - elsewhere it disappears
 * and the numbers with it. So the last seen state is remembered, namely
 * in the config: this way it also survives a restart in the middle of a Contest.
 *
 * It is reset at the change of day, because then the Contest starts over.
 */
public final class ContestState {

    /** This long before the end a warning is given */
    private static final long WARN_SECONDS = 60;
    /** The half-minute break between two Contests */
    private static final long PAUSE_SECONDS = 30;
    /** A SkyBlock day in real milliseconds */
    private static final long DAY_MILLIS = 20 * 60 * 1000L;
    /**
     * From this deviation on the end time is adjusted.
     *
     * The SkyBlock clock jumps in steps of 8.3 seconds, one's own calculation deviates
     * from it by up to a second. Whoever adjusts on every deviation makes the
     * display lock onto the coarse source - visible as a jump by one or two seconds.
     * So it is only adjusted if the deviation is larger than the noise.
     */
    private static final long RESYNC_TOLERANCE_MILLIS = 2500L;

    /**
     * The last seen source value.
     *
     * Between its jumps the source stands still: if it says "20 seconds left",
     * it says so for eight seconds. Whoever continuously calculates an end time from that
     * gets one that drifts along. So the comparison is only made at the moment of the
     * jump - then, and only then, does the source carry new information.
     */
    private static long lastSourceSeconds = Long.MIN_VALUE;

    private ContestState() {
    }

    private static ModConfig.SafariCategory cfg() {
        return ModConfig.INSTANCE.safari;
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(client -> tick());
    }

    // ---- remembered state ----

    /** The bracket reached. Empty as long as one is in none */
    public static String bracket() {
        return cfg().contestBracket == null ? "" : cfg().contestBracket;
    }

    /** One's own amount. Never negative and never unknown - without knowledge it is 0 here */
    public static int amount() {
        return Math.max(0, cfg().contestAmount);
    }

    public static String next() {
        return cfg().contestNext == null ? "" : cfg().contestNext;
    }

    /**
     * Remaining seconds until the next change.
     *
     * It is calculated against a fixed end time, not against an adjusted
     * remaining value. As a result the number falls evenly, regardless of the
     * steps in which the source jumps.
     */
    public static long secondsRemaining() {
        if (cfg().contestEndsAt <= 0) return -1;

        long now = System.currentTimeMillis();
        long left = (cfg().contestEndsAt - now) / 1000L;
        if (!cfg().contestRunning) return Math.max(0, left);
        if (left > 0) return left;

        // The Contest has just ended, now comes the half-minute break
        return Math.max(0, (cfg().contestEndsAt + PAUSE_SECONDS * 1000L - now) / 1000L);
    }

    /** Is one running right now, or is it the break in between? */
    public static boolean running() {
        return cfg().contestEndsAt > 0 && cfg().contestRunning
                && cfg().contestEndsAt > System.currentTimeMillis();
    }

    /** Remaining time as "m:ss" */
    public static String remaining() {
        long seconds = Math.max(0, secondsRemaining());
        return String.format("%d:%02d", seconds / 60, seconds % 60);
    }

    /** What the sources are currently saying, without smoothing. -1 if none yields anything */
    private static long sourceSeconds() {
        long stated = ContestTimer.statedSeconds();
        if (stated >= 0) return stated;

        long toDayEnd = SkyblockClock.secondsToDayEnd();
        // The Contest ends half a minute before the change of day
        return toDayEnd < 0 ? -1 : Math.max(0, toDayEnd - PAUSE_SECONDS);
    }

    /** How much is missing to the next bracket, from the threshold minus the amount */
    public static int needed() {
        int threshold = nextThreshold();
        return threshold <= 0 ? 0 : Math.max(0, threshold - amount());
    }

    /**
     * The learned threshold of the next bracket.
     *
     * Hypixel does not state it directly, but the tab list reveals it: if it says
     * "COMMON with 205" and "Uncommon requires +45", Uncommon is at 250. Once
     * seen, it applies for the whole Contest - even if the tab list is gone.
     */
    public static int nextThreshold() {
        return Math.max(0, cfg().contestNextThreshold);
    }

    // ---- Updating ----

    private static void tick() {
        // Neither box nor warning sound: then neither a clock nor a sidebar
        // is needed. The remembered state stays where it is and expires on its own
        if (!FeatureGate.contest()) return;

        SkyblockClock.tick();
        // The sidebar shows the remaining time; the tab list does not
        TabContest.processSidebar(ScoreboardUtils.getSidebarLines(Minecraft.getInstance()));
        observe();

        // The change of day depends on the SkyBlock date, not on the clock of the Minecraft world:
        // the two do not run in sync
        String date = SkyblockClock.date();
        if (date.isEmpty()) return;

        // If the remembered date is no longer correct, a day has passed - no matter whether we
        // watched it or Minecraft was closed.
        //
        // The date comparison alone is not enough, though: the names repeat every
        // 372 SkyBlock days, that is every 5.2 real days. If Minecraft were closed that long,
        // "Winter 7th" would match again and the old state would survive. That is why a
        // state older than one SkyBlock day counts as expired anyway.
        boolean stale = cfg().contestEndsAt > 0
                && System.currentTimeMillis() - cfg().contestEndsAt > DAY_MILLIS;

        if (stale || !date.equals(cfg().contestDate)) {
            startNewDay(date);
            return;
        }

        anchorTime();

        warnIfDue(date);
    }

    /** A new day means a new Contest: yesterday's numbers no longer apply */
    private static void startNewDay(String date) {
        cfg().contestDate = date;
        cfg().contestAmount = 0;
        cfg().contestBracket = "";
        cfg().contestNext = "";
        cfg().contestNextThreshold = 0;
        cfg().contestWarnedDate = "";
        cfg().contestEndsAt = 0L;
        cfg().contestRunning = true;
        lastSourceSeconds = Long.MIN_VALUE;
        ModConfig.INSTANCE.saveNow();
    }

    /**
     * Adjusts the end time if the source clearly says something different.
     *
     * Small deviations are ignored - they are the noise of the coarsely
     * jumping source and would make the display jitter.
     */
    private static void anchorTime() {
        long stated = ContestTimer.statedSeconds();
        boolean isRunning;
        long seconds;

        if (stated >= 0) {
            // If the Contest is in the sidebar, it is also running
            seconds = stated;
            isRunning = true;
        } else {
            long toDayEnd = SkyblockClock.secondsToDayEnd();
            if (toDayEnd < 0) return;

            // The Contest ends half a minute before the change of day. Below that the
            // break is running, and then the clock counts to the end of the day by itself
            isRunning = toDayEnd > PAUSE_SECONDS;
            seconds = isRunning ? toDayEnd - PAUSE_SECONDS : toDayEnd;
        }

        // Only if the source says something new is its value meaningful at all
        if (seconds == lastSourceSeconds && isRunning == cfg().contestRunning) return;
        lastSourceSeconds = seconds;

        long candidate = System.currentTimeMillis() + seconds * 1000L;
        boolean phaseChanged = isRunning != cfg().contestRunning;
        boolean drifted = Math.abs(candidate - cfg().contestEndsAt) > RESYNC_TOLERANCE_MILLIS;
        if (!phaseChanged && !drifted) return;

        cfg().contestEndsAt = candidate;
        cfg().contestRunning = isRunning;
    }

    /**
     * The sound one minute before the end.
     *
     * Once per Contest: the date on which the warning was given is noted - otherwise
     * the sound would come in every tick of the last minute.
     */
    private static void warnIfDue(String date) {
        if (!cfg().contestWarning) return;
        if (date.equals(cfg().contestWarnedDate)) return;
        if (!running()) return;

        long left = secondsRemaining();
        if (left <= 0 || left > WARN_SECONDS) return;

        cfg().contestWarnedDate = date;
        ModConfig.INSTANCE.saveNow();

        String file = cfg().contestWarningSound;
        if (file != null && !file.isBlank()) {
            CustomSoundPlayer.play(file, AlertVolume.factor(), ContestState.class);
        }
    }

    /**
     * Takes over what the tab list currently yields. What is missing stays as it is.
     *
     * The points are only in the list in the Canyon. Outside of it this method does not
     * take effect, so the remembered state stays unchanged - it is only supposed to
     * rise where one is actually collecting.
     */
    public static void observe() {
        if (!TabContest.isActive()) return;

        boolean changed = false;
        int seen = parse(TabContest.amount());
        if (seen >= 0 && seen != cfg().contestAmount) {
            cfg().contestAmount = seen;
            changed = true;
        }

        if (!TabContest.bracket().isEmpty() && !TabContest.bracket().equals(bracket())) {
            cfg().contestBracket = TabContest.bracket();
            changed = true;
        }

        if (!TabContest.next().isEmpty()) {
            int needed = parse(TabContest.needed());
            // The threshold is fixed, the distance to it is not - so remember the threshold
            int threshold = seen >= 0 && needed >= 0 ? seen + needed : -1;
            if (!TabContest.next().equals(next()) || (threshold >= 0 && threshold != nextThreshold())) {
                cfg().contestNext = TabContest.next();
                if (threshold >= 0) cfg().contestNextThreshold = threshold;
                changed = true;
            }
        }

        if (changed) ModConfig.INSTANCE.saveNow();
    }

    /** Hypixel writes thousands with separators */
    private static int parse(String text) {
        if (text == null || text.isBlank()) return -1;
        try {
            return Integer.parseInt(text.replace(",", "").replace(".", "").trim());
        } catch (NumberFormatException e) {
            return -1;
        }
    }
}
