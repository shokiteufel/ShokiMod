package com.shokiteufel.shokimod.render.hud;

import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.handler.SeaCreatureTracker;
import com.shokiteufel.shokimod.handler.SeaCreatureTracker.Count;
import com.shokiteufel.shokimod.render.hud.HudPanel.Segment;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The box of the Sea Creature Tracker, laid out like Feesh's: one line per creature
 * with its count and share of all catches, next to it the DH column with the Double Hooks
 * and their share. At the very bottom "Others" and the total, below that the Blood Shots (BS).
 * The Session view additionally shows time, SC/h and Hooks/h.
 *
 * The number is white, its share grey; the color of a name is the rarity of the
 * creature. Only what has already been caught is shown.
 *
 * At the bottom the totals are in two smaller lines side by side: "Total | DH | BS" and, in the
 * Session, "SC/h | Hooks/h". Each piece has its own color, and name and numbers belong
 * together: Total yellow, DH blue (like "Double Hook Chance"), BS light red, SC/h in the color of
 * "Sea Creature Chance".
 *
 * The heading is underlined because it can be clicked: it switches
 * between Total and Session (in your own inventory, as with the other boxes).
 */
public final class SeaTrackerHud {

    private static final int TITLE_COLOUR = HudColours.GOLD;
    private static final int LABEL_COLOUR = HudColours.WHITE;
    private static final int HEADER_COLOUR = HudColours.DOUBLE_HOOK;

    private static final int TOTAL_COLOUR = HudColours.YELLOW;
    private static final int DOUBLE_HOOK_COLOUR = HudColours.DOUBLE_HOOK;
    private static final int BLOOD_SHOT_COLOUR = HudColours.RED;
    private static final int SEA_CREATURE_COLOUR = HudColours.DARK_AQUA;
    /** The total lines are a little smaller than the table above them */
    private static final float SUMMARY_SCALE = 0.85f;

    private SeaTrackerHud() {
    }

    public static HudPanel build() {
        ModConfig.SeaTrackerCategory cfg = ModConfig.INSTANCE.fishing.tracker;
        HudPanel panel = new HudPanel();
        boolean session = SeaCreatureTracker.sessionView();
        // Line 0: a click on it switches the view (NearbyOverlay)
        panel.title(titleText(session), TITLE_COLOUR);

        Count total = SeaCreatureTracker.total();
        if (cfg.showDoubleHooks) panel.table("", "", "DH", HEADER_COLOUR, HEADER_COLOUR);

        for (SeaCreatureTracker.Row row : SeaCreatureTracker.rows()) {
            line(panel, row.name() + ":", row.colour(), row.count(), total, cfg);
        }
        Count others = SeaCreatureTracker.others();
        if (others != null && cfg.showOthers) line(panel, "Others:", LABEL_COLOUR, others, total, cfg);

        // The totals are at the bottom in one line: Total, Double Hooks and Blood Shots side by side,
        // each with its share. The total itself has none - it would always be a hundred.
        List<Segment> sums = new ArrayList<>();
        // Segment.withNumber: the text stays "Total: 5", with HUD > Bold numbers only the number becomes bold (not the name, not the share)
        sums.add(Segment.withNumber("Total: ", HudNumbers.amount(total.total), "", TOTAL_COLOUR));
        if (cfg.showDoubleHooks) {
            sums.add(Segment.withNumber("DH: ", HudNumbers.amount(total.dh), " " + percent(total.dh, events(total)),
                    DOUBLE_HOOK_COLOUR));
        }
        if (cfg.showBloodShot) {
            // Share of everything that was caught: the Blood Shots are added on top of the catches
            sums.add(Segment.withNumber("BS: ", HudNumbers.amount(total.cc),
                    " " + percent(total.cc, total.total + total.cc), BLOOD_SHOT_COLOUR));
        }
        panel.segments(SUMMARY_SCALE, sums);

        // Time and rates exist only for the session: the overall total has no clock
        if (session) {
            panel.table("Time:", clock(SeaCreatureTracker.sessionMillis()), "", LABEL_COLOUR, LABEL_COLOUR);
            panel.segments(SUMMARY_SCALE, List.of(
                    Segment.withNumber("SC/h: ", HudNumbers.amount(Math.round(SeaCreatureTracker.perHour())), "",
                            SEA_CREATURE_COLOUR),
                    Segment.withNumber("Hooks/h: ", HudNumbers.amount(Math.round(SeaCreatureTracker.hooksPerHour())), "",
                            DOUBLE_HOOK_COLOUR)));
        }
        return panel;
    }

    /** "Sea Creatures Session [Reset]" - the name of the view underlined, followed by the reset button */
    private static String titleText(boolean session) {
        return "Sea Creatures §n" + (session ? "Session" : "Total") + "§r  " + TitleButtons.RESET + pauseButton()
                + TitleButtons.stopped(session && SeaCreatureTracker.isPaused());
    }

    /**
     * Is a click in the heading on the reset button?
     *
     * @param localX distance from the left edge of the text, in the dimensions of the box
     */
    public static boolean resetAt(net.minecraft.client.gui.Font font, double localX) {
        return TitleButtons.at(font, beforeReset(), TitleButtons.RESET, localX);
    }

    private static String beforeReset() {
        return "Sea Creatures " + (SeaCreatureTracker.sessionView() ? "Session" : "Total") + TitleButtons.GAP;
    }

    /** Only the session has a clock */
    private static String pauseButton() {
        return TitleButtons.pause(SeaCreatureTracker.sessionView(), SeaCreatureTracker.pausedByHand());
    }

    /** Is a click in the heading on "[Pause]" (or "[Resume]")? */
    public static boolean pauseAt(net.minecraft.client.gui.Font font, double localX) {
        return TitleButtons.at(font, beforeReset() + TitleButtons.RESET, pauseButton(), localX);
    }

    private static void line(HudPanel panel, String name, int colour, Count count, Count total,
                             ModConfig.SeaTrackerCategory cfg) {
        String first = share(count.total, total.total);
        String second = cfg.showDoubleHooks ? share(count.dh, events(count)) : "";
        // The numbers of both cells bold, their share (after CELL_SPLIT) plain
        panel.table(name, first, second, colour, LABEL_COLOUR).boldValue();
    }

    /** How often the rod was cast: a Double Hook brings two catches at once */
    private static int events(Count count) {
        return count.total - count.dh;
    }

    private static String white(long value) {
        return "§f" + HudNumbers.amount(value);
    }

    /** "4 14,29%" - the number white, its share grey */
    private static String share(int part, int of) {
        // Number and share separate, so that in the table each is aligned in its own column
        return white(part) + HudPanel.CELL_SPLIT + "§7" + percent(part, of);
    }

    private static String percent(int part, int of) {
        if (of <= 0) return "0%";
        double value = part * 100.0 / of;
        // German style with a comma, as in the model; a whole value without decimal places
        return value == Math.rint(value)
                ? String.format(Locale.GERMANY, "%.0f%%", value)
                : String.format(Locale.GERMANY, "%.2f%%", value);
    }

    /** Milliseconds as h:mm:ss, without a leading hour as long as not a full one has passed */
    private static String clock(long millis) {
        long seconds = Math.max(0L, millis / 1000L);
        long hours = seconds / 3600;
        long minutes = (seconds % 3600) / 60;
        long rest = seconds % 60;
        return hours > 0
                ? String.format(Locale.ROOT, "%d:%02d:%02d", hours, minutes, rest)
                : String.format(Locale.ROOT, "%d:%02d", minutes, rest);
    }
}
