package com.shokiteufel.shokimod.render.hud;

import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.data.ModConfig.IqCategory;
import com.shokiteufel.shokimod.handler.FireVeil;

import net.minecraft.client.Minecraft;

import java.util.Locale;

/**
 * The timer panel for Fire Veil: how much longer the spell is active, then two seconds of "READY".
 *
 * Origin: IQ (Apache-2.0, PeHenrii and DarkJota), {@code FireVeilOverlayWidget}. Taken over are the wording ("Fire Veil: 4.83s",
 * "Fire Veil: READY"), the color steps of the number (green, yellow, orange, red at more than 75, 50, 25 percent of the time) and that the panel
 * is only there during the spell and the ready display. Different: here it is a panel of the HUD editor ({@code /shoki hud}) like
 * the others, with position, size and opacity; in the editor it is always there, otherwise it could never be positioned.
 */
public final class FireVeilHud {

    private FireVeilHud() {
    }

    private static IqCategory cfg() {
        return ModConfig.INSTANCE.iq;
    }

    /** Is the HUD editor currently open? The one place that is named differently per Minecraft version (26.1: screen, 26.2/26.3: gui.screen()) */
    private static boolean editorOpen() {
        return Minecraft.getInstance().gui.screen() instanceof com.shokiteufel.shokimod.gui.HudEditorScreen;
    }

    /** Should the panel be drawn now? */
    public static boolean shownNow() {
        return shownAt(System.currentTimeMillis(), editorOpen());
    }

    /** The same question for a given time */
    public static boolean shownAt(long now, boolean editorOpen) {
        IqCategory c = cfg();
        if (!timerOn(c.fireVeilTimer, c.fireVeil, c.fireVeilCountdown)) return false;
        return editorOpen || FireVeil.shouldDisplayCountdown(now);
    }

    /**
     * Is there a panel at all? The timer is a feature of its own and does not need the overlay; whoever has the overlay can still get the panel
     * there via "Ability countdown".
     */
    static boolean timerOn(boolean timer, boolean overlay, boolean overlayCountdown) {
        return timer || (overlay && overlayCountdown);
    }

    /** The color of the number according to the remaining time */
    static int colourFor(long remainingMs) {
        double ratio = Math.min(1.0, Math.max(0.0, remainingMs / (double) FireVeil.ABILITY_MS));
        if (ratio > 0.75) return HudColours.GREEN;
        if (ratio > 0.50) return HudColours.YELLOW;
        if (ratio > 0.25) return HudColours.GOLD;
        return HudColours.RED;
    }

    /** "4.83s" - two decimals as with IQ; the number changes with every tick, not with every frame */
    public static String seconds(long remainingMs) {
        return String.format(Locale.ROOT, "%.2fs", remainingMs / 1000.0);
    }

    /**
     * The panel as it is drawn now - according to the clock of the last tick, not that of the frame (see
     * {@link FireVeil#tickTime()}). The selection of panels rebuilds it with every new tick.
     */
    public static HudPanel build() {
        return build(FireVeil.tickTime(), editorOpen());
    }

    public static HudPanel build(long now, boolean editorOpen) {
        HudPanel panel = new HudPanel();
        if (FireVeil.isReadyVisible(now)) {
            panel.pair("Fire Veil", "READY", HudColours.AQUA, HudColours.GREEN);
        } else if (editorOpen && !FireVeil.shouldDisplayCountdown(now)) {
            // In the editor there is an example, so that you can see and position the panel
            panel.pair("Fire Veil", seconds(4830L), HudColours.AQUA, colourFor(4830L));
        } else {
            long left = FireVeil.remainingMs(now);
            panel.pair("Fire Veil", seconds(left), HudColours.AQUA, colourFor(left));
        }
        return panel;
    }
}
