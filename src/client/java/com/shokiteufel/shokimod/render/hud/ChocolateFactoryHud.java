package com.shokiteufel.shokimod.render.hud;

import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.handler.ChocolateFactory;

import java.util.List;

/**
 * The panel for Chocolate Factory stats (Inventory > Chocolate Factory): the numbers of the factory, as long as {@code /cf} is open (see {@link ChocolateFactory}).
 *
 * <p>A feature of its own, not one of the 26.3 migration. It always sits at its default position to the left of the window and does <b>not appear in the HUD editor</b> (user request, 5.12.: "the
 * default position is enough, that it is always there, otherwise /shoki hud gets so cluttered"; see {@link SafariHud.Panel#editable()}). The lines carry their colors in the text (§ codes), as with SkyHanni.
 */
public final class ChocolateFactoryHud {

    private ChocolateFactoryHud() {
    }

    /** Should the panel be drawn now? */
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
