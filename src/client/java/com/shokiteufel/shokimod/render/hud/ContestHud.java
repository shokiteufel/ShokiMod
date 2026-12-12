package com.shokiteufel.shokimod.render.hud;

import com.shokiteufel.shokimod.scanner.ContestState;
import com.shokiteufel.shokimod.scanner.SkyblockClock;
import com.shokiteufel.shokimod.scanner.TabContest;

/**
 * The running Contest with score and time left.
 *
 * Both are available everywhere: the clock is calculated from the day cycle, the
 * score comes from the remembered state. The tab list only shows it at the location of the
 * Contest - if it were the only source, the display would disappear when walking away.
 */
public final class ContestHud {

    private static final int TITLE_COLOUR = HudColours.GOLD;
    private static final int LABEL_COLOUR = HudColours.WHITE;
    private static final int TIME_COLOUR = HudColours.AQUA;
    private static final int AMOUNT_COLOUR = HudColours.GREEN;

    private ContestHud() {
    }

    public static HudPanel build() {
        HudPanel panel = new HudPanel();
        if (!SkyblockClock.known() && ContestState.secondsRemaining() < 0) return panel;

        // Fixed, not read from the line: the panel tracks exactly this one
        // Contest. Where Hypixel names a different one - in the Garden Jacob's - neither
        // the name nor the number should change here
        panel.title(TabContest.HOST + "'s Contest", TITLE_COLOUR);

        // During the half minute in between, the clock counts down to the next start
        panel.pair(ContestState.running() ? "Ends In:" : "Starts In:",
                ContestState.remaining(), LABEL_COLOUR, TIME_COLOUR);

        // Without a bracket you are still below the first threshold; the amount is shown anyway
        String bracket = ContestState.bracket();
        panel.pair(bracket.isEmpty() ? "Collected:" : bracket + ":",
                String.valueOf(ContestState.amount()), LABEL_COLOUR, AMOUNT_COLOUR).boldValue();

        if (!ContestState.next().isEmpty()) {
            panel.pair(ContestState.next() + " in:", "+" + ContestState.needed(),
                    LABEL_COLOUR, TIME_COLOUR).boldValue();
        }
        return panel;
    }
}
