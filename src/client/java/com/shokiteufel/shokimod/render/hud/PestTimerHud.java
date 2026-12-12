package com.shokiteufel.shokimod.render.hud;

import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.gui.HudEditorScreen;
import com.shokiteufel.shokimod.handler.PestTimer;

import java.util.List;

/**
 * The panel for Pest timer (Garden > Pest Timer): how long ago the last pest was and how long the spawn cooldown still lasts (see {@link PestTimer}).
 *
 * <p>A feature of its own, not one of the 26.3 migration. It stands where it was placed in the HUD editor ({@code /shoki hud}), only in the Garden; in the HUD editor it is always there, with an
 * example.
 */
public final class PestTimerHud {

    private static final String TITLE = "Pest timer";

    private PestTimerHud() {
    }

    /** Should the panel be drawn now? */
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
