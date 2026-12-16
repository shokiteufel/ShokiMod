package com.shokiteufel.shokimod.render.hud;

import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.gui.HudEditorScreen;
import com.shokiteufel.shokimod.handler.SkillXpTracker;
import com.shokiteufel.shokimod.handler.SkillXpTracker.Row;

import java.util.List;
import java.util.Locale;

/**
 * The box of the skill XP counter: one line per skill with its experience in this session and the rate per hour, its active
 * time in the label. At the bottom the longest active time is shown as "Time", so that one can see how long was counted.
 *
 * In the HUD editor example lines are shown as long as nothing has been counted yet - otherwise the box could never be placed.
 */
public final class SkillXpHud {

    private static final int TITLE_COLOUR = HudColours.GOLD;
    private static final int LABEL_COLOUR = HudColours.AQUA;
    private static final int VALUE_COLOUR = HudColours.WHITE;
    private static final int RATE_COLOUR = HudColours.GREEN;

    private SkillXpHud() {
    }

    /** Is there anything to show? Otherwise the box stays away */
    public static boolean hasRows() {
        return SkillXpTracker.hasRows();
    }

    private static final String TITLE = "Skill XP  ";

    /**
     * Is a click in the heading on the reset button? As with the other trackers: "Skill XP [Reset]", one click in your own inventory.
     *
     * @param localX distance from the left edge of the text, in the dimensions of the box
     */
    public static boolean resetAt(net.minecraft.client.gui.Font font, double localX) {
        return TitleButtons.at(font, TITLE, TitleButtons.RESET, localX);
    }

    private static String pauseButton() {
        return TitleButtons.pause(SkillXpTracker.running(System.currentTimeMillis()));
    }

    /** Is a click in the heading on "[Pause]"? */
    public static boolean pauseAt(net.minecraft.client.gui.Font font, double localX) {
        return TitleButtons.at(font, TITLE + TitleButtons.RESET, pauseButton(), localX);
    }

    public static HudPanel build() {
        HudPanel panel = new HudPanel();
        panel.title(TITLE + TitleButtons.RESET + pauseButton() + TitleButtons.stopped(SkillXpTracker.hasRows() && !SkillXpTracker.running(System.currentTimeMillis())), TITLE_COLOUR);

        long now = System.currentTimeMillis();
        List<Row> rows = SkillXpTracker.rows(now);
        // HudEditorScreen.isOpen() instead of Minecraft.screen: access to the latter is named differently on 26.2 and 26.3, the flag is not
        if (rows.isEmpty() && HudEditorScreen.isOpen()) {
            panel.pair("Fishing 12:34", "1.25M  5.97M/h", LABEL_COLOUR, VALUE_COLOUR).boldValue();
            panel.pair("Farming 3:10", "310k  5.9M/h", LABEL_COLOUR, VALUE_COLOUR).boldValue();
            return panel;
        }
        int shown = Math.max(1, Math.min(12, ModConfig.INSTANCE.skillXp.maxRows));
        for (int i = 0; i < rows.size() && i < shown; i++) {
            Row row = rows.get(i);
            // Experience and rate on the right are bold (HUD > Bold numbers); the active time is in the label and stays plain
            panel.pair(row.skill() + " " + clock(row.activeMs()), value(row), LABEL_COLOUR, VALUE_COLOUR).boldValue();
        }
        panel.pair("Time", clock(SkillXpTracker.longestActiveMs(now)), HudColours.GRAY, HudColours.GRAY);
        return panel;
    }

    /** "1.25M  5.97M/h" - as long as too little has been counted, a dash is shown instead of the rate */
    static String value(Row row) {
        String rate = row.perHour() > 0.0 ? HudNumbers.amount(Math.round(row.perHour())) + "/h" : "-";
        return HudNumbers.amount(Math.round(row.xp())) + "  " + rate;
    }

    /** Milliseconds as h:mm:ss, without a leading hour as long as not a full one has passed */
    static String clock(long millis) {
        long seconds = Math.max(0L, millis / 1000L);
        long hours = seconds / 3600;
        long minutes = (seconds % 3600) / 60;
        long rest = seconds % 60;
        return hours > 0
                ? String.format(Locale.ROOT, "%d:%02d:%02d", hours, minutes, rest)
                : String.format(Locale.ROOT, "%d:%02d", minutes, rest);
    }
}
