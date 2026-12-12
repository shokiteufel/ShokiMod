package com.shokiteufel.shokimod.render.hud;

import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.data.ModConfig.DeployableHudCategory;
import com.shokiteufel.shokimod.handler.DeployableTimers;
import com.shokiteufel.shokimod.handler.DeployableTimers.Row;

import net.minecraft.client.Minecraft;

import java.util.List;

/**
 * The timer panel of the deployables: how much longer your own - or all nearby - last, the next to end first.
 *
 * {@link DeployableTimers} calculates the time from the readings of the stands and it counts down evenly; the panel is rebuilt with every
 * tick (see SafariHud), so that the tenths do not jump in quarter-second steps. Yellow from 30, red from 10 seconds.
 * In the HUD editor there are two example lines, otherwise the panel could never be positioned.
 */
public final class DeployableHud {

    private static final long WARN_MILLIS = 30_000L;
    private static final long URGENT_MILLIS = 10_000L;

    private DeployableHud() {
    }

    private static DeployableHudCategory cfg() {
        return ModConfig.INSTANCE.deployables.hud;
    }

    /** Is the HUD editor currently open? The one place that is named differently per Minecraft version (26.1: screen, 26.2/26.3: gui.screen()) */
    private static boolean editorOpen() {
        return Minecraft.getInstance().gui.screen() instanceof com.shokiteufel.shokimod.gui.HudEditorScreen;
    }

    /** Should the panel be drawn now? Only with something in it - in the HUD editor always */
    public static boolean shownNow() {
        return cfg().enabled && (editorOpen() || DeployableTimers.hasRows());
    }

    static int colourFor(long remainingMs) {
        if (remainingMs <= URGENT_MILLIS) return HudColours.RED;
        if (remainingMs <= WARN_MILLIS) return HudColours.YELLOW;
        return HudColours.WHITE;
    }

    /** The panel as it is drawn now - according to the clock of the last tick */
    public static HudPanel build() {
        return build(DeployableTimers.tickTime(), editorOpen());
    }

    public static HudPanel build(long now, boolean editorOpen) {
        DeployableHudCategory c = cfg();
        HudPanel panel = new HudPanel();
        List<Row> rows = DeployableTimers.rows(now);
        if (rows.isEmpty() && editorOpen) {
            // In the editor there are examples, so that you can see and position the panel
            panel.pair("Plasmaflux Power Orb", DeployableTimers.format(27_400L, c.tenths), HudColours.GOLD, colourFor(27_400L));
            panel.pair("Totem of Corruption", DeployableTimers.format(127_000L, c.tenths), HudColours.GOLD, colourFor(127_000L));
            return panel;
        }
        boolean own = c.mode == ModConfig.DeployableHudMode.OWN;
        for (Row row : rows) {
            // In the mode "all nearby" your own are golden, those of others gray
            int label = own || row.mine() ? HudColours.GOLD : HudColours.GRAY;
            panel.pair(row.name(), DeployableTimers.format(row.remainingMs(), c.tenths), label, colourFor(row.remainingMs()));
        }
        return panel;
    }
}
