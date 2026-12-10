package com.shokiteufel.shokimod.render.hud;

import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.data.ModConfig.ReminderCategory;
import com.shokiteufel.shokimod.handler.UbikReminder;
import com.shokiteufel.shokimod.handler.UbikReminder.Phase;

import net.minecraft.client.Minecraft;

/**
 * Der Kasten zu Ubik's Cube im Rift: wie lange die Wartezeit noch dauert, dann READY.
 *
 * <p>Herkunft: Die Idee stammt aus SkyHanni ("Ubik's Cube GUI" mit "Only Show When Ready", hannibal002/SkyHanni, LGPL-2.1). Der Kasten ist hier ein Kasten des HUD-Editors
 * ({@code /shoki hud}) wie die anderen, mit Lage, Größe und Deckkraft, ohne das Würfel-Symbol. Zwei Arten, wie bei SkyHanni: immer da, mit der Restzeit - oder nur, wenn
 * der Würfel wieder spielbar ist. Im HUD-Editor ist er immer da, sonst liesse er sich nie setzen. Die Zeit kommt aus {@link UbikReminder}.
 */
public final class UbikHud {

    private static final String LABEL = "Ubik's Cube";
    /** Das Beispiel im HUD-Editor, solange der Würfel unbekannt ist: 1 h 23 min 45 s */
    private static final long SAMPLE_LEFT_MILLIS = (60L * 60 + 23 * 60 + 45) * 1000L;

    private UbikHud() {
    }

    private static ReminderCategory cfg() {
        return ModConfig.INSTANCE.chat.reminder;
    }

    /** Ist gerade der HUD-Editor offen? */
    private static boolean editorOpen() {
        return Minecraft.getInstance().gui.screen() instanceof com.shokiteufel.shokimod.gui.HudEditorScreen;
    }

    /** Soll der Kasten jetzt gezeichnet werden? */
    public static boolean shownNow() {
        ReminderCategory c = cfg();
        if (!c.ubikHud) return false;
        return shownAt(c.ubikHudOnlyReady, UbikReminder.phase(System.currentTimeMillis()), editorOpen());
    }

    /**
     * Rein: Zeigt sich der Kasten bei dieser Wahl und diesem Stand? Immer, wenn der Kasten an ist und der HUD-Editor offen ist; sonst "nur wenn ready" nur in der Phase READY,
     * und in der Wahl "immer" in jeder Phase - auch unbekannt, damit man sieht, dass die Mod den Würfel noch nicht kennt.
     */
    static boolean shownAt(boolean onlyReady, Phase phase, boolean editorOpen) {
        if (editorOpen) return true;
        return !onlyReady || phase == Phase.READY;
    }

    /** Die Farbe der Zahl nach dem Rest der Zeit: mehr als eine Stunde weiß, dann gelb, unter zehn Minuten orange, unter einer Minute rot */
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

    /** Rein: der Kasten zu einem Zeitpunkt und einem gemerkten "bereit ab" */
    static HudPanel build(long now, long readyAt, boolean editorOpen) {
        HudPanel panel = new HudPanel();
        switch (UbikReminder.phaseOf(readyAt, now)) {
            case READY -> panel.pair(LABEL, "READY", HudColours.LIGHT_PURPLE, HudColours.GREEN);
            case WAITING -> {
                long left = readyAt - now;
                panel.pair(LABEL, UbikReminder.span(left), HudColours.LIGHT_PURPLE, colourFor(left));
            }
            case UNKNOWN -> {
                // Im Editor steht ein Beispiel da; sonst "unknown", denn dann kennt die Mod den Würfel noch nicht (Fenster nie geöffnet, Zeile nie gelesen)
                if (editorOpen) panel.pair(LABEL, UbikReminder.span(SAMPLE_LEFT_MILLIS), HudColours.LIGHT_PURPLE, HudColours.WHITE);
                else panel.pair(LABEL, "unknown", HudColours.LIGHT_PURPLE, HudColours.GRAY);
            }
        }
        return panel;
    }
}
