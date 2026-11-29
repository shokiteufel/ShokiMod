package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.gui.HudEditorScreen;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;

/**
 * HUD > Editor key: Die Taste, die den HUD-Editor oeffnet - dasselbe wie {@code /shoki hud}.
 *
 * <p>Wunsch des Users (29.11.): "fuege die Moeglichkeit hinzu, dass man /shoki hud auf einen Hotkey setzen kann" und, nach der ersten Fassung (2.8.4, die nur ohne offenes Fenster
 * ging): "der Key soll immer klappen, guck mal, wie die Regel bei SH aussieht". Die Regel von SkyHanni ({@code GuiEditManager.onKeyPress}) und damit auch hier: Die Taste gilt, wenn
 * kein Fenster offen ist, im eigenen Inventar und in den Kisten-Fenstern (so sind die Menues von Hypixel: Basar, Auktionshaus, Sack, Hunting Box ...) - nicht im Chat, nicht in
 * Schildern und nicht in anderen Fenstern, in denen man Text tippt (Amboss, Suche). {@code Enter} ist als Taste nicht erlaubt (SkyHanni sagt es im Chat, hier auch), und nach dem
 * Oeffnen gilt eine halbe Sekunde Sperre, damit ein Druck nicht zweimal oeffnet. Im Editor selbst tut die Taste nichts (er ist keines dieser Fenster) und schliesst ihn nicht: Er
 * schliesst sich wie sonst.
 *
 * <p>Gefragt wird in jedem Tick, wie bei den anderen Tasten der Mod ({@link ShortcutHandler#isDown}); der Editor geht erst auf, wenn die Taste von oben nach unten wechselt (einmal
 * je Druck, nicht solange man sie haelt). Von Haus aus ist keine Taste gewaehlt ({@link FeatureGate#hudEditorKey}), dann kostet der Tick eine Abfrage. Sie gilt auch ausserhalb von
 * SkyBlock, wie der Befehl. Der Editor oeffnet sich wie nach dem Befehl ohne Vorgaenger ({@code HudEditorScreen(null, false)}); ein offenes Inventar oder eine Kiste schliesst sich
 * dabei, wie bei jedem Fensterwechsel.
 */
public final class HudEditorKey {

    /** Wo man gerade ist, soweit es fuer die Taste zaehlt */
    enum Where {
        /** Kein Fenster offen */
        NO_SCREEN,
        /** Das eigene Inventar */
        INVENTORY,
        /** Ein Kisten-Fenster: so sind die Menues von Hypixel */
        CONTAINER,
        /** Jedes andere Fenster: Chat, Schilder, Menues, der Editor selbst, Fenster mit einem Eingabefeld */
        OTHER
    }

    /** Die Taste "Enter" (GLFW 257, {@code InputConstants.KEY_RETURN}) darf nicht der Taste des Editors sein: Mit ihr wuerde jede Eingabe im Inventar oder in einem Menue den Editor aufmachen */
    static final int KEY_ENTER = 257;
    /** Nach dem Oeffnen gilt diese Sperre in Millisekunden, wie bei SkyHanni */
    static final long DEBOUNCE_MILLIS = 500L;

    private static boolean keyWasDown = false;
    private static long lastOpenAt = 0L;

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
     * Rein: Soll die Taste jetzt etwas tun? Mit einem Spieler in der Welt und ohne offenes Fenster, im eigenen Inventar oder in einem Kisten-Fenster - in jedem anderen Fenster nicht.
     *
     * @param playerInWorld ob ein Spieler da ist (nicht im Titelbild oder beim Laden)
     * @param where         wo man ist
     */
    static boolean mayOpen(boolean playerInWorld, Where where) {
        return playerInWorld && where != Where.OTHER;
    }

    /** Rein: Ist der Druck zu kurz nach dem letzten Oeffnen? Gilt eine halbe Sekunde ({@link #DEBOUNCE_MILLIS}) */
    static boolean tooSoon(long now, long lastOpenAt) {
        return now - lastOpenAt < DEBOUNCE_MILLIS;
    }

    /** Wo man ist, aus dem offenen Fenster */
    static Where whereOf(Screen screen) {
        if (screen == null) return Where.NO_SCREEN;
        if (screen instanceof InventoryScreen) return Where.INVENTORY;
        if (screen instanceof ContainerScreen) return Where.CONTAINER;
        return Where.OTHER;
    }

    private static void tick(Minecraft client) {
        if (!FeatureGate.hudEditorKey()) {
            keyWasDown = false;
            return;
        }
        int key = ModConfig.INSTANCE.hud.editorKey;
        boolean down = ShortcutHandler.isDown(key);
        boolean press = pressed(down, keyWasDown);
        keyWasDown = down;
        if (!press || !mayOpen(client.player != null, whereOf(client.gui.screen()))) return;

        if (key == KEY_ENTER) {
            client.player.sendSystemMessage(Component.literal("[ShokiMod] ").withStyle(ChatFormatting.DARK_AQUA)
                    .append(Component.literal("You can't use Enter as the key for the panel editor - pick another key under HUD > Editor key.").withStyle(ChatFormatting.GRAY)));
            return;
        }
        long now = System.currentTimeMillis();
        if (tooSoon(now, lastOpenAt)) return;
        lastOpenAt = now;
        client.setScreenAndShow(new HudEditorScreen(null, false));
    }
}
