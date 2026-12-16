package com.shokiteufel.shokimod.render.hud;

import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.handler.TreasureTracker;
import com.shokiteufel.shokimod.handler.TreasureTracker.Loot;
import com.shokiteufel.shokimod.handler.TreasureTracker.Tier;
import com.shokiteufel.shokimod.util.ItemValue;

import net.minecraft.client.Minecraft;

import java.util.List;
import java.util.Locale;

/**
 * The panel of Fishing > Treasure ({@link TreasureTracker}): hooks, the three kinds of catch and the loot that came from treasure, most valuable first, with a total at the end.
 * A panel of the HUD editor ({@code /shoki hud}) like the others. In the editor it shows an example as long as nothing is counted.
 */
public final class TreasureHud {

    private static final int LABEL = HudColours.GRAY;

    private static final String TITLE = "Treasure  ";

    private TreasureHud() {
    }

    /** Is a click in the heading on the reset button? As with the other trackers, in your own inventory */
    public static boolean resetAt(net.minecraft.client.gui.Font font, double localX) {
        return TitleButtons.at(font, TITLE, TitleButtons.RESET, localX);
    }

    private static boolean editorOpen() {
        return Minecraft.getInstance().gui.screen() instanceof com.shokiteufel.shokimod.gui.HudEditorScreen;
    }

    public static boolean shownNow() {
        ModConfig.TreasureCategory c = ModConfig.INSTANCE.fishing.treasure;
        return c.enabled && c.showHud;
    }

    public static HudPanel build() {
        boolean empty = TreasureTracker.hooks() == 0 && TreasureTracker.treasures() == 0;
        if (empty && editorOpen()) {
            return build(1200, 110, 12, 1, 75_000, colours(), List.of(new Loot("Enchanted Lily Pad", 310, 2_700_000, 0xFF55FF55), new Loot("Wet Book", 3, 450_000, 0xFF55FF55)), 8);
        }
        return build(TreasureTracker.hooks(), TreasureTracker.count(Tier.GOOD), TreasureTracker.count(Tier.GREAT), TreasureTracker.count(Tier.OUTSTANDING),
                TreasureTracker.coins(), colours(), TreasureTracker.loot(), ModConfig.INSTANCE.fishing.treasure.maxRows);
    }

    /** The colours of the three headings (Good, Great, Outstanding), as Hypixel last wrote them in the chat */
    private static int[] colours() {
        return new int[] {TreasureTracker.colour(Tier.GOOD), TreasureTracker.colour(Tier.GREAT), TreasureTracker.colour(Tier.OUTSTANDING)};
    }

    /** Pure: "12 (1.0%)" - the share of the hooks; without hooks only the number */
    static String withShare(long count, long hooks) {
        if (hooks <= 0) return Long.toString(count);
        return count + " (" + String.format(Locale.ROOT, "%.1f", 100.0 * count / hooks) + "%)";
    }

    /** Pure: the panel from the counts. {@code colours}: the colours of the Good, Great and Outstanding line; {@code loot} sorted, most valuable first */
    static HudPanel build(long hooks, int good, int great, int outstanding, long coins, int[] colours, List<Loot> loot, int maxRows) {
        HudPanel panel = new HudPanel();
        panel.title(TITLE + TitleButtons.RESET, HudColours.AQUA);
        panel.pair("Hooks:", Long.toString(hooks), LABEL, HudColours.WHITE);
        panel.pair("Treasures:", withShare(good + great + outstanding, hooks), LABEL, HudColours.WHITE);
        panel.pair("Good Catch:", Integer.toString(good), colours[0], HudColours.WHITE);
        panel.pair("Great Catch:", Integer.toString(great), colours[1], HudColours.WHITE);
        panel.pair("Outstanding Catch:", Integer.toString(outstanding), colours[2], HudColours.WHITE);

        double total = coins;
        for (Loot row : loot) total += row.value();
        if (!loot.isEmpty() || coins > 0) panel.blank();
        int limit = Math.max(1, maxRows);
        int shown = 0;
        double rest = 0;
        for (Loot row : loot) {
            if (shown < limit) {
                panel.pair("x" + row.count() + " " + row.name(), row.value() > 0 ? ItemValue.format(row.value()) : "?", row.colour() != 0 ? row.colour() : HudColours.WHITE, HudColours.GOLD);
                shown++;
            } else {
                rest += row.value();
            }
        }
        if (loot.size() > shown) panel.pair("+" + (loot.size() - shown) + " more", ItemValue.format(rest), LABEL, HudColours.GOLD);
        if (coins > 0) panel.pair("Coins", ItemValue.format(coins), HudColours.WHITE, HudColours.GOLD);
        if (!loot.isEmpty() || coins > 0) panel.pair("Total:", ItemValue.format(total), LABEL, HudColours.GOLD).boldValue();
        return panel;
    }
}
