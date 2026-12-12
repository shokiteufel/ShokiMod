package com.shokiteufel.shokimod.render.hud;

import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.data.ModConfig.ReminderCategory;
import com.shokiteufel.shokimod.handler.UbikReminder;
import com.shokiteufel.shokimod.handler.UbikReminder.Phase;

import net.minecraft.client.Minecraft;

/**
 * The box for Ubik's Cube in the Rift: how long the cooldown still lasts, then READY.
 *
 * <p>Origin: the idea comes from SkyHanni ("Ubik's Cube GUI" with "Only Show When Ready", hannibal002/SkyHanni, LGPL-2.1). Here the box is a box of the HUD editor
 * ({@code /shoki hud}) like the others, with position, size and opacity, without the cube icon. Two modes, as in SkyHanni: always there, with the remaining time - or only when
 * the cube can be played again. In the HUD editor it is always there, otherwise it could never be placed. The time comes from {@link UbikReminder}.
 */
public final class UbikHud {

    private static final String LABEL = "Ubik's Cube";
    /** The example in the HUD editor as long as the cube is unknown: 1 h 23 min 45 s */
    private static final long SAMPLE_LEFT_MILLIS = (60L * 60 + 23 * 60 + 45) * 1000L;

    private UbikHud() {
    }

    private static ReminderCategory cfg() {
        return ModConfig.INSTANCE.chat.reminder;
    }

    /** Is the HUD editor currently open? */
    private static boolean editorOpen() {
        return Minecraft.getInstance().gui.screen() instanceof com.shokiteufel.shokimod.gui.HudEditorScreen;
    }

    /** Should the box be drawn now? */
    public static boolean shownNow() {
        ReminderCategory c = cfg();
        if (!c.ubikHud) return false;
        return shownAt(c.ubikHudOnlyReady, UbikReminder.phase(System.currentTimeMillis()), editorOpen());
    }

    /**
     * Pure: does the box show with this choice and this state? Always if the box is on and the HUD editor is open; otherwise "only when ready" only in the READY phase,
     * and with the choice "always" in every phase - also unknown, so that one can see that the mod does not know the cube yet.
     */
    static boolean shownAt(boolean onlyReady, Phase phase, boolean editorOpen) {
        if (editorOpen) return true;
        return !onlyReady || phase == Phase.READY;
    }

    /** The color of the number according to the remaining time: more than an hour white, then yellow, under ten minutes orange, under one minute red */
    static int colourFor(long leftMillis) {
        if (leftMillis > 60L * 60 * 1000) return HudColours.WHITE;
        if (leftMillis > 10L * 60 * 1000) return HudColours.YELLOW;
        if (leftMillis > 60L * 1000) return HudColours.GOLD;
        return HudColours.RED;
    }

    public static HudPanel build() {
        return build(System.currentTimeMillis(), editorOpen());
    }

    static HudPanel build(long now, boolean editorOpen) {
        return build(now, UbikReminder.readyAt(), editorOpen);
    }

    /** Pure: the box for a point in time and a remembered "ready from" */
    static HudPanel build(long now, long readyAt, boolean editorOpen) {
        HudPanel panel = new HudPanel();
        switch (UbikReminder.phaseOf(readyAt, now)) {
            case READY -> panel.pair(LABEL, "READY", HudColours.LIGHT_PURPLE, HudColours.GREEN);
            case WAITING -> {
                long left = readyAt - now;
                panel.pair(LABEL, UbikReminder.span(left), HudColours.LIGHT_PURPLE, colourFor(left));
            }
            case UNKNOWN -> {
                // In the editor an example is shown; otherwise "unknown", because then the mod does not know the cube yet (window never opened, line never read)
                if (editorOpen) panel.pair(LABEL, UbikReminder.span(SAMPLE_LEFT_MILLIS), HudColours.LIGHT_PURPLE, HudColours.WHITE);
                else panel.pair(LABEL, "unknown", HudColours.LIGHT_PURPLE, HudColours.GRAY);
            }
        }
        return panel;
    }
}
