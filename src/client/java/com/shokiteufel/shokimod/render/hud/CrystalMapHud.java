package com.shokiteufel.shokimod.render.hud;

import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.gui.HudEditorScreen;
import com.shokiteufel.shokimod.handler.CrystalMap;

/**
 * The panel with the map of the Crystal Hollows (Mining > Map > Show map). It is there in the Crystal Hollows, in the HUD editor ({@code /shoki hud}) always - with a few locations as an example
 * while you are not there. What the map shows is in {@link CrystalMapPanel}; the locations come from {@link CrystalMap}.
 */
public final class CrystalMapHud {

    private CrystalMapHud() {
    }

    /** Should the panel be drawn now? */
    public static boolean shownNow() {
        if (!ModConfig.INSTANCE.mining.map.showMap) return false;
        return HudEditorScreen.isOpen() || CrystalMap.inHollows();
    }

    public static HudPanel build() {
        boolean sample = HudEditorScreen.isOpen() && !CrystalMap.inHollows();
        return new CrystalMapPanel(sample ? null : CrystalMap.snapshot(), sample, ModConfig.INSTANCE.mining.map.markerSize);
    }
}
