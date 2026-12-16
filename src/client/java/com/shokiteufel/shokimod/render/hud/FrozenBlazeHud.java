package com.shokiteufel.shokimod.render.hud;

import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.gui.HudEditorScreen;
import com.shokiteufel.shokimod.handler.FrozenBlaze;

/**
 * The timer panel for the Frozen Blazing Aura: how many more seconds it is active until you have to move again.
 *
 * Origin of the idea: Riccio Fishing Utils (GPL-3.0), "Frozen Blaze aura timer". The rule behind it is in {@link FrozenBlaze}. Here the
 * panel is own work: a panel of the HUD editor ({@code /shoki hud}) with position, size and opacity, its own wording and color steps
 * green, yellow and red. It is only there while you wear the whole set and no window with slots is open; in the editor always, otherwise it could never be positioned.
 */
public final class FrozenBlazeHud {

    private FrozenBlazeHud() {
    }

    /** Should the panel be drawn now? */
    public static boolean shownNow() {
        if (!ModConfig.INSTANCE.fishing.frozenBlaze.auraTimer) return false;
        // HudEditorScreen.isOpen() instead of Minecraft.screen: access to it is named differently on 26.2 and 26.3, the flag is not
        if (HudEditorScreen.isOpen()) return true;
        // Not over the inventory or a menu: it would lie across the items
        return FrozenBlaze.isWearing() && !SafariHud.windowWithSlotsOpen();
    }

    /** The color of the number: more than ten seconds green, up to ten yellow, up to five and off red */
    static int colourFor(int seconds) {
        if (seconds <= 5) return HudColours.RED;
        if (seconds <= 10) return HudColours.YELLOW;
        return HudColours.GREEN;
    }

    /** The value: the seconds, and when the aura is off, a hint about what to do */
    static String valueFor(int seconds) {
        return seconds <= 0 ? "OFF - move!" : seconds + "s";
    }

    public static HudPanel build() {
        // In the editor, without the set worn, there is an example
        int seconds = !FrozenBlaze.isWearing() && HudEditorScreen.isOpen() ? 30 : FrozenBlaze.auraSecondsLeft();
        HudPanel panel = new HudPanel();
        panel.pair("Blazing Aura", valueFor(seconds), HudColours.AQUA, colourFor(seconds));
        return panel;
    }
}
