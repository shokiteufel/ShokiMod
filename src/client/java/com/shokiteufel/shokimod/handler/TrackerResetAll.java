package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.gui.ResetConfirm;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Reset all trackers at once - {@code /shoki resettrackers}.
 *
 * <p>User's request (29 Nov): "is there a reset button to reset all trackers? Only via a command and with double confirmation, so including Total etc.". Until then
 * every tracker had its own reset ({@code askReset}, with one question), and it only hit the view that was currently open: with the Profit Tracker the session OR the day OR the total.
 * Here, by contrast, all views of all trackers are emptied at once.
 *
 * <p><b>Two questions in a row</b> ({@link ResetConfirm#confirm}, the same window as for the single reset, but without the "Ask before reset" switch: whoever deletes everything at once is
 * always asked twice). The first names what disappears; the second is the last chance. There is deliberately no button in the settings, only the command.
 *
 * <p><b>What is emptied:</b> the Profit Tracker (session, day and total; the selection of goods remains), the Sea Creature Tracker (session, total and every area), the Skill XP Tracker, the
 * Corpse Tracker and the slayer kill times (all personal best times) - these are the trackers that also individually have a reset button in the settings. <b>What remains:</b> the
 * Profit Tracker's diary of days ({@code config/shokimod/profit-days.log}, a file with expired days - the reset deletes no files), the NPC Daily Limit Tracker (it mirrors
 * what Hypixel allows per day, not a counter of its own), the forge, the effects and everything the mod only reads from the game.
 */
public final class TrackerResetAll {

    /** What disappears, one line per tracker - this is how it appears in the first question and in chat afterwards */
    static final List<String> WHAT = List.of(
            "Profit tracker: session, day and total",
            "Sea creature tracker: session, total and every area",
            "Skill XP tracker: this session",
            "Corpse tracker: corpses, keys and loot",
            "Slayer kill times: every personal best");

    private TrackerResetAll() {
    }

    /** The questions: first what disappears, then the last chance; only after the second "Yes" is anything emptied */
    public static void ask() {
        ResetConfirm.confirm("Reset ALL trackers?",
                "This sets back " + String.join("; ", WHAT) + ".",
                () -> ResetConfirm.confirm("Are you REALLY sure?",
                        "Last chance: all of this is gone for good, the totals too.",
                        TrackerResetAll::resetAll));
    }

    /**
     * Pure: run every step individually; if one fails, the others still run - half a reset that stops after the first error would be worse than one with a
     * reported error.
     *
     * @return the names of the steps that failed (empty: everything succeeded)
     */
    static List<String> runAll(Map<String, Runnable> steps) {
        List<String> failed = new ArrayList<>();
        for (Map.Entry<String, Runnable> step : steps.entrySet()) {
            try {
                step.getValue().run();
            } catch (RuntimeException e) {
                failed.add(step.getKey());
                ShokiMod.LOGGER.warn("[Trackers] reset of {} failed: {}", step.getKey(), e.toString());
            }
        }
        return failed;
    }

    /** The steps in the order of {@link #WHAT} */
    private static Map<String, Runnable> steps() {
        Map<String, Runnable> steps = new LinkedHashMap<>();
        steps.put("Profit tracker", ProfitTracker::resetEverything);
        steps.put("Sea creature tracker", SeaCreatureTracker::resetEverything);
        steps.put("Skill XP tracker", SkillXpTracker::reset);
        steps.put("Corpse tracker", CorpseTracker::reset);
        steps.put("Slayer kill times", SlayerKillTime::resetRecords);
        return steps;
    }

    /** After the second "Yes": empty everything and say so in chat */
    static void resetAll() {
        List<String> failed = runAll(steps());
        ShokiMod.LOGGER.info("[Trackers] all trackers reset{}", failed.isEmpty() ? "" : ", failed: " + failed);
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.player == null) return;
        client.player.sendSystemMessage(Component.literal("[ShokiMod] ").withStyle(ChatFormatting.DARK_AQUA)
                .append(Component.literal(failed.isEmpty() ? "All trackers are back to zero." : "Trackers reset, but these failed: " + String.join(", ", failed) + " - see logs/latest.log.")
                        .withStyle(failed.isEmpty() ? ChatFormatting.YELLOW : ChatFormatting.RED)));
    }
}
