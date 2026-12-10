package com.shokiteufel.shokimod.render;

import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.gui.BannerDesignScreen;
import com.shokiteufel.shokimod.render.hud.SafariHud;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Alles, was diese Mod über das Spielbild legt. Aufgerufen aus dem HudRenderMixin. */
public class HudRenderer {

    /** Hat der Einsprung vor der Spielerliste in diesem Bild die Kästen schon gezeichnet? Wird mit dem Bildende zurückgesetzt */
    private static boolean panelsDone = false;
    private static boolean hookNoted = false;
    private static boolean fallbackNoted = false;

    public static void render(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
        boolean done = panelsDone;
        panelsDone = false;
        // Fürs Performance log (Reiter Logs): ein Aufruf je Bild, ohne den Schalter kostet es einen Blick auf ein Flag
        com.shokiteufel.shokimod.util.PerfSampler.bild();
        com.shokiteufel.shokimod.util.DungeonLog.bild();
        // Die Einblendung läuft auch außerhalb von SkyBlock, damit der Testknopf
        // im Einstellungsfenster überall etwas zeigt.
        // Der Sandbox zeichnet die Vorschau selbst, über seinem Fenster - hier würde sie darunter liegen
        if (!(Minecraft.getInstance().gui.screen() instanceof BannerDesignScreen)) DropBanner.render(graphics);

        Minecraft client = Minecraft.getInstance();
        if (client.player == null || client.gui.hud.isHidden()) return;
        if (client.level == null) return;
        if (!GameState.Server.isSkyblock()) return;

        // Namensschilder werden als HUD gezeichnet, nicht als Text in der Welt:
        // so liegen sie sicher vor dem Glow-Nacheffekt
        BossNameplateRenderer.render(graphics, client, deltaTracker.getGameTimeDeltaPartialTick(true));
        // Garden > Visitor Reward Warning > Show over Name: die Belohnung über dem Namen des Besuchers
        VisitorRewardNames.render(graphics, client, deltaTracker.getGameTimeDeltaPartialTick(true));
        // Misc > Hotbar cooldowns: die Zahlen auf den Plätzen der Leiste (fertig gerechnet vom Tick, hier nur gezeichnet)
        HotbarCooldownHud.render(graphics);

        // Rückfall: Kam der Aufruf vor der Spielerliste in diesem Bild nicht an (der Einsprung fand sein Ziel in dieser Spielversion nicht),
        // kommen die Kästen hier, wie bis 2.3.14 - dann liegen sie über der Spielerliste, aber sie fehlen nie
        if (!done) {
            if (!fallbackNoted) {
                fallbackNoted = true;
                com.shokiteufel.shokimod.ShokiMod.LOGGER.info("[Hud] the panels are drawn at the end of the frame: the hook before the player list did not fire");
            }
            renderPanels(graphics);
        }
    }

    /** Der Einsprung vor dem Chat (HudRenderMixin): zeichnet die Kästen und merkt, dass das Bildende es nicht noch einmal tun muss */
    public static void renderPanelsBeforeChat(GuiGraphicsExtractor graphics) {
        panelsDone = true;
        if (!hookNoted) {
            hookNoted = true;
            com.shokiteufel.shokimod.ShokiMod.LOGGER.info("[Hud] the panels are drawn before the chat and the player list (Tab), so both cover them");
        }
        renderPanels(graphics);
    }

    /**
     * Die Kästen dieser Mod, vor dem Chat und der Spielerliste (Taste Tab) gezeichnet statt am Ende des Bildes: So liegen beide über ihnen, statt
     * dass sie sich durch die Kästen hindurch lesen lassen müssen (User 18.11.: "die Tabs von Shoki sollen hinter dem Tab-Fenster stehen",
     * 19.11.: "der Chat soll wie Tab auch über den Fenstern von Shoki liegen"). Der Aufruf kommt aus dem HudRenderMixin, genau vor dem Zeichnen des
     * Chats. Banner und Namensschilder bleiben am Ende des Bildes ({@link #render}): Ein Alarm soll auch bei gedruckter Taste zu sehen sein.
     */
    public static void renderPanels(GuiGraphicsExtractor graphics) {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || client.gui.hud.isHidden()) return;
        if (client.level == null) return;
        if (!GameState.Server.isSkyblock()) return;

        // Während man Banner oder Kästen einrichtet, sollen die Kästen nicht dazwischenliegen.
        // Bei jedem anderen offenen Fenster zeichnet sie der NearbyOverlayMixin darüber -
        // hier noch einmal zu zeichnen kostet dieselbe Arbeit und verschwindet hinter dem Fenster.
        // Ausnahme: Skill progress und sein Balken liegen bei Inventar, Kiste und Storage UNTER dem Fenster (Wunsch des Users, 4.12.): Dieser Durchgang liegt ohnehin darunter, also zeichnet er
        // sie, und die Überlagerung über dem Fenster lässt sie aus (SafariHud#drawsInPass)
        net.minecraft.client.gui.screens.Screen open = client.gui.screen();
        if (open != null) {
            if (SafariHud.isWindowWithSlots(open.getClass())) SafariHud.renderBelowWindows(graphics);
            return;
        }
        SafariHud.render(graphics);
        // Die Funny Map: der ganze Dungeon, nach den Kästen gezeichnet, damit sie über der Karte von NoammAddons liegt
        com.shokiteufel.shokimod.dungeonkarte.FunnyKarteHud.render(graphics);
    }
}
