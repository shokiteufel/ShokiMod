package com.shokiteufel.shokimod.render.hud;

import com.shokiteufel.shokimod.gui.HudEditorScreen;
import com.shokiteufel.shokimod.handler.ForgeTracker;
import com.shokiteufel.shokimod.handler.ForgeTracker.Row;

import java.util.List;

/**
 * The Forge panel: per slot the item and how much longer it needs - on every map, because the time is remembered
 * in {@link ForgeTracker}. Done is shown in green, the last five minutes in yellow.
 *
 * In the HUD editor there are example lines as long as the Forge has never been read, otherwise the panel could never be positioned.
 */
public final class ForgeHud {

    private static final int TITLE_COLOUR = HudColours.GOLD;
    private static final long SOON_MILLIS = 5 * 60_000L;

    private ForgeHud() {
    }

    /** Is there anything to show? Otherwise the panel stays away */
    public static boolean hasRows() {
        return ForgeTracker.hasRows(System.currentTimeMillis());
    }

    static int colourFor(Row row) {
        if (row.empty()) return HudColours.GRAY;
        if (row.ready()) return HudColours.GREEN;
        return row.remainingMs() <= SOON_MILLIS ? HudColours.YELLOW : HudColours.WHITE;
    }

    public static HudPanel build() {
        HudPanel panel = new HudPanel();
        panel.title("Forge", TITLE_COLOUR);

        List<Row> rows = ForgeTracker.panelRows(System.currentTimeMillis());
        // HudEditorScreen.isOpen() instead of Minecraft.screen: access to it is named differently on 26.2 and 26.3, the flag is not
        if (rows.isEmpty() && HudEditorScreen.isOpen()) {
            panel.pair("1. Refined Diamond", EffectsHud.format(2 * 3_600_000L + 15 * 60_000L), HudColours.GOLD, HudColours.WHITE);
            panel.pair("2. Mithril Plate", "Ready!", HudColours.GOLD, HudColours.GREEN);
            panel.pair("3. Empty", "-", HudColours.GRAY, HudColours.GRAY);
            return panel;
        }
        for (Row row : rows) {
            if (row.empty()) {
                panel.pair(row.slot() + ". Empty", "-", HudColours.GRAY, HudColours.GRAY);
            } else {
                panel.pair(row.slot() + ". " + row.item(), row.ready() ? "Ready!" : EffectsHud.format(row.remainingMs()),
                        HudColours.GOLD, colourFor(row));
            }
        }
        return panel;
    }
}
