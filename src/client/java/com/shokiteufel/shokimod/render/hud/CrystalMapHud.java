package com.shokiteufel.shokimod.render.hud;

import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.gui.HudEditorScreen;
import com.shokiteufel.shokimod.handler.CrystalMap;

/**
 * Der Kasten mit der Karte der Crystal Hollows (Mining > Map > Show map). Er steht in den Crystal Hollows, im HUD-Editor ({@code /shoki hud}) immer - mit ein paar Orten als Beispiel,
 * solange man nicht dort ist. Was die Karte zeigt, steht in {@link CrystalMapPanel}; die Orte stammen aus {@link CrystalMap}.
 */
public final class CrystalMapHud {

    private CrystalMapHud() {
    }

    /** Soll der Kasten jetzt gezeichnet werden? */
    public static boolean shownNow() {
        if (!ModConfig.INSTANCE.mining.map.showMap) return false;
        return HudEditorScreen.isOpen() || CrystalMap.inHollows();
    }

    public static HudPanel build() {
        boolean sample = HudEditorScreen.isOpen() && !CrystalMap.inHollows();
        return new CrystalMapPanel(sample ? null : CrystalMap.snapshot(), sample, ModConfig.INSTANCE.mining.map.markerSize);
    }
}
