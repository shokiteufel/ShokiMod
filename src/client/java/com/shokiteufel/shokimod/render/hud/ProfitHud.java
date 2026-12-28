package com.shokiteufel.shokimod.render.hud;

import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.handler.ProfitTracker;
import com.shokiteufel.shokimod.util.ItemValue;
import com.shokiteufel.shokimod.util.ItemValue.SellMode;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;

import java.util.ArrayList;
import java.util.List;

/**
 * The panel of the profit tracker: the drops, below them the total.
 *
 * The order is intentional. At the top is what is currently dropping - that changes
 * constantly and is looked at most often. The total below is the conclusion
 * and stands where you expect it at the end of a list; other
 * trackers do it that way too.
 *
 * Every name carries the colour of its rarity as it looks in the game: green
 * uncommon, blue rare, purple epic. After the item count there is the
 * sale type - but only if it differs from the default. Whoever chose
 * instant sell for everything and deviates only for the Deep Sea Orb should see something
 * there exactly that one time.
 *
 * With an open window there are two buttons in front of every line. The panel shows what
 * was counted, not what dropped; if something goes wrong once, you straighten it
 * out with these instead of resetting everything. With Shift held in
 * steps of ten.
 */
public final class ProfitHud {

    private static final int TITLE_COLOUR = HudColours.GOLD;
    private static final int LABEL_COLOUR = HudColours.WHITE;
    /**
     * Coins in the colour of the heading.
     *
     * Gold is the colour of money in the game - the coin line in the menu, the prices in the
     * Bazaar, the purse. Green was there before and looked like a check mark: good, correct,
     * done. But it is an amount.
     */
    private static final int VALUE_COLOUR = HudColours.GOLD;
    private static final int TIME_COLOUR = HudColours.AQUA;

    /** The two buttons in front of a line, in the order in which they stand */
    private static final String MINUS = "[-]";
    private static final String PLUS = "[+]";
    /**
     * The button for deleting an item.
     *
     * Red, because it is the only one that takes something away - and with a confirmation in chat, because
     * a click next to it would otherwise cost a count. The end restores the colour of the
     * line, otherwise the name would be in red too.
     */
    private static final String CROSS = "§c[X]§r";
    private static final String GAP = " ";

    /**
     * Which item is in which line - for the click.
     *
     * Filled with every build and therefore as current as the panel itself. The
     * click queries the same buffered panel that it also sees.
     */
    private static List<String> rowIds = new ArrayList<>();

    /** The line "Negative:" - for the tooltip */
    private static int negativeRow = -1;

    public static int negativeRow() {
        return negativeRow;
    }

    /** The line "+N more" (or -1) and the goods it summarises - for the value after it and the tooltip when pointing at it */
    private static int moreRow = -1;
    private static List<ProfitTracker.Row> hiddenRows = List.of();

    public static int moreRow() {
        return moreRow;
    }

    public static List<ProfitTracker.Row> hiddenRows() {
        return hiddenRows;
    }

    /** A line in the tooltip over "+N more": on the left the name with the amount, on the right the value; {@code itemId} determines the colour of the name (null: grey); with {@code negative} the value is in red */
    record RestLine(String name, String value, String itemId, boolean negative) {
    }

    /**
     * Pure: the goods that "+N more" summarises: everything from place {@code limit} of the list on, but WITHOUT the negative entries (used baits, keys, chest coins; value below zero). These have their
     * own line "Negative:" (with a breakdown in the tooltip). Until 2.10.12 they were in "+N more" and pulled its value down: "+52 more" showed 3.2m, although the first 25 goods in the
     * tooltip below it alone were worth around 10.9m - the rest, a few million in used baits, was at the very back under "+27 more" (the user's report 4.12.: "the Others price is wrong").
     * This way the line and the tooltip give the same result, and list, "+N more" and "Negative:" together are the sum (Total).
     */
    static List<ProfitTracker.Row> restOf(List<ProfitTracker.Row> rows, int limit) {
        List<ProfitTracker.Row> out = new ArrayList<>();
        if (rows == null) return out;
        for (int i = Math.max(0, limit); i < rows.size(); i++) {
            ProfitTracker.Row row = rows.get(i);
            if (row.value() < 0) continue;
            out.add(row);
        }
        return out;
    }

