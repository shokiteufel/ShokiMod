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
 * The panel with the map of the plots (Garden > Garden Plots Widget).
 *
 * Origin of the idea: Skyblocker (LGPL-3.0, "Garden Plots Widget"). What the map shows and how it is clicked is governed by {@link PlotGrid}; here is the HUD editor's
 * ({@code /shoki hud}) panel for it: since 2.7.12 a grid of square cells as in the window "Configure Plots" ({@link GardenPlotsPanel}), with the icons that
 * were given to the plots there ({@link PlotIcons}). It is there in the Garden, in the editor always (with a few infested plots as an example). With the inventory open, a click
 * on a cell sends {@code /plottp}.
 */
public final class GardenPlotsHud {

    /** Which plots are shown as infested in the HUD editor while you are not in the Garden */
    static final Set<Integer> SAMPLE_INFESTED = Set.of(4, 12, 18);

    private GardenPlotsHud() {
    }

    private static boolean inGarden() {
        return ShoppingListText.isGarden(GameState.Server.map);
    }

    /** Should the panel be drawn now? */
    public static boolean shownNow() {
        if (!ModConfig.INSTANCE.garden.plots.enabled) return false;
        return HudEditorScreen.isOpen() || inGarden();
    }

    /** Which plot the player is standing on, or -1 */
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

    /** A click with the inventory open on a cell of the map: teleport there and swallow the click */
    public static boolean handleClick(double mouseX, double mouseY) {
        SafariHud.Panel panel = SafariHud.Panel.GARDEN_PLOTS;
        if (HudEditorScreen.isOpen() || !panel.visible() || !panel.showsHere() || !panel.showsNow() || !inGarden()) return false;
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || client.getConnection() == null) return false;

        float scale = SafariHud.scaleNow(panel, panel.scale());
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
