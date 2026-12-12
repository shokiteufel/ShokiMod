package com.shokiteufel.shokimod.render.hud;

import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.gui.HudEditorScreen;
import com.shokiteufel.shokimod.handler.NpcDayLimit;

/**
 * The panel for the NPC Daily Limit Tracker: how much of the daily limit of the NPCs is already used up, for example 400k/500m.
 *
 * Origin of the idea: SkyHanni ("NPC Daily Limit Tracker"). It stands in SkyBlock as long as the tracker is on; in the HUD editor
 * ({@code /shoki hud}) always, so that it can be placed.
 */
public final class NpcDayLimitHud {

    private NpcDayLimitHud() {
    }

    /** Should the panel be drawn now? */
    public static boolean shownNow() {
        if (!ModConfig.INSTANCE.misc.npcLimit.enabled) return false;
        return GameState.Server.isSkyblock() || HudEditorScreen.isOpen();
    }

    public static HudPanel build() {
        HudPanel panel = new HudPanel();
        // "§6400k§f/§6500m": with HUD > Bold numbers both bold; NpcDayLimit.hudLine() itself stays unchanged (tests check the text)
        String line = NpcDayLimit.hudLine();
        panel.line(HudNumbers.bold() ? HudNumbers.bolden(line) : line, HudColours.WHITE);
        return panel;
    }
}