    /** Pure: the value of the goods that "+N more" summarises; only goods with a price count */
    static double restValue(List<ProfitTracker.Row> rest) {
        double sum = 0.0;
        if (rest == null) return sum;
        for (ProfitTracker.Row row : rest) {
            if (row.priced()) sum += row.value();
        }
        return sum;
    }

    /**
     * Pure: the lines of the tooltip over "+N more": every item with amount and value, in the order of the list (the most valuable first), at most {@code max}; if more remain, the
     * last line is "+N more". An item without a price has a question mark instead of the value.
     */
    static List<RestLine> restLines(List<ProfitTracker.Row> rest, int max) {
        List<RestLine> out = new ArrayList<>();
        if (rest == null || rest.isEmpty()) return out;
        int shown = Math.min(rest.size(), Math.max(1, max));
        for (int i = 0; i < shown; i++) {
            ProfitTracker.Row row = rest.get(i);
            out.add(new RestLine(row.name() + " x" + HudNumbers.amount(row.count()), row.priced() ? ItemValue.format(row.value()) : "?", row.itemId(), row.priced() && row.value() < 0));
        }
        if (rest.size() > shown) out.add(new RestLine("+" + (rest.size() - shown) + " more", "", null, false));
        return out;
    }

    private ProfitHud() {
    }

