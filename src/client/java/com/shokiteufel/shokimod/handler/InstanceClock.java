package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.data.ModConstants;
import com.shokiteufel.shokimod.util.ScoreboardUtils;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;

import java.util.List;

/**
 * Steht man in einem Dungeon (Catacombs) oder in Kuudra's Hollow? Die Antwort fuer die Uhr des Profit Trackers: Dort laeuft sie von der Tuer bis zur Truhe durch.
 *
 * Ohne das zaehlt die Uhr nur ab dem ersten Fund, und im Dungeon kommt die Beute am Ende (die Truhe): Profit/h stuende dann auf wenigen Sekunden statt auf dem ganzen Lauf.
 * Wunsch des Users (6.12.): "wenn erkannt wird das man im Dungeon oder in Kuudra soll der Tracker laufen damit es mit dem Money/h mit den Kisten richtig passt".
 *
 * Erkannt wird an der Seitenleiste, fuenfmal je Sekunde und nur, solange {@link FeatureGate#profitInstanceClock()} es braucht: "The Catacombs (F7)" im Dungeon (wie bei
 * {@link DungeonLauf} und Hide Players), " ⏣ Kuudra's Hollow (T5)" in Kuudra (so liest es auch SkyHanni, {@code KuudraApi}). Die Seitenleiste braucht weder die Tab-Liste noch die
 * Ortserkennung der Mod, der Profit Tracker bleibt also ohne die teure Abtastung der Tab-Liste.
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

    /** Rein: Sagt eine Zeile der Seitenleiste, dass man im Dungeon ("The Catacombs (F7)") oder in Kuudra (" ⏣ Kuudra's Hollow (T5)") ist? */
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

    /** Steht man in einem Dungeon oder in Kuudra? Gilt nur, solange der Profit Tracker und sein Schalter an sind; sonst immer false */
    public static boolean inside() {
        return inside;
    }
}
