package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.gui.HudEditorScreen;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;

/**
 * HUD > Editor key: Die Taste, die den HUD-Editor oeffnet - dasselbe wie {@code /shoki hud}.
 *
 * <p>Wunsch des Users (29.11.): "fuege die Moeglichkeit hinzu, dass man /shoki hud auf einen Hotkey setzen kann". Gefragt wird in jedem Tick, wie bei den anderen Tasten der Mod
 * ({@link ShortcutHandler#isDown}); der Editor geht erst auf, wenn die Taste von oben nach unten wechselt (einmal je Druck, nicht solange man sie haelt). Von Haus aus ist keine Taste
 * gewaehlt ({@link FeatureGate#hudEditorKey}), dann kostet der Tick eine Abfrage.
 *
 * <p>Die Taste gilt nur, solange kein Fenster offen ist: Im Chat, in einem Schild oder einer Suche tippt man Buchstaben, und ein offenes Inventar oder eine Kiste schliesst der Editor beim
 * Aufgehen - die Taste soll weder das eine stoeren noch das andere ungefragt zumachen. Sie gilt auch ausserhalb von SkyBlock, wie der Befehl. Der Editor ist ein eigenes Fenster der Mod
 * und oeffnet sich wie nach dem Befehl ohne Vorgaenger ({@code HudEditorScreen(null, false)}).
 */
public final class HudEditorKey {

    private static boolean keyWasDown = false;

    private HudEditorKey() {
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(HudEditorKey::tick);
    }

    /** Rein: Hat jemand die Taste gerade erst gedrueckt? Nur der Wechsel von oben nach unten zaehlt, nicht das Halten */
    static boolean pressed(boolean down, boolean wasDown) {
        return down && !wasDown;
    }

    /**
     * Rein: Soll die Taste jetzt etwas tun? Nur ohne offenes Fenster und mit einem Spieler in der Welt.
     *
     * @param playerInWorld ob ein Spieler da ist (nicht im Titelbild oder beim Laden)
     * @param screenOpen    ob irgendein Fenster offen ist (auch der Chat)
     */
    static boolean mayOpen(boolean playerInWorld, boolean screenOpen) {
        return playerInWorld && !screenOpen;
    }

    private static void tick(Minecraft client) {
        if (!FeatureGate.hudEditorKey()) {
            keyWasDown = false;
            return;
        }
        boolean down = ShortcutHandler.isDown(ModConfig.INSTANCE.hud.editorKey);
        boolean press = pressed(down, keyWasDown);
        keyWasDown = down;
        if (!press || !mayOpen(client.player != null, client.gui.screen() != null)) return;
        client.setScreenAndShow(new HudEditorScreen(null, false));
    }
}
