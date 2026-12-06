package com.shokiteufel.shokimod.render.hud;

import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.garden.FarmingHudLines;
import com.shokiteufel.shokimod.gui.HudEditorScreen;
import com.shokiteufel.shokimod.handler.FarmingHudState;

import java.util.List;

/**
 * Der Kasten zu Farming HUD (Garden > Farming HUD): Yaw, Pitch und BPS - auf Wunsch auch die gezaehlten Bloecke und das Tempo (siehe {@link FarmingHudState}).
 *
 * <p>Gebaut wie der Kasten "Performance": Beschriftung in Gold, der Wert in Weiss; untereinander oder in einer Zeile nebeneinander (dann stecken die Farben als Codes im Text, weil eine
 * Zeile nur eine Farbe kennt). Eigene Funktion, keine der 26.3-Umstellung. Er steht dort, wo man ihn im HUD-Editor ({@code /shoki hud}) hingesetzt hat, nur im Garden; im HUD-Editor steht er
 * immer, mit einem Beispiel.
 */
public final class FarmingHud {

    private static final int LABEL_COLOUR = HudColours.GOLD;
    /** Abstand zwischen zwei Angaben in der einzeiligen Form */
    private static final String GAP = "  ";

    private FarmingHud() {
    }

    /** Soll der Kasten jetzt gezeichnet werden? */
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