    public static HudPanel build() {
        HudPanel panel = new HudPanel();
        ModConfig.ProfitCategory cfg = ModConfig.INSTANCE.profit;
        List<ProfitTracker.Row> rows = ProfitTracker.rows();
        // The starting costs of a Slayer have a line of their own further down
        rows.removeIf(r -> ProfitTracker.SPAWN_COINS.equals(r.itemId()));
        List<String> ids = new ArrayList<>();
        boolean clickable = NearbyOverlay.interactive();
        moreRow = -1;
        hiddenRows = List.of();

        // The period is in the heading because it determines everything below it, underlined
        // because you can click it - and behind it the reset button, as with the Sea Creature Tracker
        panel.title(titleText(), TITLE_COLOUR);
        ids.add(null);
        // In selection mode this says what to do - in the place of the blank line, so that no line number shifts
        if (com.shokiteufel.shokimod.handler.InventoryPick.active()) {
            panel.line(HINT, LABEL_COLOUR);
        } else {
            panel.blank();
        }
        ids.add(null);

        if (rows.isEmpty()) {
            panel.line(cfg.selection == ModConfig.ProfitSelection.PICKED
                    ? "Nothing picked yet - open Items" : "Waiting for the first find", LABEL_COLOUR);
            ids.add(null);
        } else {
            int limit = Math.max(1, cfg.maxRows);
            for (int i = 0; i < rows.size() && i < limit; i++) {
                ProfitTracker.Row row = rows.get(i);
                String worth = row.priced() ? ItemValue.format(row.value()) : "?";
                // A used bait is in the negative - and in red, so that it
                // is not taken for a drop
                panel.pair(prefix(clickable) + row.name() + " x" + HudNumbers.amount(row.count())
                                + mark(row.itemId(), row.mode()),
                        worth, ProfitTracker.colourOf(row.itemId()),
                        row.value() < 0 ? HudColours.RED : VALUE_COLOUR).boldValue();
                ids.add(row.itemId());
            }
            if (rows.size() > limit) {
                if (cfg.showRestValue) {
                    // The value of the goods that are not in the list, and when pointing at it (inventory open) which ones they are - the user's request, 4.12.
                    // Without the negative entries: those are in "Negative:" (restOf)
                    List<ProfitTracker.Row> rest = restOf(rows, limit);
                    if (!rest.isEmpty()) {
                        moreRow = ids.size();
                        hiddenRows = rest;
                        double restValue = restValue(rest);
                        panel.pair("+" + rest.size() + " more", ItemValue.format(restValue), LABEL_COLOUR, restValue < 0 ? HudColours.RED : VALUE_COLOUR).boldValue();
                        ids.add(null);
                    }
                } else {
                    panel.pair("+" + (rows.size() - limit) + " more", "", LABEL_COLOUR, LABEL_COLOUR);
                    ids.add(null);
                }
            }
        }

        panel.blank();
        ids.add(null);
        // What has been deducted so far; the breakdown is in the tooltip (NearbyOverlay)
        negativeRow = ids.size();
        // Each calculated once and then only read: otherwise every sum goes through all lines
        double negative = ProfitTracker.negativeTotal();
        // The amounts on the right are bold (HUD > Bold numbers), the times and names are not
        panel.pair("Negative:", ItemValue.format(negative), LABEL_COLOUR,
                negative < 0 ? HudColours.RED : VALUE_COLOUR).boldValue();
        ids.add(null);
        // Only if a boss has already been paid for in the shown period
        if (ProfitTracker.spawnCost() < 0) {
            panel.pair("Spawn cost:", ItemValue.format(ProfitTracker.spawnCost()), LABEL_COLOUR, HudColours.RED).boldValue();
            ids.add(null);
        }
        double total = ProfitTracker.total();
        panel.pair("Total:", ItemValue.format(total), LABEL_COLOUR,
                total < 0 ? HudColours.RED : VALUE_COLOUR).boldValue();
        ids.add(null);
        // Both lines separately: whoever only wants to know how long they have been at it
        // does not need the coins per hour next to it
        if (cfg.timerEnabled && cfg.showPerHour) {
            panel.pair("Profit/h:", ItemValue.format(ProfitTracker.perHour(total)), LABEL_COLOUR, VALUE_COLOUR).boldValue();
            ids.add(null);
        }
        // Only for whoever slays: the line appears with the first boss of the shown period
        if (cfg.showBosses && ProfitTracker.bosses() > 0) {
            panel.pair("Bosses:", ProfitTracker.bossesText(ProfitTracker.bosses(), ProfitTracker.uptimeMillis(),
                        cfg.timerEnabled && ProfitTracker.view() == ModConfig.ProfitView.SESSION), LABEL_COLOUR, VALUE_COLOUR).boldValue();
            ids.add(null);
        }
        if (cfg.timerEnabled && cfg.showTime) {
            // "Active Time", not "Time": the clock only counts while something is coming in,
            // and the waiting time before a pause is deducted again
            panel.pair("Active Time:", clock(ProfitTracker.uptimeMillis()), LABEL_COLOUR, TIME_COLOUR);
            ids.add(null);
        }

        rowIds = ids;
        return panel;
    }

    private static final String ADD_LABEL = "§a[Add]";
    private static final String CANCEL_LABEL = "§e[Cancel]";
    private static final String HINT = "§eClick an item in your inventory  §7Shift: one piece";

    /**
     * "Profit Tracker Session [Reset]" - the period underlined, behind it the reset button.
     *
     * The button only exists in the current run: day and total keep running by themselves, a button
     * that empties them does not belong in the panel. Before, it was a line of its own "[ Reset ]" at the very bottom.
     */
    private static String titleText() {
        boolean session = ProfitTracker.view() == ModConfig.ProfitView.SESSION;
        return "Profit Tracker §n" + ProfitTracker.view() + "§r" + addButton() + (session ? TitleButtons.GAP + TitleButtons.RESET + pauseButton() : "")
                + TitleButtons.stopped(ProfitTracker.isPaused());
    }

    /**
     * "[Add]" behind the period - only with an open inventory, because only there can an item be clicked. In selection mode
     * it says "[Cancel]" there.
     */
    private static String addButton() {
        if (!NearbyOverlay.interactive()) return "";
        return "  " + (com.shokiteufel.shokimod.handler.InventoryPick.active() ? CANCEL_LABEL : ADD_LABEL);
    }

