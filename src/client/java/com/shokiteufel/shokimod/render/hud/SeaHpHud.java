package com.shokiteufel.shokimod.render.hud;

import com.shokiteufel.shokimod.gui.HudEditorScreen;
import com.shokiteufel.shokimod.handler.SeaCreatureHp;

import net.minecraft.client.Minecraft;

/**
 * The HP of the sea creatures nearby: one line per creature, name and health points in the colours
 * of its name tag - as with Feesh, only without the symbols on the left and the heart on the right. There is no
 * heading there either.
 *
 * Which creatures are listed here is set in /shoki seacreatures (column HP).
 */
public final class SeaHpHud {

    private SeaHpHud() {
    }

    public static HudPanel build() {
        HudPanel panel = new HudPanel();
        var rows = SeaCreatureHp.rows();
        if (!rows.isEmpty()) {
            for (SeaCreatureHp.Mob mob : rows) panel.line(mob.display(), HudColours.WHITE);
            return panel;
        }
        // In the HUD editor you should be able to grab the panel, even if nothing is nearby
        if (Minecraft.getInstance().gui.screen() instanceof HudEditorScreen) {
            for (String line : SeaCreatureHp.sample()) panel.line(line, HudColours.WHITE);
        }
        return panel;
    }
}
