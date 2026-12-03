package com.shokiteufel.shokimod.render.hud;

import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.gui.HudEditorScreen;
import com.shokiteufel.shokimod.handler.PestTimer;

import java.util.List;

/**
 * Der Kasten zu Pest timer (Garden > Pest Timer): wie lange das letzte Pest her ist und wie lange der Spawn-Cooldown noch dauert (siehe {@link PestTimer}).
 *
 * <p>Eigene Funktion, keine der 26.3-Umstellung. Er steht dort, wo man ihn im HUD-Editor ({@code /shoki hud}) hingesetzt hat, nur im Garden; im HUD-Editor steht er immer, mit einem
 * Beispiel.
 */
public final class PestTimerHud {

    private static final String TITLE = "Pest timer";

    private PestTimerHud() {
    }

    /** Soll der Kasten jetzt gezeichnet werden? */
    public static boolean shownNow() {
        if (!ModConfig.INSTANCE.garden.pestTimer.enabled) return false;
        return PestTimer.inGarden() || HudEditorScreen.isOpen();
    }

    public static HudPanel build() {
        List<String> lines;
        if (PestTimer.inGarden()) lines = PestTimer.lines(System.currentTimeMillis());
        else if (HudEditorScreen.isOpen()) lines = PestTimer.sample();
        else return new HudPanel();
        HudPanel panel = new HudPanel();
        panel.title(TITLE, HudColours.GOLD);
        for (String line : lines) panel.line(line, HudColours.WHITE);
        return panel;
    }
}
