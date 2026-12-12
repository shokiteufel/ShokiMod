package com.shokiteufel.shokimod.render.hud;

import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.garden.FarmingHudLines;
import com.shokiteufel.shokimod.gui.HudEditorScreen;
import com.shokiteufel.shokimod.handler.FarmingHudState;

import java.util.List;

/**
 * The panel for Farming HUD (Garden > Farming HUD): Yaw, Pitch and BPS - if desired also the counted blocks and the speed (see {@link FarmingHudState}).
 *
 * <p>Built like the panel "Performance": label in gold, the value in white; one below the other or side by side in one line (then the colors are embedded as codes in the text, because a
 * line only knows one color). A feature of its own, not one of the 26.3 migration. It sits where you placed it in the HUD editor ({@code /shoki hud}), only in the Garden; in the HUD editor it is
 * always there, with an example.
 */
public final class FarmingHud {

    private static final int LABEL_COLOUR = HudColours.GOLD;
    /** Spacing between two readings in the single-line form */
    private static final String GAP = "  ";

    private FarmingHud() {
    }

    /** Should the panel be drawn now? */
    public static boolean shownNow() {
        if (!ModConfig.INSTANCE.garden.farmingHud.enabled) return false;
        return HudEditorScreen.isOpen() || FarmingHudState.activeNow(System.currentTimeMillis());
    }

    public static HudPanel build() {
        ModConfig.GardenFarmingHudCategory c = ModConfig.INSTANCE.garden.farmingHud;
        long now = System.currentTimeMillis();
        FarmingHudLines.Values values;
        if (FarmingHudState.inGarden()) values = FarmingHudState.values(now);
        else if (HudEditorScreen.isOpen()) values = FarmingHudState.sample();
        else return new HudPanel();

        FarmingHudLines.Show show = new FarmingHudLines.Show(c.showYaw, c.showPitch, c.showBps, c.showBlocks, c.showSpeed, c.decimals);
        List<FarmingHudLines.Line> lines = FarmingHudLines.lines(show, values);
        HudPanel panel = new HudPanel();
        if (lines.isEmpty()) return panel;

        if (c.arrangement == ModConfig.HudArrangement.INLINE) {
            StringBuilder line = new StringBuilder();
            for (int i = 0; i < lines.size(); i++) {
                if (i > 0) line.append(GAP);
                line.append("§6").append(lines.get(i).label()).append(" §f").append(lines.get(i).value());
            }
            panel.line(line.toString(), LABEL_COLOUR);
            return panel;
        }
        for (FarmingHudLines.Line line : lines) {
            panel.pair(line.label() + ":", line.value(), LABEL_COLOUR, HudColours.WHITE);
        }
        return panel;
    }
}
