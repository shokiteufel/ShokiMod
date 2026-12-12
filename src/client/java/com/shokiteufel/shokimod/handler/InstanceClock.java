package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.data.ModConstants;
import com.shokiteufel.shokimod.util.ScoreboardUtils;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;

import java.util.List;

/**
 * Is one in a dungeon (Catacombs) or in Kuudra's Hollow? The answer for the clock of the Profit Tracker: there it runs continuously from the door to the chest.
 *
 * Without this the clock only counts from the first find, and in the dungeon the loot comes at the end (the chest): profit/h would then be based on a few seconds instead of on the whole run.
 * Request of the user (6.12.): "when it is detected that one is in the dungeon or in Kuudra, the tracker should run so that the Money/h with the chests comes out right".
 *
 * It is detected from the sidebar, five times per second and only as long as {@link FeatureGate#profitInstanceClock()} needs it: "The Catacombs (F7)" in the dungeon (as with
 * {@link DungeonLauf} and Hide Players), " ⏣ Kuudra's Hollow (T5)" in Kuudra (SkyHanni reads it this way too, {@code KuudraApi}). The sidebar needs neither the tab list nor the
 * location detection of the mod, so the Profit Tracker stays without the expensive scanning of the tab list.
 */
public final class InstanceClock {

    private static final int CHECK_TICKS = 4;
    private static final String CATACOMBS = "The Catacombs";
    private static final String KUUDRA = "Kuudra's Hollow";

    private static boolean inside = false;
    private static int ticks = 0;

    private InstanceClock() {
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(InstanceClock::tick);
    }

    /** Pure: does a line of the sidebar say that one is in the dungeon ("The Catacombs (F7)") or in Kuudra (" ⏣ Kuudra's Hollow (T5)")? */
    static boolean insideBy(List<String> sidebarLines) {
        if (sidebarLines == null) return false;
        for (String line : sidebarLines) {
            if (line == null) continue;
            String text = ScoreboardUtils.stripColor(line).replace('’', '\'');
            if (ModConstants.containsIgnoreCase(text, CATACOMBS) || ModConstants.containsIgnoreCase(text, KUUDRA)) return true;
        }
        return false;
    }

    private static void tick(Minecraft client) {
        if (!FeatureGate.profitInstanceClock()) {
            inside = false;
            ticks = 0;
            return;
        }
        if (++ticks < CHECK_TICKS) return;
        ticks = 0;
        if (client == null || client.level == null || client.player == null) {
            inside = false;
            return;
        }
        inside = insideBy(ScoreboardUtils.getSidebarLines(client));
    }

    /** Is one in a dungeon or in Kuudra? Applies only as long as the Profit Tracker and its switch are on; otherwise always false */
    public static boolean inside() {
        return inside;
    }
}