    /** Is a click in the heading on "[Add]" (or "[Cancel]")? Same measure as with resetAt */
    public static boolean addAt(Font font, double localX) {
        if (!NearbyOverlay.interactive()) return false;
        int start = font.width("Profit Tracker " + ProfitTracker.view() + "  ");
        String label = com.shokiteufel.shokimod.handler.InventoryPick.active() ? CANCEL_LABEL : ADD_LABEL;
        return localX >= start && localX < start + font.width(label);
    }

    /**
     * Is a click in the heading on the reset button?
     *
     * @param localX distance from the left edge of the text, in the dimensions of the panel
     */
    public static boolean resetAt(Font font, double localX) {
        if (ProfitTracker.view() != ModConfig.ProfitView.SESSION) return false;
        // Everything that stands before the button: the heading, and with an open inventory "[Add]" with its spacing
        return TitleButtons.at(font, "Profit Tracker " + ProfitTracker.view() + addButton() + TitleButtons.GAP, TitleButtons.RESET, localX);
    }

    /** Only the session can be paused, and only while the box shows a time or a profit per hour */
    private static String pauseButton() {
        return TitleButtons.pause(ProfitTracker.canPause());
    }

    /** Is a click in the heading on "[Pause]"? */
    public static boolean pauseAt(Font font, double localX) {
        if (ProfitTracker.view() != ModConfig.ProfitView.SESSION) return false;
        return TitleButtons.at(font, "Profit Tracker " + ProfitTracker.view() + addButton() + TitleButtons.GAP + TitleButtons.RESET, pauseButton(), localX);
    }

    /** The three buttons only stand where you can actually press them */
    private static String prefix(boolean clickable) {
        return clickable ? MINUS + GAP + PLUS + GAP + CROSS + GAP : "";
    }

    /** The item in this line, or null if there is none */
    public static String itemAt(int row) {
        return row >= 0 && row < rowIds.size() ? rowIds.get(row) : null;
    }

    /**
     * Which button sits at this spot? -1 for less, +1 for more, 0 for none.
     *
     * @param localX the distance from the left edge of the text, in the dimensions of the panel
     */
    /**
     * Which button sits at this spot?
     *
     * @return -1 for [-], 1 for [+], 2 for [X], 0 for none
     */
    public static int buttonAt(Font font, double localX) {
        return buttonAt(font.width(MINUS), font.width(PLUS), font.width(CROSS), font.width(GAP), localX);
    }

    /**
     * The same, only with widths instead of a font.
     *
     * Separated so that the calculation can be followed without a running game: whoever
     * misses here deletes a count in the worst case.
     */
    static int buttonAt(int minusWidth, int plusWidth, int crossWidth, int gapWidth, double localX) {
        if (localX < 0) return 0;
        if (localX < minusWidth) return -1;

        int plusAnfang = minusWidth + gapWidth;
        int plusEnde = plusAnfang + plusWidth;
        if (localX >= plusAnfang && localX < plusEnde) return 1;

        int kreuzAnfang = plusEnde + gapWidth;
        return localX >= kreuzAnfang && localX < kreuzAnfang + crossWidth ? 2 : 0;
    }

    /** An abbreviation after the item count if this item has its own sale type */
    private static String mark(String itemId, SellMode mode) {
        if (!ProfitTracker.hasOwnMode(itemId)) return "";
        return switch (mode) {
            case INSTANT_SELL -> " (insta)";
            case SELL_ORDER -> " (order)";
            case NPC_SELL -> " (npc)";
            // Without an entered number the market still applies, and then nothing is shown here either
            case CUSTOM -> ProfitTracker.customPrice(itemId) > 0 ? " (own)" : "";
        };
    }

    /** Milliseconds as h:mm:ss, without a leading hour if not a full one has passed yet */
    private static String clock(long millis) {
        long seconds = Math.max(0L, millis / 1000L);
        long hours = seconds / 3600;
        long minutes = (seconds % 3600) / 60;
        long rest = seconds % 60;
        return hours > 0
                ? String.format("%d:%02d:%02d", hours, minutes, rest)
                : String.format("%d:%02d", minutes, rest);
    }
}
