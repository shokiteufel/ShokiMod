package com.shokiteufel.shokimod.render.hud;

import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.scanner.ContestTimer;
import com.shokiteufel.shokimod.scanner.PerformanceState;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Frames per second, server tick rate, response time and the day counter - as desired
 * individually, one below the other or side by side.
 *
 * The colour says whether the number is good: whoever looks mostly wants to know whether it is
 * their own computer or the server, and that is told faster by the colour than by
 * the number. The day has no good or bad colour and stays white.
 *
 * Side by side everything stands in one line. The colours are then codes in
 * the text, because a line knows only one colour - Hypixel does the same in its
 * sidebar.
 */
public final class PerformanceHud {

    private static final int LABEL_COLOUR = HudColours.GOLD;
    /** Distance between two pieces of information in the single-line form */
    private static final String GAP = "  ";

    private PerformanceHud() {
    }

    /** A piece of information: label, value, and which colour the value deserves */
    private record Entry(String label, String value, int colour) {
    }

    public static HudPanel build() {
        HudPanel panel = new HudPanel();
        ModConfig.PerformanceHudCategory c = ModConfig.INSTANCE.hud.performance;
        List<Entry> entries = new ArrayList<>(4);

        if (c.showFps) {
            int fps = PerformanceState.fps();
            entries.add(new Entry("FPS", String.valueOf(fps), fpsColour(fps)));
        }
        if (c.showTps) {
            double tps = PerformanceState.tps();
            entries.add(new Entry("TPS", tps < 0 ? "-" : String.format(Locale.US, "%.1f", tps),
                    tps < 0 ? HudColours.GRAY : tpsColour(tps)));
        }
        if (c.showPing) {
            int ping = PerformanceState.ping();
            entries.add(new Entry("Ping", ping < 0 ? "-" : ping + "ms",
                    ping < 0 ? HudColours.GRAY : pingColour(ping)));
        }
        if (c.showDay) {
            long day = ContestTimer.day();
            entries.add(new Entry("Day", day < 0 ? "-" : String.format("%,d", day), HudColours.WHITE));
        }

        if (entries.isEmpty()) return panel;

        if (c.arrangement == ModConfig.HudArrangement.INLINE) {
            StringBuilder line = new StringBuilder();
            for (int i = 0; i < entries.size(); i++) {
                Entry entry = entries.get(i);
                if (i > 0) line.append(GAP);
                line.append(code(LABEL_COLOUR)).append(entry.label()).append(' ')
                        .append(code(entry.colour())).append(entry.value());
            }
            panel.line(line.toString(), LABEL_COLOUR);
            return panel;
        }

        for (int i = 0; i < entries.size(); i++) {
            Entry entry = entries.get(i);
            panel.pair(entry.label() + ":", entry.value(), LABEL_COLOUR, entry.colour());
        }
        return panel;
    }

    /** The colour code for a colour of the palette - only these occur here */
    private static String code(int colour) {
        if (colour == HudColours.GREEN) return "§a";
        if (colour == HudColours.YELLOW) return "§e";
        if (colour == HudColours.RED) return "§c";
        if (colour == HudColours.GOLD) return "§6";
        if (colour == HudColours.GRAY) return "§7";
        return "§f";
    }

    /** Above sixty is smooth, below thirty you notice it */
    private static int fpsColour(int fps) {
        if (fps >= 60) return HudColours.GREEN;
        if (fps >= 30) return HudColours.YELLOW;
        return HudColours.RED;
    }

    /** Twenty is the full tick rate; below that the world runs slower than it should */
    private static int tpsColour(double tps) {
        if (tps >= 19.5) return HudColours.GREEN;
        if (tps >= 15.0) return HudColours.YELLOW;
        return HudColours.RED;
    }

    /** Up to a hundred milliseconds you notice nothing, from three hundred on everything */
    private static int pingColour(int ping) {
        if (ping <= 100) return HudColours.GREEN;
        if (ping <= 300) return HudColours.YELLOW;
        return HudColours.RED;
    }
}
