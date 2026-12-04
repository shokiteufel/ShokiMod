package com.shokiteufel.shokimod.render.hud;

import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.gui.HudEditorScreen;
import com.shokiteufel.shokimod.handler.FishingHookDisplay;

/**
 * Der Kasten zur Zeit ueber dem Angelhaken: nur die Zahl (oder der Alarm), gross, ohne Untergrund.
 *
 * Herkunft der Idee: SkyHanni ("Fishing Hook Display"). Er steht nur da, solange der eigene Haken eine Zahl oder ein "!!!" zeigt; im HUD-Editor
 * ({@code /shoki hud}) immer, mit einem Beispiel, damit er sich setzen laesst. Lage, Groesse und Deckkraft sind einstellbar; die Deckkraft steht
 * von Haus aus auf null, es wird also nur die Schrift gezeichnet.
 */
public final class FishingHookHud {

    /** Das Beispiel im Editor: eine Zahl, wie Hypixel sie schreibt (gelb, fett) */
    static final String SAMPLE = "§e§l2.1";

    private FishingHookHud() {
    }

    /**
     * Rein: Liegt ein Fenster mit Plaetzen (Inventar, Kiste, Basar ...) ueber dem Spiel? Dann steht der Kasten nicht da: Er laege sonst quer ueber den Gegenstaenden (Meldung des Users, 4.12.,
     * Bild des Inventars mit dem Alarmtext "ALARM!" darueber: "der Fishing Hook Display soll nicht ueber dem Inventar angezeigt werden"). Die Klasse des Fensters, damit es ohne Spiel pruefbar ist.
     */
    static boolean windowCovers(Class<?> screen) {
        return screen != null && net.minecraft.client.gui.screens.inventory.AbstractContainerScreen.class.isAssignableFrom(screen);
    }

    /** Soll der Kasten jetzt gezeichnet werden? Im HUD-Editor immer (mit dem Beispiel); sonst nur mit einer Zahl oder einem Alarm und ohne ein Fenster mit Plaetzen darueber */
    public static boolean shownNow() {
        if (!ModConfig.INSTANCE.fishing.hookDisplay.enabled) return false;
        if (HudEditorScreen.isOpen()) return true;
        if (FishingHookDisplay.shown() == null) return false;
        net.minecraft.client.gui.screens.Screen screen = net.minecraft.client.Minecraft.getInstance().gui.screen();
        return screen == null || !windowCovers(screen.getClass());
    }

    public static HudPanel build() {
        String text = FishingHookDisplay.shown();
        if (text == null) text = SAMPLE;
        HudPanel panel = new HudPanel();
        panel.line(text, HudColours.WHITE);
        return panel;
    }
}
