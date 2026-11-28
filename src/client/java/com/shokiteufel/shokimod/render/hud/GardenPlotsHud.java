package com.shokiteufel.shokimod.render.hud;

import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.garden.PlotGrid;
import com.shokiteufel.shokimod.garden.PlotIcons;
import com.shokiteufel.shokimod.garden.PlotsState;
import com.shokiteufel.shokimod.garden.ShoppingListText;
import com.shokiteufel.shokimod.gui.HudEditorScreen;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

import java.util.Set;

/**
 * Der Kasten mit der Karte der Plots (Garden > Garden Plots Widget).
 *
 * Herkunft der Idee: Skyblocker (LGPL-3.0, "Garden Plots Widget"). Was die Karte zeigt und wie sie geklickt wird, regelt {@link PlotGrid}; hier ist der Kasten des
 * HUD-Editors ({@code /shoki hud}) dazu: seit 2.7.12 ein Raster aus quadratischen Feldern wie im Fenster "Configure Plots" ({@link GardenPlotsPanel}), mit den Symbolen, die
 * man den Plots dort gegeben hat ({@link PlotIcons}). Er steht im Garden, im Editor immer (mit ein paar befallenen Plots als Beispiel). Bei offenem Inventar schickt ein Klick
 * auf ein Feld {@code /plottp}.
 */
public final class GardenPlotsHud {

    /** Welche Plots im HUD-Editor als befallen gezeigt werden, solange man nicht im Garden steht */
    static final Set<Integer> SAMPLE_INFESTED = Set.of(4, 12, 18);

    private GardenPlotsHud() {
    }

    private static boolean inGarden() {
        return ShoppingListText.isGarden(GameState.Server.map);
    }

    /** Soll der Kasten jetzt gezeichnet werden? */
    public static boolean shownNow() {
        if (!ModConfig.INSTANCE.garden.plots.enabled) return false;
        return HudEditorScreen.isOpen() || inGarden();
    }

    /** Auf welchem Plot steht der Spieler, oder -1 */
    static int currentPlot() {
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.player == null) return -1;
        return PlotGrid.plotAt(client.player.getX(), client.player.getZ());
    }

    public static HudPanel build() {
        boolean sample = HudEditorScreen.isOpen() && !inGarden();
        Set<Integer> infested = sample ? SAMPLE_INFESTED : PlotsState.infested();
        return new GardenPlotsPanel(infested, currentPlot(), PlotIcons::of, PlotIcons.anyKnown());
    }

    /** Ein Klick bei offenem Inventar auf ein Feld der Karte: dorthin teleportieren und den Klick schlucken */
    public static boolean handleClick(double mouseX, double mouseY) {
        SafariHud.Panel panel = SafariHud.Panel.GARDEN_PLOTS;
        if (HudEditorScreen.isOpen() || !panel.visible() || !panel.showsHere() || !panel.showsNow() || !inGarden()) return false;
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || client.getConnection() == null) return false;

        float scale = panel.scale();
        if (scale <= 0 || !(panel.build() instanceof GardenPlotsPanel grid)) return false;
        int plot = grid.plotAt(client.font, (mouseX - SafariHud.originX(panel)) / scale, (mouseY - SafariHud.originY(panel)) / scale);
        if (plot < 0) return false;

        client.getConnection().sendCommand(PlotGrid.teleportCommand(plot));
        if (ModConfig.INSTANCE.garden.plots.closeScreenOnPlotClick) {
            Screen screen = client.gui.screen();
            if (screen != null) screen.onClose();
        }
        return true;
    }
}
