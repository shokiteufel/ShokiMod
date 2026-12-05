package com.shokiteufel.shokimod.render.hud;

import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.handler.ChocolateFactory;

import java.util.List;

/**
 * Der Kasten zu Chocolate Factory stats (Inventory > Chocolate Factory): die Zahlen der Fabrik, solange {@code /cf} offen ist (siehe {@link ChocolateFactory}).
 *
 * <p>Eigene Funktion, keine der 26.3-Umstellung. Er steht immer an seiner Standardlage links neben dem Fenster und taucht <b>nicht im HUD-Editor</b> auf (Wunsch des Users, 5.12.: "es reicht mit der
 * Standard-Position, dass es immer da ist, sonst wird /shoki hud so zugemuellt"; siehe {@link SafariHud.Panel#editable()}). Die Zeilen tragen ihre Farben im Text (§-Codes), wie bei SkyHanni.
 */
public final class ChocolateFactoryHud {

    private ChocolateFactoryHud() {
    }

    /** Soll der Kasten jetzt gezeichnet werden? */
    public static boolean shownNow() {
        if (!ModConfig.INSTANCE.inventory.chocolateFactory.enabled) return false;
        return ChocolateFactory.showing();
    }

    public static HudPanel build() {
        if (!ChocolateFactory.showing()) return new HudPanel();
        List<String> lines = ChocolateFactory.lines();
        HudPanel panel = new HudPanel();
        for (String line : lines) {
            if (line.isEmpty()) panel.blank();
            else panel.line(line, HudColours.WHITE);
        }
        return panel;
    }
}
