package com.shokiteufel.shokimod.render.hud;

import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.gui.HudEditorScreen;
import com.shokiteufel.shokimod.handler.LegionBobbin;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * The panel for the Legion/Bobbin Overlay: one line each for Legion (players nearby and what they give) and for Bobbin' Time (bobbers
 * nearby and what they give), for example "Legion: 12 (4.2%)".
 *
 * Origin of the idea: SkyHanni ("Legion/Bobbin Overlay"). Legion and Bobbin' Time can be switched on and off individually ("Show Legion",
 * "Show Bobbin' Time"). With "Hide without enchant" a line is only there if the armour carries the enchantment; in the HUD editor
 * ({@code /shoki hud}) always, with example values, so that the panel can be placed.
 */
public final class LegionBobbinHud {

    private LegionBobbinHud() {
    }

    /** Is the line there? Without "Hide without enchant" always, otherwise only with the enchantment on the armour */
    static boolean showsLine(boolean hideWithoutEnchant, boolean wearing) {
        return !hideWithoutEnchant || wearing;
    }

    /** Is the line there? Only with its switch (Show Legion / Show Bobbin' Time), and then like {@link #showsLine} */
    static boolean lineStands(boolean switchedOn, boolean hideWithoutEnchant, boolean wearing) {
        return switchedOn && showsLine(hideWithoutEnchant, wearing);
    }

    /** Should the panel be drawn now? In SkyBlock, as long as it is on and one line has something to say; in the HUD editor always (unless both lines are off) */
    public static boolean shownNow() {
        ModConfig.LegionBobbinCategory c = ModConfig.INSTANCE.misc.legionBobbin;
        if (!c.enabled || !(c.showLegion || c.showBobbin)) return false;
        if (HudEditorScreen.isOpen()) return true;
        return GameState.Server.isSkyblock()
                && (lineStands(c.showLegion, c.hideWithoutEnchant, LegionBobbin.wearingLegion())
                        || lineStands(c.showBobbin, c.hideWithoutEnchant, LegionBobbin.wearingBobbin()));
    }

    /** A number rounded to two places, as SkyHanni writes it: 7.0, 4.2, 0.35 */
    static String number(double value) {
        return Double.toString(BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP).doubleValue());
    }

    /** "Legion: 12 (4.2%)" - the label bold in light purple, the count in aqua, the value in grey */
    static String legionLine(int players, double percent) {
        return "§d§lLegion: §r§b" + players + " §r§7(" + number(percent) + "%)";
    }

    /** "Bobbin': 3 (1.8%)" - the label bold in dark aqua, the count in aqua, the value in grey */
    static String bobbinLine(int bobbers, double percent) {
        return "§3§lBobbin': §r§b" + bobbers + " §r§7(" + number(percent) + "%)";
    }

    public static HudPanel build() {
        HudPanel panel = new HudPanel();
        ModConfig.LegionBobbinCategory c = ModConfig.INSTANCE.misc.legionBobbin;
        boolean legion = lineStands(c.showLegion, c.hideWithoutEnchant, LegionBobbin.wearingLegion());
        boolean bobbin = lineStands(c.showBobbin, c.hideWithoutEnchant, LegionBobbin.wearingBobbin());
        // In the editor with nothing to say, example values are shown, but only for the lines that are on:
        // Legion V (0.35 per player) with 12 players, Bobbin' III (0.6 per bobber) with 3 bobbers
        if (!legion && !bobbin && HudEditorScreen.isOpen()) {
            if (c.showLegion) panel.line(legionLine(12, 12 * 0.35), HudColours.WHITE);
            if (c.showBobbin) panel.line(bobbinLine(3, 3 * 0.6), HudColours.WHITE);
            return panel;
        }
        if (legion) panel.line(legionLine(LegionBobbin.players(), LegionBobbin.legionPercent()), HudColours.WHITE);
        if (bobbin) panel.line(bobbinLine(LegionBobbin.bobbers(), LegionBobbin.bobbinPercent()), HudColours.WHITE);
        return panel;
    }
}
