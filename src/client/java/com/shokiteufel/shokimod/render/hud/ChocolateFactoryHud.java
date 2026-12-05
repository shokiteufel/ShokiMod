package com.shokiteufel.shokimod.render.hud;

import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.gui.HudEditorScreen;
import com.shokiteufel.shokimod.handler.ChocolateFactory;

import java.util.List;

/**
 * Der Kasten zu Chocolate Factory stats (Inventory > Chocolate Factory): die Zahlen der Fabrik, solange {@code /cf} offen ist (siehe {@link ChocolateFactory}).
 *
 * <p>Eigene Funktion, keine der 26.3-Umstellung. Er steht dort, wo man ihn im HUD-Editor ({@code /shoki hud}) hingesetzt hat, nur im Fenster der Fabrik (und in den beiden, die ihren Stand
 * weiterzeigen); im HUD-Editor steht er immer, mit einem Beispiel. Die Zeilen tragen ihre Farben im Text (§-Codes), wie bei SkyHanni.
 */
public final class ChocolateFactoryHud {

    private ChocolateFactoryHud() {
    }

    /** Soll der Kasten jetzt gezeichnet werden? */
    public static boolean shownNow() {
        if (!ModConfig.INSTANCE.inventory.chocolateFactory.enabled) return false;
        return ChocolateFactory.showing() || HudEditorScreen.isOpen();
    }

    public static HudPanel build() {
        List<String> lines;
        if (ChocolateFactory.showing()) lines = ChocolateFactory.lines();
        else if (HudEditorScreen.isOpen()) lines = ChocolateFactory.sample();
        else return new HudPanel();
        HudPanel panel = new HudPanel();
        for (String line : lines) {
            if (line.isEmpty()) panel.blank();
            else panel.line(line, HudColours.WHITE);
        }
        return panel;
    }
}
